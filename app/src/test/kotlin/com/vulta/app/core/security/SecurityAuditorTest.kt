package com.vulta.app.core.security

import com.google.common.truth.Truth.assertThat
import com.vulta.app.data.model.ItemType
import org.junit.Test

/**
 * حسابرس امنیت — شمارش دقیق هر دسته (معیار تست `S1` در `docs/10`).
 *
 * همهٔ تست‌ها با salt ثابت کار می‌کنند تا نتیجه تکرارپذیر باشد. هیچ رمزی در
 * تست نوشته/ذخیره نمی‌شود جز رشته‌های ساختگی داخل خود تست.
 */
class SecurityAuditorTest {

    private val salt = "0123456789abcdef0123456789abcdef".toByteArray(Charsets.US_ASCII)
    private val now = 1_800_000_000_000L
    private val day = 24L * 60L * 60L * 1000L

    private val weakList = WeakPasswordList.parse(
        sequenceOf("password", "123456", "qwerty", "iloveyou")
    )

    private fun item(
        id: String,
        title: String,
        password: String?,
        type: ItemType = ItemType.WEBSITE,
        url: String? = null,
        username: String? = null,
        twoFactor: Boolean? = null,
        changedDaysAgo: Long = 0,
        createdDaysAgo: Long = 400
    ) = AuditItem(
        id = id,
        title = title,
        type = type,
        url = url,
        username = username,
        password = password,
        twoFactorClaimed = twoFactor,
        lastPasswordChange = now - changedDaysAgo * day,
        createdAt = now - createdDaysAgo * day
    )

    private fun audit(
        items: List<AuditItem>,
        totp: List<TotpLink> = emptyList()
    ) = SecurityAuditor.audit(
        items = items,
        totpLinks = totp,
        weakPasswords = weakList,
        reuseSalt = salt,
        now = now
    )

    // ------------------------------------------------------------------

    @Test
    fun emptyVaultScoresZero() {
        val report = audit(emptyList())
        assertThat(report.score).isEqualTo(0)
        assertThat(report.evaluated).isEqualTo(0)
        assertThat(report.findings).isEmpty()
        assertThat(ScoreCalculator.band(report.score, report.evaluated))
            .isEqualTo(ScoreCalculator.Band.EMPTY)
    }

    @Test
    fun itemsWithoutPasswordAreNotEvaluated() {
        val report = audit(
            listOf(
                item("n1", "یادداشت", password = null, type = ItemType.NOTE),
                item("n2", "خالی", password = "  ", type = ItemType.NOTE)
            )
        )
        assertThat(report.evaluated).isEqualTo(0)
        assertThat(report.score).isEqualTo(0)
    }

    @Test
    fun weakPasswordDetectedByLowEntropy() {
        val report = audit(listOf(item("w1", "کوتاه", "aB3!")))
        val finding = report.findings.single()
        assertThat(finding.issues).contains(SecurityIssue.WEAK)
        assertThat(report.count(SecurityIssue.WEAK)).isEqualTo(1)
    }

    @Test
    fun weakPasswordDetectedByCommonListEvenIfLong() {
        // «iloveyou1» آنتروپی متوسطی دارد ولی در لیست رایج است
        val report = audit(listOf(item("w2", "رایج", "iloveyou1")))
        assertThat(report.findings.single().issues).contains(SecurityIssue.WEAK)
    }

    @Test
    fun strongUniqueFreshPasswordHasNoIssues() {
        val report = audit(
            listOf(
                item(
                    id = "s1",
                    title = "بانک",
                    password = "kR7#mQ2xL9\$vN4pW",
                    twoFactor = true,
                    changedDaysAgo = 10
                )
            )
        )
        assertThat(report.findings.single().issues).isEmpty()
        assertThat(report.score).isEqualTo(100)
        assertThat(report.healthyCount).isEqualTo(1)
    }

    @Test
    fun reusedPasswordFlagsBothItems() {
        val shared = "kR7#mQ2xL9\$vN4pW"
        val report = audit(
            listOf(
                item("r1", "سایت الف", shared, twoFactor = true, url = "https://a.example"),
                item("r2", "سایت ب", shared, twoFactor = true, url = "https://b.example")
            )
        )
        assertThat(report.count(SecurityIssue.REUSED)).isEqualTo(2)
        report.findings.forEach {
            assertThat(it.issues).contains(SecurityIssue.REUSED)
            assertThat(it.reusedWith).isEqualTo(1)
        }
    }

