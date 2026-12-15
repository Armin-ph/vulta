package com.vulta.app.core.security

import com.vulta.app.core.crypto.Hkdf
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.util.PersianText
import com.vulta.app.data.model.ItemType
import java.util.Base64
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** دستهٔ مشکل — همان پنج موردی که `docs/09` فاز ۷ و `FR-SEC-01..05` می‌خواهند. */
enum class SecurityIssue { WEAK, REUSED, OLD, DUPLICATE, NO_2FA }

/**
 * ورودی حسابرس — عمداً ساده و بی‌وابستگی به Room.
 *
 * این جداسازی دو فایده دارد: (۱) تست واحد بدون دیتابیس ممکن است، (۲) حسابرس
 * هیچ‌وقت مجبور نیست به `payload` کامل دسترسی داشته باشد، فقط همان چهار فیلدی
 * که برای تحلیل لازم است.
 */
data class AuditItem(
    val id: String,
    val title: String,
    val type: ItemType,
    val url: String?,
    val username: String?,
    val password: String?,
    val twoFactorClaimed: Boolean?,
    val lastPasswordChange: Long?,
    val createdAt: Long
)

/** پیوند یک حساب TOTP به آیتم (یا `null` وقتی هنوز وصل نشده). */
data class TotpLink(
    val itemId: String?,
    val issuer: String,
    val accountName: String
)

/** نتیجهٔ تحلیل یک آیتم. ترتیب `issues` معنادار نیست؛ UI خودش مرتب می‌کند. */
data class SecurityFinding(
    val itemId: String,
    val title: String,
    val type: ItemType,
    val issues: Set<SecurityIssue>,
    val strengthBits: Double,
    val ageDays: Long,
    /** چند آیتم دیگر همان رمز را دارند (۰ = فقط خودش). */
    val reusedWith: Int,
    val duplicateOfTitle: String?,
    val hasTwoFactor: Boolean
) {
    val deduction: Int get() = ScoreCalculator.deduction(issues)
    val itemScore: Int get() = (100 - deduction).coerceAtLeast(0)
}

/**
 * گزارش کامل — تنها منبع حقیقت برای امتیاز و شمارش‌ها.
 *
 * `score` برای گاوصندوق خالی **صفر** است (معیار پذیرش فاز ۷)، ولی `evaluated`
 * هم صفر است تا UI بتواند «چیزی برای بررسی نیست» را از «همه‌چیز بد است»
 * تشخیص بدهد.
 */
data class SecurityReport(
    val score: Int,
    val findings: List<SecurityFinding>,
    val evaluated: Int,
    val checkedAt: Long
) {
    fun count(issue: SecurityIssue): Int = findings.count { issue in it.issues }

    fun with(issue: SecurityIssue): List<SecurityFinding> =
        findings.filter { issue in it.issues }
            .sortedWith(
                compareByDescending<SecurityFinding> { it.issues.size }
                    .thenBy { it.title }
            )

    val totalIssues: Int
        get() = findings.sumOf { it.issues.size }

    /** آیتم‌هایی که هیچ مشکلی ندارند — برای نمایش «سالم». */
    val healthyCount: Int
        get() = findings.count { it.issues.isEmpty() }

    companion object {
        fun empty(now: Long = 0L) = SecurityReport(
            score = 0,
            findings = emptyList(),
            evaluated = 0,
            checkedAt = now
        )
    }
}

/**
 * حسابرس امنیت — همه‌چیز محلی و در حافظه.
 *
 * قواعد (منطبق بر `docs/01` §۴٫۵):
 *  • **WEAK** — آنتروپی < ۴۰ بیت **یا** بودن در لیست ۱۰۰۰ رمز رایج.
 *  • **REUSED** — همان رمز در بیش از یک آیتم. تشخیص با **HMAC-SHA256(salt, رمز)**
 *    است و salt هر گاوصندوق از DEK مشتق می‌شود؛ خود رمز یا هش قابل‌حمل جایی
 *    ذخیره نمی‌شود و اثر انگشت‌ها هم بعد از پایان تحلیل پاک می‌شوند.
 *    (دلیل: `docs/03` — hash بی‌نمک حملهٔ دیکشنری است، پس keyed hash.)
 *  • **OLD** — بیش از ۱۸۰ روز از آخرین تغییر رمز.
 *  • **DUPLICATE** — همان سایت + همان نام کاربری در آیتم دیگری.
 *  • **NO_2FA** — حساب رمزدار از نوع وب/ایمیل/شبکهٔ اجتماعی/بانک که نه فیلد
 *    2FA دارد نه حساب TOTP متصل.
 *
 * ⚠️ هیچ‌جای این فایل رمزی را لاگ یا ذخیره نمی‌کند؛ آرایه‌های موقت با
 * `SecretBytes.wipe` پاک می‌شوند.
 */
object SecurityAuditor {

