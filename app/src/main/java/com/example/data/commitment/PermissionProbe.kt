package com.example.data.commitment

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.model.PermissionHealthState
import com.example.data.model.PermissionProbeResult
import com.example.data.model.ProtectionPermissionType

interface PermissionProbe {
    fun checkAll(): Map<ProtectionPermissionType, PermissionProbeResult>
    fun check(type: ProtectionPermissionType): PermissionProbeResult
}

/**
 * Inspects real Android OS permission states conservatively.
 * Any exception or unverifiable lookup returns UNABLE_TO_VERIFY (never ACTIVE).
 */
class AndroidPermissionProbe(
    private val context: Context
) : PermissionProbe {

    private val appContext = context.applicationContext

    override fun checkAll(): Map<ProtectionPermissionType, PermissionProbeResult> =
        ProtectionPermissionType.entries.associateWith { type -> check(type) }

    override fun check(type: ProtectionPermissionType): PermissionProbeResult = when (type) {
        ProtectionPermissionType.ACCESSIBILITY -> checkAccessibility()
        ProtectionPermissionType.USAGE_ACCESS -> checkUsageAccess()
        ProtectionPermissionType.DEVICE_ADMIN -> checkDeviceAdmin()
        ProtectionPermissionType.NOTIFICATIONS -> checkNotifications()
    }

    private fun checkAccessibility(): PermissionProbeResult {
        return try {
            val expectedComponent = ComponentName(appContext, EmberAccessibilityService::class.java)
            val enabledInSettings = isAccessibilityListedInSecureSettings(expectedComponent)
            val enabledInManager = isAccessibilityListedInManager(expectedComponent)
            val isEnabled = enabledInSettings || enabledInManager
            val isConnected = EmberAccessibilityService.isConnected

            when {
                isEnabled && isConnected -> PermissionProbeResult(
                    state = PermissionHealthState.ACTIVE,
                    detail = "Enabled in Android Settings and actively connected."
                )
                isEnabled && !isConnected -> PermissionProbeResult(
                    state = PermissionHealthState.NEEDS_ATTENTION,
                    detail = "Enabled in Settings, but service is not currently connected. Toggle it off and back on if it stays unbound."
                )
                else -> PermissionProbeResult(
                    state = PermissionHealthState.DISABLED,
                    detail = "WILLGUARD Commitment Check is turned off in Accessibility Settings."
                )
            }
        } catch (_: SecurityException) {
            PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "Android restricted reading Accessibility status on this device."
            )
        } catch (_: RuntimeException) {
            PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "Could not verify Accessibility service state right now."
            )
        }
    }

    private fun isAccessibilityListedInSecureSettings(expected: ComponentName): Boolean {
        val raw = Settings.Secure.getString(
            appContext.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(raw)
        while (splitter.hasNext()) {
            val token = splitter.next()
            val candidate = ComponentName.unflattenFromString(token)
            if (candidate != null && candidate == expected) {
                return true
            }
        }
        return false
    }

    private fun isAccessibilityListedInManager(expected: ComponentName): Boolean {
        val manager = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabled.any { info ->
            val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
            serviceInfo.packageName == expected.packageName && serviceInfo.name == expected.className
        }
    }

    private fun checkUsageAccess(): PermissionProbeResult {
        return try {
            val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return PermissionProbeResult(
                    state = PermissionHealthState.NOT_SUPPORTED,
                    detail = "AppOpsManager is not available on this device."
                )
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName
                )
            }
            when (mode) {
                AppOpsManager.MODE_ALLOWED -> PermissionProbeResult(
                    state = PermissionHealthState.ACTIVE,
                    detail = "Usage Access is granted."
                )
                AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> PermissionProbeResult(
                    state = PermissionHealthState.DISABLED,
                    detail = "Usage Access is not granted or has been revoked."
                )
                else -> PermissionProbeResult(
                    state = PermissionHealthState.NEEDS_ATTENTION,
                    detail = "Usage Access is set to default system state. Review in Settings."
                )
            }
        } catch (_: SecurityException) {
            PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "System restricted Usage Access verification."
            )
        } catch (_: RuntimeException) {
            PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "Unable to verify Usage Access on this Android version."
            )
        }
    }

    private fun checkDeviceAdmin(): PermissionProbeResult {
        return try {
            if (!appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN)) {
                return PermissionProbeResult(
                    state = PermissionHealthState.NOT_SUPPORTED,
                    detail = "This device does not support Android Device Admin.",
                    isDeviceOwnerSupported = false
                )
            }
            val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return PermissionProbeResult(
                    state = PermissionHealthState.NOT_SUPPORTED,
                    detail = "DevicePolicyManager is unavailable on this device.",
                    isDeviceOwnerSupported = false
                )
            val component = ComponentName(appContext, EmberDeviceAdminReceiver::class.java)
            val isAdminActive = dpm.isAdminActive(component)
            val isDeviceOwner = try {
                dpm.isDeviceOwnerApp(appContext.packageName)
            } catch (_: RuntimeException) {
                false
            }
            if (isAdminActive) {
                val ownerDetail = if (isDeviceOwner) {
                    "Active (device owner managed)."
                } else {
                    "Active (ordinary Device Admin — adds a deactivation step, does not prevent uninstall)."
                }
                PermissionProbeResult(
                    state = PermissionHealthState.ACTIVE,
                    detail = ownerDetail,
                    isDeviceOwnerSupported = isDeviceOwner
                )
            } else {
                PermissionProbeResult(
                    state = PermissionHealthState.DISABLED,
                    detail = "Ordinary Device Admin is inactive. Enabling it adds a voluntary deactivation step before removal.",
                    isDeviceOwnerSupported = isDeviceOwner
                )
            }
        } catch (_: SecurityException) {
            PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "Unable to read Device Admin status due to system restrictions."
            )
        } catch (_: RuntimeException) {
            PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "Could not verify Device Admin status on this device."
            )
        }
    }

    private fun checkNotifications(): PermissionProbeResult {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val runtimeGranted = ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!runtimeGranted) {
                    return PermissionProbeResult(
                        state = PermissionHealthState.DISABLED,
                        detail = "Notification permission is denied. Local interruption alerts cannot be delivered."
                    )
                }
            }

            val areEnabled = NotificationManagerCompat.from(appContext).areNotificationsEnabled()
            if (!areEnabled) {
                return PermissionProbeResult(
                    state = PermissionHealthState.DISABLED,
                    detail = "Notifications are blocked for WILLGUARD in Android Settings."
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (manager != null) {
                    AndroidProtectionNotifier.ensureChannel(appContext)
                    val channel = manager.getNotificationChannel(AndroidProtectionNotifier.CHANNEL_ID)
                    if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                        return PermissionProbeResult(
                            state = PermissionHealthState.NEEDS_ATTENTION,
                            detail = "WILLGUARD's Commitment Protection Alerts channel is muted in Settings."
                        )
                    }
                }
            }

            PermissionProbeResult(
                state = PermissionHealthState.ACTIVE,
                detail = "Notifications and the interruption alert channel are enabled."
            )
        } catch (_: RuntimeException) {
            PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "Could not verify notification and channel availability."
            )
        }
    }
}

