package com.example.vpn

import android.content.Context
import android.net.VpnService
import com.example.model.LogLevel
import com.example.model.VpnConnectionState
import com.example.model.VpnLogItem
import com.example.model.VpnSecurity
import com.example.model.VpnServerConfig
import com.example.model.VpnSettingsState
import com.example.model.VpnTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object VPNManager {

    private val logSeq = AtomicLong(1L)

    @Volatile var pendingServer: VpnServerConfig? = null
    @Volatile var pendingSettings: VpnSettingsState = VpnSettingsState()

    private val _telemetry = MutableStateFlow(VpnTelemetry())
    val telemetry: StateFlow<VpnTelemetry> = _telemetry.asStateFlow()

    private val _logs = MutableStateFlow<List<VpnLogItem>>(emptyList())
    val logs: StateFlow<List<VpnLogItem>> = _logs.asStateFlow()

    private val _latencies = MutableStateFlow<Map<String, Int>>(emptyMap())
    val latencies: StateFlow<Map<String, Int>> = _latencies.asStateFlow()

    var onSessionCompleted: ((VpnTelemetry) -> Unit)? = null
    var onLogPersisted: ((VpnLogItem) -> Unit)? = null

    fun prepareVpnIntent(context: Context) = VpnService.prepare(context)

    fun connect(context: Context, server: VpnServerConfig, settings: VpnSettingsState) {
        pendingServer = server
        pendingSettings = settings
        _telemetry.value = VpnTelemetry(
            state = VpnConnectionState.CONNECTING,
            activeServer = server
        )
        JvcVpnService.startConnect(context)
    }

    fun disconnect(context: Context) {
        val snapshot = _telemetry.value
        if (snapshot.state == VpnConnectionState.CONNECTED || snapshot.state == VpnConnectionState.RECONNECTING) {
            onSessionCompleted?.invoke(snapshot)
        }
        JvcVpnService.startDisconnect(context)
    }

    internal fun updateState(state: VpnConnectionState, server: VpnServerConfig?) {
        _telemetry.update { it.copy(state = state, activeServer = server ?: it.activeServer, errorMessage = null) }
    }

    internal fun markConnected(server: VpnServerConfig, latencyMs: Int) {
        _latencies.update { it + (server.id to latencyMs) }
        _telemetry.value = VpnTelemetry(
            state = VpnConnectionState.CONNECTED,
            activeServer = server,
            latencyMs = latencyMs
        )
    }

    internal fun updateLatency(serverId: String, latencyMs: Int) {
        if (latencyMs <= 0) return
        _latencies.update { it + (serverId to latencyMs) }
        _telemetry.update { current ->
            if (current.activeServer?.id == serverId) {
                current.copy(latencyMs = latencyMs)
            } else {
                current
            }
        }
    }

    internal fun updateTraffic(
        downloadBps: Long,
        uploadBps: Long,
        totalRx: Long,
        totalTx: Long,
        durationSeconds: Long
    ) {
        _telemetry.update {
            it.copy(
                downloadBytesPerSec = downloadBps,
                uploadBytesPerSec = uploadBps,
                totalRxBytes = totalRx,
                totalTxBytes = totalTx,
                durationSeconds = durationSeconds
            )
        }
    }

    internal fun updateTelemetryError(message: String) {
        val current = _telemetry.value
        val errSnapshot = current.copy(
            state = VpnConnectionState.ERROR,
            downloadBytesPerSec = 0L,
            uploadBytesPerSec = 0L,
            errorMessage = message
        )
        _telemetry.value = errSnapshot
        onSessionCompleted?.invoke(errSnapshot)
    }

    internal fun markDisconnected(finalState: VpnConnectionState = VpnConnectionState.DISCONNECTED) {
        val current = _telemetry.value
        if (current.durationSeconds > 0L || current.totalRxBytes > 0L) {
            onSessionCompleted?.invoke(current.copy(state = finalState))
        }
        _telemetry.value = VpnTelemetry(
            state = finalState,
            activeServer = current.activeServer
        )
    }

    fun appendLog(level: LogLevel, tag: String, message: String) {
        val item = VpnLogItem(
            id = logSeq.getAndIncrement(),
            timestampMillis = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message
        )
        _logs.update { current -> (listOf(item) + current).take(500) }
        onLogPersisted?.invoke(item)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun loadInitialLogs(items: List<VpnLogItem>) {
        if (_logs.value.isEmpty() && items.isNotEmpty()) {
            _logs.value = items
        }
    }

    /**
     * Measures real TCP (+ TLS handshake when configured) latency in milliseconds.
     * Returns -1 when unreachable or timed out.
     */
    suspend fun pingServer(server: VpnServerConfig): Int = withContext(Dispatchers.IO) {
        val rtt = try {
            val start = System.nanoTime()
            Socket().use { sock ->
                runCatching { sock.bind(null) }
                sock.connect(InetSocketAddress(server.host.trim(), server.port.toInt()), 4000)
                if (server.securityEnum == VpnSecurity.TLS) {
                    val sni = server.sni?.takeIf { it.isNotBlank() } ?: server.host.trim()
                    val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                        .createSocket(sock, sni, server.port.toInt(), true) as SSLSocket
                    ssl.soTimeout = 4000
                    ssl.sslParameters = SSLParameters().apply {
                        serverNames = listOf(SNIHostName(sni))
                    }
                    ssl.startHandshake()
                }
            }
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
        } catch (_: Exception) {
            -1
        }
        _latencies.update { it + (server.id to rtt) }
        appendLog(
            if (rtt > 0) LogLevel.INFO else LogLevel.WARNING,
            "Ping",
            if (rtt > 0) "${server.name} (${server.host}): ${rtt}ms" else "${server.name} (${server.host}): timeout/unreachable"
        )
        rtt
    }

    suspend fun pingAllServers(servers: List<VpnServerConfig>) = coroutineScope {
        servers.map { srv ->
            async(Dispatchers.IO) { pingServer(srv) }
        }.awaitAll()
    }

    fun formatBytes(bytes: Long): String {
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format("%.2f GB", bytes / gb)
            bytes >= mb -> String.format("%.2f MB", bytes / mb)
            bytes >= kb -> String.format("%.1f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"

    fun formatDuration(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return String.format("%02d:%02d:%02d", h, m, s)
    }
}
