package com.vulta.app.core.autofill

import com.google.common.truth.Truth.assertThat
import com.vulta.app.core.security.AuditItem
import com.vulta.app.data.model.ItemType
import org.junit.Test

/**
 * تطبیق Autofill — ستون فقرات قاعدهٔ ضد فیشینگ (`FR-AFL-05`، تست `SEC15`).
 *
 * هر تستی که می‌گوید «پیشنهاد نشد» به‌اندازهٔ تستی که می‌گوید «پیشنهاد شد»
 * مهم است: مثبت کاذب یعنی رمز در سایت اشتباه؛ منفی کاذب فقط یعنی کاربر دستی
 * تایپ می‌کند.
 */
class AutofillMatcherTest {

    private fun item(
        id: String,
        title: String,
        url: String?,
        username: String? = "ali",
        password: String? = "kR7#mQ2xL9\$vN4pW"
    ) = AuditItem(
        id = id,
        title = title,
        type = ItemType.WEBSITE,
        url = url,
        username = username,
        password = password,
        twoFactorClaimed = false,
        lastPasswordChange = null,
        createdAt = 0L
    )

    private fun page(host: String) = AutofillPage(
        target = AutofillTarget.Web(host),
        fields = emptyList()
    )

    private fun appPage(packageName: String) = AutofillPage(
        target = AutofillTarget.App(packageName, AutofillMatcher.appKeyOf(packageName)),
        fields = emptyList()
    )

    // --- تطبیق دامنه -------------------------------------------------------