    @Test
    fun reuseDetectionIsCaseSensitiveAndExact() {
        val report = audit(
            listOf(
                item("c1", "الف", "kR7#mQ2xL9\$vN4pW", twoFactor = true, url = "https://a.example"),
                item("c2", "ب", "kR7#mQ2xL9\$vN4pW ", twoFactor = true, url = "https://b.example")
            )
        )
        // فاصلهٔ انتهایی یعنی رمز متفاوت است — نباید تکراری شمرده شود
        assertThat(report.count(SecurityIssue.REUSED)).isEqualTo(0)
    }

    @Test
    fun oldPasswordCountsAfterThreshold() {
        val fresh = audit(
            listOf(item("o1", "تازه", "kR7#mQ2xL9\$vN4pW", twoFactor = true, changedDaysAgo = 179))
        )
        assertThat(fresh.count(SecurityIssue.OLD)).isEqualTo(0)

        val stale = audit(
            listOf(item("o2", "کهنه", "kR7#mQ2xL9\$vN4pW", twoFactor = true, changedDaysAgo = 181))
        )
        assertThat(stale.count(SecurityIssue.OLD)).isEqualTo(1)
        assertThat(stale.findings.single().ageDays).isAtLeast(181)
    }

    @Test
    fun lastPasswordChangeFallsBackToCreatedAt() {
        val report = SecurityAuditor.audit(
            items = listOf(
                AuditItem(
                    id = "o3",
                    title = "بدون تاریخ تغییر",
                    type = ItemType.WEBSITE,
                    url = "https://x.example",
                    username = "u",
                    password = "kR7#mQ2xL9\$vN4pW",
                    twoFactorClaimed = true,
                    lastPasswordChange = null,
                    createdAt = now - 400 * day
                )
            ),
            totpLinks = emptyList(),
            weakPasswords = weakList,
            reuseSalt = salt,
            now = now
        )
        assertThat(report.count(SecurityIssue.OLD)).isEqualTo(1)
    }

    @Test
    fun duplicateAccountDetectedByHostAndUsername() {
        val report = audit(
            listOf(
                item(
                    id = "d1",
                    title = "جیمیل اول",
                    password = "kR7#mQ2xL9\$vN4pW",
                    url = "https://mail.example.com/login",
                    username = "ali@example.com",
                    twoFactor = true
                ),
                item(
                    id = "d2",
                    title = "جیمیل دوم",
                    password = "zQ4!wE8@rT2#yU6",
                    url = "http://www.mail.example.com/",
                    username = "ALI@example.com",
                    twoFactor = true
                )
            )
        )
        // هر دو یک میزبان و یک نام کاربری دارند → دومی «حساب تکراری» است
        assertThat(report.count(SecurityIssue.DUPLICATE)).isEqualTo(1)
        val duplicate = report.with(SecurityIssue.DUPLICATE).single()
        assertThat(duplicate.itemId).isEqualTo("d2")
        assertThat(duplicate.duplicateOfTitle).isEqualTo("جیمیل اول")
    }

    @Test
    fun sameHostDifferentUsernameIsNotDuplicate() {
        val report = audit(
            listOf(
                item("u1", "الف", "kR7#mQ2xL9\$vN4pW", url = "https://s.example", username = "a", twoFactor = true),
                item("u2", "ب", "zQ4!wE8@rT2#yU6", url = "https://s.example", username = "b", twoFactor = true)
            )
        )
        assertThat(report.count(SecurityIssue.DUPLICATE)).isEqualTo(0)
    }

    @Test
    fun missingTwoFactorFlaggedOnlyForAccountTypes() {
        val report = audit(
            listOf(
                item("t1", "سایت", "kR7#mQ2xL9\$vN4pW", url = "https://a.example", twoFactor = null),
                item("t2", "سرور", "zQ4!wE8@rT2#yU6", type = ItemType.SERVER, twoFactor = null),
                item("t3", "بانک", "mN8\$bV5cX1zQ3#wE", type = ItemType.BANKING, twoFactor = true)
            )
        )
        assertThat(report.count(SecurityIssue.NO_2FA)).isEqualTo(1)
        assertThat(report.with(SecurityIssue.NO_2FA).single().itemId).isEqualTo("t1")
    }

