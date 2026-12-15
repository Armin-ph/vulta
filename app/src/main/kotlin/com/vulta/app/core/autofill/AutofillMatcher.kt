package com.vulta.app.core.autofill

import com.vulta.app.core.security.AuditItem
import com.vulta.app.core.security.DomainMatcher
import com.vulta.app.core.util.PersianText
import java.util.Locale

/**
 * راز TOTP برای Autofill.
 *
 * عمداً از `DecryptedTotp` (لایهٔ data) جدا است تا منطق تطبیق بدون دیتابیس
 * تست شود.
 */
data class TotpSecret(
    val itemId: String?,
    val issuer: String,
    val accountName: String,
    val secretBase32: String,
    val digits: Int = 6,
    val period: Int = 30,
    val algorithm: String = "SHA1"
)

/**
 * تطبیق فرم با آیتم‌های گاوصندوق — قلب قاعدهٔ ضد فیشینگ (`FR-AFL-05`).
 *
 * سلسله‌مراتب اعتماد، از قوی به ضعیف:
 *  ۱. [MatchReason.DOMAIN] — میزبان ذخیره‌شده == میزبان صفحه.
 *  ۲. [MatchReason.SUBDOMAIN] — همان eTLD+1 (login.example.com ↔ example.com).
 *     طبق `docs/04 §۹` مجاز است، ولی با برچسب اطلاع.
 *  ۳. [MatchReason.APP_NAME] — اپ native: نام اپ در آدرس آیتم پیدا شد.
 *  ۴. [MatchReason.NO_DOMAIN] — اپ native و آیتم آدرس ندارد.
 *
 * دو تصمیم سخت‌گیرانه که عمداً این‌طور است:
 *  • در فرم وب، آیتمی که آدرس ندارد **پیشنهاد نمی‌شود** — حتی اگر عنوانش
 *    شبیه صفحه باشد. عنوان را صفحهٔ فیشینگ تعیین می‌کند؛ دامنه را نه.
 *  • در اپ native، آیتمی که آدرس دارد ولی با نام اپ نمی‌خواند پیشنهاد نمی‌شود.
 *    «همهٔ آیتم‌ها را در هر اپی نشان بده» راحت‌ترین راه نشت کل گاوصندوق به یک
 *    اپ ناشناس است.
 */
object AutofillMatcher {

    /** سقف پیشنهاد — منوی Autofill جای بیشتری ندارد و کاربر هم انتخاب نمی‌کند. */
    const val MAX_CANDIDATES = 5

    /** کوتاه‌تر از این، نام اپ بی‌معنا و پرخطاست (`com.a.b`). */
    private const val MIN_APP_KEY = 4

    fun match(
        page: AutofillPage,
        items: List<AuditItem>,
        totpLinks: List<TotpSecret> = emptyList()
    ): List<AutofillCandidate> {
        val withPassword = items.filter { !it.password.isNullOrBlank() }
        if (withPassword.isEmpty()) return emptyList()

        val scored = when (val target = page.target) {
            is AutofillTarget.Web -> matchWeb(withPassword, target.host)
            is AutofillTarget.App -> matchApp(withPassword, target)
            AutofillTarget.Unknown -> emptyList()
        }

        return scored
            .sortedWith(
                compareBy<Scored> { it.reason.ordinal }
                    .thenBy { it.item.title.lowercase(Locale.ROOT) }
            )
            .take(MAX_CANDIDATES)
            .map { build(it, totpLinks) }
    }

    // ------------------------------------------------------------------

    private data class Scored(val item: AuditItem, val reason: MatchReason)

