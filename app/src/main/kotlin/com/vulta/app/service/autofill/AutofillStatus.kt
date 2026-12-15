package com.vulta.app.service.autofill

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * وضعیت سرویس Autofill در سیستم.
 *
 * ⚠️ یک واقعیت پلتفرم که نباید به کاربر دروغ گفت: **اپ نمی‌تواند خودش را
 * سرویس Autofill کند**. کاربر باید در تنظیمات اندروید انتخابش کند. پس این کلاس
 * فقط «وضعیت» را می‌خواند و «درخواست» را باز می‌کند؛ هرگز ادعا نمی‌کند که فعال
 * شده مگر سیستم واقعاً همین Component را نشان داده باشد.
 */
object AutofillStatus {

    /** کلید ذخیره‌شدهٔ سیستم — همان چیزی که تنظیمات اندروید می‌نویسد. */
    private const val SETTING_KEY = "autofill_service"

    private fun component(context: Context) = ComponentName(
        context.packageName,
        VultaAutofillService::class.java.name
    )

    /**
     * آیا Vulta **همین حالا** سرویس Autofill انتخاب‌شدهٔ سیستم است؟
     *
     * مقایسه با هر دو شکل `flattenToString` و `flattenToShortString` انجام
     * می‌شود چون بعضی ROMها مقدار را کوتاه ذخیره می‌کنند.
     */
    fun isEnabled(context: Context): Boolean {
        val stored = runCatching {
            Settings.Secure.getString(context.contentResolver, SETTING_KEY)
        }.getOrNull() ?: return false

        if (stored.isBlank()) return false
        val expected = component(context)
        return stored.equals(expected.flattenToString(), ignoreCase = true) ||
            stored.equals(expected.flattenToShortString(), ignoreCase = true) ||
            // بعضی ROMها مقدار را با کلاس کامل و بدون نام بسته ذخیره می‌کنند
            stored.contains(VultaAutofillService::class.java.name, ignoreCase = true)
    }

    /**
     * Intent باز کردن صفحهٔ انتخاب سرویس Autofill.
     *
     * `data = package:<pkg>` در API 26+ سیستم را مستقیم روی اپ ما می‌برد.
     */
    fun requestIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
            data = android.net.Uri.parse("package:${context.packageName}")
        }

    /** آیا دستگاه اصلاً از Autofill پشتیبانی می‌کند؟ */
    fun isSupported(context: Context): Boolean =
        runCatching {
            // توجه: `Context.AUTOFILL_SERVICE` وجود خارجی ندارد (javap روی android.jar
            // تایید کرد)؛ مسیر رسمی همان getSystemService(Class) است.
            context.getSystemService(android.view.autofill.AutofillManager::class.java) != null
        }.getOrDefault(false)
}
