package com.vulta.app.core.totp

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * تجزیه‌ی `otpauth://` — همان چیزی که از QR یا پیست کاربر می‌آید.
 *
 * رد کردن‌ها عمداً سخت‌گیرانه تست می‌شوند: secret اشتباه یعنی کاربر همیشه کد
 * غلط می‌بیند و دنبال باگ در جای دیگر می‌گردد.
 */
class OtpAuthUriTest {

    @Test
    fun parsesStandardGoogleStyleUri() {
        val result = OtpAuthUri.parse(
            "otpauth://totp/Google:john.doe@gmail.com?secret=JBSWY3DPEHPK3PXP&issuer=Google"
        )
        assertThat(result).isInstanceOf(OtpAuthUri.Result.Ok::class.java)
        val parsed = (result as OtpAuthUri.Result.Ok).parsed
        assertThat(parsed.issuer).isEqualTo("Google")
        assertThat(parsed.accountName).isEqualTo("john.doe@gmail.com")
        assertThat(parsed.secretBase32).isEqualTo("JBSWY3DPEHPK3PXP")
        assertThat(parsed.digits).isEqualTo(6)
        assertThat(parsed.period).isEqualTo(30)
        assertThat(parsed.algorithm).isEqualTo(TotpEngine.Algorithm.SHA1)
    }

    @Test
    fun parsesEncodedLabelAndExtraParams() {
        val result = OtpAuthUri.parse(
            "otpauth://totp/ACME%20Co:user%40example.com" +
                "?secret=jbswy3dpehpk3pxp&issuer=ACME%20Co&digits=8&period=60&algorithm=SHA256"
        )
        val parsed = (result as OtpAuthUri.Result.Ok).parsed
        assertThat(parsed.issuer).isEqualTo("ACME Co")
        assertThat(parsed.accountName).isEqualTo("user@example.com")
        assertThat(parsed.secretBase32).isEqualTo("JBSWY3DPEHPK3PXP")
        assertThat(parsed.digits).isEqualTo(8)
        assertThat(parsed.period).isEqualTo(60)
        assertThat(parsed.algorithm).isEqualTo(TotpEngine.Algorithm.SHA256)
    }

    @Test
    fun labelWithoutColonUsesIssuerParam() {
        val result = OtpAuthUri.parse(
            "otpauth://totp/john.doe?secret=JBSWY3DPEHPK3PXP&issuer=GitHub"
        )
        val parsed = (result as OtpAuthUri.Result.Ok).parsed
        assertThat(parsed.issuer).isEqualTo("GitHub")
        assertThat(parsed.accountName).isEqualTo("john.doe")
    }

    @Test
    fun rejectsHotp() {
        val result = OtpAuthUri.parse("otpauth://hotp/Test:user?secret=JBSWY3DPEHPK3PXP&counter=1")
        assertThat(result).isInstanceOf(OtpAuthUri.Result.Invalid::class.java)
        assertThat((result as OtpAuthUri.Result.Invalid).reason)
            .isEqualTo(OtpAuthUri.Reason.UNSUPPORTED_TYPE)
    }

    @Test
    fun rejectsMissingOrBadSecret() {
        val noSecret = OtpAuthUri.parse("otpauth://totp/Test:user?issuer=Test")
        assertThat((noSecret as OtpAuthUri.Result.Invalid).reason)
            .isEqualTo(OtpAuthUri.Reason.MISSING_SECRET)

        val badSecret = OtpAuthUri.parse("otpauth://totp/Test:user?secret=not!base32")
        assertThat((badSecret as OtpAuthUri.Result.Invalid).reason)
            .isEqualTo(OtpAuthUri.Reason.BAD_SECRET)
    }

    @Test
    fun rejectsForeignQrContent() {
        val https = OtpAuthUri.parse("https://example.com")
        assertThat((https as OtpAuthUri.Result.Invalid).reason)
            .isEqualTo(OtpAuthUri.Reason.NOT_OTPAUTH)

        val wifi = OtpAuthUri.parse("WIFI:S:home;T:WPA;P:secret;;")
        assertThat((wifi as OtpAuthUri.Result.Invalid).reason)
            .isEqualTo(OtpAuthUri.Reason.NOT_OTPAUTH)

        val empty = OtpAuthUri.parse(null)
        assertThat((empty as OtpAuthUri.Result.Invalid).reason)
            .isEqualTo(OtpAuthUri.Reason.NOT_OTPAUTH)
    }

    @Test
    fun normalizesManualSecretInput() {
        assertThat(OtpAuthUri.normalizeSecret("jbsw y3dp ehpk 3pxp"))
            .isEqualTo("JBSWY3DPEHPK3PXP")
        assertThat(OtpAuthUri.normalizeSecret("JBSW-Y3DP-EHPK-3PXP"))
            .isEqualTo("JBSWY3DPEHPK3PXP")
        assertThat(OtpAuthUri.normalizeSecret("   ")).isNull()
        assertThat(OtpAuthUri.normalizeSecret("hello world")).isNull()
    }

    @Test
    fun configFromParsedUriIsUsable() {
        val result = OtpAuthUri.parse(
            "otpauth://totp/Test:user?secret=JBSWY3DPEHPK3PXP&digits=8&period=60"
        )
        val parsed = (result as OtpAuthUri.Result.Ok).parsed
        val code = TotpEngine.code(parsed.secretBase32, 1_000L, parsed.config())
        assertThat(code.length).isEqualTo(8)
    }
}
