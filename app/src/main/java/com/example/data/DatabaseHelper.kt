package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.model.Announcement
import com.example.model.ConnectionSession
import com.example.model.LogLevel
import com.example.model.ServerFolder
import com.example.model.UserSubscription
import com.example.model.VpnLogItem
import com.example.model.VpnServerConfig
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Date

@Entity(tableName = "vpn_logs")
data class VpnLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val level: String,
    val tag: String,
    val message: String
)

@Entity(tableName = "cached_servers")
data class CachedServerEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val folderId: String,
    val carrierGroup: String,
    val countryCode: String,
    val host: String,
    val port: Long,
    val protocol: String,
    val transport: String,
    val security: String,
    val uuid: String,
    val alterId: Long,
    val wsPath: String?,
    val wsHost: String?,
    val sni: String?,
    val publicKey: String?,
    val shortId: String?,
    val flow: String?,
    val method: String?,
    val headerType: String?,
    val tier: String,
    val enabled: Boolean,
    val favorite: Boolean,
    val sourceType: String,
    val sortOrder: Long
)

@Entity(tableName = "local_folders")
data class LocalFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val carrierTag: String,
    val sortOrder: Long,
    val enabled: Boolean
)

@Entity(tableName = "local_subscriptions")
data class LocalSubscriptionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val url: String,
    val carrierGroup: String,
    val autoUpdate: Boolean,
    val autoUpdateHours: Long,
    val serverCount: Long,
    val updatedAtMillis: Long,
    val expiresAtMillis: Long? = null,
    val usedBytes: Long? = null,
    val totalBytes: Long? = null
)

@Entity(tableName = "local_history")
data class LocalHistoryEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val serverId: String,
    val serverName: String,
    val protocol: String,
    val status: String,
    val durationSeconds: Long,
    val rxBytes: Long,
    val txBytes: Long,
    val latencyMs: Long,
    val errorMessage: String?,
    val createdAtMillis: Long
)

@Entity(tableName = "local_announcements")
data class LocalAnnouncementEntity(
    @PrimaryKey val id: String,
    val title: String,
    val message: String,
    val priority: String,
    val enabled: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Dao
interface VpnLogDao {
    @Query("SELECT * FROM vpn_logs ORDER BY timestampMillis DESC LIMIT 300")
    fun observeLogs(): Flow<List<VpnLogEntity>>

    @Query("SELECT * FROM vpn_logs ORDER BY timestampMillis DESC LIMIT 300")
    suspend fun getRecentLogs(): List<VpnLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(entity: VpnLogEntity)

    @Query("DELETE FROM vpn_logs")
    suspend fun clearAll()
}

@Dao
interface CachedServerDao {
    @Query("SELECT * FROM cached_servers WHERE (userId = :userId OR (sourceType = 'PUBLISHED' AND enabled = 1)) ORDER BY sortOrder ASC, name ASC")
    fun observeUserAndEnabledPublishedServers(userId: String): Flow<List<CachedServerEntity>>

    @Query("SELECT * FROM cached_servers WHERE userId = :userId AND sourceType != 'PUBLISHED' ORDER BY sortOrder ASC, name ASC")
    fun observeUserLocalConfigs(userId: String): Flow<List<CachedServerEntity>>

    @Query("SELECT * FROM cached_servers WHERE sourceType = 'PUBLISHED' AND enabled = 1 ORDER BY sortOrder ASC, name ASC")
    fun observeEnabledSystemServers(): Flow<List<CachedServerEntity>>

    @Query("SELECT * FROM cached_servers WHERE sourceType = 'PUBLISHED' ORDER BY sortOrder ASC, name ASC")
    fun observeAllSystemServers(): Flow<List<CachedServerEntity>>

    @Query("SELECT * FROM cached_servers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CachedServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedServerEntity>)

    @Query("UPDATE cached_servers SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE cached_servers SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM cached_servers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM cached_servers WHERE id LIKE :idPrefix || '%'")
    suspend fun deleteByIdPrefix(idPrefix: String)

    @Query("DELETE FROM cached_servers WHERE sourceType = 'PUBLISHED'")
    suspend fun clearPublishedServers()

    @Transaction
    suspend fun replacePublishedServers(items: List<CachedServerEntity>) {
        clearPublishedServers()
        if (items.isNotEmpty()) {
            upsertAll(items)
        }
    }
}

@Dao
interface LocalFolderDao {
    @Query("SELECT * FROM local_folders WHERE enabled = 1 ORDER BY sortOrder ASC, name ASC")
    fun observeEnabledFolders(): Flow<List<LocalFolderEntity>>

    @Query("SELECT * FROM local_folders ORDER BY sortOrder ASC, name ASC")
    fun observeAllFolders(): Flow<List<LocalFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LocalFolderEntity>)

    @Query("SELECT COUNT(*) FROM local_folders")
    suspend fun countFolders(): Int

    @Query("DELETE FROM local_folders")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<LocalFolderEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            upsertAll(items)
        }
    }
}

@Dao
interface LocalSubscriptionDao {
    @Query("SELECT * FROM local_subscriptions WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeUserSubscriptions(userId: String): Flow<List<LocalSubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LocalSubscriptionEntity)

    @Query("DELETE FROM local_subscriptions WHERE id = :subId")
    suspend fun deleteById(subId: String)
}

@Dao
interface LocalHistoryDao {
    @Query("SELECT * FROM local_history WHERE userId = :userId ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeHistory(userId: String): Flow<List<LocalHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: LocalHistoryEntity)
}

@Dao
interface LocalAnnouncementDao {
    @Query("SELECT * FROM local_announcements WHERE enabled = 1 ORDER BY updatedAtMillis DESC")
    fun observePublishedAnnouncements(): Flow<List<LocalAnnouncementEntity>>

