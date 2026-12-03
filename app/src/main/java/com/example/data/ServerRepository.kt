package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Announcement
import com.example.model.ConnectionSession
import com.example.model.PublishedSubscription
import com.example.model.ServerFolder
import com.example.model.UserSubscription
import com.example.model.VpnServerConfig
import com.example.model.VpnTelemetry
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ServerRepository(
    private val db: FirebaseFirestore,
    private val dbHelper: DatabaseHelper,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        dbHelper = DatabaseHelper.getInstance(context.applicationContext)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    private fun isCloudSessionFor(userId: String): Boolean =
        userId != GUEST_USER_ID && auth.currentUser?.uid == userId

    suspend fun ensureLocalDefaultFolders() {
        if (dbHelper.localFolderDao().countFolders() == 0) {
            dbHelper.localFolderDao().upsertAll(
                listOf(
                    LocalFolderEntity("metfone", "Metfone", "Metfone", 1L, true),
                    LocalFolderEntity("cellcard", "Cellcard", "Cellcard", 2L, true),
                    LocalFolderEntity("other", "Other", "Other", 3L, true)
                )
            )
        }
    }

    fun observeLocalFolders(): Flow<List<ServerFolder>> = flow {
        ensureLocalDefaultFolders()
        emitAll(
            dbHelper.localFolderDao().observeEnabledFolders()
                .map { list -> list.map { it.toDomain() } }
        )
    }

    fun observeLocalSystemServers(): Flow<List<VpnServerConfig>> =
        dbHelper.cachedServerDao().observeEnabledSystemServers()
            .map { list -> list.map { it.toDomain() } }

    fun observeLocalGuestConfigs(userId: String): Flow<List<VpnServerConfig>> =
        dbHelper.cachedServerDao().observeUserLocalConfigs(userId)
            .map { list -> list.map { it.toDomain() } }

    fun observeLocalSubscriptions(userId: String): Flow<List<UserSubscription>> =
        dbHelper.localSubscriptionDao().observeUserSubscriptions(userId)
            .map { list -> list.map { it.toDomain() } }

    fun observeLocalHistory(userId: String): Flow<List<ConnectionSession>> =
        dbHelper.localHistoryDao().observeHistory(userId)
            .map { list -> list.map { it.toDomain() } }

    fun observePublishedFolders(): Flow<List<ServerFolder>> = flow {
        val path = "server_folders"
        emitAll(
            db.collection(path)
                .whereEqualTo("enabled", true)
                .snapshots()
                .map { snap ->
                    val list = snap.toObjects(ServerFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                    if (!snap.metadata.isFromCache || list.isNotEmpty()) {
                        runCatching { dbHelper.localFolderDao().replaceAll(list.map { it.toEntity() }) }
                    }
                    list
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observePublishedServers(): Flow<List<VpnServerConfig>> = flow {
        val path = "servers"
        emitAll(
            db.collection(path)
                .whereEqualTo("enabled", true)
                .snapshots()
                .map { snap ->
                    val items = snap.toObjects(VpnServerConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { it.copy(sourceType = "PUBLISHED") }
                        .sortedBy { it.sortOrder }
                    if (!snap.metadata.isFromCache || items.isNotEmpty()) {
                        runCatching {
                            dbHelper.cachedServerDao().replacePublishedServers(
                                items.map { it.toCachedEntity(SYSTEM_OWNER_ID) }
                            )
                        }
                    }
                    items
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observePublishedSubscriptions(): Flow<List<PublishedSubscription>> = flow {
        val path = "subscriptions"
        emitAll(
            db.collection(path)
                .whereEqualTo("enabled", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublishedSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeLocalAnnouncements(): Flow<List<Announcement>> =
        dbHelper.localAnnouncementDao().observePublishedAnnouncements()
            .map { list -> list.map { it.toDomain() } }

    fun observePublishedAnnouncements(): Flow<List<Announcement>> = flow {
        val path = "announcements"
        emitAll(
            db.collection(path)
                .whereEqualTo("enabled", true)
                .snapshots()
                .map { snap ->
                    val items = snap.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                    if (!snap.metadata.isFromCache || items.isNotEmpty()) {
                        runCatching {
                            dbHelper.localAnnouncementDao().replaceAll(items.map { it.toEntity() })
                        }
                    }
                    items
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun registerDevicePresence(
        deviceId: String,
        appVersion: String,
        language: String
    ): Result<Unit> {
        val cleanId = deviceId.takeIf { it.matches(ID_REGEX) } ?: return Result.failure(
            IllegalArgumentException("Invalid device ID")
        )
        val cleanLang = if (language == "km") "km" else "en"
        val cleanVer = appVersion.ifBlank { "1.0" }.take(20)
        val path = "app_clients/$cleanId"
        return try {
            val ref = db.collection("app_clients").document(cleanId)
            val exists = ref.get().await().exists()
            if (!exists) {
                ref.set(
                    mapOf(
                        "deviceId" to cleanId,
                        "appVersion" to cleanVer,
                        "language" to cleanLang,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "lastActiveAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "appVersion" to cleanVer,
                        "language" to cleanLang,
                        "lastActiveAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAppUserCount(): Flow<Int> = flow {
        val path = "app_clients"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap -> snap.size().coerceAtLeast(1) }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    handleFirestoreError(root, OperationType.LIST, path)
                    emit(1)
                }
        )
    }

    fun observeUserLocalConfigs(userId: String): Flow<List<VpnServerConfig>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$userId/local_configs"
        emitAll(
            db.collection("users").document(userId).collection("local_configs")
                .snapshots()
                .map { snap ->
                    val items = snap.toObjects(VpnServerConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    runCatching {
                        dbHelper.cachedServerDao().upsertAll(items.map { it.toCachedEntity(uid) })
                    }
                    items
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == uid) handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeUserSubscriptions(userId: String): Flow<List<UserSubscription>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$userId/subscriptions"
        emitAll(
            db.collection("users").document(userId).collection("subscriptions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == uid) handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeConnectionHistory(userId: String): Flow<List<ConnectionSession>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$userId/connection_history"
        emitAll(
            db.collection("users").document(userId).collection("connection_history")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ConnectionSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == uid) handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveUserConfig(userId: String, config: VpnServerConfig): Result<Unit> {
        val docId = config.id.takeIf { it.isNotBlank() && it.matches(ID_REGEX) }
            ?: "cfg_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        if (!isCloudSessionFor(userId)) {
            return try {
                val safeConfig = config.copy(
                    id = docId,
                    userId = userId,
                    sourceType = if (config.sourceType == "PUBLISHED") "MANUAL" else config.sourceType
                )
                dbHelper.cachedServerDao().upsertAll(listOf(safeConfig.toCachedEntity(userId)))
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val path = "users/$userId/local_configs/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user write rejected" }
            val docRef = db.collection("users").document(userId)
                .collection("local_configs").document(docId)
            val exists = docRef.get().await().exists()
            if (!exists) {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to config.name.take(80),
                    "folderId" to config.folderId.ifBlank { "other" }.take(128),
                    "carrierGroup" to config.carrierGroup.ifBlank { "Other" }.take(40),
                    "countryCode" to config.countryCode.ifBlank { "SG" }.take(8),
                    "host" to config.host.take(255),
                    "port" to config.port.coerceIn(1L, 65535L),
                    "protocol" to config.protocolEnum.name,
                    "transport" to config.transportEnum.name,
                    "security" to config.securityEnum.name,
                    "uuid" to config.uuid.take(128),
                    "alterId" to config.alterId.coerceIn(0L, 64L),
                    "wsPath" to config.wsPath?.take(200),
                    "wsHost" to config.wsHost?.take(255),
                    "sni" to config.sni?.take(255),
                    "publicKey" to config.publicKey?.take(128),
                    "shortId" to config.shortId?.take(32),
                    "flow" to config.flow?.take(64),
                    "method" to config.method?.take(64),
                    "headerType" to config.headerType?.take(32),
                    "favorite" to config.favorite,
                    "sourceType" to (if (config.sourceType == "PUBLISHED") "MANUAL" else config.sourceType),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "name" to config.name.take(80),
                    "folderId" to config.folderId.ifBlank { "other" }.take(128),
                    "carrierGroup" to config.carrierGroup.ifBlank { "Other" }.take(40),
                    "countryCode" to config.countryCode.ifBlank { "SG" }.take(8),
                    "host" to config.host.take(255),
                    "port" to config.port.coerceIn(1L, 65535L),
                    "protocol" to config.protocolEnum.name,
                    "transport" to config.transportEnum.name,
                    "security" to config.securityEnum.name,
                    "uuid" to config.uuid.take(128),
                    "alterId" to config.alterId.coerceIn(0L, 64L),
                    "favorite" to config.favorite,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                config.wsPath?.let { updatePayload["wsPath"] = it.take(200) }
                config.wsHost?.let { updatePayload["wsHost"] = it.take(255) }
                config.sni?.let { updatePayload["sni"] = it.take(255) }
                config.publicKey?.let { updatePayload["publicKey"] = it.take(128) }
                config.shortId?.let { updatePayload["shortId"] = it.take(32) }
                config.flow?.let { updatePayload["flow"] = it.take(64) }
                config.method?.let { updatePayload["method"] = it.take(64) }
                config.headerType?.let { updatePayload["headerType"] = it.take(32) }
                docRef.update(updatePayload).await()
            }
            dbHelper.cachedServerDao().upsertAll(listOf(config.copy(id = docId, userId = uid).toCachedEntity(uid)))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleUserConfigFavorite(userId: String, config: VpnServerConfig): Result<Unit> {
        if (!isCloudSessionFor(userId)) {
            return try {
                dbHelper.cachedServerDao().setFavorite(config.id, !config.favorite)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val path = "users/$userId/local_configs/${config.id}"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user write rejected" }
            db.collection("users").document(userId)
                .collection("local_configs").document(config.id)
                .update(
                    mapOf(
                        "favorite" to !config.favorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            dbHelper.cachedServerDao().setFavorite(config.id, !config.favorite)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUserConfig(userId: String, configId: String): Result<Unit> {
        if (!isCloudSessionFor(userId)) {
            return try {
                dbHelper.cachedServerDao().deleteById(configId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val path = "users/$userId/local_configs/$configId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user delete rejected" }
            db.collection("users").document(userId)
                .collection("local_configs").document(configId)
                .delete().await()
            dbHelper.cachedServerDao().deleteById(configId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordConnectionSession(userId: String, telemetry: VpnTelemetry): Result<Unit> {
        val server = telemetry.activeServer ?: return Result.success(Unit)
        val docId = "sess_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val statusStr = when (telemetry.state.name) {
            "CONNECTED" -> "CONNECTED"
            "ERROR" -> "ERROR"
            else -> "DISCONNECTED"
        }

        if (!isCloudSessionFor(userId)) {
            return try {
                dbHelper.localHistoryDao().insert(
                    LocalHistoryEntity(
                        id = docId,
                        userId = userId,
                        serverId = server.id.ifBlank { "unknown" }.take(128),
                        serverName = server.name.ifBlank { server.host }.take(80),
                        protocol = server.protocol.take(32),
                        status = statusStr,
                        durationSeconds = telemetry.durationSeconds.coerceIn(0L, 31536000L),
                        rxBytes = telemetry.totalRxBytes.coerceAtLeast(0L),
                        txBytes = telemetry.totalTxBytes.coerceAtLeast(0L),
                        latencyMs = (telemetry.latencyMs?.toLong() ?: -1L).coerceIn(-1L, 60000L),
                        errorMessage = telemetry.errorMessage?.take(300),
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        val path = "users/$userId/connection_history/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cross-user write rejected" }
            val payload = mapOf(
                "userId" to uid,
                "serverId" to server.id.ifBlank { "unknown" }.take(128),
                "serverName" to server.name.ifBlank { server.host }.take(80),
                "protocol" to server.protocol.take(32),
                "status" to statusStr,
                "durationSeconds" to telemetry.durationSeconds.coerceIn(0L, 31536000L),
                "rxBytes" to telemetry.totalRxBytes.coerceAtLeast(0L),
                "txBytes" to telemetry.totalTxBytes.coerceAtLeast(0L),
                "latencyMs" to (telemetry.latencyMs?.toLong() ?: -1L).coerceIn(-1L, 60000L),
                "errorMessage" to telemetry.errorMessage?.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("users").document(userId)
                .collection("connection_history").document(docId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val GUEST_USER_ID = "guest_local"
        const val SYSTEM_OWNER_ID = "SYSTEM"
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
