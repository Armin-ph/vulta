package com.vulta.app.core.backup

import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.Base64Codec
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * خودِ فرمت فایل `.vulta` و رمزنگاری payload.
 *
 * ساختار بایتی (`docs/07` §۳):
 * ```
 * ┌──────────┬───────────┬──────────────────────┬───────────────────────┐
 * │ MAGIC 8B │ hdrLen 4B │ header JSON (UTF-8)  │ ciphertext ‖ tag(16)  │
 * └──────────┴───────────┴──────────────────────┴───────────────────────┘
 * ```
 *
 * **انحراف صریح از سند:** سند MAGIC را `VULTA\x00BK1` نوشته که ۹ بایت است،
 * ولی همان جدول «۸ بایت» می‌خواهد. این‌جا `VULTA\0B1` (۸ بایت) استفاده می‌شود؛
 * تشخیص نسخه همچنان از `v` داخل header می‌آید. (ثبت‌شده در DEVELOPER.md)
 *
 * همه‌ی این توابع **خالص** هستند (بدون Android) تا روی JVM تست شوند.
 */
object BackupFormat {

    /** ۸ بایت امضای فایل. تغییر آن = همه‌ی بکاپ‌های قبلی ناخوانا می‌شوند. */
    val MAGIC: ByteArray = byteArrayOf(
        'V'.code.toByte(), 'U'.code.toByte(), 'L'.code.toByte(), 'T'.code.toByte(),
        'A'.code.toByte(), 0, 'B'.code.toByte(), '1'.code.toByte()
    )

    /** سقف کل فایل (هم نوشتن و هم خواندن) — `docs/07` §۴. */
    const val MAX_FILE_BYTES: Long = 200L * 1024 * 1024

    /** سقف payload بعد از باز شدن gzip. */
    const val MAX_PAYLOAD_BYTES: Long = 200L * 1024 * 1024

    /** سقف نسبت فشرده‌سازی؛ بیشتر از این یعنی احتمال zip bomb. */
    const val MAX_COMPRESSION_RATIO: Long = 100L

    private const val HEADER_LENGTH_BYTES = 4

    // ------------------------------------------------------------------
    // ساخت فایل
    // ------------------------------------------------------------------

    /**
     * هدر را با هش خودش کامل می‌کند.
     *
     * ترتیب: اول هش روی شکل «بدون هش» محاسبه می‌شود، بعد فیلد پر می‌شود. چون
     * `encodeDefaults = true` است، شکل canonical همیشه همان است که نوشته شد.
     */
    fun sealedHeader(header: BackupHeader): BackupHeader {
        val canonical = canonicalHeaderBytes(header)
        return header.copy(headerSha256 = Base64Codec.encode(sha256(canonical)))
    }

    /** فایل کامل: MAGIC + طول + header + ciphertext. */
    fun encode(header: BackupHeader, ciphertext: ByteArray): ByteArray {
        val headerBytes = BackupJson.encodeToString(BackupHeader.serializer(), header)
            .toByteArray(Charsets.UTF_8)

        val out = ByteArrayOutputStream(MAGIC.size + HEADER_LENGTH_BYTES + headerBytes.size + ciphertext.size)
        out.write(MAGIC)
        out.write(uint32(headerBytes.size))
        out.write(headerBytes)
        out.write(ciphertext)
        return out.toByteArray()
    }

    // ------------------------------------------------------------------
    // خواندن فایل
    // ------------------------------------------------------------------

    data class Parsed(
        val header: BackupHeader,
        val headerBytes: ByteArray,
        val ciphertext: ByteArray
    )