    private fun matchWeb(items: List<AuditItem>, targetHost: String): List<Scored> {
        val normalizedTarget = strip(targetHost)
        if (normalizedTarget.isEmpty()) return emptyList()

        val results = ArrayList<Scored>(4)
        for (item in items) {
            val storedHost = item.url?.let(DomainMatcher::extractHost)?.let(::strip)
            if (storedHost.isNullOrEmpty()) continue

            when {
                storedHost == normalizedTarget -> results += Scored(item, MatchReason.DOMAIN)
                DomainMatcher.isSameSite(storedHost, normalizedTarget) ->
                    results += Scored(item, MatchReason.SUBDOMAIN)
                // دامنهٔ متفاوت → هیچ پیشنهادی (ضد فیشینگ)
            }
        }
        return results
    }

    private fun matchApp(items: List<AuditItem>, target: AutofillTarget.App): List<Scored> {
        val key = target.appKey?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (key.length < MIN_APP_KEY) return emptyList()

        val results = ArrayList<Scored>(2)
        for (item in items) {
            val storedHost = item.url?.let(DomainMatcher::extractHost)?.lowercase(Locale.ROOT)

            if (storedHost.isNullOrBlank()) {
                // آیتم بدون آدرس: تنها راه تطبیق، نام اپ در عنوان/نام کاربری است
                val title = PersianText.normalize(item.title).lowercase(Locale.ROOT)
                val user = item.username.orEmpty().lowercase(Locale.ROOT)
                if (title.contains(key) || user.contains(key)) {
                    results += Scored(item, MatchReason.NO_DOMAIN)
                }
            } else if (storedHost.contains(key)) {
                results += Scored(item, MatchReason.APP_NAME)
            }
        }
        return results
    }

    private fun build(scored: Scored, totpLinks: List<TotpSecret>): AutofillCandidate {
        val item = scored.item
        val totp = resolveTotp(item, totpLinks)
        return AutofillCandidate(
            itemId = item.id,
            title = item.title.ifBlank { item.username.orEmpty() },
            username = item.username?.takeIf { it.isNotBlank() },
            password = item.password.orEmpty(),
            reason = scored.reason,
            totpSecretBase32 = totp?.secretBase32,
            totpDigits = totp?.digits ?: 6,
            totpPeriod = totp?.period ?: 30,
            totpAlgorithm = totp?.algorithm ?: "SHA1"
        )
    }

    /**
     * کدام راز TOTP به این آیتم تعلق دارد؟
     *
     * همان قاعدهٔ [com.vulta.app.core.security.SecurityAuditor]: پیوند مستقیم
     * اول، و اگر نبود تطبیق issuer/account با عنوان/نام کاربری — چون فاز ۶
     * حساب‌ها را با `itemId = null` می‌سازد.
     */
    private fun resolveTotp(item: AuditItem, links: List<TotpSecret>): TotpSecret? {
        links.firstOrNull { it.itemId == item.id }?.let { return it }

        val title = PersianText.normalize(item.title).lowercase(Locale.ROOT)
        val user = item.username.orEmpty().trim().lowercase(Locale.ROOT)

        return links.firstOrNull { link ->
            link.itemId == null && (
                (title.isNotEmpty() &&
                    PersianText.normalize(link.issuer).lowercase(Locale.ROOT) == title) ||
                    (user.isNotEmpty() &&
                        link.accountName.trim().lowercase(Locale.ROOT) == user)
                )
        }
    }

    /**
     * استخراج کلید اپ از نام بسته.
     *
     * `com.instagram.android` → `instagram`. قاعده: دومین بخش، اگر به‌اندازهٔ
     * کافی بلند باشد. برای `ir.dakhlyar.app` هم `dakhlyar` می‌دهد.
     */
    fun appKeyOf(packageName: String?): String? {
        val labels = packageName.orEmpty().split('.').filter { it.isNotBlank() }
        if (labels.size < 2) return null
        val candidate = labels[1].lowercase(Locale.ROOT)
        return if (candidate.length >= MIN_APP_KEY) candidate else null
    }

    private fun strip(host: String): String =
        host.trim().lowercase(Locale.ROOT).removePrefix("www.")
}
