package com.vulta.app.core.util

import android.util.Log
import com.vulta.app.BuildConfig

/**
 * تنها راه لاگ کردن در پروژه.
 *
 * قواعد سخت:
 *  ۱. هیچ مقدار کاربر (رمز، توکن، URL، عنوان آیتم، ایمیل) به عنوان پارامتر لاگ نمی‌آید.
 *     فقط رویداد و شماره/کد مجاز است: Logx.d("unlock", "failed #3")
 *  ۲. در release هیچ خروجی تولید نمی‌شود (R8 هم متدها را حذف می‌کند).
 *  ۳. هر `Log.` خام در کد = خطای بازبینی.
 *
 * برای همین، امضای متدها عمداً رشته‌های آزاد نمی‌گیرد؛ فقط رویداد و متادیتای محدود.
 */
object Logx {

    private const val TAG_PREFIX = "Vulta/"

    fun d(event: String, detail: String = "") {
        if (BuildConfig.DEBUG) Log.d(TAG_PREFIX + event, detail)
    }

    fun i(event: String, detail: String = "") {
        if (BuildConfig.DEBUG) Log.i(TAG_PREFIX + event, detail)
    }

    /** هشدارها در release هم ثبت نمی‌شوند؛ فقط در debug دیده می‌شوند. */
    fun w(event: String, detail: String = "") {
        if (BuildConfig.DEBUG) Log.w(TAG_PREFIX + event, detail)
    }

    /**
     * خطا: فقط کد خطا، هرگز پیام استثنا (ممکن است داده کاربر در پیام باشد).
     */
    fun e(event: String, code: String = "") {
        if (BuildConfig.DEBUG) Log.e(TAG_PREFIX + event, code)
    }
}
