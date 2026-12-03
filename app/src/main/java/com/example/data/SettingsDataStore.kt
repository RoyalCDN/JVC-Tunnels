package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.NavStyle
import com.example.model.RouteMode
import com.example.model.ThemeMode
import com.example.model.VpnSettingsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.jvcSettingsDataStore by preferencesDataStore(name = "jvc_tunnel_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val NAV_STYLE = stringPreferencesKey("nav_style")
        val SHOW_PUBLIC_IP = booleanPreferencesKey("show_public_ip")
        val TUN_MODE = booleanPreferencesKey("tun_mode")
        val LOCAL_SOCKS_PORT = intPreferencesKey("local_socks_port")
        val LOCAL_HTTP_PORT = intPreferencesKey("local_http_port")
        val BYPASS_LAN = booleanPreferencesKey("bypass_lan")
        val IPV6_ENABLED = booleanPreferencesKey("ipv6_enabled")
        val AUTO_ROUTE = booleanPreferencesKey("auto_route")
        val PRIMARY_DNS = stringPreferencesKey("primary_dns")
        val SECONDARY_DNS = stringPreferencesKey("secondary_dns")
        val REMOTE_DNS = stringPreferencesKey("remote_dns")
        val FAKE_DNS = booleanPreferencesKey("fake_dns")
        val DNS_ROUTING = booleanPreferencesKey("dns_routing")
        val ROUTE_MODE = stringPreferencesKey("route_mode")
        val DISALLOWED_APPS = stringSetPreferencesKey("disallowed_apps")
        val CONNECTION_TIMEOUT_SEC = intPreferencesKey("connection_timeout_sec")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val NETWORK_MONITORING = booleanPreferencesKey("network_monitoring")
        val LOG_LEVEL = stringPreferencesKey("log_level")
        val ALLOW_INSECURE_TLS = booleanPreferencesKey("allow_insecure_tls")
        val PREFERRED_PROTOCOL = stringPreferencesKey("preferred_protocol")
        val SELECTED_SERVER_ID = stringPreferencesKey("selected_server_id")
        val GUEST_MODE = booleanPreferencesKey("guest_mode")
        val DEVICE_ID = stringPreferencesKey("device_id")
    }

    val settingsFlow: Flow<VpnSettingsState> = context.jvcSettingsDataStore.data.map { prefs ->
        VpnSettingsState(
            themeMode = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.key,
            language = prefs[Keys.LANGUAGE] ?: "en",
            navStyle = prefs[Keys.NAV_STYLE] ?: NavStyle.CURVE.key,
            deviceId = prefs[Keys.DEVICE_ID].orEmpty(),
            showPublicIp = prefs[Keys.SHOW_PUBLIC_IP] ?: false,
            tunModeEnabled = prefs[Keys.TUN_MODE] ?: true,
            localSocksPort = (prefs[Keys.LOCAL_SOCKS_PORT] ?: 10808).coerceIn(1024, 65534),
            localHttpPort = (prefs[Keys.LOCAL_HTTP_PORT] ?: 10809).coerceIn(1025, 65535),
            bypassLan = prefs[Keys.BYPASS_LAN] ?: true,
            ipv6Enabled = prefs[Keys.IPV6_ENABLED] ?: true,
            autoRouteEnabled = prefs[Keys.AUTO_ROUTE] ?: true,
            primaryDns = prefs[Keys.PRIMARY_DNS] ?: "1.1.1.1",
            secondaryDns = prefs[Keys.SECONDARY_DNS] ?: "8.8.8.8",
            remoteDns = prefs[Keys.REMOTE_DNS] ?: "tcp://1.1.1.1",
            fakeDnsEnabled = prefs[Keys.FAKE_DNS] ?: false,
            dnsRoutingEnabled = prefs[Keys.DNS_ROUTING] ?: true,
            routeMode = prefs[Keys.ROUTE_MODE] ?: RouteMode.RULE.key,
            disallowedApps = prefs[Keys.DISALLOWED_APPS] ?: emptySet(),
            connectionTimeoutSec = (prefs[Keys.CONNECTION_TIMEOUT_SEC] ?: 6).coerceIn(3, 30),
            autoReconnectEnabled = prefs[Keys.AUTO_RECONNECT] ?: true,
            networkMonitoringEnabled = prefs[Keys.NETWORK_MONITORING] ?: true,
            logLevel = prefs[Keys.LOG_LEVEL] ?: "warning",
            allowInsecureTls = prefs[Keys.ALLOW_INSECURE_TLS] ?: false,
            preferredProtocol = prefs[Keys.PREFERRED_PROTOCOL] ?: "AUTO",
            selectedServerId = prefs[Keys.SELECTED_SERVER_ID]
        )
    }

    val guestModeFlow: Flow<Boolean> = context.jvcSettingsDataStore.data.map { prefs ->
        prefs[Keys.GUEST_MODE] ?: false
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.GUEST_MODE] = enabled }
    }

    suspend fun getOrCreateDeviceId(): String {
        val existing = context.jvcSettingsDataStore.data.first()[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        context.jvcSettingsDataStore.edit { prefs ->
            prefs[Keys.DEVICE_ID] = generated
        }
        return generated
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.jvcSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setLanguage(language: String) {
        context.jvcSettingsDataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setNavStyle(style: NavStyle) {
        context.jvcSettingsDataStore.edit { it[Keys.NAV_STYLE] = style.key }
    }

    suspend fun setShowPublicIp(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.SHOW_PUBLIC_IP] = enabled }
    }

    suspend fun setTunMode(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.TUN_MODE] = enabled }
    }

    suspend fun setLocalPorts(socksPort: Int, httpPort: Int) {
        val cleanSocks = socksPort.coerceIn(1024, 65534)
        val cleanHttp = httpPort.coerceIn(1024, 65535).let { if (it == cleanSocks) cleanSocks + 1 else it }
        context.jvcSettingsDataStore.edit {
            it[Keys.LOCAL_SOCKS_PORT] = cleanSocks
            it[Keys.LOCAL_HTTP_PORT] = cleanHttp
        }
    }

    suspend fun setBypassLan(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.BYPASS_LAN] = enabled }
    }

    suspend fun setIpv6Enabled(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.IPV6_ENABLED] = enabled }
    }

    suspend fun setAutoRoute(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.AUTO_ROUTE] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setNetworkMonitoring(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.NETWORK_MONITORING] = enabled }
    }

    suspend fun setConnectionTimeoutSec(seconds: Int) {
        context.jvcSettingsDataStore.edit { it[Keys.CONNECTION_TIMEOUT_SEC] = seconds.coerceIn(3, 30) }
    }

    suspend fun setLogLevel(level: String) {
        val clean = level.lowercase().takeIf { it in setOf("none", "error", "warning", "info", "debug") } ?: "warning"
        context.jvcSettingsDataStore.edit { it[Keys.LOG_LEVEL] = clean }
    }

    suspend fun setAllowInsecureTls(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.ALLOW_INSECURE_TLS] = enabled }
    }

    suspend fun setDnsServers(primary: String, secondary: String) {
        context.jvcSettingsDataStore.edit {
            it[Keys.PRIMARY_DNS] = primary.trim().ifEmpty { "1.1.1.1" }
            it[Keys.SECONDARY_DNS] = secondary.trim().ifEmpty { "8.8.8.8" }
        }
    }

    suspend fun setRemoteDns(remoteDns: String) {
        context.jvcSettingsDataStore.edit {
            it[Keys.REMOTE_DNS] = remoteDns.trim().ifEmpty { "tcp://1.1.1.1" }
        }
    }

    suspend fun setFakeDns(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.FAKE_DNS] = enabled }
    }

    suspend fun setDnsRouting(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.DNS_ROUTING] = enabled }
    }

    suspend fun setRouteMode(mode: RouteMode) {
        context.jvcSettingsDataStore.edit { it[Keys.ROUTE_MODE] = mode.key }
    }

    suspend fun toggleDisallowedApp(packageName: String) {
        context.jvcSettingsDataStore.edit { prefs ->
            val current = prefs[Keys.DISALLOWED_APPS] ?: emptySet()
            prefs[Keys.DISALLOWED_APPS] = if (packageName in current) current - packageName else current + packageName
        }
    }

    suspend fun setDisallowedApps(packages: Set<String>) {
        context.jvcSettingsDataStore.edit { it[Keys.DISALLOWED_APPS] = packages }
    }

    suspend fun setPreferredProtocol(protocol: String) {
        context.jvcSettingsDataStore.edit { it[Keys.PREFERRED_PROTOCOL] = protocol }
    }

    suspend fun setSelectedServerId(serverId: String?) {
        context.jvcSettingsDataStore.edit {
            if (serverId == null) it.remove(Keys.SELECTED_SERVER_ID)
            else it[Keys.SELECTED_SERVER_ID] = serverId
        }
    }
}
