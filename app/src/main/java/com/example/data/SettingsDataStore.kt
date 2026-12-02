package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.VpnSettingsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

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
        val GUEST_MODE = booleanPreferencesKey("guest_mode")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val ADMIN_EMAIL = stringPreferencesKey("admin_email")
        val ADMIN_PASSWORD_HASH = stringPreferencesKey("admin_password_hash")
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

    val guestModeFlow: Flow<Boolean> = context.jvcSettingsDataStore.data.map { prefs ->
        prefs[Keys.GUEST_MODE] ?: false
    }

    private fun configuredBuildAdminPasswordOrNull(): String? {
        val raw = runCatching { com.example.BuildConfig.ADMIN_PANEL_PASSWORD }.getOrNull()?.trim().orEmpty()
        return raw.takeIf { it.isNotEmpty() && it != PLACEHOLDER_ADMIN_PASSWORD }
    }

    val hasLocalAdminAccountFlow: Flow<Boolean> = context.jvcSettingsDataStore.data.map { prefs ->
        val hasStored = !prefs[Keys.ADMIN_EMAIL].isNullOrBlank() && !prefs[Keys.ADMIN_PASSWORD_HASH].isNullOrBlank()
        hasStored || configuredBuildAdminPasswordOrNull() != null
    }

    val localAdminEmailFlow: Flow<String?> = context.jvcSettingsDataStore.data.map { prefs ->
        prefs[Keys.ADMIN_EMAIL] ?: AuthRepository.BOOTSTRAPPED_ADMIN_EMAIL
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

    suspend fun registerInitialLocalAdmin(email: String, password: String): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        val allowedAdminEmail = AuthRepository.BOOTSTRAPPED_ADMIN_EMAIL.trim().lowercase()
        if (cleanEmail != allowedAdminEmail) {
            return Result.failure(
                IllegalArgumentException("Only authorized Admin Gmail ($allowedAdminEmail) is allowed.")
            )
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
        }
        val current = context.jvcSettingsDataStore.data.first()
        if (!current[Keys.ADMIN_EMAIL].isNullOrBlank() && !current[Keys.ADMIN_PASSWORD_HASH].isNullOrBlank()) {
            return Result.failure(IllegalStateException("Admin account is already registered. Please sign in."))
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(password, salt)
        val encoded = "${salt.toHex()}:${hash.toHex()}"
        context.jvcSettingsDataStore.edit { prefs ->
            prefs[Keys.ADMIN_EMAIL] = allowedAdminEmail
            prefs[Keys.ADMIN_PASSWORD_HASH] = encoded
        }
        return Result.success(Unit)
    }

    suspend fun verifyLocalAdmin(email: String, password: String): Boolean {
        val cleanEmail = email.trim().lowercase()
        val allowedAdminEmail = AuthRepository.BOOTSTRAPPED_ADMIN_EMAIL.trim().lowercase()

        val prefs = context.jvcSettingsDataStore.data.first()
        val expectedEmail = (prefs[Keys.ADMIN_EMAIL]?.trim()?.lowercase() ?: allowedAdminEmail)
        val emailMatches = MessageDigest.isEqual(
            cleanEmail.toByteArray(Charsets.UTF_8),
            expectedEmail.toByteArray(Charsets.UTF_8)
        ) && MessageDigest.isEqual(
            cleanEmail.toByteArray(Charsets.UTF_8),
            allowedAdminEmail.toByteArray(Charsets.UTF_8)
        )
        if (!emailMatches) return false

        val configuredSecret = configuredBuildAdminPasswordOrNull()
        if (configuredSecret != null && MessageDigest.isEqual(
                password.toByteArray(Charsets.UTF_8),
                configuredSecret.toByteArray(Charsets.UTF_8)
            )
        ) {
            return true
        }

        val storedEncoded = prefs[Keys.ADMIN_PASSWORD_HASH] ?: return false
        val parts = storedEncoded.split(':')
        if (parts.size != 2) return false
        val salt = parts[0].fromHex() ?: return false
        val expectedHash = parts[1].fromHex() ?: return false
        val actualHash = pbkdf2(password, salt)
        return MessageDigest.isEqual(actualHash, expectedHash)
    }

    private fun pbkdf2(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHex(): ByteArray? {
        if (length % 2 != 0) return null
        return runCatching {
            ByteArray(length / 2) { i ->
                substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }

    companion object {
        private const val PBKDF2_ITERATIONS = 120_000
        private const val PLACEHOLDER_ADMIN_PASSWORD = "CHANGE_ME_ADMIN_PASSWORD"
    }
}
