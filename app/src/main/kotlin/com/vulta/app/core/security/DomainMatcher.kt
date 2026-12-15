package com.vulta.app.core.security

import java.net.IDN
import java.util.Locale

/**
 * بررسی مقصد باز کردن لینک — لایه‌ی ضد‌فیشینگ.
 *
 * دو کار جدا انجام می‌دهد و **نباید** یکی به‌جای دیگری گرفته شود:
 *
 *  ۱. **فیلتر طرح (scheme):** فقط `http` و `https` باز می‌شوند. `javascript:`،
 *     `data:`، `intent:`، `file:`، `content:` و `blob:` مسدودند. دلیل: یک
 *     `javascript:` در WebView/Intent می‌تواند اجرای کد باشد، و `intent:` می‌تواند
 *     اپ دلخواه مهاجم را با داده‌ی رمز باز کند.
 *
 *  ۲. **هشدار هم‌شباهت دامنه:** آدرس ذخیره‌شده در آیتم با آدرسی که کاربر الان
 *     باز می‌کند مقایسه می‌شود. اگر دامنه‌ی ثبت‌شده یکی نباشد یا نویسه‌های
 *     هم‌شکل (سیریلیک/یونانی شبیه لاتین) داشته باشد، هشدار می‌دهیم.
 *
 * هیچ‌کدام «قفل» نیست: تصمیم نهایی با کاربر است — ولی هرگز بی‌صدا باز نمی‌کنیم.
 */
object DomainMatcher {

    private val ALLOWED_SCHEMES = setOf("http", "https")

    /** طرح‌هایی که به‌طور مشخص خطرناک‌اند و پیام اختصاصی می‌گیرند. */
    private val EXPLICITLY_DANGEROUS = setOf(
        "javascript", "data", "vbscript", "file", "content", "intent", "about", "blob", "jar"
    )

    sealed interface Target {
        /** قابل باز کردن در مرورگر. */
        data class Safe(val url: String, val host: String) : Target

        /** طرح مسدود (با نام طرح برای پیام دقیق). */
        data class Blocked(val scheme: String) : Target

        /** خالی یا بی‌معنا. */
        data object Empty : Target
    }

    /**
     * نرمال‌سازی آدرس: اگر طرح ندارد، `https://` را **فقط در خروجی** اضافه می‌کنیم.
     * ورودی کاربر تغییر نمی‌کند.
     */
    fun parse(raw: String?): Target {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return Target.Empty

        val schemeSeparator = text.indexOf(':')
        val scheme = if (schemeSeparator > 0) {
            text.substring(0, schemeSeparator).lowercase(Locale.ROOT)
        } else {
            null
        }

        // «example.com:8080/path» یک پورت است، نه طرح — پس فقط حروف را طرح می‌دانیم
        val looksLikeScheme = scheme != null && scheme.isNotEmpty() && scheme.all { it.isLetter() }

        if (looksLikeScheme) {
            if (scheme in EXPLICITLY_DANGEROUS) return Target.Blocked(scheme)
            if (scheme !in ALLOWED_SCHEMES) return Target.Blocked(scheme)
        }

        val withScheme = when {
            looksLikeScheme -> text
            text.startsWith("//") -> "https:$text"
            else -> "https://$text"
        }

        val host = extractHost(withScheme) ?: return Target.Blocked("invalid")
        return Target.Safe(withScheme, host)
    }

    /** استخراج هاست خام (بدون پورت و بدون userinfo). */
    fun extractHost(url: String): String? {
        val withoutScheme = url.substringAfter("://", url)
        val authority = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        // حذف userinfo — ترفند رایج: https://apple.com@evil.com
        val hostPort = authority.substringAfterLast('@')
        val host = hostPort.substringBefore(':')
        if (host.isBlank()) return null
        return host.lowercase(Locale.ROOT).trimEnd('.')
    }

    /**
     * «همان سایت» بودن: مقایسه‌ی دامنه‌ی ثبت‌شده (تقریب eTLD+1).
     * `accounts.google.com` و `google.com` هم‌سایت‌اند؛ `google.com.evil.co` نیست.
     *
     * ⚠️ این تقریب است، نه Public Suffix List؛ برای هشدار کافی است و تکیه‌گاه
     * تصمیم امنیتی نیست.
     */
    fun isSameSite(a: String?, b: String?): Boolean {
        val hostA = a?.let { extractHost(it) ?: it }?.let(::stripWww) ?: return false
        val hostB = b?.let { extractHost(it) ?: it }?.let(::stripWww) ?: return false
        if (hostA == hostB) return true
        val siteA = registrableDomain(hostA) ?: return false
        val siteB = registrableDomain(hostB) ?: return false
        return siteA == siteB
    }

    /**
     * دامنه‌ی ثبت‌شده (تقریب): دو برچسب آخر، به‌جز TLDهای دو‌بخشی رایج
     * (`co.uk`, `com.au`, `ac.ir` …).
     */
    fun registrableDomain(host: String): String? {
        val clean = stripWww(host)
        val labels = clean.split('.').filter { it.isNotEmpty() }
        if (labels.size < 2) return null

        val lastThree = if (labels.size >= 3) labels.takeLast(3).joinToString(".") else null

        return if (lastThree != null && SECOND_LEVEL_SUFFIXES.any { lastThree.endsWith(".$it") }) {
            lastThree
        } else {
            labels.takeLast(2).joinToString(".")
        }
    }

    /**
     * نویسه‌های هم‌شکل: اگر یک برچسب هاست **هم** لاتین و **هم** سیریلیک/یونانی
     * داشته باشد، مشکوک است (مثلاً `аpple.com` با «а» سیریلیک).
     *
     * دامنه‌های کامل غیرلاتین (فارسی/عربی) مشکلی ندارند: آن‌ها همه‌یک‌الفبا هستند
     * و در `xn--…` هم پیشوند یکسانی دارند.
     */
    fun hasSuspiciousCharacters(host: String): Boolean {
        val labels = host.split('.').filter { it.isNotEmpty() && !it.startsWith("xn--") }
        if (labels.isEmpty()) return false

        for (label in labels) {
            var hasLatin = false
            var hasCyrillicOrGreek = false
            for (ch in label) {
                when (Character.UnicodeBlock.of(ch)) {
                    Character.UnicodeBlock.BASIC_LATIN,
                    Character.UnicodeBlock.LATIN_1_SUPPLEMENT,
                    Character.UnicodeBlock.LATIN_EXTENDED_A -> hasLatin = true

                    Character.UnicodeBlock.CYRILLIC,
                    Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY,
                    Character.UnicodeBlock.GREEK -> hasCyrillicOrGreek = true

                    else -> Unit
                }
            }
            if (hasLatin && hasCyrillicOrGreek) return true
        }
        return false
    }

    /** نمایش خوانا: punycode → یونیکد برای پیام‌ها. */
    fun displayHost(host: String): String = runCatching {
        IDN.toUnicode(host)
    }.getOrElse { host }

    private fun stripWww(host: String): String =
        if (host.startsWith("www.")) host.removePrefix("www.") else host

    private val SECOND_LEVEL_SUFFIXES = listOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.au", "net.au", "org.au",
        "co.jp", "or.jp", "ne.jp",
        "co.kr", "or.kr",
        "com.br", "com.tr", "com.cn", "com.hk", "com.sg",
        "co.in", "co.za", "co.nz",
        "ac.ir", "co.ir", "org.ir", "gov.ir", "net.ir", "sch.ir", "id.ir"
    )
}
