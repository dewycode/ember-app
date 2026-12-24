package com.example.data.commitment

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.PermissionHealthState
import com.example.data.model.ProtectionPermissionType

interface ProtectionNotifier {
    fun notifyInterruption(
        type: ProtectionPermissionType,
        state: PermissionHealthState,
        detail: String
    ): Boolean

    fun notifyCommitmentCompleted(durationDays: Int): Boolean

    fun cancelAlert(type: ProtectionPermissionType)
}

/**
 * Local-only notification dispatcher (no FCM dependency).
 * Respects Android 13+ POST_NOTIFICATIONS permission and channel importance.
 */
class AndroidProtectionNotifier(
    context: Context
) : ProtectionNotifier {

    private val appContext = context.applicationContext

    override fun notifyInterruption(
        type: ProtectionPermissionType,
        state: PermissionHealthState,
        detail: String
    ): Boolean {
        if (!canPostNotifications()) return false
        ensureChannel(appContext)

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, ROUTE_COMMITMENT_STATUS)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationIdFor(type),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_willguard)
            .setContentTitle("${type.displayName}: ${state.displayLabel}")
            .setContentText(detail)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$detail\nAffected: ${type.affectedFeatures}.")
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(notificationIdFor(type), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun notifyCommitmentCompleted(durationDays: Int): Boolean {
        if (!canPostNotifications()) return false
        ensureChannel(appContext)

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, ROUTE_COMMITMENT_STATUS)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            COMPLETION_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_willguard)
            .setContentTitle("$durationDays-day commitment complete")
            .setContentText("Your voluntary WILLGUARD commitment period has finished. Open WILLGUARD to review your summary.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(COMPLETION_NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun cancelAlert(type: ProtectionPermissionType) {
        try {
            NotificationManagerCompat.from(appContext).cancel(notificationIdFor(type))
        } catch (_: RuntimeException) {
            // Best-effort cancellation
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = manager?.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    companion object {
        const val CHANNEL_ID = "ember_protection_alerts"
        const val EXTRA_OPEN_ROUTE = "ember_open_route"
        const val ROUTE_COMMITMENT_STATUS = "commitment_status"
        private const val COMPLETION_NOTIFICATION_ID = 4199

        fun notificationIdFor(type: ProtectionPermissionType): Int = 4100 + type.ordinal

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val existing = manager.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.protection_channel_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = context.getString(R.string.protection_channel_description)
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}
