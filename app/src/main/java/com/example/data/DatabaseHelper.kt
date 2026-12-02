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
import com.example.model.LogLevel
import com.example.model.VpnLogItem
import com.example.model.VpnServerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    val tier: String,
    val enabled: Boolean,
    val favorite: Boolean,
    val sourceType: String,
    val sortOrder: Long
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
    @Query("SELECT * FROM cached_servers WHERE userId = :userId OR sourceType = 'PUBLISHED' ORDER BY sortOrder ASC, name ASC")
    fun observeServers(userId: String): Flow<List<CachedServerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedServerEntity>)

    @Query("DELETE FROM cached_servers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [VpnLogEntity::class, CachedServerEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DatabaseHelper : RoomDatabase() {
    abstract fun vpnLogDao(): VpnLogDao
    abstract fun cachedServerDao(): CachedServerDao

    companion object {
        @Volatile
        private var INSTANCE: DatabaseHelper? = null

        fun getInstance(context: Context): DatabaseHelper {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DatabaseHelper::class.java,
                    "jvc_tunnel_local.db"
                ).build().also { INSTANCE = it }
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
    tier = tier,
    enabled = enabled,
    favorite = favorite,
    sourceType = sourceType,
    sortOrder = sortOrder
)

fun VpnLogDao.observeDomainLogs(): Flow<List<VpnLogItem>> =
    observeLogs().map { list -> list.map { it.toDomain() } }
