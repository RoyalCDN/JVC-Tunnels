package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Announcement
import com.example.model.PublishedSubscription
import com.example.model.ServerFolder
import com.example.model.UserProfile
import com.example.model.VpnServerConfig
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AdminRepository(
    private val db: FirebaseFirestore,
    private val dbHelper: DatabaseHelper,
    private val auth: FirebaseAuth = Firebase.auth,
    private val sessionManager: AdminSessionManager? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        dbHelper = DatabaseHelper.getInstance(context.applicationContext),
        sessionManager = AdminSessionManager.getInstance(context.applicationContext)
    )

    fun isCloudAdminActive(): Boolean {
        val user = auth.currentUser ?: return false
        val isBootstrapped = user.isEmailVerified &&
            user.email.equals(AuthRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
        val hasValidSession = sessionManager?.isSessionValid(user.uid, user.email) ?: true
        if (sessionManager != null) {
            return hasValidSession && (isBootstrapped || sessionManager.currentRole() == UserRole.ADMIN)
        }
        return isBootstrapped
    }

    fun cloudAdminActiveFlow(): Flow<Boolean> = callbackFlow {
        val emitCurrent = {
            trySend(isCloudAdminActive())
        }
        emitCurrent()
        val listener = FirebaseAuth.AuthStateListener { emitCurrent() }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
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

    private suspend fun isServerVerifiedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (sessionManager != null && !sessionManager.isSessionValid(user.uid, user.email)) {
            return false
        }
        if (user.isEmailVerified && user.email.equals(AuthRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
            return true
        }
        return runCatching {
            db.collection("admins").document(user.uid).get(Source.SERVER).await().exists()
        }.getOrDefault(false)
    }

    suspend fun requireAuthorizedAdmin(): Result<String> {
        val user = auth.currentUser ?: run {
            sessionManager?.revokeSession("Unauthenticated admin operation rejected")
            return Result.failure(AdminForbiddenException(403, "HTTP 403 Forbidden: Administrator sign-in required"))
        }
        if (sessionManager != null && !sessionManager.isSessionValid(user.uid, user.email)) {
            return Result.failure(AdminForbiddenException(403, "HTTP 403 Forbidden: Admin session missing or expired"))
        }
        if (!isServerVerifiedAdmin()) {
            sessionManager?.revokeSession("Non-admin access denied")
            return Result.failure(AdminForbiddenException(403, "HTTP 403 Forbidden: Administrator role required"))
        }
        return Result.success(user.uid)
    }

    fun observeAllFolders(): Flow<List<ServerFolder>> = flow {
        requireAuthorizedAdmin().getOrElse { throw it }
        ensureDefaultFoldersExist()
        val uid = auth.currentUser?.uid
        val path = "server_folders"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    val items = snap.toObjects(ServerFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                    if (!snap.metadata.isFromCache || items.isNotEmpty()) {
                        runCatching { dbHelper.localFolderDao().replaceAll(items.map { it.toEntity() }) }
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

    fun observeAllServers(): Flow<List<VpnServerConfig>> = flow {
        requireAuthorizedAdmin().getOrElse { throw it }
        val uid = auth.currentUser?.uid
        val path = "servers"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    val items = snap.toObjects(VpnServerConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { it.copy(sourceType = "PUBLISHED") }
                        .sortedBy { it.sortOrder }
                    if (!snap.metadata.isFromCache || items.isNotEmpty()) {
                        runCatching {
                            dbHelper.cachedServerDao().replacePublishedServers(
                                items.map { it.toCachedEntity(ServerRepository.SYSTEM_OWNER_ID) }
                            )
                        }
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

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        requireAuthorizedAdmin().getOrElse { throw it }
        val uid = auth.currentUser?.uid
        val path = "users"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == uid) handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeAllSubscriptions(): Flow<List<PublishedSubscription>> = flow {
        requireAuthorizedAdmin().getOrElse { throw it }
        val uid = auth.currentUser?.uid
        val path = "subscriptions"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublishedSubscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == uid) handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeAllAnnouncements(): Flow<List<Announcement>> = flow {
        requireAuthorizedAdmin().getOrElse { throw it }
        val uid = auth.currentUser?.uid
        val path = "announcements"
        emitAll(
            db.collection(path)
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
                    if (auth.currentUser?.uid == uid) handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveFolder(folder: ServerFolder): Result<String> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val docId = folder.id.takeIf { it.isNotBlank() && it.matches(ID_REGEX) }
            ?: folder.carrierTag.lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").take(40)
                .ifEmpty { "fld_${UUID.randomUUID().toString().replace("-", "").take(10)}" }
        val normalized = folder.copy(id = docId)

        val path = "server_folders/$docId"
        return try {
            val ref = db.collection("server_folders").document(docId)
            val exists = ref.get().await().exists()
            if (!exists) {
                ref.set(
                    mapOf(
                        "name" to folder.name.take(60),
                        "carrierTag" to folder.carrierTag.take(32),
                        "sortOrder" to folder.sortOrder.coerceIn(0L, 10000L),
                        "enabled" to folder.enabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to folder.name.take(60),
                        "carrierTag" to folder.carrierTag.take(32),
                        "sortOrder" to folder.sortOrder.coerceIn(0L, 10000L),
                        "enabled" to folder.enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            dbHelper.localFolderDao().upsertAll(listOf(normalized.toEntity()))
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureDefaultFoldersExist(): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        return try {
            val defaults = listOf(
                ServerFolder(id = "metfone", name = "Metfone", carrierTag = "Metfone", sortOrder = 1L, enabled = true),
                ServerFolder(id = "cellcard", name = "Cellcard", carrierTag = "Cellcard", sortOrder = 2L, enabled = true),
                ServerFolder(id = "other", name = "Other", carrierTag = "Other", sortOrder = 3L, enabled = true)
            )
            if (dbHelper.localFolderDao().countFolders() == 0) {
                dbHelper.localFolderDao().upsertAll(defaults.map { it.toEntity() })
            }
            defaults.forEach { folder ->
                val ref = db.collection("server_folders").document(folder.id)
                if (!ref.get().await().exists()) {
                    saveFolder(folder)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "server_folders")
            Result.failure(e)
        }
    }

    suspend fun saveServer(server: VpnServerConfig): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val docId = server.id.takeIf { it.isNotBlank() && it.matches(ID_REGEX) }
            ?: "srv_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val folderId = server.folderId.ifBlank { "other" }.take(128)
        val systemServer = server.copy(
            id = docId,
            userId = ServerRepository.SYSTEM_OWNER_ID,
            folderId = folderId,
            sourceType = "PUBLISHED"
        )

        val path = "servers/$docId"
        return try {
            val folderRef = db.collection("server_folders").document(folderId)
            if (!folderRef.get().await().exists()) {
                saveFolder(
                    ServerFolder(
                        id = folderId,
                        name = server.carrierGroup.ifBlank { "Other" },
                        carrierTag = server.carrierGroup.ifBlank { "Other" },
                        sortOrder = 10L,
                        enabled = true
                    )
                ).getOrThrow()
            }

            val ref = db.collection("servers").document(docId)
            val exists = ref.get().await().exists()
            if (!exists) {
                val payload = mapOf(
                    "name" to server.name.take(80),
                    "folderId" to folderId,
                    "carrierGroup" to server.carrierGroup.ifBlank { "Other" }.take(40),
                    "countryCode" to server.countryCode.ifBlank { "SG" }.take(8),
                    "host" to server.host.take(255),
                    "port" to server.port.coerceIn(1L, 65535L),
                    "protocol" to server.protocolEnum.name,
                    "transport" to server.transportEnum.name,
                    "security" to server.securityEnum.name,
                    "uuid" to server.uuid.take(128),
                    "alterId" to server.alterId.coerceIn(0L, 64L),
                    "wsPath" to server.wsPath?.take(200),
                    "wsHost" to server.wsHost?.take(255),
                    "sni" to server.sni?.take(255),
                    "publicKey" to server.publicKey?.take(128),
                    "shortId" to server.shortId?.take(32),
                    "flow" to server.flow?.take(64),
                    "method" to server.method?.take(64),
                    "headerType" to server.headerType?.take(32),
                    "tier" to if (server.tier == "premium") "premium" else "free",
                    "enabled" to server.enabled,
                    "sortOrder" to server.sortOrder.coerceIn(0L, 10000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "name" to server.name.take(80),
                    "folderId" to folderId,
                    "carrierGroup" to server.carrierGroup.ifBlank { "Other" }.take(40),
                    "countryCode" to server.countryCode.ifBlank { "SG" }.take(8),
                    "host" to server.host.take(255),
                    "port" to server.port.coerceIn(1L, 65535L),
                    "protocol" to server.protocolEnum.name,
                    "transport" to server.transportEnum.name,
                    "security" to server.securityEnum.name,
                    "uuid" to server.uuid.take(128),
                    "alterId" to server.alterId.coerceIn(0L, 64L),
                    "tier" to if (server.tier == "premium") "premium" else "free",
                    "enabled" to server.enabled,
                    "sortOrder" to server.sortOrder.coerceIn(0L, 10000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                server.wsPath?.let { payload["wsPath"] = it.take(200) }
                server.wsHost?.let { payload["wsHost"] = it.take(255) }
                server.sni?.let { payload["sni"] = it.take(255) }
                server.publicKey?.let { payload["publicKey"] = it.take(128) }
                server.shortId?.let { payload["shortId"] = it.take(32) }
                server.flow?.let { payload["flow"] = it.take(64) }
                server.method?.let { payload["method"] = it.take(64) }
                server.headerType?.let { payload["headerType"] = it.take(32) }
                ref.update(payload).await()
            }
            dbHelper.cachedServerDao().upsertAll(listOf(systemServer.toCachedEntity(ServerRepository.SYSTEM_OWNER_ID)))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importSystemServers(
        servers: List<VpnServerConfig>,
        folderId: String,
        carrierGroup: String,
        tier: String
    ): Result<Int> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        var count = 0
        for ((index, cfg) in servers.withIndex()) {
            val res = saveServer(
                cfg.copy(
                    id = "srv_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    folderId = folderId,
                    carrierGroup = carrierGroup,
                    tier = tier,
                    enabled = true,
                    sortOrder = (index + 1).toLong(),
                    sourceType = "PUBLISHED"
                )
            )
            if (res.isSuccess) count++
        }
        return if (count > 0) Result.success(count)
        else Result.failure(IllegalStateException("Failed to import system servers"))
    }

    suspend fun syncLocalSystemToCloud(): Result<Int> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        return try {
            ensureDefaultFoldersExist()
            val localFolders = dbHelper.localFolderDao().observeAllFolders().first().map { it.toDomain() }
            localFolders.forEach { folder -> saveFolder(folder) }
            val localServers = dbHelper.cachedServerDao().observeAllSystemServers().first().map { it.toDomain() }
            var synced = 0
            localServers.forEach { srv ->
                if (saveServer(srv).isSuccess) synced++
            }
            val localAnnouncements = dbHelper.localAnnouncementDao().observeAllAnnouncements().first().map { it.toDomain() }
            localAnnouncements.forEach { ann ->
                saveAnnouncement(ann)
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleServerEnabled(serverId: String, enabled: Boolean): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val path = "servers/$serverId"
        return try {
            db.collection("servers").document(serverId)
                .update(mapOf("enabled" to enabled, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            dbHelper.cachedServerDao().setEnabled(serverId, enabled)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteServer(serverId: String): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val path = "servers/$serverId"
        return try {
            db.collection("servers").document(serverId).delete().await()
            dbHelper.cachedServerDao().deleteById(serverId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun savePublishedSubscription(sub: PublishedSubscription): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val docId = sub.id.takeIf { it.isNotBlank() && it.matches(ID_REGEX) }
            ?: "psub_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "subscriptions/$docId"
        return try {
            val ref = db.collection("subscriptions").document(docId)
            val exists = ref.get().await().exists()
            if (!exists) {
                ref.set(
                    mapOf(
                        "name" to sub.name.take(80),
                        "url" to sub.url.take(512),
                        "folderId" to sub.folderId.ifBlank { "other" }.take(128),
                        "enabled" to sub.enabled,
                        "autoUpdateHours" to sub.autoUpdateHours.coerceIn(1L, 720L),
                        "serverCount" to sub.serverCount.coerceIn(0L, 5000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to sub.name.take(80),
                        "url" to sub.url.take(512),
                        "folderId" to sub.folderId.ifBlank { "other" }.take(128),
                        "enabled" to sub.enabled,
                        "autoUpdateHours" to sub.autoUpdateHours.coerceIn(1L, 720L),
                        "serverCount" to sub.serverCount.coerceIn(0L, 5000L),
                        "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun deletePublishedSubscription(subId: String): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val path = "subscriptions/$subId"
        return try {
            db.collection("subscriptions").document(subId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserAccess(
        targetUserId: String,
        planTier: String,
        accountStatus: String,
        expiresAt: Timestamp?
    ): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val path = "users/$targetUserId"
        return try {
            val payload = mutableMapOf<String, Any>(
                "planTier" to if (planTier == "premium") "premium" else "free",
                "accountStatus" to if (accountStatus == "suspended") "suspended" else "active",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (expiresAt != null) {
                payload["expiresAt"] = expiresAt
            }
            db.collection("users").document(targetUserId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAnnouncement(announcement: Announcement): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val docId = announcement.id.takeIf { it.isNotBlank() && it.matches(ID_REGEX) }
            ?: "ann_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val priority = if (announcement.priority in listOf("info", "warning", "urgent")) {
            announcement.priority
        } else {
            "info"
        }
        val cleanTitle = announcement.title.trim().take(100)
        val cleanMessage = announcement.message.trim().take(1000)
        if (cleanTitle.isEmpty() || cleanMessage.isEmpty()) {
            return Result.failure(IllegalArgumentException("Title and message are required"))
        }

        val normalized = announcement.copy(
            id = docId,
            title = cleanTitle,
            message = cleanMessage,
            priority = priority
        )

        val path = "announcements/$docId"
        return try {
            val ref = db.collection("announcements").document(docId)
            val exists = ref.get().await().exists()
            if (!exists) {
                ref.set(
                    mapOf(
                        "title" to cleanTitle,
                        "message" to cleanMessage,
                        "priority" to priority,
                        "enabled" to announcement.enabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "title" to cleanTitle,
                        "message" to cleanMessage,
                        "priority" to priority,
                        "enabled" to announcement.enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            dbHelper.localAnnouncementDao().upsertAll(listOf(normalized.toEntity()))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAnnouncementEnabled(announcementId: String, enabled: Boolean): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val path = "announcements/$announcementId"
        return try {
            db.collection("announcements").document(announcementId)
                .update(mapOf("enabled" to enabled, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            dbHelper.localAnnouncementDao().setEnabled(announcementId, enabled)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAnnouncement(announcementId: String): Result<Unit> {
        requireAuthorizedAdmin().getOrElse { return Result.failure(it) }
        val path = "announcements/$announcementId"
        return try {
            db.collection("announcements").document(announcementId).delete().await()
            dbHelper.localAnnouncementDao().deleteById(announcementId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
