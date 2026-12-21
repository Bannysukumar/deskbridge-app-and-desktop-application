package com.desk.bridge.webrtc

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

data class RemoteAudioChunk(
    val seq: Long,
    val pcm: ByteArray,
    val sampleRate: Int,
    val channels: Int
)

class AudioClient(
    private val apiBase: String,
    private val accessToken: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
) {
    suspend fun poll(
        sessionId: String,
        source: String,
        after: Long,
        maxChunks: Int = 4
    ): RemoteAudioChunk? =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(
                    "${apiBase.trimEnd('/')}/sessions/$sessionId/audio" +
                        "?source=$source&after=$after&max=$maxChunks"
                )
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "application/octet-stream")
                .get()
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    when (response.code) {
                        204 -> null
                        in 200..299 -> {
                            val bytes = response.body?.bytes() ?: return@use null
                            if (bytes.isEmpty()) return@use null
                            RemoteAudioChunk(
                                seq = response.header("X-Audio-Seq")?.toLongOrNull() ?: (after + 1),
                                pcm = bytes,
                                sampleRate = response.header("X-Audio-Sample-Rate")?.toIntOrNull() ?: 16000,
                                channels = response.header("X-Audio-Channels")?.toIntOrNull() ?: 1
                            )
                        }
                        else -> null
                    }
                }
            } catch (_: SocketTimeoutException) {
                null
            } catch (_: Exception) {
                null
            }
        }

    suspend fun publish(sessionId: String, source: String, pcm: ByteArray, sampleRate: Int = 16000) =
        withContext(Dispatchers.IO) {
            if (pcm.isEmpty()) return@withContext
            val body = pcm.toRequestBody("application/octet-stream".toMediaType())
            val request = Request.Builder()
                .url(
                    "${apiBase.trimEnd('/')}/sessions/$sessionId/audio" +
                        "?source=$source&sampleRate=$sampleRate&channels=1"
                )
                .header("Authorization", "Bearer $accessToken")
                .post(body)
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (response.code !in 200..299) {
                        // Soft-fail — Call stays up; next batch retries.
                        return@use
                    }
                }
            } catch (_: SocketTimeoutException) {
                // Soft-fail timeouts so UI does not flash "timeout" during Call.
            } catch (_: Exception) {
            }
        }
}
