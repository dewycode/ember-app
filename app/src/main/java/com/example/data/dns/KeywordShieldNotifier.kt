package com.example.data.dns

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
 * Calm, rate-limited local notifications for Keyword Shield matches.
 * Never includes the matched URL, page title, or browsing history in the notification.
 */
object KeywordShieldNotifier {
    const val CHANNEL_ID = "ember_keyword_shield_alerts"
    const val NOTIFICATION_ID = 4208
    const val ROUTE_DNS_PROTECTION = "dns_protection"
    private const val RATE_LIMIT_MS = 30_000L

    @Volatile
    private var lastAlertAtMs: Long = 0L

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.keyword_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.keyword_channel_description)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notifyMatchIfAllowed(context: Context, matchedRuleLabel: String?) {
        val now = System.currentTimeMillis()
        if (now - lastAlertAtMs < RATE_LIMIT_MS) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)
        lastAlertAtMs = now

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AndroidProtectionNotifier.EXTRA_OPEN_ROUTE, ROUTE_DNS_PROTECTION)
        }
        val pending = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ruleText = matchedRuleLabel?.takeIf { it.isNotBlank() }?.let { " (rule: $it)" }.orEmpty()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.example.R.drawable.ic_stat_willguard)
            .setContentTitle("WILLGUARD Keyword Shield")
            .setContentText("A pause reminder was triggered in your browser$ruleText. Step back and reset.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }
}
