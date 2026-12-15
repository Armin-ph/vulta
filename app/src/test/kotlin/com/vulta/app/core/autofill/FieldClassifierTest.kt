package com.vulta.app.core.autofill

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * تشخیص نقش فیلد — تست `I5` در `docs/10` بدون AssistStructure واقعی.
 *
 * ثابت‌های `InputType` این‌جا عددی نوشته شده‌اند (همان مقادیر پلتفرم) چون در
 * تست JVM کلاس‌های اندروید stub هستند.
 */
class FieldClassifierTest {

    private val text = 0x00000001
    private val number = 0x00000002
    private val passwordVariation = 0x00000080
    private val webPasswordVariation = 0x000000E0
    private val numberPasswordVariation = 0x00000010

    private fun field(hint: String?, inputType: Int = text) =
        FieldSpec(id = 1, hint = hint, inputType = inputType)

    // --- رمز ---------------------------------------------------------------

    @Test
    fun passwordVariationsAreDetected() {
        assertThat(FieldClassifier.isPasswordInput(text or passwordVariation)).isTrue()
        assertThat(FieldClassifier.isPasswordInput(text or webPasswordVariation)).isTrue()
        assertThat(FieldClassifier.isPasswordInput(number or numberPasswordVariation)).isTrue()
        assertThat(FieldClassifier.isPasswordInput(text)).isFalse()
        assertThat(FieldClassifier.isPasswordInput(0)).isFalse()
    }

    @Test
    fun autofillHintPasswordWins() {
        assertThat(FieldClassifier.classify(field("password"))).isEqualTo(FieldRole.PASSWORD)
        assertThat(FieldClassifier.classify(field("newPassword"))).isEqualTo(FieldRole.PASSWORD)
    }

    @Test
    fun idEntryAloneIsEnough() {
        // خیلی از سایت‌ها autofillHints ندارند و فقط id دارند
        assertThat(FieldClassifier.classify(field("login_password"))).isEqualTo(FieldRole.PASSWORD)
        assertThat(FieldClassifier.classify(field("user_pwd"))).isEqualTo(FieldRole.PASSWORD)
    }

    @Test
    fun passportAndCvvAreNotPasswords() {
        assertThat(FieldClassifier.classify(field("passport_number"))).isEqualTo(FieldRole.OTHER)
        assertThat(FieldClassifier.classify(field("cvv"))).isEqualTo(FieldRole.OTHER)
        assertThat(FieldClassifier.classify(field("search_query"))).isEqualTo(FieldRole.OTHER)
    }

    // --- نام کاربری --------------------------------------------------------

    @Test
    fun usernameVariantsAreRecognised() {
        assertThat(FieldClassifier.classify(field("username"))).isEqualTo(FieldRole.USERNAME)
        assertThat(FieldClassifier.classify(field("user-name"))).isEqualTo(FieldRole.USERNAME)
        assertThat(FieldClassifier.classify(field("login_id"))).isEqualTo(FieldRole.USERNAME)
        assertThat(FieldClassifier.classify(field("phone"))).isEqualTo(FieldRole.USERNAME)
    }

    @Test
    fun emailIsLabelledAsEmail() {
        assertThat(FieldClassifier.classify(field("email"))).isEqualTo(FieldRole.EMAIL)
        assertThat(FieldClassifier.classify(field("emailAddress"))).isEqualTo(FieldRole.EMAIL)
    }

    // --- کد یک‌بارمصرف -----------------------------------------------------

    @Test
    fun otpFieldsAreDetected() {
        assertThat(FieldClassifier.classify(field("otp"))).isEqualTo(FieldRole.OTP)
        assertThat(FieldClassifier.classify(field("otp_code"))).isEqualTo(FieldRole.OTP)
        assertThat(FieldClassifier.classify(field("verification_code"))).isEqualTo(FieldRole.OTP)
        assertThat(FieldClassifier.classify(field("twofactor"))).isEqualTo(FieldRole.OTP)
        assertThat(FieldClassifier.classify(field("2fa"))).isEqualTo(FieldRole.OTP)
    }