    @Query("SELECT * FROM local_announcements ORDER BY updatedAtMillis DESC")
    fun observeAllAnnouncements(): Flow<List<LocalAnnouncementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<LocalAnnouncementEntity>)

    @Query("UPDATE local_announcements SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM local_announcements WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM local_announcements")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<LocalAnnouncementEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            upsertAll(items)
        }
    }
}

@Database(
    entities = [
        VpnLogEntity::class,
        CachedServerEntity::class,
        LocalFolderEntity::class,
        LocalSubscriptionEntity::class,
        LocalHistoryEntity::class,
        LocalAnnouncementEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class DatabaseHelper : RoomDatabase() {
    abstract fun vpnLogDao(): VpnLogDao
    abstract fun cachedServerDao(): CachedServerDao
    abstract fun localFolderDao(): LocalFolderDao
    abstract fun localSubscriptionDao(): LocalSubscriptionDao
    abstract fun localHistoryDao(): LocalHistoryDao
    abstract fun localAnnouncementDao(): LocalAnnouncementDao

    companion object {
        @Volatile
        private var INSTANCE: DatabaseHelper? = null

        fun getInstance(context: Context): DatabaseHelper {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DatabaseHelper::class.java,
                    "jvc_tunnel_local.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

fun VpnLogEntity.toDomain(): VpnLogItem = VpnLogItem(
    id = id,
    timestampMillis = timestampMillis,
    level = LogLevel.entries.firstOrNull { it.name == level } ?: LogLevel.INFO,
    tag = tag,
    message = message
)

fun CachedServerEntity.toDomain(): VpnServerConfig = VpnServerConfig(
    id = id,
    userId = userId,
    name = name,
    folderId = folderId,
    carrierGroup = carrierGroup,
    countryCode = countryCode,
    host = host,
    port = port,
    protocol = protocol,
    transport = transport,
    security = security,
    uuid = uuid,
    alterId = alterId,
    wsPath = wsPath,
    wsHost = wsHost,
    sni = sni,
    publicKey = publicKey,
    shortId = shortId,
    flow = flow,
    method = method,
    headerType = headerType,
    tier = tier,
    enabled = enabled,
    favorite = favorite,
    sourceType = sourceType,
    sortOrder = sortOrder
)

fun VpnServerConfig.toCachedEntity(ownerUid: String): CachedServerEntity = CachedServerEntity(
    id = id,
    userId = if (userId.isBlank()) ownerUid else userId,
    name = name,
    folderId = folderId,
    carrierGroup = carrierGroup,
    countryCode = countryCode,
    host = host,
    port = port,
    protocol = protocol,
    transport = transport,
    security = security,
    uuid = uuid,
    alterId = alterId,
    wsPath = wsPath,
    wsHost = wsHost,
    sni = sni,
    publicKey = publicKey,
    shortId = shortId,
    flow = flow,
    method = method,
    headerType = headerType,
    tier = tier,
    enabled = enabled,
    favorite = favorite,
    sourceType = sourceType,
    sortOrder = sortOrder
)

fun LocalFolderEntity.toDomain(): ServerFolder = ServerFolder(
    id = id,
    name = name,
    carrierTag = carrierTag,
    sortOrder = sortOrder,
    enabled = enabled
)

fun ServerFolder.toEntity(): LocalFolderEntity = LocalFolderEntity(
    id = id,
    name = name,
    carrierTag = carrierTag,
    sortOrder = sortOrder,
    enabled = enabled
)

fun LocalSubscriptionEntity.toDomain(): UserSubscription = UserSubscription(
    id = id,
    userId = userId,
    name = name,
    url = url,
    carrierGroup = carrierGroup,
    autoUpdate = autoUpdate,
    autoUpdateHours = autoUpdateHours,
    serverCount = serverCount,
    expiresAtMillis = expiresAtMillis,
    usedBytes = usedBytes,
    totalBytes = totalBytes,
    updatedAt = Timestamp(Date(updatedAtMillis))
)

fun LocalHistoryEntity.toDomain(): ConnectionSession = ConnectionSession(
    id = id,
    userId = userId,
    serverId = serverId,
    serverName = serverName,
    protocol = protocol,
    status = status,
    durationSeconds = durationSeconds,
    rxBytes = rxBytes,
    txBytes = txBytes,
    latencyMs = latencyMs,
    errorMessage = errorMessage,
    createdAt = Timestamp(Date(createdAtMillis)),
    updatedAt = Timestamp(Date(createdAtMillis))
)

fun LocalAnnouncementEntity.toDomain(): Announcement = Announcement(
    id = id,
    title = title,
    message = message,
    priority = priority,
    enabled = enabled,
    createdAt = Timestamp(Date(createdAtMillis)),
    updatedAt = Timestamp(Date(updatedAtMillis))
)

fun Announcement.toEntity(): LocalAnnouncementEntity {
    val now = System.currentTimeMillis()
    val createdMs = createdAt?.toDate()?.time ?: now
    val updatedMs = updatedAt?.toDate()?.time ?: now
    return LocalAnnouncementEntity(
        id = id,
        title = title,
        message = message,
        priority = priority,
        enabled = enabled,
        createdAtMillis = createdMs,
        updatedAtMillis = updatedMs
    )
}

fun VpnLogDao.observeDomainLogs(): Flow<List<VpnLogItem>> =
    observeLogs().map { list -> list.map { it.toDomain() } }
