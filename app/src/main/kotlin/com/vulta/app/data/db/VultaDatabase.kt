package com.vulta.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.vulta.app.data.db.dao.ActivityDao
import com.vulta.app.data.db.dao.AttachmentDao
import com.vulta.app.data.db.dao.BackupMetadataDao
import com.vulta.app.data.db.dao.CategoryDao
import com.vulta.app.data.db.dao.ChangeLogDao
import com.vulta.app.data.db.dao.ItemRevisionDao
import com.vulta.app.data.db.dao.TagDao
import com.vulta.app.data.db.dao.TotpDao
import com.vulta.app.data.db.dao.TrustedDeviceDao
import com.vulta.app.data.db.dao.SyncConflictDao
import com.vulta.app.data.db.dao.SyncStateDao
import com.vulta.app.data.db.dao.VaultDao
import com.vulta.app.data.db.dao.VaultItemDao
import com.vulta.app.data.db.entity.ActivityLogEntity
import com.vulta.app.data.db.entity.AttachmentEntity
import com.vulta.app.data.db.entity.BackupMetadataEntity
import com.vulta.app.data.db.entity.CategoryEntity
import com.vulta.app.data.db.entity.ChangeLogEntity
import com.vulta.app.data.db.entity.ItemRevisionEntity
import com.vulta.app.data.db.entity.ItemTagEntity
import com.vulta.app.data.db.entity.SyncConflictEntity
import com.vulta.app.data.db.entity.SyncStateEntity
import com.vulta.app.data.db.entity.TagEntity
import com.vulta.app.data.db.entity.TotpAccountEntity
import com.vulta.app.data.db.entity.TrustedDeviceEntity
import com.vulta.app.data.db.entity.VaultEntity
import com.vulta.app.data.db.entity.VaultItemEntity

/**
 * دیتابیس Vulta — نسخه‌ی ۱، تمام ۱۴ جدول `docs/03`.
 *
 * قواعد سخت:
 *  • هرگز fallbackToDestructiveMigration — از دست رفتن داده = فاجعه.
 *  • exportSchema فعال؛ JSON اسکیما در app/schemas/ برای تست migration.
 *  • ایندکس‌های partial (WHERE) را Room پشتیبانی نمی‌کند؛ معادل کامل‌ستونه
 *    تعریف شده (توضیح در entity و DEVELOPER.md).
 */
@Database(
    entities = [
        VaultEntity::class,
        VaultItemEntity::class,
        CategoryEntity::class,
        TagEntity::class,
        ItemTagEntity::class,
        AttachmentEntity::class,
        TotpAccountEntity::class,
        ItemRevisionEntity::class,
        ChangeLogEntity::class,
        TrustedDeviceEntity::class,
        SyncStateEntity::class,
        SyncConflictEntity::class,
        ActivityLogEntity::class,
        BackupMetadataEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class VultaDatabase : RoomDatabase() {

    abstract fun vaultDao(): VaultDao
    abstract fun vaultItemDao(): VaultItemDao
    abstract fun categoryDao(): CategoryDao
    abstract fun tagDao(): TagDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun totpDao(): TotpDao
    abstract fun itemRevisionDao(): ItemRevisionDao
    abstract fun changeLogDao(): ChangeLogDao
    abstract fun trustedDeviceDao(): TrustedDeviceDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun syncConflictDao(): SyncConflictDao
    abstract fun activityDao(): ActivityDao
    abstract fun backupMetadataDao(): BackupMetadataDao

    companion object {
        const val FILE_NAME = "vulta.db"

        fun build(context: Context): VultaDatabase =
            Room.databaseBuilder(context.applicationContext, VultaDatabase::class.java, FILE_NAME)
                .build()
    }
}
