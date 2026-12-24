package com.example.data.dns

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.commitment.AndroidProtectionNotifier
import com.example.data.local.EmberDatabase
import com.example.data.local.toDomain
import com.example.data.model.VpnRuntimePhase
import com.example.data.model.VpnRuntimeStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicLong

/**
 * Optional, DNS-only local Android VpnService.
 *
 * Key architectural guarantees:
 * - Routes ONLY the virtual DNS addresses (10.111.222.1/32 and fd11:2222:3333::1/128) — does NOT
 *   tunnel general web/app traffic through an external VPN.
 * - Calls protect(socket) on every upstream UDP/TCP DNS forwarder socket to avoid routing loops.
 * - Supports UDP DNS queries with TCP fallback on TC-truncated responses or UDP timeouts.
 * - Never starts silently without explicit user consent and VpnService.prepare().
 * - Never persists DNS queries or browsing history.
 */
class EmberDnsVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private var packetLoopJob: Job? = null
    private var ruleObserverJob: Job? = null

    @Volatile
    private var currentMatcher: DnsDomainMatcher = DnsDomainMatcher(emptySet(), emptyList())

    @Volatile
    private var upstreamIpv4: String = "1.1.1.3"

    @Volatile
    private var upstreamIpv6: String = "2606:4700:4700::1113"

    private val processedCounter = AtomicLong(0L)
    private val blockedCounter = AtomicLong(0L)

    private val querySemaphore = Semaphore(MAX_CONCURRENT_QUERIES)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent.action == ACTION_STOP) {
            stopDnsVpn("Local VPN stopped.")
            return START_NOT_STICKY
        }
        startDnsVpn()
        return START_NOT_STICKY
    }

    override fun onRevoke() {
        updateStatus(
            VpnRuntimePhase.REVOKED,
            message = "VPN permission was revoked by Android or replaced by another VPN."
        )
        closeResources()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        closeResources()
        if (_runtimeState.value.phase == VpnRuntimePhase.RUNNING ||
            _runtimeState.value.phase == VpnRuntimePhase.STARTING
        ) {
            updateStatus(VpnRuntimePhase.STOPPED, message = "Local VPN is not running.")
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startDnsVpn() {
        ensureNotificationChannel()
        val notification = buildForegroundNotification("Starting DNS-only local filter...")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: RuntimeException) {
            updateStatus(
                VpnRuntimePhase.ERROR,
                message = "Android blocked starting the local DNS VPN foreground service.",
                lastError = e.localizedMessage ?: e.javaClass.simpleName
            )
            stopSelf()
            return
        }

        updateStatus(VpnRuntimePhase.STARTING, message = "Preparing local DNS-only interface...")
        observeRulesFromRoom()

        serviceScope.launch {
            try {
                // Prime config and rules before establishing the interface.
                val db = EmberDatabase.getInstance(applicationContext)
                val cfg = db.dnsProtectionConfigDao().getConfig()?.toDomain()
                val rules = db.dnsCustomRuleDao().getAll().map { it.toDomain() }
                if (cfg != null) {
                    upstreamIpv4 = cfg.vpnUpstreamIpv4.ifBlank { "1.1.1.3" }
                    upstreamIpv6 = cfg.vpnUpstreamIpv6.ifBlank { "2606:4700:4700::1113" }
                    currentMatcher = DnsDomainMatcher(cfg.enabledBuiltInCategories, rules)
                }

                closeTunOnly()
                val builder = Builder()
                    .setSession("WILLGUARD Local DNS Shield")
                    .setMtu(1500)
                    .addAddress(VIRTUAL_CLIENT_IPV4, 32)
                    .addRoute(VIRTUAL_DNS_IPV4, 32)
                    .addDnsServer(VIRTUAL_DNS_IPV4)
                    .setBlocking(true)

                // Add IPv6 virtual DNS route best-effort so IPv6-capable networks stay handled.
                runCatching {
                    builder
                        .addAddress(VIRTUAL_CLIENT_IPV6, 128)
                        .addRoute(VIRTUAL_DNS_IPV6, 128)
                        .addDnsServer(VIRTUAL_DNS_IPV6)
                }

                val established = builder.establish()
                if (established == null) {
                    updateStatus(
                        VpnRuntimePhase.ERROR,
                        message = "Android refused to establish the local VPN interface.",
                        lastError = "VpnService.Builder.establish() returned null."
                    )
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@launch
                }

                tunInterface = established
                processedCounter.set(0L)
                blockedCounter.set(0L)
                updateStatus(
                    VpnRuntimePhase.RUNNING,
                    message = "DNS-only local filter active (upstream: $upstreamIpv4)."
                )
                refreshNotification("DNS-only local filter active • upstream $upstreamIpv4")
                startPacketLoop(established)
            } catch (e: SecurityException) {
                updateStatus(
                    VpnRuntimePhase.ERROR,
                    message = "VPN permission unavailable on this device.",
                    lastError = e.localizedMessage
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            } catch (e: RuntimeException) {
                updateStatus(
                    VpnRuntimePhase.ERROR,
                    message = "Unable to start local DNS VPN.",
                    lastError = e.localizedMessage
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun observeRulesFromRoom() {
        ruleObserverJob?.cancel()
        ruleObserverJob = serviceScope.launch {
            val db = EmberDatabase.getInstance(applicationContext)
            launch {
                db.dnsProtectionConfigDao().observeConfig().collect { entity ->
                    val cfg = entity?.toDomain() ?: return@collect
                    upstreamIpv4 = cfg.vpnUpstreamIpv4.ifBlank { "1.1.1.3" }
                    upstreamIpv6 = cfg.vpnUpstreamIpv6.ifBlank { "2606:4700:4700::1113" }
                    val rules = db.dnsCustomRuleDao().getAll().map { it.toDomain() }
                    currentMatcher = DnsDomainMatcher(cfg.enabledBuiltInCategories, rules)
                }
            }
            launch {
                db.dnsCustomRuleDao().observeAll().collect { entities ->
                    val cfg = db.dnsProtectionConfigDao().getConfig()?.toDomain()
                    currentMatcher = DnsDomainMatcher(
                        enabledCategories = cfg?.enabledBuiltInCategories ?: emptySet(),
                        customRules = entities.map { it.toDomain() }
                    )
                }
            }
        }
    }

    private fun startPacketLoop(pfd: ParcelFileDescriptor) {
        packetLoopJob?.cancel()
        packetLoopJob = serviceScope.launch {
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val writeLock = Any()
            val buffer = ByteArray(2048)

            try {
                while (isActive && tunInterface === pfd) {
                    val bytesRead = input.read(buffer)
                    if (bytesRead <= 0) continue
                    val packet = buffer.copyOf(bytesRead)
                    val parsed = DnsPacketCodec.parseUdpDnsPacket(packet, bytesRead) ?: continue
                    val question = parsed.question ?: continue

                    launch(Dispatchers.IO) {
                        querySemaphore.withPermit {
                            val processed = processedCounter.incrementAndGet()
                            val decision = currentMatcher.evaluate(question.queryName)
                            val rawDnsResponse = if (decision.shouldBlock) {
                                blockedCounter.incrementAndGet()
                                DnsPacketCodec.buildErrorResponse(
                                    parsed.dnsPayload,
                                    question,
                                    DnsPacketCodec.RCODE_NXDOMAIN
                                )
                            } else {
                                forwardToUpstream(parsed)
                                    ?: DnsPacketCodec.buildErrorResponse(
                                        parsed.dnsPayload,
                                        question,
                                        DnsPacketCodec.RCODE_SERVFAIL
                                    )
                            }

                            val maxUdpPayload = if (parsed.ipVersion == 6) MAX_UDP_DNS_PAYLOAD_IPV6 else MAX_UDP_DNS_PAYLOAD_IPV4
                            val dnsResponse = if (rawDnsResponse.size > maxUdpPayload) {
                                DnsPacketCodec.buildTruncatedResponse(parsed.dnsPayload, question)
                            } else {
                                rawDnsResponse
                            }

                            val replyPacket = DnsPacketCodec.buildUdpDnsResponsePacket(parsed, dnsResponse)
                            synchronized(writeLock) {
                                runCatching {
                                    output.write(replyPacket)
                                    output.flush()
                                }
                            }

                            if (processed % 5L == 0L || decision.shouldBlock) {
                                _runtimeState.update { state ->
                                    state.copy(
                                        queriesProcessed = processedCounter.get(),
                                        queriesBlocked = blockedCounter.get()
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Closing the TUN fd during stop/revoke normally interrupts the blocking read.
            }
        }
    }

    private fun forwardToUpstream(request: DnsPacketCodec.ParsedUdpDnsPacket): ByteArray? {
        // Strictly allow IP literals only so InetAddress.getByName never triggers an unprotected DNS lookup loop.
        val validIpv4 = upstreamIpv4.takeIf { DnsHostnameValidator.isValidIpv4(it) }
        val validIpv6 = upstreamIpv6.takeIf { DnsHostnameValidator.isValidIpv6(it) }
        val candidates = if (request.ipVersion == 6) {
            listOfNotNull(validIpv6, validIpv4)
        } else {
            listOfNotNull(validIpv4, validIpv6)
        }

        for (targetHost in candidates) {
            val targetAddress = runCatching { InetAddress.getByName(targetHost) }.getOrNull() ?: continue
            val udpResponse = forwardViaUdp(request.dnsPayload, targetAddress)
            if (udpResponse != null && !DnsPacketCodec.isTruncatedResponse(udpResponse)) {
                return udpResponse
            }
            // Fallback to TCP DNS (RFC 1035 §4.2.2) when response is truncated (TC=1) or UDP fails.
            val tcpResponse = forwardViaTcp(request.dnsPayload, targetAddress)
            if (tcpResponse != null) return tcpResponse
            if (udpResponse != null) return udpResponse
        }
        return null
    }

    private fun forwardViaUdp(query: ByteArray, address: InetAddress): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            if (!protect(socket)) return null
            socket.soTimeout = UPSTREAM_TIMEOUT_MS
            val outPacket = DatagramPacket(query, query.size, address, DnsPacketCodec.DNS_PORT)
            socket.send(outPacket)
            val respBuf = ByteArray(4096)
            val inPacket = DatagramPacket(respBuf, respBuf.size)
            socket.receive(inPacket)
            respBuf.copyOf(inPacket.length)
        } catch (_: Exception) {
            null
        } finally {
            socket?.close()
        }
    }

    private fun forwardViaTcp(query: ByteArray, address: InetAddress): ByteArray? {
        var socket: Socket? = null
        return try {
            socket = Socket()
            if (!protect(socket)) return null
            socket.soTimeout = UPSTREAM_TIMEOUT_MS
            socket.connect(InetSocketAddress(address, DnsPacketCodec.DNS_PORT), UPSTREAM_TIMEOUT_MS)
            DnsPacketCodec.writeTcpDnsMessage(socket.getOutputStream(), query)
            DnsPacketCodec.readTcpDnsMessage(socket.getInputStream())
        } catch (_: Exception) {
            null
        } finally {
            socket?.close()
        }
    }

    private fun stopDnsVpn(message: String) {
        closeResources()
        updateStatus(VpnRuntimePhase.STOPPED, message = message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun closeTunOnly() {
        runCatching { tunInterface?.close() }
        tunInterface = null
    }

    private fun closeResources() {
        packetLoopJob?.cancel()
        packetLoopJob = null
        ruleObserverJob?.cancel()
        ruleObserverJob = null
        closeTunOnly()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.dns_vpn_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.dns_vpn_channel_description)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun refreshNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildForegroundNotification(text))
    }

    private fun buildForegroundNotification(contentText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AndroidProtectionNotifier.EXTRA_OPEN_ROUTE, KeywordShieldNotifier.ROUTE_DNS_PROTECTION)
        }
        val openPending = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, EmberDnsVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.example.R.drawable.ic_stat_willguard)
            .setContentTitle("WILLGUARD Local DNS Shield")
            .setContentText(contentText)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun updateStatus(phase: VpnRuntimePhase, message: String, lastError: String? = null) {
        _runtimeState.value = VpnRuntimeStatus(
            phase = phase,
            message = message,
            queriesProcessed = processedCounter.get(),
            queriesBlocked = blockedCounter.get(),
            lastError = lastError
        )
    }

    companion object {
        const val ACTION_START = "com.example.action.START_DNS_VPN"
        const val ACTION_STOP = "com.example.action.STOP_DNS_VPN"
        const val CHANNEL_ID = "ember_dns_vpn_channel"
        const val NOTIFICATION_ID = 4207

        private const val VIRTUAL_CLIENT_IPV4 = "10.111.222.2"
        private const val VIRTUAL_DNS_IPV4 = "10.111.222.1"
        private const val VIRTUAL_CLIENT_IPV6 = "fd11:2222:3333::2"
        private const val VIRTUAL_DNS_IPV6 = "fd11:2222:3333::1"
        private const val UPSTREAM_TIMEOUT_MS = 3_500
        private const val MAX_CONCURRENT_QUERIES = 32
        private const val MAX_UDP_DNS_PAYLOAD_IPV4 = 1_472
        private const val MAX_UDP_DNS_PAYLOAD_IPV6 = 1_400

        private val _runtimeState = MutableStateFlow(VpnRuntimeStatus())
        val runtimeState: StateFlow<VpnRuntimeStatus> = _runtimeState.asStateFlow()

        val isRunning: Boolean
            get() = _runtimeState.value.phase == VpnRuntimePhase.RUNNING ||
                _runtimeState.value.phase == VpnRuntimePhase.STARTING
    }
}
