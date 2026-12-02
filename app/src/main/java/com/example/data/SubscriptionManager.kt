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

    suspend fun fetchAndParseSubscription(
        url: String,
        carrierGroup: String = "Other"
    ): Result<List<VpnServerConfig>> = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = url.trim()
            require(cleanUrl.startsWith("https://", ignoreCase = true) || cleanUrl.startsWith("http://", ignoreCase = true)) {
                "Subscription URL must start with https:// or http://"
            }
            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "JVC-Tunnel-Android/1.0")
                .build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code} while fetching subscription"))
                }
                resp.body?.string().orEmpty()
            }
            val configs = ConfigurationParser.parseBatch(
                rawContent = body,
                sourceType = ConfigSourceType.SUBSCRIPTION,
                defaultCarrierGroup = carrierGroup,
                defaultFolderId = carrierGroup.lowercase().replace(" ", "_")
            )
            if (configs.isEmpty()) {
                Result.failure(IllegalStateException("No valid VLESS or VMess nodes found in subscription"))
            } else {
                Result.success(configs)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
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
            val parsed = fetchAndParseSubscription(url, carrierGroup).getOrElse { return Result.failure(it) }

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
                val payload = mapOf(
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
                        updatedAtMillis = System.currentTimeMillis()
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
            val parsed = fetchAndParseSubscription(subscription.url, subscription.carrierGroup)
                .getOrElse { return Result.failure(it) }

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
                db.collection("users").document(userId).collection("subscriptions").document(subscription.id)
                    .update(
                        mapOf(
                            "name" to subscription.name.take(80),
                            "url" to subscription.url.take(512),
                            "carrierGroup" to subscription.carrierGroup.take(40),
                            "autoUpdate" to subscription.autoUpdate,
                            "autoUpdateHours" to subscription.autoUpdateHours.coerceIn(1L, 720L),
                            "serverCount" to parsed.size.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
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
                        updatedAtMillis = System.currentTimeMillis()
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

    suspend fun deleteSubscription(userId: String, subId: String): Result<Unit> {
        val path = "users/$userId/subscriptions/$subId"
        return try {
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
