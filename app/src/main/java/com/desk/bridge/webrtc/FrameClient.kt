package com.desk.bridge.webrtc

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class RemoteFrame(
    val seq: Long,
    val jpegBytes: ByteArray,
    val width: Int,
    val height: Int,
    val capturedAtMs: Long
)

class FrameClient(
    private val apiBase: String,
    private val accessToken: String,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
) {
    suspend fun poll(sessionId: String, source: String, after: Long): RemoteFrame? =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("${apiBase.trimEnd('/')}/sessions/$sessionId/frame?source=$source&after=$after")
                .header("Authorization", "Bearer $accessToken")
                .header("Accept", "image/jpeg")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                when (response.code) {
                    204 -> null
                    in 200..299 -> {
                        val bytes = response.body?.bytes() ?: return@use null
                        if (bytes.isEmpty()) return@use null
                        RemoteFrame(
                            seq = response.header("X-Frame-Seq")?.toLongOrNull() ?: (after + 1),
                            jpegBytes = bytes,
                            width = response.header("X-Frame-Width")?.toIntOrNull() ?: 0,
                            height = response.header("X-Frame-Height")?.toIntOrNull() ?: 0,
                            capturedAtMs = response.header("X-Frame-Captured-At")?.toLongOrNull() ?: 0L
                        )
                    }
                    else -> error("frame poll HTTP ${response.code}")
                }
            }
        }
}
