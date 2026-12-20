package com.desk.bridge.webrtc

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class SignalMessage(
    val type: String,
    val sessionId: String,
    val sdp: String? = null,
    val candidate: Map<String, Any?>? = null
)

data class SignalEnvelope(
    val seq: Long,
    val type: String,
    val payload: Map<String, Any?>
)

class SignalClient(
    private val apiBase: String,
    private val accessToken: String,
    private val client: OkHttpClient = OkHttpClient()
) {
    private val json = "application/json; charset=utf-8".toMediaType()

    suspend fun post(sessionId: String, message: SignalMessage) = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject()
            .put("type", message.type)
            .put("sessionId", message.sessionId)
        if (message.sdp != null) bodyJson.put("sdp", message.sdp)
        if (message.candidate != null) bodyJson.put("candidate", JSONObject(message.candidate))
        val request = Request.Builder()
            .url("${apiBase.trimEnd('/')}/sessions/$sessionId/signal")
            .header("Authorization", "Bearer $accessToken")
            .post(bodyJson.toString().toRequestBody(json))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("signal post HTTP ${response.code}")
        }
    }

    suspend fun poll(sessionId: String, after: Long): List<SignalEnvelope> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("${apiBase.trimEnd('/')}/sessions/$sessionId/signal?after=$after")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("signal poll HTTP ${response.code}")
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) return@use emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.getJSONObject(i)
                    val payloadJson = item.optJSONObject("payload") ?: JSONObject()
                    add(
                        SignalEnvelope(
                            seq = item.optLong("seq"),
                            type = item.optString("type"),
                            payload = payloadJson.toMap()
                        )
                    )
                }
            }
        }
    }
}

private fun JSONObject.toMap(): Map<String, Any?> {
    val out = mutableMapOf<String, Any?>()
    val keys = keys()
    while (keys.hasNext()) {
        val key = keys.next()
        out[key] = when (val value = get(key)) {
            JSONObject.NULL -> null
            is JSONObject -> value.toMap()
            is JSONArray -> value.toList()
            else -> value
        }
    }
    return out
}

private fun JSONArray.toList(): List<Any?> {
    val out = mutableListOf<Any?>()
    for (i in 0 until length()) {
        out += when (val value = get(i)) {
            JSONObject.NULL -> null
            is JSONObject -> value.toMap()
            is JSONArray -> value.toList()
            else -> value
        }
    }
    return out
}
