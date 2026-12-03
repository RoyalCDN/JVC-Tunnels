package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ConfigSourceType
import com.example.model.UserSubscription
import com.example.model.VpnServerConfig
import com.example.vpn.ConfigurationParser
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit

class SubscriptionManager(
    private val db: FirebaseFirestore,
    private val serverRepository: ServerRepository,
    private val dbHelper: DatabaseHelper,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, serverRepository: ServerRepository) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        serverRepository = serverRepository,
        dbHelper = DatabaseHelper.getInstance(context.applicationContext)
    )

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun isCloudSessionFor(userId: String): Boolean =
        userId != ServerRepository.GUEST_USER_ID && auth.currentUser?.uid == userId

    data class SubscriptionFetchResult(
        val configs: List<VpnServerConfig>,
        val expiresAtMillis: Long? = null,
        val usedBytes: Long? = null,
        val totalBytes: Long? = null
    )

    suspend fun fetchAndParseSubscription(
        url: String,
        carrierGroup: String = "Other"
    ): Result<List<VpnServerConfig>> =
        fetchSubscriptionDetails(url, carrierGroup).map { it.configs }

    suspend fun fetchSubscriptionDetails(
        url: String,
        carrierGroup: String = "Other"
    ): Result<SubscriptionFetchResult> = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = url.trim()
            require(cleanUrl.startsWith("https://", ignoreCase = true) || cleanUrl.startsWith("http://", ignoreCase = true)) {
                "Subscription URL must start with https:// or http://"
            }
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "JVC-Tunnel-Android/2.0 (v2box)")
                .build()
            var userInfoHeader: String? = null
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code} while fetching subscription"))
                }
                userInfoHeader = resp.header("Subscription-Userinfo")
                    ?: resp.header("subscription-userinfo")
                resp.body?.string().orEmpty()
            }
            val configs = ConfigurationParser.parseBatch(
                rawContent = body,
                sourceType = ConfigSourceType.SUBSCRIPTION,
                defaultCarrierGroup = carrierGroup,
                defaultFolderId = carrierGroup.lowercase().replace(" ", "_")
            )
            if (configs.isEmpty()) {
                Result.failure(IllegalStateException("No valid server nodes found in subscription"))
            } else {
                val (expiresAt, used, total) = parseUserInfoHeader(userInfoHeader)
                Result.success(
                    SubscriptionFetchResult(
                        configs = configs,
                        expiresAtMillis = expiresAt,
                        usedBytes = used,
                        totalBytes = total
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseUserInfoHeader(raw: String?): Triple<Long?, Long?, Long?> {
        if (raw.isNullOrBlank()) return Triple(null, null, null)
        val pairs = raw.split(';', ',').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null
            else part.substring(0, idx).trim().lowercase() to part.substring(idx + 1).trim().toLongOrNull()
        }.toMap()
        val upload = pairs["upload"] ?: 0L
        val download = pairs["download"] ?: 0L
        val used = if (pairs.containsKey("upload") || pairs.containsKey("download")) (upload + download).coerceAtLeast(0L) else null
        val total = pairs["total"]?.takeIf { it > 0L }
        val expireSec = pairs["expire"]?.takeIf { it > 0L }
        val expireMillis = expireSec?.let { if (it < 10_000_000_000L) it * 1000L else it }
        return Triple(expireMillis, used, total)
    }

    suspend fun addAndSyncSubscription(
        userId: String,
        name: String,
        url: String,
        carrierGroup: String,
        autoUpdate: Boolean,
        autoUpdateHours: Long
    ): Result<Int> {
        val subId = "sub_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$userId/subscriptions/$subId"
        return try {
            val details = fetchSubscriptionDetails(url, carrierGroup).getOrElse { return Result.failure(it) }
            val parsed = details.configs

            parsed.forEachIndexed { index, cfg ->
                val deterministicId = "${subId}_n$index"
                serverRepository.saveUserConfig(
                    userId = userId,
                    config = cfg.copy(
                        id = deterministicId,
                        folderId = carrierGroup.lowercase().replace(" ", "_"),
                        carrierGroup = carrierGroup,
                        sourceType = ConfigSourceType.SUBSCRIPTION.name
                    )
                )
            }

            if (isCloudSessionFor(userId)) {
                val uid = auth.currentUser?.uid ?: error("Not signed in")
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "name" to name.trim().take(80),
                    "url" to url.trim().take(512),
                    "carrierGroup" to carrierGroup.trim().ifEmpty { "Other" }.take(40),
                    "autoUpdate" to autoUpdate,
                    "autoUpdateHours" to autoUpdateHours.coerceIn(1L, 720L),
                    "serverCount" to parsed.size.toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                details.expiresAtMillis?.let { payload["expiresAtMillis"] = it }
                details.usedBytes?.let { payload["usedBytes"] = it }
                details.totalBytes?.let { payload["totalBytes"] = it }
                db.collection("users").document(userId).collection("subscriptions").document(subId)
                    .set(payload).await()
            } else {
                dbHelper.localSubscriptionDao().upsert(
                    LocalSubscriptionEntity(
                        id = subId,
                        userId = userId,
                        name = name.trim().take(80),
                        url = url.trim().take(512),
                        carrierGroup = carrierGroup.trim().ifEmpty { "Other" }.take(40),
                        autoUpdate = autoUpdate,
                        autoUpdateHours = autoUpdateHours.coerceIn(1L, 720L),
                        serverCount = parsed.size.toLong(),
                        updatedAtMillis = System.currentTimeMillis(),
                        expiresAtMillis = details.expiresAtMillis,
                        usedBytes = details.usedBytes,
                        totalBytes = details.totalBytes
                    )
                )
            }
            Result.success(parsed.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isCloudSessionFor(userId)) handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSubscription(userId: String, subscription: UserSubscription): Result<Int> {
        val path = "users/$userId/subscriptions/${subscription.id}"
        return try {
            val details = fetchSubscriptionDetails(subscription.url, subscription.carrierGroup)
                .getOrElse { return Result.failure(it) }
            val parsed = details.configs

            // Remove stale nodes from previous sync before inserting updated ones
            dbHelper.cachedServerDao().deleteByIdPrefix("${subscription.id}_n")

            parsed.forEachIndexed { index, cfg ->
                val deterministicId = "${subscription.id}_n$index"
                serverRepository.saveUserConfig(
                    userId = userId,
                    config = cfg.copy(
                        id = deterministicId,
                        folderId = subscription.carrierGroup.lowercase().replace(" ", "_"),
                        carrierGroup = subscription.carrierGroup,
                        sourceType = ConfigSourceType.SUBSCRIPTION.name
                    )
                )
            }

            if (isCloudSessionFor(userId)) {
                val payload = mutableMapOf<String, Any>(
                    "name" to subscription.name.take(80),
                    "url" to subscription.url.take(512),
                    "carrierGroup" to subscription.carrierGroup.take(40),
                    "autoUpdate" to subscription.autoUpdate,
                    "autoUpdateHours" to subscription.autoUpdateHours.coerceIn(1L, 720L),
                    "serverCount" to parsed.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                details.expiresAtMillis?.let { payload["expiresAtMillis"] = it }
                details.usedBytes?.let { payload["usedBytes"] = it }
                details.totalBytes?.let { payload["totalBytes"] = it }
                db.collection("users").document(userId).collection("subscriptions").document(subscription.id)
                    .update(payload).await()
            } else {
                dbHelper.localSubscriptionDao().upsert(
                    LocalSubscriptionEntity(
                        id = subscription.id,
                        userId = userId,
                        name = subscription.name.take(80),
                        url = subscription.url.take(512),
                        carrierGroup = subscription.carrierGroup.take(40),
                        autoUpdate = subscription.autoUpdate,
                        autoUpdateHours = subscription.autoUpdateHours.coerceIn(1L, 720L),
                        serverCount = parsed.size.toLong(),
                        updatedAtMillis = System.currentTimeMillis(),
                        expiresAtMillis = details.expiresAtMillis ?: subscription.expiresAtMillis,
                        usedBytes = details.usedBytes ?: subscription.usedBytes,
                        totalBytes = details.totalBytes ?: subscription.totalBytes
                    )
                )
            }
            Result.success(parsed.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isCloudSessionFor(userId)) handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun autoRefreshDueSubscriptions(
        userId: String,
        subscriptions: List<UserSubscription>
    ): Int {
        val now = System.currentTimeMillis()
        var refreshedCount = 0
        for (sub in subscriptions) {
            if (!sub.autoUpdate) continue
            val lastUpdated = sub.updatedAt?.toDate()?.time ?: 0L
            val intervalMs = sub.autoUpdateHours.coerceIn(1L, 720L) * 3_600_000L
            if (now - lastUpdated >= intervalMs) {
                if (updateSubscription(userId, sub).isSuccess) {
                    refreshedCount++
                }
            }
        }
        return refreshedCount
    }

    suspend fun deleteSubscription(userId: String, subId: String): Result<Unit> {
        val path = "users/$userId/subscriptions/$subId"
        return try {
            dbHelper.cachedServerDao().deleteByIdPrefix("${subId}_n")
            if (isCloudSessionFor(userId)) {
                db.collection("users").document(userId).collection("subscriptions").document(subId)
                    .delete().await()
            } else {
                dbHelper.localSubscriptionDao().deleteById(subId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isCloudSessionFor(userId)) handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
