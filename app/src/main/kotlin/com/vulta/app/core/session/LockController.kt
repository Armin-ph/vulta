package com.vulta.app.core.session

import com.vulta.app.core.util.Logx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** سیاست قفل خودکار — از تنظیمات کاربر می‌آید. */
data class LockPolicy(
    /** ۰ = به‌محض رفتن به پس‌زمینه قفل کن. */
    val autoLockMinutes: Int = 2,
    val lockOnScreenOff: Boolean = true
)

/**
 * کنترل‌کننده‌ی قفل خودکار.
 *
 * سه محرک:
 *  ۱. رفتن اپ به پس‌زمینه → تایمر [LockPolicy.autoLockMinutes] ثانیه‌ای
 *  ۲. خاموش شدن صفحه → قفل فوری (اگر تنظیم روشن باشد)
 *  ۳. بازگشت به پیش‌زمینه → اگر بیش از تایمر گذشته، همان لحظه قفل
 *
 * چرا تایمر جدا از «بررسی در بازگشت»؟ چون اگر کاربر اپ را نبندد و گوشی در
 * پس‌زمینه بماند، نشست باید همان‌جا پاک شود، نه فقط وقتی برگشت.
 *
 * ⚠️ تایمر و وضعیت پس‌زمینه در حافظه‌اند: کشتن فرایند یعنی نشست هم رفته است
 * (VaultSession فقط در RAM است) — پس هیچ حالت ناامنی ساخته نمی‌شود.
 */
class LockController(
    private val session: VaultSession,
    policy: Flow<LockPolicy>,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis
) {

    private val monitor = Any()
    private var current = LockPolicy()
    private var backgroundedAt: Long? = null
    private var timer: Job? = null

    init {
        scope.launch {
            policy.collect { value ->
                synchronized(monitor) { current = value }
            }
        }
    }

    /** اپ به پیش‌زمینه آمد. */
    fun onForeground() {
        var lockNow = false
        var elapsed = 0L
        var timeout = 0L
        synchronized(monitor) {
            val startedAt = backgroundedAt
            backgroundedAt = null
            timer?.cancel()
            timer = null
            if (startedAt != null) {
                elapsed = clock() - startedAt
                timeout = current.autoLockMinutes.coerceAtLeast(0) * 60_000L
                lockNow = timeout == 0L || elapsed >= timeout
            }
        }
        if (lockNow) {
            Logx.i("auto_lock", "foreground")
            session.lock()
        } else if (elapsed > 0) {
            Logx.d("auto_lock", "still-valid")
        }
    }

    /** اپ به پس‌زمینه رفت. */
    fun onBackground() {
        synchronized(monitor) {
            backgroundedAt = clock()
            timer?.cancel()
            val timeout = current.autoLockMinutes.coerceAtLeast(0) * 60_000L
            timer = if (timeout > 0L) {
                scope.launch {
                    delay(timeout)
                    Logx.i("auto_lock", "background-timeout")
                    session.lock()
                }
            } else {
                session.lock()
                null
            }
        }
    }

    /** صفحه خاموش شد. */
    fun onScreenOff() {
        val shouldLock = synchronized(monitor) { current.lockOnScreenOff }
        if (shouldLock) {
            Logx.i("auto_lock", "screen-off")
            session.lock()
        }
    }

    /** قفل فوری (دکمه‌ی «همین حالا قفل کن» یا Panic). */
    fun lockNow() {
        synchronized(monitor) {
            backgroundedAt = null
            timer?.cancel()
            timer = null
        }
        session.lock()
    }

    /** برای تست/دیباگ. */
    fun isBackgrounded(): Boolean = synchronized(monitor) { backgroundedAt != null }
}
