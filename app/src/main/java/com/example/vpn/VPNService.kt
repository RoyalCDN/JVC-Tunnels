package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.model.LogLevel
import com.example.model.VpnConnectionState
import com.example.model.VpnServerConfig
import com.example.model.VpnSettingsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.amnezia.awg.hevtunnel.TProxyService
import java.io.File

class JvcVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine = V2RayEngine()

    private var tunInterface: ParcelFileDescriptor? = null
    @Volatile private var hevTunnelActive = false
    private var telemetryJob: Job? = null
    private var connectJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private var activeServer: VpnServerConfig? = null
    private var activeSettings: VpnSettingsState = VpnSettingsState()
    @Volatile private var userRequestedDisconnect = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                userRequestedDisconnect = true
                VPNManager.appendLog(LogLevel.INFO, "VPN", "Disconnect requested by user")
                teardownTunnel(finalState = VpnConnectionState.DISCONNECTED, error = null)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                val server = VPNManager.pendingServer ?: run {
                    VPNManager.appendLog(LogLevel.ERROR, "VPN", "No server configuration supplied")
                    VPNManager.updateTelemetryError("No server configuration selected")
                    stopSelf()
                    return START_NOT_STICKY
                }
                val settings = VPNManager.pendingSettings
                userRequestedDisconnect = false
                activeServer = server
                activeSettings = settings

                startForegroundCompat(
                    buildNotification(
                        title = getString(R.string.app_name),
                        text = "${getString(R.string.vpn_status_connecting)} • ${server.name}"
                    )
                )
                connectToServer(server, settings, isReconnect = false)
                return START_STICKY
            }
            else -> {
                val server = VPNManager.pendingServer
                if (server != null) {
                    activeServer = server
                    activeSettings = VPNManager.pendingSettings
                    startForegroundCompat(
                        buildNotification(
                            title = getString(R.string.app_name),
                            text = "${getString(R.string.vpn_status_connecting)} • ${server.name}"
                        )
                    )
                    connectToServer(server, activeSettings, isReconnect = false)
                    return START_STICKY
                }
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun connectToServer(
        server: VpnServerConfig,
        settings: VpnSettingsState,
        isReconnect: Boolean
    ) {
        connectJob?.cancel()
        connectJob = serviceScope.launch {
            cleanupActiveTunnelResources()

            val state = if (isReconnect) VpnConnectionState.RECONNECTING else VpnConnectionState.CONNECTING
            VPNManager.updateState(state, server)
            VPNManager.appendLog(
                LogLevel.INFO,
                server.protocol,
                "${if (isReconnect) "Reconnecting" else "Connecting"} to ${server.name} (${server.host}:${server.port}, ${server.transport}/${server.security})"
            )

            // 1. Pre-TUN reachability check on physical network (protectSocket = null avoids Android pre-TUN protect() false failures)
            val handshake = engine.verifyServerHandshake(
                config = server,
                allowInsecureTls = settings.allowInsecureTls,
                protectSocket = null,
                onLog = { msg -> VPNManager.appendLog(LogLevel.INFO, "Handshake", msg) }
            )

            val latencyMs = handshake.getOrElse { error ->
                val msg = error.localizedMessage ?: "Connection handshake failed"
                VPNManager.appendLog(LogLevel.ERROR, "Handshake", "Handshake failed for ${server.host}:${server.port} — $msg")
                VPNManager.updateTelemetryError(msg)
                if (!isReconnect || !settings.autoReconnectEnabled) {
                    teardownForeground()
                    stopSelf()
                }
                return@launch
            }

            // 2. Start Xray-core (`libv2ray`) local SOCKS5/HTTP engine
            val coreResult = engine.startCore(
                context = this@JvcVpnService,
                config = server,
                settings = settings,
                onLog = { msg -> VPNManager.appendLog(LogLevel.INFO, "Xray", msg) },
                onCoreShutdown = {
                    if (!userRequestedDisconnect && tunInterface != null) {
                        VPNManager.appendLog(LogLevel.WARNING, "Xray", "Core exited unexpectedly")
                    }
                }
            )
            coreResult.getOrElse { error ->
                val msg = error.localizedMessage ?: "Failed to start Xray core"
                VPNManager.appendLog(LogLevel.ERROR, "Xray", msg)
                VPNManager.updateTelemetryError(msg)
                if (!isReconnect || !settings.autoReconnectEnabled) {
                    teardownForeground()
                    stopSelf()
                }
                return@launch
            }

            // 3. Establish Android TUN interface and exclude our own app package so Xray outbound sockets bypass TUN natively
            val primaryDns = settings.primaryDns.trim().ifBlank { "1.1.1.1" }
            val secondaryDns = settings.secondaryDns.trim().ifBlank { "8.8.8.8" }
            val established = runCatching {
                val builder = Builder()
                    .setSession("JVC Tunnel - ${server.name}")
                    .setMtu(TUN_MTU)
                    .addAddress("10.1.0.1", 30)
                    .addAddress("fdfe:dcba:9876::1", 126)
                    .addDnsServer(primaryDns)
                    .addDnsServer(secondaryDns)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    builder.setMetered(false)
                }

                if (settings.autoRouteEnabled) {
                    builder.addRoute("0.0.0.0", 0)
                    builder.addRoute("::", 0)
                } else {
                    builder.addRoute("10.1.0.0", 30)
                }

                // Prevent routing loop for our own Xray-core outbound sockets and Firebase sync
                runCatching { builder.addDisallowedApplication(packageName) }

                builder.establish()
            }.getOrNull()

            if (established == null) {
                engine.stopCore()
                val msg = getString(R.string.error_vpn_permission_denied)
                VPNManager.appendLog(LogLevel.ERROR, "TUN", msg)
                VPNManager.updateTelemetryError(msg)
                teardownForeground()
                stopSelf()
                return@launch
            }

            tunInterface = established

            // 4. Write hev-socks5-tunnel YAML config (with explicit tunnel.ipv4/ipv6) and attach native TUN -> SOCKS5 forwarder
            val hevStart = runCatching {
                val configFile = File(filesDir, "hev-tunnel.yml")
                configFile.writeText(buildHevTunnelYaml(mtu = TUN_MTU, socksPort = V2RayEngine.LOCAL_SOCKS_PORT))
                TProxyService.TProxyStartService(configFile.absolutePath, established.fd)
            }

            val tunnelBackendLabel: String
            if (hevStart.isSuccess) {
                hevTunnelActive = true
                tunnelBackendLabel = "hev-socks5-tunnel"
            } else {
                val err = hevStart.exceptionOrNull()?.localizedMessage ?: "hev-socks5-tunnel unavailable"
                VPNManager.appendLog(LogLevel.WARNING, "TUN", "$err — switching to AndroidLibXrayLite native TUN")
                val nativeResult = engine.startCore(
                    context = this@JvcVpnService,
                    config = server,
                    settings = settings,
                    onLog = { msg -> VPNManager.appendLog(LogLevel.INFO, "Xray", msg) },
                    onCoreShutdown = {
                        if (!userRequestedDisconnect && tunInterface != null) {
                            VPNManager.appendLog(LogLevel.WARNING, "Xray", "Core exited unexpectedly")
                        }
                    },
                    tunFd = established.fd,
                    useNativeTunInbound = true
                )
                if (nativeResult.isFailure) {
                    val nativeErr = nativeResult.exceptionOrNull()?.localizedMessage ?: err
                    VPNManager.appendLog(LogLevel.ERROR, "TUN", nativeErr)
                    cleanupActiveTunnelResources()
                    VPNManager.updateTelemetryError(nativeErr)
                    teardownForeground()
                    stopSelf()
                    return@launch
                }
                tunnelBackendLabel = "AndroidLibXrayLite TUN"
            }

            registerNetworkCallback()
            VPNManager.markConnected(server, latencyMs)
            VPNManager.appendLog(
                LogLevel.SUCCESS,
                "Tunnel",
                "Xray (${engine.coreVersion()}) + $tunnelBackendLabel active (10.1.0.1/30, DNS=$primaryDns). Connected to ${server.name} in ${latencyMs}ms"
            )

            // 5. Measure true end-to-end internet HTTP 204 delay through the active proxy outbound asynchronously
            serviceScope.launch {
                var coreDelay = engine.measureCoreDelay("https://www.gstatic.com/generate_204")
                if (coreDelay <= 0) {
                    coreDelay = engine.measureCoreDelay("http://cp.cloudflare.com/generate_204")
                }
                if (coreDelay > 0 && engine.isCoreRunning()) {
                    VPNManager.updateLatency(server.id, coreDelay)
                    VPNManager.appendLog(LogLevel.SUCCESS, "Internet", "Real internet verified via ${server.name}: ${coreDelay}ms")
                } else if (engine.isCoreRunning()) {
                    VPNManager.appendLog(LogLevel.WARNING, "Internet", "Tunnel active, but remote internet probe (HTTP 204) timed out — verify server UUID/path/SNI")
                }
            }

            startTelemetryLoop(server)
        }
    }

    private fun buildHevTunnelYaml(mtu: Int, socksPort: Int): String = """
        tunnel:
          name: tun0
          mtu: $mtu
          multi-queue: false
          ipv4: 10.1.0.2
          ipv6: 'fdfe:dcba:9876::2'
        socks5:
          port: $socksPort
          address: 127.0.0.1
          udp: 'udp'
        misc:
          task-stack-size: 81920
          tcp-buffer-size: 65536
          connect-timeout: 5000
          read-write-timeout: 60000
          log-file: stderr
          log-level: warn
    """.trimIndent()

    private fun startTelemetryLoop(server: VpnServerConfig) {
        telemetryJob?.cancel()
        telemetryJob = serviceScope.launch {
            var totalRx = 0L
            var totalTx = 0L
            var prevHevTx = 0L
            var prevHevRx = 0L
            var seconds = 0L

            while (isActive && tunInterface != null) {
                delay(1000L)
                if (!engine.isCoreRunning()) {
                    if (!userRequestedDisconnect) {
                        VPNManager.appendLog(LogLevel.ERROR, "Xray", "Xray tunnel process stopped unexpectedly")
                        teardownTunnel(VpnConnectionState.ERROR, "Xray core stopped unexpectedly")
                        stopSelf()
                    }
                    break
                }

                seconds += 1L
                val (xrayUpDelta, xrayDownDelta) = engine.queryOutboundDeltaBytes()
                val hevStats = if (hevTunnelActive) {
                    runCatching { TProxyService.TProxyGetStats() }.getOrNull()
                } else {
                    null
                }

                var dlBps = xrayDownDelta.coerceAtLeast(0L)
                var ulBps = xrayUpDelta.coerceAtLeast(0L)

                if (hevStats != null && hevStats.size >= 4) {
                    val hevTxNow = hevStats[1].coerceAtLeast(0L)
                    val hevRxNow = hevStats[3].coerceAtLeast(0L)
                    val hevTxDelta = (hevTxNow - prevHevTx).coerceAtLeast(0L)
                    val hevRxDelta = (hevRxNow - prevHevRx).coerceAtLeast(0L)
                    prevHevTx = hevTxNow
                    prevHevRx = hevRxNow

                    if (dlBps == 0L && ulBps == 0L && (hevTxDelta > 0L || hevRxDelta > 0L)) {
                        dlBps = hevTxDelta
                        ulBps = hevRxDelta
                    }
                }

                totalRx += dlBps
                totalTx += ulBps

                VPNManager.updateTraffic(
                    downloadBps = dlBps,
                    uploadBps = ulBps,
                    totalRx = totalRx,
                    totalTx = totalTx,
                    durationSeconds = seconds
                )
                updateNotification(
                    title = "JVC Tunnel • ${server.name}",
                    text = "↓ ${VPNManager.formatSpeed(dlBps)}  ↑ ${VPNManager.formatSpeed(ulBps)}  • ${VPNManager.formatDuration(seconds)}"
                )
            }
        }
    }

    private fun registerNetworkCallback() {
        if (networkCallback != null) return
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (userRequestedDisconnect) return
                val server = activeServer ?: return
                if (VPNManager.telemetry.value.state == VpnConnectionState.RECONNECTING) {
                    VPNManager.appendLog(LogLevel.INFO, "Network", "Network restored; reconnecting tunnel")
                    connectToServer(server, activeSettings, isReconnect = true)
                }
            }

            override fun onLost(network: Network) {
                if (userRequestedDisconnect) return
                if (activeSettings.autoReconnectEnabled &&
                    VPNManager.telemetry.value.state == VpnConnectionState.CONNECTED
                ) {
                    VPNManager.appendLog(LogLevel.WARNING, "Network", "Active network lost; waiting to reconnect")
                    VPNManager.updateState(VpnConnectionState.RECONNECTING, activeServer)
                }
            }
        }
        networkCallback = callback
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, callback) }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun cleanupActiveTunnelResources() {
        telemetryJob?.cancel()
        telemetryJob = null
        if (hevTunnelActive) {
            hevTunnelActive = false
            runCatching { TProxyService.TProxyStopService() }
        }
        engine.stopCore()
        runCatching { tunInterface?.close() }
        tunInterface = null
    }

    private fun teardownTunnel(finalState: VpnConnectionState, error: String?) {
        connectJob?.cancel()
        unregisterNetworkCallback()
        cleanupActiveTunnelResources()
        if (error != null) {
            VPNManager.updateTelemetryError(error)
        } else {
            VPNManager.markDisconnected(finalState)
        }
        teardownForeground()
    }

    private fun teardownForeground() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    override fun onRevoke() {
        userRequestedDisconnect = true
        VPNManager.appendLog(LogLevel.WARNING, "VPN", "VPN permission revoked by system")
        teardownTunnel(VpnConnectionState.DISCONNECTED, null)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        unregisterNetworkCallback()
        cleanupActiveTunnelResources()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(title, text))
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JvcVpnService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.vpn_action_disconnect), disconnectIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.vpn_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_notification_channel_desc)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_CONNECT = "com.example.vpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "com.example.vpn.ACTION_DISCONNECT"
        private const val CHANNEL_ID = "jvc_vpn_channel"
        private const val NOTIFICATION_ID = 7001
        private const val TUN_MTU = 1500

        fun startConnect(context: Context) {
            val intent = Intent(context, JvcVpnService::class.java).apply {
                action = ACTION_CONNECT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun startDisconnect(context: Context) {
            val intent = Intent(context, JvcVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            context.startService(intent)
        }
    }
}
