package com.vulta.app.core.totp

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * معیار پذیرش فاز ۶: «RFC 6238 vectors پاس».
 *
 * جدول از RFC 6238 Appendix B (۸ رقم، هر سه الگوریتم) با همان بذرهایی که RFC
 * مشخص کرده. این تست مستقل از پیاده‌سازی است: اگر کسی الگوریتم را «بهینه» کند و
 * بشکند، همین‌جا لو می‌رود.
 */
class TotpEngineTest {

    // RFC 6238 Appendix B seeds
    private val seedSha1 = "12345678901234567890"
    private val seedSha256 = "12345678901234567890123456789012"
    private val seedSha512 =
        "1234567890123456789012345678901234567890123456789012345678901234"

    private val seedSha1B32 = Base32.encode(seedSha1.toByteArray(Charsets.US_ASCII))
    private val seedSha256B32 = Base32.encode(seedSha256.toByteArray(Charsets.US_ASCII))
    private val seedSha512B32 = Base32.encode(seedSha512.toByteArray(Charsets.US_ASCII))

    private fun code8(secret: String, seconds: Long, algorithm: TotpEngine.Algorithm): String =
        TotpEngine.code(
            secretBase32 = secret,
            timeMillis = seconds * 1000L,
            config = TotpEngine.Config(digits = 8, period = 30, algorithm = algorithm)
        )

    @Test
    fun rfc6238VectorsSha1() {
        val expected = mapOf(
            59L to "94287082",
            1111111109L to "07081804",
            1111111111L to "14050471",
            1234567890L to "89005924",
            2000000000L to "69279037",
            20000000000L to "65353130"
        )
        expected.forEach { (time, want) ->
            assertThat(code8(seedSha1B32, time, TotpEngine.Algorithm.SHA1)).isEqualTo(want)
        }
    }

    @Test
    fun rfc6238VectorsSha256() {
        val expected = mapOf(
            59L to "46119246",
            1111111109L to "68084774",
            1111111111L to "67062674",
            1234567890L to "91819424",
            2000000000L to "90698825",
            20000000000L to "77737706"
        )
        expected.forEach { (time, want) ->
            assertThat(code8(seedSha256B32, time, TotpEngine.Algorithm.SHA256)).isEqualTo(want)
        }
    }

    @Test
    fun rfc6238VectorsSha512() {
        val expected = mapOf(
            59L to "90693936",
            1111111109L to "25091201",
            1111111111L to "99943326",
            1234567890L to "93441116",
            2000000000L to "38618901",
            20000000000L to "47863826"
        )
        expected.forEach { (time, want) ->
            assertThat(code8(seedSha512B32, time, TotpEngine.Algorithm.SHA512)).isEqualTo(want)
        }
    }

    @Test
    fun rfc4226HotpCounters() {
        // RFC 4226 Appendix D — ۶ رقم با همان بذر SHA1
        val expected = listOf(
            "755224", "287082", "359152", "969429", "338314",
            "254676", "287922", "162583", "399871", "520489"
        )
        expected.forEachIndexed { counter, want ->
            assertThat(TotpEngine.hotp(seedSha1B32, counter.toLong())).isEqualTo(want)
        }
    }

    @Test
    fun codeKeepsLeadingZeros() {
        // وکتور 1111111109 با ۸ رقم «07081804» است؛ با ۶ رقم باید «081804» شود
        val code = TotpEngine.code(
            seedSha1B32,
            1111111109L * 1000L,
            TotpEngine.Config(digits = 6, period = 30, algorithm = TotpEngine.Algorithm.SHA1)
        )
        assertThat(code).isEqualTo("081804")
        assertThat(code.length).isEqualTo(6)
    }

