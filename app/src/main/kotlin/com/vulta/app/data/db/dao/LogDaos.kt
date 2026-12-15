package com.vulta.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.vulta.app.data.db.entity.ActivityLogEntity
import com.vulta.app.data.db.entity.BackupMetadataEntity
import com.vulta.app.data.db.entity.ChangeLogEntity
import com.vulta.app.data.db.entity.SyncConflictEntity
import com.vulta.app.data.db.entity.SyncStateEntity
import com.vulta.app.data.db.entity.TrustedDeviceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChangeLogDao {

    @Insert
    suspend fun insert(entry: ChangeLogEntity)

    /** cursor برای همتا — کوئری مرجع `docs/03` §۷. */
    @Query("SELECT * FROM change_log WHERE seq > :afterSeq ORDER BY seq ASC LIMIT :limit")
    suspend fun cursor(afterSeq: Long, limit: Int): List<ChangeLogEntity>

    @Query("SELECT MAX(seq) FROM change_log")
    suspend fun maxSeq(): Long?

    @Query("DELETE FROM change_log")
    suspend fun deleteAll()

    /** سیاست نگه‌داری §۸: آخرین ۹۰ روز یا ۱۰٬۰۰۰ ردیف. */
    @Query("DELETE FROM change_log WHERE ts < :beforeTs")
    suspend fun deleteOlderThan(beforeTs: Long)

    @Query(
        """
        DELETE FROM change_log WHERE seq NOT IN
        (SELECT seq FROM change_log ORDER BY seq DESC LIMIT :keep)
        """
    )
    suspend fun trimToLast(keep: Int)
}

@Dao
interface TrustedDeviceDao {

    @Upsert
    suspend fun upsert(device: TrustedDeviceEntity)

    @Query("SELECT * FROM trusted_device WHERE status = 'TRUSTED'")
    fun observeTrusted(): Flow<List<TrustedDeviceEntity>>

    @Query("SELECT * FROM trusted_device WHERE device_id = :deviceId")
    suspend fun getById(deviceId: String): TrustedDeviceEntity?

    @Query("UPDATE trusted_device SET status = 'REVOKED', sync_enabled = 0 WHERE device_id = :deviceId")
    suspend fun revoke(deviceId: String)

    @Query("DELETE FROM trusted_device WHERE device_id = :deviceId")
    suspend fun delete(deviceId: String)
}

@Dao
interface SyncStateDao {

    @Upsert
    suspend fun upsert(state: SyncStateEntity)

    @Query("SELECT * FROM sync_state WHERE peer_device_id = :peerId")
    suspend fun byPeer(peerId: String): SyncStateEntity?
}

@Dao
interface SyncConflictDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conflict: SyncConflictEntity)

    @Query("SELECT * FROM sync_conflict WHERE resolved_at IS NULL ORDER BY created_at DESC")
    fun observeOpen(): Flow<List<SyncConflictEntity>>

    @Query("UPDATE sync_conflict SET resolved_at = :resolvedAt, resolution = :resolution WHERE id = :id")
    suspend fun resolve(id: String, resolvedAt: Long, resolution: String)

    /** حل‌شده‌ها پس از ۳۰ روز حذف (§۸). */
    @Query("DELETE FROM sync_conflict WHERE resolved_at IS NOT NULL AND resolved_at < :beforeTs")
    suspend fun deleteResolvedOlderThan(beforeTs: Long)
}

@Dao
interface ActivityDao {

    @Insert
    suspend fun insert(event: ActivityLogEntity)

    @Query("SELECT * FROM activity_log ORDER BY ts DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ActivityLogEntity>>

    @Query("DELETE FROM activity_log WHERE ts < :beforeTs")
    suspend fun deleteOlderThan(beforeTs: Long)

    @Query(
        """
        DELETE FROM activity_log WHERE id NOT IN
        (SELECT id FROM activity_log ORDER BY ts DESC LIMIT :keep)
        """
    )
    suspend fun trimToLast(keep: Int)
}

@Dao
interface BackupMetadataDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: BackupMetadataEntity)

    @Query("SELECT * FROM backup_metadata ORDER BY created_at DESC")
    fun observeAll(): Flow<List<BackupMetadataEntity>>

    /** آخرین بکاپ — کوئری مرجع §۷. */
    @Query("SELECT * FROM backup_metadata ORDER BY created_at DESC LIMIT 1")
    suspend fun latest(): BackupMetadataEntity?

    @Query("DELETE FROM backup_metadata WHERE id NOT IN (SELECT id FROM backup_metadata ORDER BY created_at DESC LIMIT :keep)")
    suspend fun trimToLast(keep: Int)

    // --- فاز ۹ ---

    @Query("SELECT * FROM backup_metadata ORDER BY created_at DESC")
    suspend fun all(): List<BackupMetadataEntity>

    @Query("SELECT * FROM backup_metadata WHERE id = :id")
    suspend fun byId(id: String): BackupMetadataEntity?

    @Query("DELETE FROM backup_metadata WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM backup_metadata")
    suspend fun deleteAll()

    /** اولین بکاپ خودکار — برای بررسی «امروز بکاپ گرفته شده؟» */
    @Query("SELECT * FROM backup_metadata WHERE mode = 'AUTO' ORDER BY created_at DESC LIMIT 1")
    suspend fun latestAuto(): BackupMetadataEntity?
}
