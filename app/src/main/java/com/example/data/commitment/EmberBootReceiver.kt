package com.example.data.commitment

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-schedules conservative WorkManager checks and triggers a single best-effort evaluation
 * after device reboot or app update. Does NOT start a continuous background service.
 */
class EmberBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            try {
                val appContext = context.applicationContext
                ProtectionWorkScheduler.schedulePeriodic(appContext)
                ProtectionWorkScheduler.enqueueImmediateCheck(appContext, source = "boot_completed")
            } catch (_: RuntimeException) {
                // Best-effort post-boot reschedule; next app open will re-verify.
            }
        }
    }
}
