package com.example.data.accountability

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
import com.example.data.commitment.AndroidProtectionNotifier

/**
 * Calm, deduplicated local notifications for Accountability Partner requests
 * (incoming requests awaiting partner decision, and Time Delay requests ready to confirm).
 * Note: Background push delivery when the partner's app is closed requires FCM backend setup.
 */
object AccountabilityNotifier {
    const val CHANNEL_ID = "ember_accountability_alerts"
    const val ROUTE_ACCOUNTABILITY = "accountability"
    private const val NOTIFICATION_ID_PARTNER = 4401
    private const val NOTIFICATION_ID_DELAY_READY = 4402

    @Volatile
    private var lastPartnerRequestNotifiedId: String = ""

    @Volatile
    private var lastDelayReadyNotifiedId: String = ""

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.accountability_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.accountability_channel_description)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notifyIncomingPartnerRequest(context: Context, requestId: String, requesterName: String, featureLabel: String) {
        if (requestId.isBlank() || requestId == lastPartnerRequestNotifiedId) return
        if (!canPost(context)) return
        ensureChannel(context)
        val posted = post(
            context = context,
            id = NOTIFICATION_ID_PARTNER,
            title = "Accountability Approval Requested",
            body = "$requesterName asked to disable $featureLabel. Open WILLGUARD to approve or reject."
        )
        if (posted) {
            lastPartnerRequestNotifiedId = requestId
        }
    }

    fun notifyTimeDelayReady(context: Context, requestId: String, featureLabel: String) {
        if (requestId.isBlank() || requestId == lastDelayReadyNotifiedId) return
        if (!canPost(context)) return
        ensureChannel(context)
        val posted = post(
            context = context,
            id = NOTIFICATION_ID_DELAY_READY,
            title = "Time Delay Complete",
            body = "Your waiting period for $featureLabel has finished. Open WILLGUARD to confirm or cancel."
        )
        if (posted) {
            lastDelayReadyNotifiedId = requestId
        }
    }

    fun resetDedupState() {
        lastPartnerRequestNotifiedId = ""
        lastDelayReadyNotifiedId = ""
    }

    private fun canPost(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun post(context: Context, id: Int, title: String, body: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AndroidProtectionNotifier.EXTRA_OPEN_ROUTE, ROUTE_ACCOUNTABILITY)
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.example.R.drawable.ic_stat_willguard)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }
}
