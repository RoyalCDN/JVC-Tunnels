package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VpnProtocol(val label: String) {
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks"),
    SOCKS("SOCKS5"),
    HTTP("HTTP");

    companion object {
        fun fromRaw(raw: String?): VpnProtocol {
            val clean = raw?.trim().orEmpty()
            return when {
                clean.equals("SS", ignoreCase = true) || clean.equals("SHADOWSOCKS", ignoreCase = true) -> SHADOWSOCKS
                clean.equals("TROJAN", ignoreCase = true) -> TROJAN
                clean.equals("VMESS", ignoreCase = true) -> VMESS
                clean.equals("SOCKS", ignoreCase = true) || clean.equals("SOCKS5", ignoreCase = true) -> SOCKS
                clean.equals("HTTP", ignoreCase = true) || clean.equals("HTTPS", ignoreCase = true) -> HTTP
                else -> entries.firstOrNull { it.name.equals(clean, ignoreCase = true) || it.label.equals(clean, ignoreCase = true) } ?: VLESS
            }
        }
    }
}

enum class VpnTransport(val label: String) {
    TCP("TCP"),
    WS("WebSocket"),
    GRPC("gRPC"),
    HTTPUPGRADE("HTTPUpgrade"),
    XHTTP("XHTTP"),
    H2("HTTP/2");

    companion object {
        fun fromRaw(raw: String?): VpnTransport {
            return when (raw?.trim()?.uppercase()) {
                "WS", "WEBSOCKET" -> WS
                "GRPC" -> GRPC
                "HTTPUPGRADE" -> HTTPUPGRADE
                "XHTTP", "SPLITHTTP" -> XHTTP
                "H2", "HTTP" -> H2
                else -> TCP
            }
        }
    }
}

enum class VpnSecurity(val label: String) {
    NONE("None"),
    TLS("TLS"),
    REALITY("Reality");

    companion object {
        fun fromRaw(raw: String?): VpnSecurity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class ConfigSourceType {
    PUBLISHED, CLIPBOARD, QR, FILE, SUBSCRIPTION, MANUAL;

    companion object {
        fun fromRaw(raw: String?): ConfigSourceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

enum class VpnConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTING,
    ERROR
}

enum class ThemeMode(val key: String) {
    SYSTEM("SYSTEM"),
    LIGHT("LIGHT"),
    DARK("DARK");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class NavStyle(val key: String) {
    CURVE("CURVE"),
    FLAT("FLAT");

    companion object {
        fun fromRaw(raw: String?): NavStyle =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: CURVE
    }
}

enum class RouteMode(val key: String) {
    RULE("RULE"),
    GLOBAL("GLOBAL"),
    DIRECT("DIRECT"),
    BLOCK("BLOCK");

    companion object {
        fun fromRaw(raw: String?): RouteMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: RULE
    }
}

enum class LogLevel {
    INFO, SUCCESS, WARNING, ERROR
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val planTier: String = "free",
    val accountStatus: String = "active",
    val role: String = "user",
    val preferredLanguage: String = "en",
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServerFolder(
    @DocumentId val id: String = "",
    val name: String = "",
    val carrierTag: String = "Other",
    val sortOrder: Long = 0L,
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VpnServerConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val folderId: String = "other",
    val carrierGroup: String = "Other",
    val countryCode: String = "SG",
    val host: String = "",
    val port: Long = 443L,
    val protocol: String = "VLESS",
    val transport: String = "TCP",
    val security: String = "TLS",
    val uuid: String = "",
    val alterId: Long = 0L,
    val wsPath: String? = null,
    val wsHost: String? = null,
    val sni: String? = null,
    val publicKey: String? = null,
    val shortId: String? = null,
    val flow: String? = null,
    val method: String? = null,
    val headerType: String? = null,
    val tier: String = "free",
    val enabled: Boolean = true,
    val favorite: Boolean = false,
    val sourceType: String = "PUBLISHED",
    val sortOrder: Long = 0L,
    val latencyMs: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val protocolEnum: VpnProtocol get() = VpnProtocol.fromRaw(protocol)
    val transportEnum: VpnTransport get() = VpnTransport.fromRaw(transport)
    val securityEnum: VpnSecurity get() = VpnSecurity.fromRaw(security)
    val isUserOwned: Boolean get() = sourceType != "PUBLISHED"
}

@Keep
@IgnoreExtraProperties
data class UserSubscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val url: String = "",
    val carrierGroup: String = "Other",
    val autoUpdate: Boolean = true,
    val autoUpdateHours: Long = 24L,
    val serverCount: Long = 0L,
    val expiresAtMillis: Long? = null,
    val usedBytes: Long? = null,
    val totalBytes: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublishedSubscription(
    @DocumentId val id: String = "",
    val name: String = "",
    val url: String = "",
    val folderId: String = "other",
    val enabled: Boolean = true,
    val autoUpdateHours: Long = 24L,
    val serverCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConnectionSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val serverId: String = "",
    val serverName: String = "",
    val protocol: String = "VLESS",
    val status: String = "DISCONNECTED",
    val durationSeconds: Long = 0L,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val latencyMs: Long = -1L,
    val errorMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val priority: String = "info",
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class VpnLogItem(
    val id: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis(),
    val level: LogLevel = LogLevel.INFO,
    val tag: String = "VPN",
    val message: String = ""
)

data class VpnSettingsState(
    // General
    val themeMode: String = ThemeMode.SYSTEM.key,
    val language: String = "en",
    val navStyle: String = NavStyle.CURVE.key,
    // Device
    val deviceId: String = "",
    val showPublicIp: Boolean = false,
    // Tunnel & Proxy
    val tunModeEnabled: Boolean = true,
    val localSocksPort: Int = 10808,
    val localHttpPort: Int = 10809,
    val bypassLan: Boolean = true,
    val ipv6Enabled: Boolean = true,
    val autoRouteEnabled: Boolean = true,
    // DNS Settings
    val primaryDns: String = "1.1.1.1",
    val secondaryDns: String = "8.8.8.8",
    val remoteDns: String = "tcp://1.1.1.1",
    val fakeDnsEnabled: Boolean = false,
    val dnsRoutingEnabled: Boolean = true,
    // Route Settings
    val routeMode: String = RouteMode.RULE.key,
    val disallowedApps: Set<String> = emptySet(),
    // Advanced
    val connectionTimeoutSec: Int = 6,
    val autoReconnectEnabled: Boolean = true,
    val networkMonitoringEnabled: Boolean = true,
    val logLevel: String = "warning",
    val allowInsecureTls: Boolean = false,
    // Selection
    val preferredProtocol: String = "AUTO",
    val selectedServerId: String? = null
) {
    val themeModeEnum: ThemeMode get() = ThemeMode.fromRaw(themeMode)
    val navStyleEnum: NavStyle get() = NavStyle.fromRaw(navStyle)
    val routeModeEnum: RouteMode get() = RouteMode.fromRaw(routeMode)
}

data class PublicIpInfo(
    val ip: String = "",
    val country: String = "",
    val isp: String = "",
    val checkedAtMillis: Long = 0L
)

data class SpeedTestResult(
    val downloadBps: Long = 0L,
    val latencyMs: Int = -1,
    val testedAtMillis: Long = 0L,
    val serverLabel: String = ""
)

data class VpnTelemetry(
    val state: VpnConnectionState = VpnConnectionState.DISCONNECTED,
    val activeServer: VpnServerConfig? = null,
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val totalRxBytes: Long = 0L,
    val totalTxBytes: Long = 0L,
    val durationSeconds: Long = 0L,
    val latencyMs: Int? = null,
    val errorMessage: String? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
