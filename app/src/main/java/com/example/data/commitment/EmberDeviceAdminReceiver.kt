package com.example.data.commitment

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.example.R
import com.example.data.model.PermissionHealthState
import com.example.data.model.PermissionProbeResult
import com.example.data.model.ProtectionPermissionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Ordinary, non-destructive Device Admin receiver.
 * Does NOT call setUninstallBlocked() or claim device-owner/uninstall-proof control.
 */
class EmberDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        updateStatusAsync(
            context = context.applicationContext,
            result = PermissionProbeResult(
                state = PermissionHealthState.ACTIVE,
                detail = "Active (ordinary Device Admin — adds a deactivation step, does not prevent uninstall).",
                isDeviceOwnerSupported = false
            ),
            source = "device_admin_enabled"
        )
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return context.getString(R.string.device_admin_disable_warning)
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        updateStatusAsync(
            context = context.applicationContext,
            result = PermissionProbeResult(
                state = PermissionHealthState.DISABLED,
                detail = "Ordinary Device Admin was deactivated.",
                isDeviceOwnerSupported = false
            ),
            source = "device_admin_disabled"
        )
    }

    private fun updateStatusAsync(
        context: Context,
        result: PermissionProbeResult,
        source: String
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                CommitmentProtectionRepository.getInstance(context)
                    .onSystemComponentChanged(
                        type = ProtectionPermissionType.DEVICE_ADMIN,
                        overrideResult = result,
                        source = source
                    )
            } catch (_: RuntimeException) {
                // Keep receiver exception-safe.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
