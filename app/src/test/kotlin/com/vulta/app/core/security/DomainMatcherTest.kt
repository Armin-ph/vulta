package com.vulta.app.core.security

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * معیار پذیرش فاز ۵: «باز کردن `javascript:` مسدود است».
 *
 * این تست‌ها امنیتی‌اند: حذف یا آسان‌کردنشان بدون تصمیم صریح ممنوع.
 */
class DomainMatcherTest {

    @Test
    fun javascriptSchemeIsBlocked() {
        val result = DomainMatcher.parse("javascript:alert(1)")
        assertThat(result).isInstanceOf(DomainMatcher.Target.Blocked::class.java)
        assertThat((result as DomainMatcher.Target.Blocked).scheme).isEqualTo("javascript")
    }

    @Test
    fun dangerousSchemesAreBlocked() {
        listOf(
            "data:text/html;base64,PHNjcmlwdD4=",
            "intent://evil#Intent;scheme=https;end",
            "file:///sdcard/secret.txt",
            "content://com.other.provider/row/1",
            "blob:https://example.com/abc"
        ).forEach { raw ->
            assertThat(DomainMatcher.parse(raw))
                .isInstanceOf(DomainMatcher.Target.Blocked::class.java)
        }
    }

    @Test
    fun httpsUrlIsAllowed() {
        val result = DomainMatcher.parse("https://accounts.google.com/signin")
        assertThat(result).isInstanceOf(DomainMatcher.Target.Safe::class.java)
        assertThat((result as DomainMatcher.Target.Safe).host).isEqualTo("accounts.google.com")
    }

    @Test
    fun bareDomainGetsHttpsPrefix() {
        val result = DomainMatcher.parse("example.com/login")
        assertThat(result).isInstanceOf(DomainMatcher.Target.Safe::class.java)
        assertThat((result as DomainMatcher.Target.Safe).url).isEqualTo("https://example.com/login")
    }

    @Test
    fun hostWithPortIsNotMistakenForScheme() {
        val result = DomainMatcher.parse("example.com:8080/admin")
        assertThat(result).isInstanceOf(DomainMatcher.Target.Safe::class.java)
        assertThat((result as DomainMatcher.Target.Safe).host).isEqualTo("example.com")
    }

    @Test
    fun userinfoTrickDoesNotChangeRealHost() {
        assertThat(DomainMatcher.extractHost("https://apple.com@evil.example/login"))
            .isEqualTo("evil.example")
    }

    @Test
    fun emptyInputIsReportedAsEmpty() {
        assertThat(DomainMatcher.parse("   ")).isEqualTo(DomainMatcher.Target.Empty)
        assertThat(DomainMatcher.parse(null)).isEqualTo(DomainMatcher.Target.Empty)
    }

    @Test
    fun subdomainAndApexAreSameSite() {
        assertThat(DomainMatcher.isSameSite("accounts.google.com", "google.com")).isTrue()
        assertThat(DomainMatcher.isSameSite("www.example.co.uk", "example.co.uk")).isTrue()
    }

    @Test
    fun lookalikeDomainOnOtherSuffixIsNotSameSite() {
        assertThat(DomainMatcher.isSameSite("google.com", "google.com.evil.co")).isFalse()
        assertThat(DomainMatcher.isSameSite("paypal.com", "paypal.co")).isFalse()
    }

    @Test
    fun mixedCyrillicLatinHostIsSuspicious() {
        // «а» سیریلیک در ابتدای apple
        assertThat(DomainMatcher.hasSuspiciousCharacters("аpple.com")).isTrue()
    }

    @Test
    fun plainLatinHostIsNotSuspicious() {
        assertThat(DomainMatcher.hasSuspiciousCharacters("apple.com")).isFalse()
        assertThat(DomainMatcher.hasSuspiciousCharacters("xn--mgbaam7a8h.com")).isFalse()
    }

    @Test
    fun registrableDomainKeepsSecondLevelSuffix() {
        assertThat(DomainMatcher.registrableDomain("mail.example.co.uk"))
            .isEqualTo("example.co.uk")
        assertThat(DomainMatcher.registrableDomain("a.b.example.org"))
            .isEqualTo("example.org")
    }
}
