package com.vulta.app.core.autofill

/**
 * تشخیص نقش فیلدها — بدون اندروید، پس قابل تست واحد.
 *
 * ⚠️ ثابت‌های `InputType` عمداً دستی تعریف شده‌اند، نه با import
 * `android.text.InputType`: در تست JVM اندروید stub است و همه‌اش صفر برمی‌گردد،
 * پس تست «رمز تشخیص داده شد» همیشه شکست می‌خورد یا همیشه می‌گذشت. اعداد زیر
 * مقادیر رسمی پلتفرم‌اند.
 */
object FieldClassifier {

    // android.text.InputType
    private const val MASK_CLASS = 0x0000000F
    private const val MASK_VARIATION = 0x00000FF0

    private const val CLASS_TEXT = 0x00000001
    private const val CLASS_NUMBER = 0x00000002

    private const val TEXT_VARIATION_PASSWORD = 0x00000080
    private const val TEXT_VARIATION_VISIBLE_PASSWORD = 0x00000090
    private const val TEXT_VARIATION_WEB_PASSWORD = 0x000000E0
    private const val NUMBER_VARIATION_PASSWORD = 0x00000010

    // android.view.View.AUTOFILL_HINT_* (حروف کوچک، بدون جداکننده)
    private const val HINT_USERNAME = "username"
    private const val HINT_PASSWORD = "password"
    private const val HINT_EMAIL = "emailaddress"
    private const val HINT_NEW_PASSWORD = "newpassword"

    /**
     * واژه‌های رمز — بدون «pass» تنها.
     *
     * اگر «pass» را می‌پذیرفتیم، فیلد `passportNumber` هم رمز تشخیص داده می‌شد
     * (آیتم هویت!) و رمز حساب جای شمارهٔ گذرنامه پر می‌شد.
     */
    private val PASSWORD_WORDS = listOf("password", "passwd", "pwd", "رمز", "گذرواژه")

    private val USERNAME_WORDS = listOf(
        "username", "userid", "user", "login", "email", "mail", "account",
        "identifier", "phone", "نام کاربری", "شناسه", "ایمیل", "موبایل", "تلفن"
    )

    /**
     * واژه‌های OTP — عمداً **فهرست بسته**.
     *
     * اگر «code» یا «securitycode» را می‌پذیرفتیم، فیلد کد پستی و CVV هم OTP
     * تشخیص داده می‌شد و کاربر کد یک‌بارمصرف را جای کد پستی می‌دید.
     */
    private val OTP_WORDS = listOf(
        "otp", "totp", "2fa", "mfa", "onetime", "twofactor", "authcode",
        "verificationcode", "smsotpcode", "smscode",
        "کدیگبارمصرف", "کدیکبارمصرف", "کدتأیید", "کدتایید"
    )

    /** آیا فیلد از نوع رمز است (بر اساس `inputType` واقعی پلتفرم)؟ */
    fun isPasswordInput(inputType: Int): Boolean {
        val klass = inputType and MASK_CLASS
        val variation = inputType and MASK_VARIATION
        return when (klass) {
            CLASS_TEXT -> variation == TEXT_VARIATION_PASSWORD ||
                variation == TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == TEXT_VARIATION_WEB_PASSWORD

            CLASS_NUMBER -> variation == NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    /**
     * نقش یک فیلد. ترتیب بررسی مهم است: OTP اول (چون فیلد کد گاهی
     * `password` هم تایپ شده)، بعد رمز، بعد نام کاربری.
     */
    fun classify(field: FieldSpec): FieldRole {
        val hint = normalize(field.hint)

        if (hint.isNotEmpty() && OTP_WORDS.any { hint.contains(it) }) return FieldRole.OTP

        if (hint == HINT_PASSWORD || hint == HINT_NEW_PASSWORD) return FieldRole.PASSWORD
        if (isPasswordInput(field.inputType)) return FieldRole.PASSWORD
        // «passportnumber» شامل «pass» نیست چون «pass» تنها پذیرفته نمی‌شود
        if (hint.isNotEmpty() && PASSWORD_WORDS.any { hint.contains(it) }) return FieldRole.PASSWORD

        if (hint == HINT_USERNAME) return FieldRole.USERNAME
        // «email» تنها هم ایمیل است؛ برچسب دقیق‌تر کمک می‌کند UI درست حرف بزند
        if (hint == HINT_EMAIL || hint == "email") return FieldRole.EMAIL
        if (hint.isNotEmpty() && USERNAME_WORDS.any { hint.contains(it) }) return FieldRole.USERNAME

        return FieldRole.OTHER
    }

    /**
     * انتخاب فیلدهای یک صفحه برای پر کردن.
     *
     * قاعدهٔ «نام کاربری = آخرین فیلد نام‌کاربری **پیش از** رمز»: در فرم‌هایی که
     * فیلد جستجو یا ایمیل بازیابی هم دارند، اولین فیلد اغلب جستجو است و اگر
     * آن را پر کنیم، نام کاربری سر جای خودش نمی‌رود.
     */
    fun select(page: AutofillPage): SelectedFields {
        val usable = page.fields.filter { it.isEnabled && it.isVisible }

        val password = usable.firstOrNull {
            it.isFocused && classify(it) == FieldRole.PASSWORD
        } ?: usable.firstOrNull { classify(it) == FieldRole.PASSWORD }

        val passwordIndex = password?.let { usable.indexOf(it) } ?: usable.size

        val username = usable.withIndex()
            .filter { (index, field) ->
                index < passwordIndex &&
                    classify(field).let { it == FieldRole.USERNAME || it == FieldRole.EMAIL }
            }
            .lastOrNull()
            ?.value
            ?: usable.firstOrNull {
                classify(it) == FieldRole.USERNAME || classify(it) == FieldRole.EMAIL
            }

        val otp = usable.firstOrNull { classify(it) == FieldRole.OTP }

        return SelectedFields(username = username, password = password, otp = otp)
    }

    /** نتیجهٔ انتخاب — هر سه می‌توانند null باشند (فرم ناشناخته). */
    data class SelectedFields(
        val username: FieldSpec?,
        val password: FieldSpec?,
        val otp: FieldSpec? = null
    ) {
        /** فرمی که ارزش پیشنهاد دارد: یا رمز دارد یا نام کاربری. */
        val isFillable: Boolean get() = password != null || username != null
    }

    /**
     * نرمال‌سازی برای تطبیق کلمه: کوچک، بدون فاصله/خط‌تیره/زیرخط/نقطه.
     *
     * «user-name»، «user_name» و «userName» باید یکی شوند — و فارسی هم که
     * فاصلهٔ مجازی/نیم‌فاصله دارد.
     */
    fun normalize(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch.isLetterOrDigit()) sb.append(ch.lowercaseChar())
        }
        return sb.toString()
    }
}