    @Test
    fun codeChangesAcrossPeriodBoundary() {
        val atStart = TotpEngine.code(seedSha1B32, 30_000L, TotpEngine.Config())
        val atEnd = TotpEngine.code(seedSha1B32, 59_999L, TotpEngine.Config())
        val next = TotpEngine.code(seedSha1B32, 60_000L, TotpEngine.Config())
        assertThat(atStart).isEqualTo(atEnd)
        assertThat(next).isNotEqualTo(atStart)
    }

    @Test
    fun remainingSecondsCountsDownAndWraps() {
        assertThat(TotpEngine.remainingSeconds(0L)).isEqualTo(30)
        assertThat(TotpEngine.remainingSeconds(1_000L)).isEqualTo(29)
        assertThat(TotpEngine.remainingSeconds(29_000L)).isEqualTo(1)
        assertThat(TotpEngine.remainingSeconds(30_000L)).isEqualTo(30)
        assertThat(TotpEngine.remainingSeconds(59_500L, period = 60)).isEqualTo(1)
    }

    @Test
    fun progressIsOneAtPeriodStartAndSmallAtEnd() {
        assertThat(TotpEngine.progress(0L)).isWithin(0.001f).of(1f)
        assertThat(TotpEngine.progress(29_000L)).isWithin(0.05f).of(1f / 30f)
    }

    @Test
    fun formatForDisplaySplitsInHalf() {
        assertThat(TotpEngine.formatForDisplay("482913")).isEqualTo("482 913")
        assertThat(TotpEngine.formatForDisplay("12345678")).isEqualTo("1234 5678")
        assertThat(TotpEngine.formatForDisplay("12345")).isEqualTo("12345")
    }

    @Test
    fun uriRoundTripsThroughParser() {
        val uri = TotpEngine.buildOtpAuthUri(
            issuer = "ACME Co",
            accountName = "user@example.com",
            secretBase32 = seedSha1B32,
            config = TotpEngine.Config(
                digits = 8,
                period = 60,
                algorithm = TotpEngine.Algorithm.SHA256
            )
        )
        val parsed = OtpAuthUri.parse(uri)
        assertThat(parsed).isInstanceOf(OtpAuthUri.Result.Ok::class.java)
        val data = (parsed as OtpAuthUri.Result.Ok).parsed
        assertThat(data.issuer).isEqualTo("ACME Co")
        assertThat(data.accountName).isEqualTo("user@example.com")
        assertThat(data.digits).isEqualTo(8)
        assertThat(data.period).isEqualTo(60)
        assertThat(data.algorithm).isEqualTo(TotpEngine.Algorithm.SHA256)
        assertThat(data.secretBase32).isEqualTo(seedSha1B32)
    }

    @Test
    fun invalidBase32IsRejected() {
        assertThat(Base32.decodeOrNull("JBSWY3DPEHPK3PXP")).isNotNull()
        assertThat(Base32.decodeOrNull("JBSWY3DPEHPK3PX1")).isNull() // 1 بیرون الفباست
        assertThat(Base32.decodeOrNull("ABC")).isNull() // طول نامعتبر
        assertThat(Base32.decodeOrNull("")).isNull()

        val error = runCatching { TotpEngine.code("not-base32!", 0L) }.exceptionOrNull()
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun algorithmNameFallsBackToSha1() {
        assertThat(TotpEngine.Algorithm.fromName(null)).isEqualTo(TotpEngine.Algorithm.SHA1)
        assertThat(TotpEngine.Algorithm.fromName("sha-256")).isEqualTo(TotpEngine.Algorithm.SHA256)
        assertThat(TotpEngine.Algorithm.fromName("SHA512")).isEqualTo(TotpEngine.Algorithm.SHA512)
        assertThat(TotpEngine.Algorithm.fromName("md5")).isEqualTo(TotpEngine.Algorithm.SHA1)
    }

    @Test
    fun configSanitizesOutOfRangeValues() {
        val config = TotpEngine.Config(digits = 2, period = 5).sanitized()
        assertThat(config.digits).isEqualTo(4)
        assertThat(config.period).isEqualTo(10)
    }
}
