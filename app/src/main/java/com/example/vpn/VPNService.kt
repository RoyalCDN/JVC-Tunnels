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
import java.io.FileInputStream
import java.io.FileOutputStream

class JvcVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine = V2RayEngine()

    private var tunInterface: ParcelFileDescriptor? = null
    private var router: TunPacketRouter? = null
    private var routerJob: Job? = null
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
                // System Always-On restart or sticky restart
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

            // 1. Perform REAL protected socket + TLS / WS handshake before marking CONNECTED
            val handshake = engine.verifyServerHandshake(
                config = server,
                allowInsecureTls = settings.allowInsecureTls,
                protectSocket = { sock -> protect(sock) },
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

            // 2. Establish Android TUN interface
            val established = runCatching {
                val builder = Builder()
                    .setSession("JVC Tunnel - ${server.name}")
                    .setMtu(1500)
                    .addAddress("10.8.0.2", 24)
                    .addDnsServer(settings.primaryDns)
                    .addDnsServer(settings.secondaryDns)

                if (settings.autoRouteEnabled) {
                    builder.addRoute("0.0.0.0", 0)
                } else {
                    builder.addRoute("10.8.0.0", 24)
                }

                // Prevent routing loop for our own proxy sockets and Firebase sync
                runCatching { builder.addDisallowedApplication(packageName) }

                builder.establish()
            }.getOrNull()

            if (established == null) {
                val msg = getString(R.string.error_vpn_permission_denied)
                VPNManager.appendLog(LogLevel.ERROR, "TUN", msg)
                VPNManager.updateTelemetryError(msg)
                teardownForeground()
                stopSelf()
                return@launch
            }

            tunInterface = established
            val tunIn = FileInputStream(established.fileDescriptor)
            val tunOut = FileOutputStream(established.fileDescriptor)
            val newRouter = TunPacketRouter(
                tunInput = tunIn,
                tunOutput = tunOut,
                config = server,
                primaryDns = settings.primaryDns,
                allowInsecureTls = settings.allowInsecureTls,
                engine = engine,
                protectTcp = { sock -> protect(sock) },
                protectUdp = { dgram -> protect(dgram) },
                onLog = { msg -> VPNManager.appendLog(LogLevel.WARNING, "Router", msg) }
            )
            router = newRouter
            routerJob = newRouter.runLoop(serviceScope)

            registerNetworkCallback()
            VPNManager.markConnected(server, latencyMs)
            VPNManager.appendLog(
                LogLevel.SUCCESS,
                "Tunnel",
                "TUN established (10.8.0.2/24, DNS=${settings.primaryDns}). Connected to ${server.name} in ${latencyMs}ms"
            )

            startTelemetryLoop(server, newRouter)
        }
    }

    private fun startTelemetryLoop(server: VpnServerConfig, activeRouter: TunPacketRouter) {
        telemetryJob?.cancel()
        telemetryJob = serviceScope.launch {
            var prevRx = 0L
            var prevTx = 0L
            var seconds = 0L
            while (isActive && tunInterface != null) {
                delay(1000L)
                seconds += 1L
                val totalRx = activeRouter.rxBytes.get()
                val totalTx = activeRouter.txBytes.get()
                val dlBps = (totalRx - prevRx).coerceAtLeast(0L)
                val ulBps = (totalTx - prevTx).coerceAtLeast(0L)
                prevRx = totalRx
                prevTx = totalTx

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
        routerJob?.cancel()
        routerJob = null
        router?.closeAllSessions()
        router = null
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