    @Test
    fun exactHostMatches() {
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(item("1", "بانک", "https://bank.example/login"))
        )
        assertThat(result).hasSize(1)
        assertThat(result.single().reason).isEqualTo(MatchReason.DOMAIN)
        assertThat(result.single().domainVerified).isTrue()
    }

    @Test
    fun wwwPrefixIsIgnored() {
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(item("1", "بانک", "https://www.bank.example/"))
        )
        assertThat(result.single().reason).isEqualTo(MatchReason.DOMAIN)
    }

    @Test
    fun subdomainMatchesSameSite() {
        val result = AutofillMatcher.match(
            page("login.example.com"),
            listOf(item("1", "سرویس", "https://example.com/"))
        )
        assertThat(result.single().reason).isEqualTo(MatchReason.SUBDOMAIN)
        assertThat(result.single().domainVerified).isTrue()
    }

    @Test
    fun differentDomainIsNeverOffered() {
        // قلب ضد فیشینگ: example-bank.com شبیه مثال است ولی دامنهٔ دیگری است
        val result = AutofillMatcher.match(
            page("example-bank.com"),
            listOf(item("1", "بانک", "https://example.com/login"))
        )
        assertThat(result).isEmpty()
    }

    @Test
    fun lookalikeUnicodeDomainIsNeverOffered() {
        // «а» سیریلیک به‌جای «a» لاتین
        val result = AutofillMatcher.match(
            page("b\u0430nk.example"),
            listOf(item("1", "بانک", "https://bank.example/"))
        )
        assertThat(result).isEmpty()
    }

    @Test
    fun itemWithoutUrlIsNotOfferedOnWeb() {
        // عنوان شبیه است، ولی چیزی برای تأیید نیست
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(item("1", "bank.example", null))
        )
        assertThat(result).isEmpty()
    }

    @Test
    fun userinfoTrickIsRejected() {
        // https://bank.example@evil.com  →  میزبان واقعی evil.com است
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(item("1", "بانک", "https://bank.example@evil.com/"))
        )
        assertThat(result).isEmpty()
    }

    @Test
    fun multipleMatchesAreSortedByTrustThenTitle() {
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(
                item("2", "ب", "https://login.bank.example/"),
                item("1", "آ", "https://bank.example/"),
                item("3", "ت", "https://other.example/")
            )
        )
        assertThat(result.map { it.itemId }).containsExactly("1", "2").inOrder()
        assertThat(result.first().reason).isEqualTo(MatchReason.DOMAIN)
    }

    @Test
    fun candidatesAreCapped() {
        val items = (1..12).map { index ->
            item(index.toString(), "سایت $index", "https://bank.example/")
        }
        val result = AutofillMatcher.match(page("bank.example"), items)
        assertThat(result).hasSize(AutofillMatcher.MAX_CANDIDATES)
    }

    @Test
    fun itemsWithoutPasswordAreNeverOffered() {
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(
                item("1", "بدون رمز", "https://bank.example/", password = null),
                item("2", "رمز خالی", "https://bank.example/", password = "  ")
            )
        )
        assertThat(result).isEmpty()
    }

    // --- اپ native ---------------------------------------------------------

    @Test
    fun appKeyIsDerivedFromPackage() {
        assertThat(AutofillMatcher.appKeyOf("com.instagram.android")).isEqualTo("instagram")
        assertThat(AutofillMatcher.appKeyOf("ir.dakhlyar.app")).isEqualTo("dakhlyar")
        assertThat(AutofillMatcher.appKeyOf("com.a.b")).isNull()
        assertThat(AutofillMatcher.appKeyOf(null)).isNull()
        assertThat(AutofillMatcher.appKeyOf("single")).isNull()
    }

    @Test
    fun appMatchesByHostWhenUrlPresent() {
        val result = AutofillMatcher.match(
            appPage("com.instagram.android"),
            listOf(item("1", "اینستاگرام", "https://www.instagram.com/"))
        )
        assertThat(result.single().reason).isEqualTo(MatchReason.APP_NAME)
        assertThat(result.single().domainVerified).isFalse()
    }

    @Test
    fun appWithUnrelatedUrlIsNotOffered() {
        // هیچ چیزی در آدرس با نام اپ نمی‌خواند → حدس نزن
        val result = AutofillMatcher.match(
            appPage("com.instagram.android"),
            listOf(item("1", "بانک", "https://bank.example/"))
        )
        assertThat(result).isEmpty()
    }

    @Test
    fun appMatchesByTitleWhenItemHasNoUrl() {
        val result = AutofillMatcher.match(
            appPage("com.instagram.android"),
            listOf(item("1", "Instagram", null))
        )
        assertThat(result.single().reason).isEqualTo(MatchReason.NO_DOMAIN)
    }

    @Test
    fun unknownTargetGivesNoCandidates() {
        val result = AutofillMatcher.match(
            AutofillPage(target = AutofillTarget.Unknown, fields = emptyList()),
            listOf(item("1", "بانک", "https://bank.example/"))
        )
        assertThat(result).isEmpty()
    }

    // --- تعیین مقصد --------------------------------------------------------

    @Test
    fun targetIsWebWhenDomainIsReported() {
        val target = AutofillTargets.of("com.android.chrome", "bank.example")
        assertThat(target).isInstanceOf(AutofillTarget.Web::class.java)
        assertThat((target as AutofillTarget.Web).host).isEqualTo("bank.example")
    }

    @Test
    fun browserWithoutDomainGivesNoTarget() {
        // مرورگری که webDomain نمی‌دهد: حدس زدن با نام اپ = نشت رمز
        val target = AutofillTargets.of("com.android.chrome", null)
        assertThat(target).isEqualTo(AutofillTarget.Unknown)
    }

    @Test
    fun nativeAppBecomesAppTarget() {
        val target = AutofillTargets.of("com.instagram.android", null)
        assertThat(target).isInstanceOf(AutofillTarget.App::class.java)
        assertThat((target as AutofillTarget.App).appKey).isEqualTo("instagram")
    }

    @Test
    fun missingPackageGivesNoTarget() {
        assertThat(AutofillTargets.of(null, null)).isEqualTo(AutofillTarget.Unknown)
        assertThat(AutofillTargets.of("  ", null)).isEqualTo(AutofillTarget.Unknown)
    }

    // --- TOTP --------------------------------------------------------------

    @Test
    fun linkedTotpIsAttachedToCandidate() {
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(item("1", "بانک", "https://bank.example/")),
            totpLinks = listOf(
                TotpSecret(
                    itemId = "1",
                    issuer = "بانک",
                    accountName = "ali",
                    secretBase32 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"
                )
            )
        )
        assertThat(result.single().totpSecretBase32).isNotNull()
        assertThat(result.single().totpDigits).isEqualTo(6)
    }

    @Test
    fun unlinkedTotpMatchesByIssuer() {
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(item("1", "بانک", "https://bank.example/")),
            totpLinks = listOf(
                TotpSecret(
                    itemId = null,
                    issuer = "بانک",
                    accountName = "someone-else",
                    secretBase32 = "JBSWY3DPEHPK3PXP"
                )
            )
        )
        assertThat(result.single().totpSecretBase32).isEqualTo("JBSWY3DPEHPK3PXP")
    }

    @Test
    fun totpOfAnotherItemIsNotAttached() {
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(item("1", "بانک", "https://bank.example/")),
            totpLinks = listOf(
                TotpSecret(
                    itemId = "another",
                    issuer = "دیگری",
                    accountName = "reza",
                    secretBase32 = "JBSWY3DPEHPK3PXP"
                )
            )
        )
        assertThat(result.single().totpSecretBase32).isNull()
    }

    @Test
    fun candidateCarriesTitleAndUsername() {
        val result = AutofillMatcher.match(
            page("bank.example"),
            listOf(item("1", "", "https://bank.example/", username = "ali@example.com"))
        )
        // عنوان خالی → نام کاربری به‌عنوان عنوان نمایش داده می‌شود
        assertThat(result.single().title).isEqualTo("ali@example.com")
        assertThat(result.single().username).isEqualTo("ali@example.com")
    }
}
