package com.example.data.onboarding

import android.content.Context
import android.provider.Settings
import com.example.data.commitment.AndroidPermissionProbe
import com.example.data.commitment.PermissionProbe
import com.example.data.dns.PrivateDnsIntents
import com.example.data.model.PermissionHealthState
import com.example.data.model.ProtectionPermissionType

enum class OnboardingBlockingState(val statusLabel: String) {
    NOT_CONFIGURED("Not set"),
    USAGE_ACCESS_ONLY("Usage Access"),
    NEEDS_REVIEW("Needs review"),
    UNABLE_TO_VERIFY("Unverified")
}

enum class OnboardingPrivateDnsState(val statusLabel: String) {
    NOT_CONFIGURED("Manual"),
    CONFIGURED("Configured"),
    USER_CONFIRMED("Confirmed"),
    UNSUPPORTED("Android 9+"),
    UNABLE_TO_VERIFY("Manual")
}

data class OnboardingBlockingStatus(
    val state: OnboardingBlockingState = OnboardingBlockingState.NOT_CONFIGURED,
    val detail: String = "Explains Usage Access before opening Settings. Overlay blocking not included.",
    val usageAccessGranted: Boolean = false
)

data class OnboardingPrivateDnsStatus(
    val state: OnboardingPrivateDnsState = OnboardingPrivateDnsState.NOT_CONFIGURED,
    val detail: String = "Guides you through manual setup in Android Network Settings."
)

data class OnboardingProtectionSnapshot(
    val blocking: OnboardingBlockingStatus = OnboardingBlockingStatus(),
    val privateDns: OnboardingPrivateDnsStatus = OnboardingPrivateDnsStatus()
)

interface OnboardingProtectionChecker {
    fun check(privateDnsConfirmedAtMs: Long = 0L): OnboardingProtectionSnapshot
}

/**
 * Inspects real Android settings conservatively for Onboarding Screen 04.
 *
 * Honesty guarantees:
 * - Never fakes Active or Configured states.
 * - Explicitly notes that Display Over Apps (SYSTEM_ALERT_WINDOW) overlay pausing and
 *   automatic in-app website blocking are NOT declared or implemented in this build.
 * - Only reports Private DNS as Configured when Android exposes mode=hostname and a non-blank
 *   specifier; otherwise distinguishes Not configured vs user-confirmed vs unsupported.
 */
class AndroidOnboardingProtectionChecker(
    private val context: Context,
    private val permissionProbe: PermissionProbe = AndroidPermissionProbe(context.applicationContext),
    private val isPrivateDnsSupported: Boolean = PrivateDnsIntents.isPrivateDnsOsSupported(),
    private val settingsGlobalReader: (String) -> String? = { key ->
        runCatching { Settings.Global.getString(context.applicationContext.contentResolver, key) }.getOrNull()
    }
) : OnboardingProtectionChecker {

    override fun check(privateDnsConfirmedAtMs: Long): OnboardingProtectionSnapshot =
        OnboardingProtectionSnapshot(
            blocking = evaluateBlockingStatus(),
            privateDns = evaluatePrivateDnsStatus(privateDnsConfirmedAtMs)
        )

    private fun evaluateBlockingStatus(): OnboardingBlockingStatus {
        val result = permissionProbe.check(ProtectionPermissionType.USAGE_ACCESS)
        return when (result.state) {
            PermissionHealthState.ACTIVE -> OnboardingBlockingStatus(
                state = OnboardingBlockingState.USAGE_ACCESS_ONLY,
                detail = "Usage Access is granted for voluntary check-ins. Overlay pausing and automatic website blocking are not included in this build.",
                usageAccessGranted = true
            )
            PermissionHealthState.DISABLED -> OnboardingBlockingStatus(
                state = OnboardingBlockingState.NOT_CONFIGURED,
                detail = "Usage Access is not granted. Overlay pausing and automatic website blocking are not included in this build.",
                usageAccessGranted = false
            )
            PermissionHealthState.NEEDS_ATTENTION -> OnboardingBlockingStatus(
                state = OnboardingBlockingState.NEEDS_REVIEW,
                detail = result.detail,
                usageAccessGranted = false
            )
            PermissionHealthState.NOT_SUPPORTED,
            PermissionHealthState.UNABLE_TO_VERIFY -> OnboardingBlockingStatus(
                state = OnboardingBlockingState.UNABLE_TO_VERIFY,
                detail = result.detail,
                usageAccessGranted = false
            )
        }
    }

    private fun evaluatePrivateDnsStatus(privateDnsConfirmedAtMs: Long): OnboardingPrivateDnsStatus {
        if (!isPrivateDnsSupported) {
            return OnboardingPrivateDnsStatus(
                state = OnboardingPrivateDnsState.UNSUPPORTED,
                detail = "Android Private DNS requires Android 9 (API 28) or newer."
            )
        }

        val mode = settingsGlobalReader("private_dns_mode")?.trim()?.lowercase()
        val specifier = settingsGlobalReader("private_dns_specifier")?.trim()

        return when {
            mode == "hostname" && !specifier.isNullOrBlank() -> OnboardingPrivateDnsStatus(
                state = OnboardingPrivateDnsState.CONFIGURED,
                detail = "Private DNS hostname detected: $specifier"
            )
            mode == "opportunistic" -> OnboardingPrivateDnsStatus(
                state = OnboardingPrivateDnsState.NOT_CONFIGURED,
                detail = "Android Private DNS is set to Automatic (no filtering hostname configured)."
            )
            mode == "off" -> OnboardingPrivateDnsStatus(
                state = OnboardingPrivateDnsState.NOT_CONFIGURED,
                detail = "Android Private DNS is currently turned off."
            )
            privateDnsConfirmedAtMs > 0L -> OnboardingPrivateDnsStatus(
                state = OnboardingPrivateDnsState.USER_CONFIRMED,
                detail = "Confirmed in Protect. Android did not expose the active resolver hostname to verify."
            )
            else -> OnboardingPrivateDnsStatus(
                state = OnboardingPrivateDnsState.NOT_CONFIGURED,
                detail = "Configure manually in Android Network & Internet → Private DNS. No background VPN required."
            )
        }
    }
}
