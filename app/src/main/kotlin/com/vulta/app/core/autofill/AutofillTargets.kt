package com.vulta.app.core.autofill

/**
 * تعیین مقصد فرم از داده‌های خام پلتفرم.
 *
 * این تابع کوچک اما **امنیتی** است، برای همین در `core` و تست‌پذیر است، نه در
 * آداپتور اندروید.
 *
 * ⚠️ قاعدهٔ مهم: اگر صفحه داخل یک **مرورگر** است و مرورگر دامنه را گزارش نکرده،
 * مقصد را [AutofillTarget.Unknown] می‌گذاریم — نه `App("com.android.chrome")`.
 *
 * چرا؟ چون در آن حالت «نام اپ» می‌شود `android` و «تطبیق با نام اپ» هر آیتمی
 * را که «android» در آدرسش دارد پیشنهاد می‌دهد. یعنی یک صفحهٔ فیشینگ در مرورگری
 * که `webDomain` نمی‌دهد می‌تواند رمز آیتم‌های مرتبط با android را ببیند. وقتی
 * دامنه‌ای برای تأیید نیست، درست‌ترین پاسخ «هیچ پیشنهادی» است.
 */
object AutofillTargets {

    /**
     * بسته‌های شناخته‌شدهٔ مرورگر.
     *
     * فهرست دستی است و کامل نیست؛ عمداً محافظه‌کارانه: تنها کاری که می‌کند
     * «ساکت شدن» است، پس بستهٔ ازقلم‌افتاده فقط یک فرصت را از دست می‌دهد،
     * نه اینکه ریسک بسازد.
     */
    val BROWSER_PACKAGES: Set<String> = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.chromium.chrome",
        "com.google.android.apps.chrome",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.focus",
        "com.brave.browser",
        "com.microsoft.emmx",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.sec.android.app.sbrowser",
        "com.duckduckgo.mobile.android",
        "com.vivaldi.browser",
        "com.yandex.browser",
        "com.kiwibrowser.browser",
        "com.ecosia.android"
    )

    fun of(packageName: String?, webHost: String?): AutofillTarget {
        if (!webHost.isNullOrBlank()) return AutofillTarget.Web(webHost)

        val pkg = packageName?.trim().orEmpty()
        if (pkg.isEmpty()) return AutofillTarget.Unknown

        if (pkg.lowercase() in BROWSER_PACKAGES) return AutofillTarget.Unknown

        return AutofillTarget.App(packageName = pkg, appKey = AutofillMatcher.appKeyOf(pkg))
    }

    /** آیا این بسته مرورگر است؟ (برای پیام «دامنه تأیید نشد») */
    fun isBrowser(packageName: String?): Boolean =
        packageName?.trim()?.lowercase() in BROWSER_PACKAGES
}
