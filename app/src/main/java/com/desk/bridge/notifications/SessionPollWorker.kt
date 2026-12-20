package com.desk.bridge.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.desk.bridge.R
import com.desk.bridge.data.api.DeskBridgeApi
import com.desk.bridge.data.auth.TokenStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/**
 * Periodically polls in-app notifications.
 * Replace token registration with real FCM once google-services.json is provided.
 */
@HiltWorker
class SessionPollWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val api: DeskBridgeApi,
    private val tokenStore: TokenStore
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val token = tokenStore.accessToken.first()
        if (token.isNullOrBlank()) return Result.success()

        return try {
            ensureChannel()
            val notes = api.listNotifications()
            val unread = notes.firstOrNull { !it.read }
            if (unread != null) {
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(unread.title)
                    .setContentText(unread.body)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                NotificationManagerCompat.from(applicationContext).notify(1001, notification)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "DeskBridge alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "deskbridge_alerts"
    }
}
