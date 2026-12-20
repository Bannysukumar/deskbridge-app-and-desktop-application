package com.desk.bridge.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.desk.bridge.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.desk.bridge.data.api.DeskBridgeApi

@AndroidEntryPoint
class DeskBridgeFirebaseMessagingService : FirebaseMessagingService() {

    @Inject
    lateinit var api: DeskBridgeApi

    override fun onNewToken(token: String) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                api.registerPushToken(
                    mapOf(
                        "token" to token,
                        "platform" to "ANDROID"
                    )
                )
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        ensureChannel()
        val title = message.notification?.title
            ?: message.data["title"]
            ?: "DeskBridge"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: "New alert"
        val notification = NotificationCompat.Builder(this, SessionPollWorker.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(this).notify(title.hashCode(), notification)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            SessionPollWorker.CHANNEL_ID,
            "DeskBridge alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)
    }
}
