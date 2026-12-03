package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class UserRole {
    USER,
    ADMIN
}

class AdminForbiddenException(
    val httpStatusCode: Int = 403,
    message: String = "HTTP 403 Forbidden: Administrator privileges required"
) : SecurityException(message)

data class AdminSession(
    val uid: String,
    val email: String,
    val role: UserRole,
    val issuedAtMillis: Long,
    val expiresAtMillis: Long,
    val sessionId: String,
    val tokenFingerprint: String
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        nowMillis >= expiresAtMillis || issuedAtMillis <= 0L

    fun isValidFor(
        expectedUid: String?,
        expectedEmail: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (role != UserRole.ADMIN) return false
        if (uid.isBlank() || email.isBlank() || sessionId.isBlank() || tokenFingerprint.isBlank()) return false
        if (isExpired(nowMillis)) return false
        if (expectedUid.isNullOrBlank() || uid != expectedUid) return false
        if (!expectedEmail.isNullOrBlank() && !email.equals(expectedEmail, ignoreCase = true)) return false
        return true
    }

    fun toJson(): String = JSONObject().apply {
        put("uid", uid)
        put("email", email)
        put("role", role.name)
        put("issuedAtMillis", issuedAtMillis)
        put("expiresAtMillis", expiresAtMillis)
        put("sessionId", sessionId)
        put("tokenFingerprint", tokenFingerprint)
    }.toString()

    companion object {
        fun fromJson(raw: String): AdminSession? = runCatching {
            val obj = JSONObject(raw)
            val roleName = obj.optString("role", "")
            val parsedRole = UserRole.entries.firstOrNull { it.name == roleName } ?: return@runCatching null
            AdminSession(
                uid = obj.optString("uid", ""),
                email = obj.optString("email", ""),
                role = parsedRole,
                issuedAtMillis = obj.optLong("issuedAtMillis", 0L),
                expiresAtMillis = obj.optLong("expiresAtMillis", 0L),
                sessionId = obj.optString("sessionId", ""),
                tokenFingerprint = obj.optString("tokenFingerprint", "")
            )
        }.getOrNull()
    }
}

interface SecureTokenStorage {
    fun writeEncryptedSession(serializedJson: String)
    fun readEncryptedSession(): String?
    fun clearSession()
}

class InMemoryTokenStorage : SecureTokenStorage {
    @Volatile
    private var payload: String? = null

    override fun writeEncryptedSession(serializedJson: String) {
        payload = serializedJson
    }

    override fun readEncryptedSession(): String? = payload

    override fun clearSession() {
        payload = null
    }
}

class KeystoreSecureTokenStorage(context: Context) : SecureTokenStorage {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun writeEncryptedSession(serializedJson: String) {
        try {
            val secretKey = getOrCreateAesKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(serializedJson.toByteArray(Charsets.UTF_8))
            val encoded = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(cipherText, Base64.NO_WRAP)
            prefs.edit().putString(KEY_SESSION_BLOB, encoded).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt admin session; clearing stored state", e)
            clearSession()
        }
    }

    @Synchronized
    override fun readEncryptedSession(): String? {
        val raw = prefs.getString(KEY_SESSION_BLOB, null) ?: return null
        return try {
            val parts = raw.split(':')
            if (parts.size != 2) {
                clearSession()
                return null
            }
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val secretKey = getExistingAesKey() ?: run {
                clearSession()
                return null
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "Admin session decryption failed (tampered/invalidated); revoking", e)
            clearSession()
            null
        }
    }

    @Synchronized
    override fun clearSession() {
        prefs.edit().remove(KEY_SESSION_BLOB).apply()
    }

    private fun getExistingAesKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun getOrCreateAesKey(): SecretKey {
        getExistingAesKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val TAG = "AdminTokenStorage"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "jvc_admin_session_aes_key_v1"
        private const val PREFS_NAME = "jvc_secure_admin_prefs"
        private const val KEY_SESSION_BLOB = "encrypted_admin_session"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

class AdminSessionManager(
    private val storage: SecureTokenStorage,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val sessionTtlMillis: Long = DEFAULT_SESSION_TTL_MILLIS
) {
    private val _session = MutableStateFlow<AdminSession?>(null)
    val sessionFlow: StateFlow<AdminSession?> = _session.asStateFlow()

    private val _userRole = MutableStateFlow(UserRole.USER)
    val userRoleFlow: StateFlow<UserRole> = _userRole.asStateFlow()

    private val _lastRevocationReason = MutableStateFlow<String?>(null)
    val lastRevocationReason: StateFlow<String?> = _lastRevocationReason.asStateFlow()

    fun currentSessionOrNull(): AdminSession? = _session.value

    fun currentRole(): UserRole = _userRole.value

    fun issueVerifiedSession(
        uid: String,
        email: String,
        idToken: String,
        tokenExpiryMillis: Long? = null
    ): AdminSession {
        require(uid.isNotBlank() && email.isNotBlank() && idToken.isNotBlank()) {
            "Verified UID, email, and server token are required to establish an admin session"
        }
        val now = clock()
        val maxEnd = now + sessionTtlMillis
        val effectiveExpiry = if (tokenExpiryMillis != null && tokenExpiryMillis > now) {
            minOf(maxEnd, tokenExpiryMillis)
        } else {
            maxEnd
        }
        val session = AdminSession(
            uid = uid,
            email = email,
            role = UserRole.ADMIN,
            issuedAtMillis = now,
            expiresAtMillis = effectiveExpiry,
            sessionId = UUID.randomUUID().toString(),
            tokenFingerprint = sha256Hex(idToken)
        )
        storage.writeEncryptedSession(session.toJson())
        _lastRevocationReason.value = null
        _session.value = session
        _userRole.value = UserRole.ADMIN
        return session
    }

    fun restoreAndValidate(
        currentAuthUid: String?,
        currentAuthEmail: String?
    ): AdminSession? {
        if (currentAuthUid.isNullOrBlank()) {
            if (_session.value != null || storage.readEncryptedSession() != null) {
                revokeSession("Unauthenticated context")
            }
            return null
        }

        val active = _session.value ?: storage.readEncryptedSession()?.let(AdminSession::fromJson)
        if (active == null) {
            _userRole.value = UserRole.USER
            return null
        }

        val now = clock()
        if (!active.isValidFor(currentAuthUid, currentAuthEmail, now)) {
            revokeSession(
                if (active.isExpired(now)) "Admin session expired"
                else "Unauthorized or mismatched session"
            )
            return null
        }

        _session.value = active
        _userRole.value = UserRole.ADMIN
        return active
    }

    fun isSessionValid(
        currentAuthUid: String?,
        currentAuthEmail: String?
    ): Boolean = restoreAndValidate(currentAuthUid, currentAuthEmail) != null

    fun revokeSession(reason: String = "Logged out") {
        storage.clearSession()
        _session.value = null
        _userRole.value = UserRole.USER
        _lastRevocationReason.value = reason
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DEFAULT_SESSION_TTL_MILLIS = 60L * 60L * 1000L // 60 minutes

        @Volatile
        private var INSTANCE: AdminSessionManager? = null

        fun getInstance(context: Context): AdminSessionManager =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: AdminSessionManager(
                    KeystoreSecureTokenStorage(context.applicationContext)
                ).also { INSTANCE = it }
            }
    }
}