    /** آستانهٔ PRD: ۱۸۰ روز. */
    const val OLD_PASSWORD_DAYS = 180L

    /** آستانهٔ PRD: آنتروپی کمتر از ۴۰ بیت = ضعیف. */
    const val WEAK_BITS_THRESHOLD = 40.0

    private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

    /**
     * salt تشخیص تکرار از DEK گاوصندوق.
     *
     * یک منبع حقیقت برای همه‌ی صفحاتی که تحلیل می‌کنند (خانه و مرکز امنیت)؛
     * اگر دو صفحه salt متفاوت بسازند، رمزهای تکراری هیچ‌وقت پیدا نمی‌شوند.
     *
     * @return آرایه‌ی تازه (۳۲ بایت) — مسئولیت پاک‌سازی با صداکننده است.
     */
    fun saltFromDek(dek: ByteArray): ByteArray = Hkdf.derive(
        salt = SALT_CONTEXT,
        ikm = dek,
        info = SALT_INFO,
        length = SecretBytes.KEY_SIZE
    )

    private val SALT_CONTEXT = "vulta:v1:security-reuse-salt".toByteArray(Charsets.UTF_8)
    private val SALT_INFO = "reuse-fingerprint".toByteArray(Charsets.UTF_8)

    private val TWO_FACTOR_TYPES = setOf(
        ItemType.WEBSITE,
        ItemType.EMAIL,
        ItemType.SOCIAL,
        ItemType.BANKING
    )

    /**
     * @param reuseSalt salt مشتق‌شده از DEK گاوصندوق (حداقل ۱۶ بایت). برای تست،
     *        هر آرایهٔ ثابتی کار می‌کند.
     */
    fun audit(
        items: List<AuditItem>,
        totpLinks: List<TotpLink> = emptyList(),
        weakPasswords: WeakPasswordList = WeakPasswordList.empty(),
        reuseSalt: ByteArray,
        now: Long = System.currentTimeMillis()
    ): SecurityReport {
        require(reuseSalt.size >= 16) { "reuse salt too short" }

        // فقط آیتم‌های رمزدار تحلیل می‌شوند؛ بقیه (یادداشت، هویت) نه ضعیف‌اند نه سالم
        val candidates = items.filter { !it.password.isNullOrBlank() }
        if (candidates.isEmpty()) return SecurityReport.empty(now)

        // اثر انگشت رمزها — فقط در RAM
        val fingerprints = HashMap<String, MutableList<String>>(candidates.size)
        val fingerprintByItem = HashMap<String, String>(candidates.size)
        // کلید یکتای سایت برای تشخیص حساب تکراری
        val siteUsernames = HashMap<String, MutableList<AuditItem>>(candidates.size)
        /** آیتم → آیتم مرجع همان سایت/کاربر (فقط برای تکراری‌ها) */
        val duplicateOf = HashMap<String, AuditItem>(candidates.size)
        try {
            for (item in candidates) {
                val fp = fingerprint(reuseSalt, item.password.orEmpty())
                fingerprintByItem[item.id] = fp
                fingerprints.getOrPut(fp) { ArrayList(2) }.add(item.id)
            }

            for (item in candidates) {
                val key = siteKey(item) + "\u0000" + normalizeUser(item.username)
                siteUsernames.getOrPut(key) { ArrayList(2) }.add(item)
            }

            /*
             * فقط «تکراری‌های بعدی» علامت می‌خورند، نه اولی.
             *
             * اگر همه علامت می‌خوردند، یک جفت حساب تکراری دو بار در شمارش
             * می‌آمد و کاربر فکر می‌کرد دو مشکل جدا دارد. مرجع = قدیمی‌ترین
             * (createdAt، و برای تساوی id) تا نتیجه در هر اجرا یکسان بماند.
             */
            for ((_, group) in siteUsernames) {
                if (group.size < 2) continue
                val ordered = group.sortedWith(compareBy({ it.createdAt }, { it.id }))
                val first = ordered.first()
                for (index in 1 until ordered.size) {
                    duplicateOf[ordered[index].id] = first
                }
            }

            val usedTwoFactor = HashMap<String, Boolean>(candidates.size)
            for (item in candidates) {
                usedTwoFactor[item.id] = hasTwoFactor(item, totpLinks)
            }

            val findings = candidates.map { item ->
                val issues = LinkedHashSet<SecurityIssue>(3)
                val password = item.password.orEmpty()
                val strength = PasswordStrength.estimate(password)

                if (strength.bits < WEAK_BITS_THRESHOLD || weakPasswords.contains(password)) {
                    issues += SecurityIssue.WEAK
                }

                val sharedWith = (fingerprints[fingerprintByItem[item.id]]?.size ?: 1) - 1
                if (sharedWith > 0) issues += SecurityIssue.REUSED

                val ageMillis = now - (item.lastPasswordChange ?: item.createdAt)
                val ageDays = (ageMillis / DAY_MILLIS).coerceAtLeast(0L)
                if (ageDays > OLD_PASSWORD_DAYS) issues += SecurityIssue.OLD

                val sameSite = duplicateOf[item.id]
                if (sameSite != null) issues += SecurityIssue.DUPLICATE

                val twoFactor = usedTwoFactor[item.id] ?: false
                if (!twoFactor && item.type in TWO_FACTOR_TYPES) {
                    issues += SecurityIssue.NO_2FA
                }

                SecurityFinding(
                    itemId = item.id,
                    title = item.title.ifBlank { item.username.orEmpty() },
                    type = item.type,
                    issues = issues.toSet(),
                    strengthBits = strength.bits,
                    ageDays = ageDays,
                    reusedWith = sharedWith.coerceAtLeast(0),
                    duplicateOfTitle = sameSite?.title?.ifBlank { sameSite.username.orEmpty() },
                    hasTwoFactor = twoFactor
                )
            }

            return SecurityReport(
                score = ScoreCalculator.score(findings),
                findings = findings.sortedWith(
                    compareByDescending<SecurityFinding> { it.deduction }
                        .thenBy { it.title }
                ),
                evaluated = findings.size,
                checkedAt = now
            )
        } finally {
            // اثر انگشت‌ها و نقشهٔ تکرار فقط برای همین تحلیل بودند
            fingerprints.clear()
            fingerprintByItem.clear()
            siteUsernames.clear()
            duplicateOf.clear()
        }
    }

