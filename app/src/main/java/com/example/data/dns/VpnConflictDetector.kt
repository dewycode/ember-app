package com.example.data.dns

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.model.VpnConflictCheckResult

/**
 * Checks whether another VPN is currently active on this user profile.
 * Never claims there is no conflict if Android restricts inspecting network capabilities.
 */
object VpnConflictDetector {

    @Suppress("DEPRECATION")
    fun checkForOtherActiveVpn(
        context: Context,
        isEmberVpnRunning: Boolean
    ): VpnConflictCheckResult {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return VpnConflictCheckResult(
                    anotherVpnActive = false,
                    canVerify = false,
                    detail = "ConnectivityManager unavailable; cannot verify active VPNs."
                )

            val vpnNetworks = cm.allNetworks.count { network ->
                val caps = cm.getNetworkCapabilities(network)
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
            val activeHasVpn = cm.activeNetwork?.let { network ->
                cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            } ?: false

            val otherVpnActive = when {
                isEmberVpnRunning -> vpnNetworks > 1
                else -> vpnNetworks > 0 || activeHasVpn
            }

            if (otherVpnActive) {
                VpnConflictCheckResult(
                    anotherVpnActive = true,
                    canVerify = true,
                    detail = "Another VPN appears to be active on this Android profile."
                )
            } else {
                VpnConflictCheckResult(
                    anotherVpnActive = false,
                    canVerify = true,
                    detail = "No conflicting VPN detected right now."
                )
            }
        } catch (_: SecurityException) {
            VpnConflictCheckResult(
                anotherVpnActive = false,
                canVerify = false,
                detail = "Android restricted checking active VPN transports on this device."
            )
        } catch (_: RuntimeException) {
            VpnConflictCheckResult(
                anotherVpnActive = false,
                canVerify = false,
                detail = "Unable to verify whether another VPN is active."
            )
        }
    }
}
