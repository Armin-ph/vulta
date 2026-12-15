package com.vulta.app.data.backup

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vulta.app.R
import com.vulta.app.VultaApplication
import com.vulta.app.core.VaultError
import com.vulta.app.core.util.Logx
import java.util.concurrent.TimeUnit

/**
 * بکاپ خودکار روزانه (`docs/07` §۶).
 *
 * چرا Worker و نه تایمر درون‌اپ؟ چون بکاپ باید حتی وقتی کاربر اپ را باز نکرده
 * هم اجرا شود — ولی فقط **بعد از** یک باز شدن موفق، چون کلید از DEK می‌آید.
 * به همین دلیل [BackupScheduler.runAfterUnlock] هم وجود دارد: بعد از هر باز
 * شدن، اگر بکاپ امروز گرفته نشده باشد، همین Worker یک‌بار اجرا می‌شود.
 */
class BackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? VultaApplication ?: return Result.success()

        return try {
            val created = app.graph.backupManager.autoBackupIfDue()
            Logx.d("backup_worker", if (created == null) "skipped" else "ok")
            Result.success()
        } catch (e: VaultError.Locked) {
            // گاوصندوق قفل است؛ retry فایده ندارد — باز شدن بعدی دوباره صف می‌کند.
            Logx.d("backup_worker", "locked")
            Result.success()
        } catch (e: VaultError.BackupTooLarge) {
            Logx.e("backup_worker", "too-large")
            BackupNotifier.notifyFailure(applicationContext)
            Result.failure()
        } catch (t: Throwable) {
            Logx.e("backup_worker", t::class.simpleName ?: "error")
            // خطای موقت (فضا، I/O) → یک بار دیگر با backoff تلاش شود.
            Result.retry()
        }
    }
}

/**
 * زمان‌بندی کارها.
 *
 * دو ورودی:
 *  • [ensureScheduled] — یک کار دوره‌ای روزانه با قید «باتری کم نباشد».
 *  • [runAfterUnlock] — بعد از هر باز شدن موفق؛ Worker خودش «سررسید شده؟» را
 *    بررسی می‌کند، پس صدا زدن مکرر بی‌خطر است.
 *
 * هر دو با `KEEP` ثبت می‌شوند تا صف تکراری ساخته نشود.
 */
object BackupScheduler {

    private const val WORK_DAILY = "vulta-backup-daily"
    private const val WORK_AFTER_UNLOCK = "vulta-backup-after-unlock"

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints())
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_DAILY,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }.onFailure { Logx.w("backup_schedule", "failed") }
    }

    /** اجرای فوری (اگر سررسید باشد) — از مسیر «بکاپ‌گیری اکنون» یا بعد از باز شدن. */
    fun runAfterUnlock(context: Context) {
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(constraints())
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_AFTER_UNLOCK,
                ExistingWorkPolicy.KEEP,
                request
            )
        }.onFailure { Logx.w("backup_schedule", "failed") }
    }

    private fun constraints(): Constraints = Constraints.Builder()
        .setRequiresBatteryNotLow(true)
        .build()
}

/**
 * اعلان کوتاه خطای بکاپ — **هیچ جزئیات حساسی** در آن نیست.
 *
 * اگر کاربر اجازه‌ی اعلان نداده باشد، بی‌صدا هیچ نمی‌شود؛ ما هیچ‌وقت برای
 * اعلان بکاپ اجازه نمی‌گیریم (مزاحمت بی‌دلیل).
 */
object BackupNotifier {

    private const val CHANNEL_ID = "vulta_backup"
    private const val NOTIFICATION_ID = 4201

    fun notifyFailure(context: Context) {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return

            // روی ۱۳+ اگر کاربر اجازه نيافته باشد، `notify` استثنا می‌دهد.
            // ما هیچ‌وقت برای این اعلان اجازه نمی‌گیریم؛ فقط بی‌صدا رد می‌شویم.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.backup_notification_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
                context.getSystemService(NotificationManager::class.java)
                    ?.createNotificationChannel(channel)
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.backup_notification_title))
                .setContentText(context.getString(R.string.backup_notification_body))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()

            manager.notify(NOTIFICATION_ID, notification)
        }.onFailure { Logx.w("backup_notify", "failed") }
    }
}