/**
 * Safe Android Settings launchers with graceful fallbacks across OEMs.
 */
object ProtectionSettingsIntents {

    fun openPermissionSettings(context: Context, type: ProtectionPermissionType): Boolean {
        return when (type) {
            ProtectionPermissionType.ACCESSIBILITY ->
                launchFirstResolvable(
                    context,
                    listOf(
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                        appDetailsIntent(context),
                        Intent(Settings.ACTION_SETTINGS)
                    )
                )

            ProtectionPermissionType.USAGE_ACCESS ->
                launchFirstResolvable(
                    context,
                    listOf(
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        },
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                        appDetailsIntent(context),
                        Intent(Settings.ACTION_SETTINGS)
                    )
                )

            ProtectionPermissionType.DEVICE_ADMIN -> {
                val component = ComponentName(context.applicationContext, EmberDeviceAdminReceiver::class.java)
                val addAdmin = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
                    putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Voluntary accountability check. Ordinary Device Admin adds a deactivation step before removal, but does not prevent uninstallation."
                    )
                }
                val securitySettings = Intent(Settings.ACTION_SECURITY_SETTINGS)
                launchFirstResolvable(
                    context,
                    listOf(addAdmin, securitySettings, appDetailsIntent(context), Intent(Settings.ACTION_SETTINGS))
                )
            }

            ProtectionPermissionType.NOTIFICATIONS -> {
                val channelIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        putExtra(Settings.EXTRA_CHANNEL_ID, AndroidProtectionNotifier.CHANNEL_ID)
                    }
                } else {
                    null
                }
                val appNotifIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                } else {
                    null
                }
                launchFirstResolvable(
                    context,
                    listOfNotNull(appNotifIntent, channelIntent, appDetailsIntent(context), Intent(Settings.ACTION_SETTINGS))
                )
            }
        }
    }

    private fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }

    private fun launchFirstResolvable(context: Context, candidates: List<Intent>): Boolean {
        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: RuntimeException) {
                // Try fallback intent
            }
        }
        return false
    }
}