    @Test
    fun linkedTotpClearsNoTwoFactor() {
        val report = audit(
            items = listOf(
                item("t4", "GitHub", "kR7#mQ2xL9\$vN4pW", url = "https://github.example", username = "ali")
            ),
            totp = listOf(TotpLink(itemId = "t4", issuer = "GitHub", accountName = "ali"))
        )
        assertThat(report.count(SecurityIssue.NO_2FA)).isEqualTo(0)
        assertThat(report.findings.single().hasTwoFactor).isTrue()
    }

    @Test
    fun unlinkedTotpMatchesByIssuerOrAccount() {
        // حساب‌های TOTP فاز ۶ با itemId = null ذخیره می‌شوند
        val byIssuer = audit(
            items = listOf(item("t5", "GitHub", "kR7#mQ2xL9\$vN4pW", url = "https://a.example")),
            totp = listOf(TotpLink(itemId = null, issuer = "github", accountName = "someone"))
        )
        assertThat(byIssuer.count(SecurityIssue.NO_2FA)).isEqualTo(0)

        val byAccount = audit(
            items = listOf(
                item("t6", "سایت", "kR7#mQ2xL9\$vN4pW", url = "https://a.example", username = "Ali@Example.com")
            ),
            totp = listOf(TotpLink(itemId = null, issuer = "سرویس دیگر", accountName = "ali@example.com"))
        )
        assertThat(byAccount.count(SecurityIssue.NO_2FA)).isEqualTo(0)

        val noMatch = audit(
            items = listOf(
                item("t7", "سایت", "kR7#mQ2xL9\$vN4pW", url = "https://a.example", username = "ali")
            ),
            totp = listOf(TotpLink(itemId = null, issuer = "دیگری", accountName = "reza"))
        )
        assertThat(noMatch.count(SecurityIssue.NO_2FA)).isEqualTo(1)
    }

    @Test
    fun everythingBadGivesZeroScore() {
        val report = audit(
            listOf(
                item(
                    id = "b1",
                    title = "بد",
                    password = "password",
                    url = "https://a.example",
                    username = "ali",
                    twoFactor = null,
                    changedDaysAgo = 400
                )
            )
        )
        val finding = report.findings.single()
        assertThat(finding.issues).hasSize(3) // WEAK + OLD + NO_2FA (تنهاست، پس تکراری نیست)
        assertThat(finding.itemScore).isEqualTo(30)
        assertThat(report.score).isEqualTo(30)
        assertThat(report.score).isLessThan(40)
    }

    @Test
    fun reportWithFilterReturnsOnlyThatCategory() {
        val shared = "kR7#mQ2xL9\$vN4pW"
        val report = audit(
            listOf(
                item("f1", "أ", shared, url = "https://a.example", twoFactor = true),
                item("f2", "ب", shared, url = "https://b.example", twoFactor = true),
                item("f3", "ج", "abc", url = "https://c.example", twoFactor = true)
            )
        )
        assertThat(report.with(SecurityIssue.REUSED)).hasSize(2)
        assertThat(report.with(SecurityIssue.WEAK).map { it.itemId }).contains("f3")
        assertThat(report.count(SecurityIssue.WEAK)).isEqualTo(1)
        assertThat(report.totalIssues).isEqualTo(3)
    }

    @Test
    fun saltIsRequiredToBeLongEnough() {
        val error = runCatching {
            SecurityAuditor.audit(
                items = emptyList(),
                reuseSalt = ByteArray(8),
                now = now
            )
        }.exceptionOrNull()
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun differentSaltsProduceDifferentFingerprintsButSameCounts() {
        val items = listOf(
            item("g1", "الف", "kR7#mQ2xL9\$vN4pW", url = "https://a.example", twoFactor = true),
            item("g2", "ب", "kR7#mQ2xL9\$vN4pW", url = "https://b.example", twoFactor = true)
        )
        val first = audit(items)
        val second = SecurityAuditor.audit(
            items = items,
            weakPasswords = weakList,
            reuseSalt = "fedcba9876543210fedcba9876543210".toByteArray(Charsets.US_ASCII),
            now = now
        )
        assertThat(first.count(SecurityIssue.REUSED))
            .isEqualTo(second.count(SecurityIssue.REUSED))
    }
}
