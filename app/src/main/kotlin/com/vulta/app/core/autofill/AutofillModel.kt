package com.vulta.app.core.autofill

/**
 * نقش یک فیلد در فرم ورود.
 *
 * `OTHER` یعنی «دیدی، ولی کاری با آن نداریم» — عمداً به‌جای `null` تا آمار
 * تشخیص در تست قابل شمارش باشد.
 */
enum class FieldRole { USERNAME, PASSWORD, OTP, EMAIL, OTHER }

/**
 * یک فیلد فرم، **بی‌وابسته به اندروید**.
 *
 * چرا مدل جدا و نه `AssistStructure.ViewNode` مستقیم؟ چون منطق تصمیم‌گیری
 * (کدام فیلد نام کاربری است، کدام رمز، کدام کد یک‌بارمصرف) تنها بخشی از Autofill
 * است که می‌شود بدون دستگاه تست کرد. آداپتور اندروید
 * (`service/autofill/AutofillStructureReader`) این مدل را از ViewNode می‌سازد و
 * همهٔ تصمیم‌ها این‌جا و در [AutofillMatcher] گرفته می‌شوند.
 *
 * @param id شناسهٔ محلی (اندروید: `ViewNode.id`، در Map به `AutofillId` نگاشت می‌شود)
 * @param hint مقدار `autofillHints` یا `hint`/`contentDescription` فیلد
 * @param text متن فعلی فیلد — فقط برای تشخیص «خالی است یا نه»، هرگز لاگ نمی‌شود
 */
data class FieldSpec(
    val id: Int,
    val hint: String? = null,
    val className: String? = null,
    val inputType: Int = 0,
    val text: String? = null,
    val isFocused: Boolean = false,
    val isEnabled: Boolean = true,
    val isVisible: Boolean = true
)

/**
 * مقصد فرم.
 *
 * سه حالت، و تفاوتشان امنیتی است نه نمایشی:
 *  • [Web] دامنه دارد → تطبیق **فقط** با دامنه (قاعدهٔ ضد فیشینگ).
 *  • [App] اپ native است → دامنه‌ای برای مقایسه نیست؛ تطبیق ضعیف‌تر و
 *    با برچسب «بدون تأیید دامنه».
 *  • [Unknown] هیچ‌کدام → هیچ پیشنهادی نمی‌دهیم (خطای parse نباید به نشت داده
 *    تبدیل شود).
 */
sealed interface AutofillTarget {

    /** صفحهٔ وب. [host] باید از خودِ وب‌ویو بیاید، نه از عنوان صفحه. */
    data class Web(val host: String) : AutofillTarget

    /** اپ native. [appKey] از نام بستهٔ اپ مشتق می‌شود (مثلاً `instagram`). */
    data class App(val packageName: String, val appKey: String?) : AutofillTarget

    data object Unknown : AutofillTarget
}

/** صفحهٔ فرم: مقصد + فیلدهایش. */
data class AutofillPage(
    val target: AutofillTarget,
    val fields: List<FieldSpec>,
    /** آیا فرم داخل WebView است؟ (برای پیام «دامنه قابل تأیید نیست») */
    val inWebView: Boolean = false
) {
    val isEmpty: Boolean get() = fields.isEmpty()
}

/** دلیل تطبیق — UI بر اساسش برچسب می‌سازد و تست بر اساسش شمارش می‌کند. */
enum class MatchReason {
    /** دامنهٔ ذخیره‌شده با دامنهٔ صفحه یکی است (eTLD+1). قوی‌ترین حالت. */
    DOMAIN,

    /** زیردامنه/دامنهٔ والد — همان سایت، ولی نه دقیقاً همان میزبان. */
    SUBDOMAIN,

    /** اپ native: نام اپ در آدرس/عنوان آیتم پیدا شد. تأیید دامنه ندارد. */
    APP_NAME,

    /** آیتم اصلاً آدرس ندارد؛ فقط نام کاربری/عنوان با اپ می‌خواند. */
    NO_DOMAIN
}

/**
 * یک پیشنهاد آمادهٔ پر کردن.
 *
 * `password` این‌جا رمز خام است و **فقط در RAM** زندگی می‌کند تا در `Dataset`
 * گذاشته شود؛ هیچ‌جا نوشته، لاگ یا کش نمی‌شود.
 */
data class AutofillCandidate(
    val itemId: String,
    val title: String,
    val username: String?,
    val password: String,
    val reason: MatchReason,
    val totpSecretBase32: String? = null,
    val totpDigits: Int = 6,
    val totpPeriod: Int = 30,
    val totpAlgorithm: String = "SHA1"
) {
    /** دامنه تأیید شده؟ تنها حالت‌های [MatchReason.DOMAIN] و [MatchReason.SUBDOMAIN]. */
    val domainVerified: Boolean
        get() = reason == MatchReason.DOMAIN || reason == MatchReason.SUBDOMAIN
}