    @Test
    fun postalCodeIsNotOtp() {
        // مهم‌ترین مثبت کاذب ممکن: کد پستی/امنیتی نباید OTP شمرده شود
        assertThat(FieldClassifier.classify(field("postal_code"))).isEqualTo(FieldRole.OTHER)
        assertThat(FieldClassifier.classify(field("security_code"))).isEqualTo(FieldRole.OTHER)
        assertThat(FieldClassifier.classify(field("zipcode"))).isEqualTo(FieldRole.OTHER)
    }

    @Test
    fun otpBeatsPasswordType() {
        // بعضی سایت‌ها فیلد کد را password تایپ می‌کنند
        val spec = FieldSpec(id = 1, hint = "otp", inputType = text or passwordVariation)
        assertThat(FieldClassifier.classify(spec)).isEqualTo(FieldRole.OTP)
    }

    // --- انتخاب فیلدهای صفحه ----------------------------------------------

    @Test
    fun usernameIsTheLastOneBeforePassword() {
        val page = AutofillPage(
            target = AutofillTarget.Web("bank.example"),
            fields = listOf(
                FieldSpec(id = 1, hint = "search"),
                FieldSpec(id = 2, hint = "email_recovery"),
                FieldSpec(id = 3, hint = "username"),
                FieldSpec(id = 4, hint = "password", inputType = text or passwordVariation)
            )
        )
        val selected = FieldClassifier.select(page)
        assertThat(selected.username?.id).isEqualTo(3)
        assertThat(selected.password?.id).isEqualTo(4)
        assertThat(selected.isFillable).isTrue()
    }

    @Test
    fun passwordOnlyFormStillFills() {
        val page = AutofillPage(
            target = AutofillTarget.Web("bank.example"),
            fields = listOf(
                FieldSpec(id = 9, hint = "password", inputType = text or passwordVariation)
            )
        )
        val selected = FieldClassifier.select(page)
        assertThat(selected.username).isNull()
        assertThat(selected.password?.id).isEqualTo(9)
        assertThat(selected.isFillable).isTrue()
    }

    @Test
    fun focusedPasswordWins() {
        val page = AutofillPage(
            target = AutofillTarget.Web("bank.example"),
            fields = listOf(
                FieldSpec(id = 1, hint = "password", inputType = text or passwordVariation),
                FieldSpec(
                    id = 2,
                    hint = "password",
                    inputType = text or passwordVariation,
                    isFocused = true
                )
            )
        )
        assertThat(FieldClassifier.select(page).password?.id).isEqualTo(2)
    }

    @Test
    fun disabledOrHiddenFieldsAreSkipped() {
        val page = AutofillPage(
            target = AutofillTarget.Web("bank.example"),
            fields = listOf(
                FieldSpec(
                    id = 1,
                    hint = "password",
                    inputType = text or passwordVariation,
                    isVisible = false
                ),
                FieldSpec(
                    id = 2,
                    hint = "username",
                    isEnabled = false
                )
            )
        )
        val selected = FieldClassifier.select(page)
        assertThat(selected.isFillable).isFalse()
    }

    @Test
    fun formWithoutLoginFieldsIsNotFillable() {
        val page = AutofillPage(
            target = AutofillTarget.Web("shop.example"),
            fields = listOf(
                FieldSpec(id = 1, hint = "search_query"),
                FieldSpec(id = 2, hint = "quantity", inputType = number)
            )
        )
        assertThat(FieldClassifier.select(page).isFillable).isFalse()
    }

    @Test
    fun otpFieldIsSelectedWhenPresent() {
        val page = AutofillPage(
            target = AutofillTarget.Web("bank.example"),
            fields = listOf(
                FieldSpec(id = 1, hint = "username"),
                FieldSpec(id = 2, hint = "password", inputType = text or passwordVariation),
                FieldSpec(id = 3, hint = "otp_code")
            )
        )
        assertThat(FieldClassifier.select(page).otp?.id).isEqualTo(3)
    }

    // --- نرمال‌سازی --------------------------------------------------------

    @Test
    fun normalizeStripsSeparatorsAndLowercases() {
        assertThat(FieldClassifier.normalize("User_Name-1")).isEqualTo("username1")
        assertThat(FieldClassifier.normalize("  Pass Word  ")).isEqualTo("password")
        assertThat(FieldClassifier.normalize(null)).isEmpty()
        assertThat(FieldClassifier.normalize("")).isEmpty()
    }
}
