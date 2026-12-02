package com.example.data

import android.content.Context
import com.example.R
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
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireAdminSession() {
        check(auth.currentUser != null) { "Admin must be signed in" }
    }

    fun observeAllFolders(): Flow<List<ServerFolder>> = flow {
        requireAdminSession()
        val uid = auth.currentUser?.uid
        val path = "server_folders"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ServerFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == uid) handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeAllServers(): Flow<List<VpnServerConfig>> = flow {
        requireAdminSession()
        val uid = auth.currentUser?.uid
        val path = "servers"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VpnServerConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { it.copy(sourceType = "PUBLISHED") }
                        .sortedBy { it.sortOrder }
                }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    if (auth.currentUser?.uid == uid) handleFirestoreError(root, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        requireAdminSession()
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
        requireAdminSession()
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

    suspend fun saveFolder(folder: ServerFolder): Result<String> {
        val docId = folder.id.takeIf { it.isNotBlank() && it.matches(ID_REGEX) }
            ?: folder.carrierTag.lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").take(40)
                .ifEmpty { "fld_${UUID.randomUUID().toString().replace("-", "").take(10)}" }
        val path = "server_folders/$docId"
        return try {
            requireAdminSession()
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
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureDefaultFoldersExist(): Result<Unit> {
        return try {
            requireAdminSession()
            val defaults = listOf(
                ServerFolder(id = "metfone", name = "Metfone", carrierTag = "Metfone", sortOrder = 1L, enabled = true),
                ServerFolder(id = "cellcard", name = "Cellcard", carrierTag = "Cellcard", sortOrder = 2L, enabled = true),
                ServerFolder(id = "other", name = "Other", carrierTag = "Other", sortOrder = 3L, enabled = true)
            )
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
        val docId = server.id.takeIf { it.isNotBlank() && it.matches(ID_REGEX) }
            ?: "srv_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "servers/$docId"
        return try {
            requireAdminSession()
            val folderId = server.folderId.ifBlank { "other" }.take(128)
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
                    "uuid" to server.uuid.take(64),
                    "alterId" to server.alterId.coerceIn(0L, 64L),
                    "wsPath" to server.wsPath?.take(200),
                    "wsHost" to server.wsHost?.take(255),
                    "sni" to server.sni?.take(255),
                    "publicKey" to server.publicKey?.take(128),
                    "shortId" to server.shortId?.take(32),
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
                    "uuid" to server.uuid.take(64),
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
                ref.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleServerEnabled(serverId: String, enabled: Boolean): Result<Unit> {
        val path = "servers/$serverId"
        return try {
            requireAdminSession()
            db.collection("servers").document(serverId)
                .update(mapOf("enabled" to enabled, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteServer(serverId: String): Result<Unit> {
        val path = "servers/$serverId"
        return try {
            requireAdminSession()
            db.collection("servers").document(serverId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun savePublishedSubscription(sub: PublishedSubscription): Result<Unit> {
        val docId = sub.id.takeIf { it.isNotBlank() && it.matches(ID_REGEX) }
            ?: "psub_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "subscriptions/$docId"
        return try {
            requireAdminSession()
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
        val path = "subscriptions/$subId"
        return try {
            requireAdminSession()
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
        val path = "users/$targetUserId"
        return try {
            requireAdminSession()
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

    companion object {
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
