package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.model.UserProfile
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

class AuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val credentialMutex = Mutex()
    @Volatile
    private var interactiveRequested = false

    fun currentUserOrNull(): FirebaseUser? = auth.currentUser

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun attemptAutoSignIn(context: Context): Boolean {
        if (auth.currentUser != null || interactiveRequested) return auth.currentUser != null
        val clientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
            ?: return false
        val hostContext = context.findActivity() ?: context
        val cm = CredentialManager.create(hostContext)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        return credentialMutex.withLock {
            if (auth.currentUser != null || interactiveRequested) {
                return@withLock auth.currentUser != null
            }
            try {
                val cred = cm.getCredential(hostContext, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    ensureUserProfileExists()
                    true
                } else {
                    false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun signInWithGoogleInteractive(activity: Activity): Result<FirebaseUser> {
        val clientId = try {
            activity.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return Result.failure(IllegalStateException("Google Sign-In configuration missing (default_web_client_id)"))
        }
        interactiveRequested = true
        return try {
            credentialMutex.withLock {
                val cm = CredentialManager.create(activity)
                val primaryOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                val primaryRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(primaryOption)
                    .build()

                try {
                    completeGoogleCredentialSignIn(cm, activity, primaryRequest)
                } catch (primaryErr: CancellationException) {
                    throw primaryErr
                } catch (primaryErr: Exception) {
                    if (shouldFallbackToGoogleIdOption(primaryErr)) {
                        Log.w(
                            "Auth",
                            "Primary Sign-In with Google failed (${primaryErr::class.java.simpleName}: ${primaryErr.message}); trying Google ID account chooser",
                            primaryErr
                        )
                        val fallbackOption = GetGoogleIdOption.Builder()
                            .setFilterByAuthorizedAccounts(false)
                            .setServerClientId(clientId)
                            .setAutoSelectEnabled(false)
                            .build()
                        val fallbackRequest = GetCredentialRequest.Builder()
                            .addCredentialOption(fallbackOption)
                            .build()
                        try {
                            completeGoogleCredentialSignIn(cm, activity, fallbackRequest)
                        } catch (fallbackErr: CancellationException) {
                            throw fallbackErr
                        } catch (fallbackErr: GetCredentialCancellationException) {
                            Log.w("Auth", "Google Sign-In fallback cancelled/dismissed: ${fallbackErr.message}", fallbackErr)
                            Result.failure(if (primaryErr !is GetCredentialCancellationException) primaryErr else fallbackErr)
                        } catch (fallbackErr: Exception) {
                            Log.e("Auth", "Google Sign-In fallback failed", fallbackErr)
                            Result.failure(fallbackErr)
                        }
                    } else if (primaryErr is GetCredentialCancellationException) {
                        Log.w("Auth", "Google Sign-In cancelled or dismissed: ${primaryErr.message}", primaryErr)
                        Result.failure(primaryErr)
                    } else {
                        Log.e("Auth", "Google Sign-In failed", primaryErr)
                        Result.failure(primaryErr)
                    }
                }
            }
        } finally {
            interactiveRequested = false
        }
    }

    private suspend fun completeGoogleCredentialSignIn(
        cm: CredentialManager,
        activity: Activity,
        request: GetCredentialRequest
    ): Result<FirebaseUser> {
        val cred = cm.getCredential(activity, request).credential
        return if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            val user = result.user ?: return Result.failure(IllegalStateException("Authentication returned no user"))
            ensureUserProfileExists()
            Result.success(user)
        } else {
            Result.failure(IllegalStateException("Unexpected credential type: ${cred.type}"))
        }
    }

    private fun shouldFallbackToGoogleIdOption(error: Throwable): Boolean {
        if (error is NoCredentialException ||
            error is GetCredentialUnsupportedException ||
            error is GetCredentialProviderConfigurationException ||
            error is GetCredentialUnknownException ||
            error is GetCredentialCustomException
        ) {
            return true
        }
        if (error is GetCredentialCancellationException) {
            val msg = error.message.orEmpty()
            return msg.contains("28444") ||
                msg.contains("Developer console", ignoreCase = true) ||
                msg.contains("Cannot find", ignoreCase = true) ||
                msg.contains("16:")
        }
        return false
    }

    fun formatAuthError(error: Throwable, language: String): String {
        val msg = error.message.orEmpty()
        val isKm = language == "km"
        val isConfigMismatch = msg.contains("28444") ||
            msg.contains("10:") ||
            msg.contains("Developer console", ignoreCase = true) ||
            error is GetCredentialProviderConfigurationException

        return when {
            isConfigMismatch -> if (isKm) {
                "ការចូលគណនីបរាជ័យដោយសារការកំណត់ Google Sign-In / SHA-1 មិនត្រូវគ្នា។ សូមប្រើ APK ផ្លូវការ ឬពិនិត្យ Google Play Services។ (${error::class.java.simpleName}: $msg)"
            } else {
                "Google Sign-In configuration/SHA-1 mismatch. Please install the official AI Studio APK or verify Google Play Services. (${error::class.java.simpleName}: $msg)"
            }
            error is NoCredentialException -> if (isKm) {
                "រកមិនឃើញគណនី Google លើទូរស័ព្ទនេះទេ។ សូមបន្ថែមគណនី Google ក្នុង Settings > Accounts រួចសាកល្បងម្តងទៀត។"
            } else {
                "No Google account found on this device. Add a Google account in device Settings and try again."
            }
            error is GetCredentialUnsupportedException -> if (isKm) {
                "ទូរស័ព្ទ ឬ Google Play Services មិនទាន់គាំទ្រ Credential Manager ទេ។ សូមអាប់ដេត Google Play Services។"
            } else {
                "Credential Manager is unsupported or outdated on this device. Please update Google Play Services."
            }
            error is FirebaseNetworkException -> if (isKm) {
                "មិនមានការតភ្ជាប់អ៊ីនធឺណិតទេ។ សូមពិនិត្យបណ្តាញរបស់អ្នក រួចសាកល្បងម្តងទៀត។"
            } else {
                "Network error while contacting Google/Firebase. Check your internet connection and retry."
            }
            error is GetCredentialCancellationException -> if (isKm) {
                "ការចូលជាមួយ Google ត្រូវបានបោះបង់ ឬរារាំង (${msg.ifBlank { "cancelled" }})។ សូមប្រាកដថាមានគណនី Google លើទូរស័ព្ទ រួចសាកល្បងម្តងទៀត។"
            } else {
                "Google Sign-In was cancelled or blocked (${msg.ifBlank { "cancelled" }}). Ensure a Google account is active on this device and retry."
            }
            error is GetCredentialException -> if (isKm) {
                "ចូលគណនី Google មិនបានសម្រេច (${error.type}): ${msg.ifBlank { "Unknown error" }}"
            } else {
                "Google Sign-In failed (${error.type}): ${msg.ifBlank { "Unknown error" }}"
            }
            else -> if (isKm) {
                "ចូលគណនីមិនបានសម្រេច៖ ${error.localizedMessage ?: error::class.java.simpleName}"
            } else {
                error.localizedMessage ?: "Sign in failed (${error::class.java.simpleName}). Please retry."
            }
        }
    }

    suspend fun signOut(context: Context, sessionManager: AdminSessionManager? = null) {
        val cm = CredentialManager.create(context.findActivity() ?: context)
        withContext(NonCancellable) {
            sessionManager?.revokeSession("User signed out")
            try {
                cm.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }

    suspend fun ensureUserProfileExists(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to user.uid,
                    "displayName" to (user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@") ?: "JVC User").take(60),
                    "email" to (user.email ?: "user@jvctunnel.local").take(120),
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "planTier" to "free",
                    "accountStatus" to "active",
                    "role" to "user",
                    "preferredLanguage" to "en",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Not signed in")
        check(uid == userId) { "User mismatch" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(root, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun verifyServerUserRole(
        userId: String? = auth.currentUser?.uid,
        forceTokenRefresh: Boolean = false
    ): UserRole {
        val current = auth.currentUser ?: return UserRole.USER
        if (userId != null && current.uid != userId) return UserRole.USER

        val tokenResult = try {
            current.getIdToken(forceTokenRefresh).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Auth", "Server token verification failed: ${e.message}")
            return UserRole.USER
        }

        val verifiedClaim = tokenResult.claims["email_verified"] as? Boolean ?: current.isEmailVerified
        val tokenEmail = (tokenResult.claims["email"] as? String) ?: current.email
        if (verifiedClaim && tokenEmail.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
            return UserRole.ADMIN
        }

        val isServerAdminDoc = try {
            db.collection("admins").document(current.uid).get(Source.SERVER).await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${current.uid}")
            false
        }
        return if (isServerAdminDoc) UserRole.ADMIN else UserRole.USER
    }

    suspend fun establishVerifiedSession(
        sessionManager: AdminSessionManager,
        forceTokenRefresh: Boolean = false
    ): UserRole {
        val current = auth.currentUser
        if (current == null) {
            sessionManager.revokeSession("No authenticated Firebase account")
            return UserRole.USER
        }

        val role = verifyServerUserRole(current.uid, forceTokenRefresh)
        if (role != UserRole.ADMIN) {
            sessionManager.revokeSession("Account ${current.email.orEmpty()} does not hold ADMIN role")
            return UserRole.USER
        }

        val tokenResult = runCatching { current.getIdToken(false).await() }.getOrNull()
        val idToken = tokenResult?.token
        if (idToken.isNullOrBlank()) {
            sessionManager.revokeSession("Missing verified server ID token")
            return UserRole.USER
        }

        val expiryMillis = tokenResult.expirationTimestamp.takeIf { it > 0L }?.let { ts ->
            if (ts < 10_000_000_000L) ts * 1000L else ts
        }
        sessionManager.issueVerifiedSession(
            uid = current.uid,
            email = current.email.orEmpty().ifBlank { BOOTSTRAPPED_ADMIN_EMAIL },
            idToken = idToken,
            tokenExpiryMillis = expiryMillis
        )
        return UserRole.ADMIN
    }

    suspend fun isUserAdmin(userId: String): Boolean =
        verifyServerUserRole(userId = userId, forceTokenRefresh = false) == UserRole.ADMIN

    suspend fun updatePreferredLanguage(userId: String, language: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = auth.currentUser?.uid ?: error("Not signed in")
            check(uid == userId) { "Cross-user write rejected" }
            db.collection("users").document(userId)
                .update(
                    mapOf(
                        "preferredLanguage" to language,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "sovannloch@gmail.com"
    }
}