    // ------------------------------------------------------------------

    /**
     * HMAC-SHA256 با salt گاوصندوق.
     *
     * چرا HMAC و نه SHA-256 ساده؟ چون اگر روزی چیزی از این داده بیرون بیاید،
     * بدون salt قابل مقایسه با جدول‌های rainbow نیست.
     */
    private fun fingerprint(salt: ByteArray, password: String): String {
        val plain = password.toByteArray(Charsets.UTF_8)
        var digest: ByteArray? = null
        try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(salt, "HmacSHA256"))
            digest = mac.doFinal(plain)
            return Base64.getEncoder().encodeToString(digest)
        } finally {
            SecretBytes.wipe(plain)
            if (digest != null) SecretBytes.wipe(digest)
        }
    }

    /**
     * کلید سایت: دامنهٔ میزبان اگر بود، وگرنه نام سرویس/بانک/پلتفرم، وگرنه عنوان.
     * عنوان با `PersianText.normalize` نرمال می‌شود تا «گیمیل» و «گیمل» یکی شوند.
     */
    private fun siteKey(item: AuditItem): String {
        val fromUrl = item.url?.let(::hostOf)
        if (!fromUrl.isNullOrEmpty()) return fromUrl

        val raw = item.title.ifBlank { item.username.orEmpty() }
        return PersianText.normalize(raw).lowercase(Locale.ROOT)
    }

    /** استخراج میزبان از URL بدون import کردن کلاس‌های شبکه. */
    private fun hostOf(url: String): String? {
        val withoutScheme = url.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("HTTPS://")
            .removePrefix("HTTP://")
        if (withoutScheme.isEmpty()) return null
        val host = withoutScheme.substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            // userinfo
            .substringAfterLast('@')
            .substringBefore(':')
        if (host.isEmpty()) return null
        return host.removePrefix("www.").lowercase(Locale.ROOT)
    }

    private fun normalizeUser(username: String?): String =
        username.orEmpty().trim().lowercase(Locale.ROOT)

    /**
     * آیا این آیتم ۲FA دارد؟
     *
     * سه راه پذیرفته می‌شود:
     *  ۱. کاربر خودش در فرم تیک «۲FA فعال است» زده.
     *  ۲. یک حساب TOTP مستقیماً به این آیتم وصل است (`itemId`).
     *  ۳. یک حساب TOTP بدون پیوند، نام سرویس یا نام حسابش با این آیتم می‌خواند —
     *     چون در فاز ۶ حساب‌ها با `itemId = null` ذخیره می‌شوند و بی این قاعده
     *     همهٔ حساب‌ها برای همیشه «بدون ۲FA» می‌ماندند.
     */
    private fun hasTwoFactor(item: AuditItem, links: List<TotpLink>): Boolean {
        if (item.twoFactorClaimed == true) return true

        val title = PersianText.normalize(item.title).lowercase(Locale.ROOT)
        val user = normalizeUser(item.username)

        return links.any { link ->
            when {
                link.itemId == item.id -> true
                link.itemId != null -> false
                else -> {
                    val issuer = PersianText.normalize(link.issuer).lowercase(Locale.ROOT)
                    val account = normalizeUser(link.accountName)
                    (title.isNotEmpty() && issuer.isNotEmpty() && issuer == title) ||
                        (user.isNotEmpty() && account.isNotEmpty() && account == user)
                }
            }
        }
    }
}