    /**
     * فقط ساختار را می‌خواند — هیچ رمزگشایی و هیچ کلیدی لازم نیست.
     *
     * @throws VaultError.BackupNotVulta اگر MAGIC نخواند
     * @throws VaultError.BackupVersion اگر نسخه بزرگ‌تر از پشتیبانی باشد
     * @throws VaultError.BackupCorrupt اگر طول header یا JSON معتبر نباشد
     * @throws VaultError.BackupTooLarge اگر فایل از سقف بگذرد
     */
    fun parse(bytes: ByteArray): Parsed {
        if (bytes.size > MAX_FILE_BYTES) throw VaultError.BackupTooLarge()

        // ترتیب مهم است: اول امضا، بعد طول. وگرنه فایلی که فقط امضایش درست
        // است (فایل بریده) با پیام گمراه‌کننده‌ی «بکاپ Vulta نیست» رد می‌شد.
        if (bytes.size < MAGIC.size) throw VaultError.BackupNotVulta()

        for (i in MAGIC.indices) {
            if (bytes[i] != MAGIC[i]) throw VaultError.BackupNotVulta()
        }

        if (bytes.size < MAGIC.size + HEADER_LENGTH_BYTES) throw VaultError.BackupCorrupt()

        val headerLength = readUInt32(bytes, MAGIC.size)
        if (headerLength <= 0 || headerLength > bytes.size - MAGIC.size - HEADER_LENGTH_BYTES) {
            throw VaultError.BackupCorrupt()
        }

        val headerStart = MAGIC.size + HEADER_LENGTH_BYTES
        val headerBytes = bytes.copyOfRange(headerStart, headerStart + headerLength)
        val header = try {
            BackupJson.decodeFromString(BackupHeader.serializer(), String(headerBytes, Charsets.UTF_8))
        } catch (t: Throwable) {
            throw VaultError.BackupCorrupt(t)
        }

        if (header.format != BackupHeader.FORMAT) throw VaultError.BackupNotVulta()
        if (header.v > BackupHeader.VERSION) throw VaultError.BackupVersion(header.v)

        val ciphertext = bytes.copyOfRange(headerStart + headerLength, bytes.size)
        if (ciphertext.isEmpty()) throw VaultError.BackupCorrupt()

        return Parsed(header = header, headerBytes = headerBytes, ciphertext = ciphertext)
    }

    // ------------------------------------------------------------------
    // هش header
    // ------------------------------------------------------------------

    /** شکل canonical: همان header با هش خالی. */
    fun canonicalHeaderBytes(header: BackupHeader): ByteArray =
        BackupJson.encodeToString(BackupHeader.serializer(), header.copy(headerSha256 = ""))
            .toByteArray(Charsets.UTF_8)

    /**
     * آیا هش ثبت‌شده با محتوای فعلی می‌خواند؟
     *
     * مقایسه ثابت‌زمان است تا حتی همین بررسی هم oracle نسازد (هرچند داده حساس
     * نیست، قاعده‌ی پروژه است).
     */
    fun verifyHeaderHash(header: BackupHeader): Boolean {
        val expected = header.headerSha256
        if (expected.isEmpty()) return false
        val actual = Base64Codec.encode(sha256(canonicalHeaderBytes(header)))
        return constantTimeEquals(expected, actual)
    }

    // ------------------------------------------------------------------
    // فشرده‌سازی و هش payload
    // ------------------------------------------------------------------

    fun compress(payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(payload.size / 2 + 64)
        GZIPOutputStream(out).use { gzip ->
            gzip.write(payload)
        }
        return out.toByteArray()
    }

    /**
     * باز کردن gzip با دو سقف: حجم نهایی و نسبت فشرده‌سازی.
     *
     * چرا این‌قدر سخت‌گیرانه؟ چون فایل بکاپ از بیرون می‌آید و بدترین حالت
     * ورودی یک gzip با نسبت ۱۰۰۰× است که حافظه را می‌بلعد.
     */
    fun decompress(compressed: ByteArray, expectedPlainBytes: Long): ByteArray {
        if (compressed.isEmpty()) throw VaultError.BackupCorrupt()

        val out = ByteArrayOutputStream(minOf(compressed.size * 4, 1 shl 20))
        val buffer = ByteArray(8 * 1024)
        var total = 0L

        try {
            GZIPInputStream(compressed.inputStream()).use { gzip ->
                while (true) {
                    val read = gzip.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_PAYLOAD_BYTES) throw VaultError.BackupTooLarge()
                    if (total > compressed.size.toLong() * MAX_COMPRESSION_RATIO) {
                        throw VaultError.BackupTooLarge()
                    }
                    out.write(buffer, 0, read)
                }
            }
        } catch (e: VaultError) {
            throw e
        } catch (t: Throwable) {
            throw VaultError.BackupCorrupt(t)
        }

        if (expectedPlainBytes > 0 && total != expectedPlainBytes) throw VaultError.BackupCorrupt()
        return out.toByteArray()
    }

    fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    // ------------------------------------------------------------------

    private fun uint32(value: Int): ByteArray = byteArrayOf(
        ((value ushr 24) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun readUInt32(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) throw VaultError.BackupCorrupt()
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }
}
