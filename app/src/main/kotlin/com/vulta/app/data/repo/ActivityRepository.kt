package com.vulta.app.data.repo

import com.vulta.app.data.db.VultaDatabase
import com.vulta.app.data.db.entity.ActivityLogEntity
import com.vulta.app.data.prefs.DeviceIdentityStore
import kotlinx.coroutines.flow.Flow

/**
 * لاگ فعالیت — ثبت رویداد بدون هیچ محتوای حساس.
 * نگه‌داری: ۹۰ روز / ۵۰۰۰ ردیف (پاک‌سازی روزانه در فاز ۱۲).
 */
class ActivityRepository(
    private val db: VultaDatabase,
    private val deviceIdentity: DeviceIdentityStore
) {

    companion object {
        const val KEEP_DAYS = 90L
        const val KEEP_ROWS = 5_000
        const val KEEP_MILLIS = KEEP_DAYS * 24L * 60L * 60L * 1000L
    }

    fun observeRecent(limit: Int = 100): Flow<List<ActivityLogEntity>> =
        db.activityDao().observeRecent(limit)

    suspend fun log(vaultId: String, event: String, itemId: String? = null, meta: String? = null) {
        db.activityDao().insert(
            ActivityLogEntity(
                vaultId = vaultId,
                event = event,
                itemId = itemId,
                meta = meta,
                deviceId = deviceIdentity.id(),
                ts = System.currentTimeMillis()
            )
        )
    }

    /** برای MaintenanceWorker. */
    suspend fun trim(now: Long = System.currentTimeMillis()) {
        db.activityDao().deleteOlderThan(now - KEEP_MILLIS)
        db.activityDao().trimToLast(KEEP_ROWS)
    }
}
