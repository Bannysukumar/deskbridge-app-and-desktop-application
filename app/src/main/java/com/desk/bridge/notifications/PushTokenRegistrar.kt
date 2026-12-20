package com.desk.bridge.notifications

import android.content.Context
import android.provider.Settings
import com.desk.bridge.data.api.DeskBridgeApi
import com.google.firebase.messaging.FirebaseMessaging
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Registers an FCM token with the backend when Firebase is configured.
 * Falls back to a stable WorkManager placeholder if FCM token fetch fails
 * (e.g. placeholder google-services.json before operator replaces it).
 */
object PushTokenRegistrar {

    suspend fun registerAfterAuth(context: Context, api: DeskBridgeApi) {
        val token = runCatching { fetchFcmToken() }.getOrElse {
            val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            val stable = androidId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            "wm-$stable"
        }
        api.registerPushToken(
            mapOf(
                "token" to token,
                "platform" to "ANDROID"
            )
        )
    }

    private suspend fun fetchFcmToken(): String = suspendCancellableCoroutine { cont ->
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                if (token.isNullOrBlank()) {
                    cont.resumeWithException(IllegalStateException("Empty FCM token"))
                } else {
                    cont.resume(token)
                }
            }
            .addOnFailureListener { cont.resumeWithException(it) }
    }
}
