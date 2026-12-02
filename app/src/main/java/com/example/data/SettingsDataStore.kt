package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.VpnSettingsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jvcSettingsDataStore by preferencesDataStore(name = "jvc_tunnel_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val TUN_MODE = booleanPreferencesKey("tun_mode")
        val AUTO_ROUTE = booleanPreferencesKey("auto_route")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val ALLOW_INSECURE_TLS = booleanPreferencesKey("allow_insecure_tls")
        val PRIMARY_DNS = stringPreferencesKey("primary_dns")
        val SECONDARY_DNS = stringPreferencesKey("secondary_dns")
        val PREFERRED_PROTOCOL = stringPreferencesKey("preferred_protocol")
        val SELECTED_SERVER_ID = stringPreferencesKey("selected_server_id")
    }

    val settingsFlow: Flow<VpnSettingsState> = context.jvcSettingsDataStore.data.map { prefs ->
        VpnSettingsState(
            language = prefs[Keys.LANGUAGE] ?: "en",
            tunModeEnabled = prefs[Keys.TUN_MODE] ?: true,
            autoRouteEnabled = prefs[Keys.AUTO_ROUTE] ?: true,
            autoReconnectEnabled = prefs[Keys.AUTO_RECONNECT] ?: true,
            allowInsecureTls = prefs[Keys.ALLOW_INSECURE_TLS] ?: false,
            primaryDns = prefs[Keys.PRIMARY_DNS] ?: "1.1.1.1",
            secondaryDns = prefs[Keys.SECONDARY_DNS] ?: "8.8.8.8",
            preferredProtocol = prefs[Keys.PREFERRED_PROTOCOL] ?: "AUTO",
            selectedServerId = prefs[Keys.SELECTED_SERVER_ID]
        )
    }

    suspend fun setLanguage(language: String) {
        context.jvcSettingsDataStore.edit { it[Keys.LANGUAGE] = language }
    }

    suspend fun setTunMode(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.TUN_MODE] = enabled }
    }

    suspend fun setAutoRoute(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.AUTO_ROUTE] = enabled }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.jvcSettingsDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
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
