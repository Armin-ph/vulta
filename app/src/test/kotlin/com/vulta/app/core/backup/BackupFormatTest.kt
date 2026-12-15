package com.vulta.app.core.backup

import com.google.common.truth.Truth.assertThat
import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.Base64Codec
import com.vulta.app.core.crypto.KdfParams
import com.vulta.app.core.crypto.KdfProfile
import com.vulta.app.core.crypto.KeyBlobs
import com.vulta.app.core.crypto.KdfDescriptor
import com.vulta.app.core.crypto.RecoveryWrapDescriptor
import com.vulta.app.core.crypto.RotateDescriptor
import com.vulta.app.core.crypto.VerifierDescriptor
import com.vulta.app.core.crypto.WrapDescriptor
import org.junit.Test

/**
 * تست‌های فرمت فایل و بسته‌بندی payload (JVM، بدون Android).
 *
 * چه چیزی را تضمین می‌کند؟
 *  • round-trip کامل: هرچه می‌نویسیم همان را می‌خوانیم
 *  • هر دستکاری در header یا بدنه تشخیص داده می‌شود
 *  • فایل غریبه/جدیدتر/بریده با خطای روشن رد می‌شود، نه crash
 *  • gzip بمب با سقف نسبت فشرده‌سازی رد می‌شود
 */
class BackupFormatTest {

    private val now = 1_700_000_000_000L
    private val key = ByteArray(32) { (it + 1).toByte() }

    // ------------------------------------------------------------------
    // container
    // ------------------------------------------------------------------

    @Test
    fun `container round trip keeps header and ciphertext`() {
        val header = BackupFormat.sealedHeader(sampleHeader())
        val ciphertext = ByteArray(64) { it.toByte() }

        val file = BackupFormat.encode(header, ciphertext)
        val parsed = BackupFormat.parse(file)

        assertThat(parsed.header.createdAt).isEqualTo(header.createdAt)
        assertThat(parsed.header.vaultId).isEqualTo(header.vaultId)
        assertThat(parsed.ciphertext).isEqualTo(ciphertext)
        assertThat(BackupFormat.verifyHeaderHash(parsed.header)).isTrue()
    }

    @Test
    fun `the file starts with the documented magic`() {
        val file = BackupFormat.encode(BackupFormat.sealedHeader(sampleHeader()), ByteArray(8))

        assertThat(file.copyOfRange(0, BackupFormat.MAGIC.size)).isEqualTo(BackupFormat.MAGIC)
        assertThat(BackupFormat.MAGIC.size).isEqualTo(8)
    }

    @Test
    fun `a file without the magic is not a vulta backup`() {
        val file = BackupFormat.encode(BackupFormat.sealedHeader(sampleHeader()), ByteArray(16))
        file[0] = 'X'.code.toByte()

        val thrown = runCatching { BackupFormat.parse(file) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupNotVulta::class.java)
    }

    @Test
    fun `a newer file version is refused instead of guessed`() {
        val header = sampleHeader().copy(v = BackupHeader.VERSION + 1)
        val file = BackupFormat.encode(BackupFormat.sealedHeader(header), ByteArray(16))

        val thrown = runCatching { BackupFormat.parse(file) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupVersion::class.java)
    }

    @Test
    fun `tampering with the item count breaks the header hash`() {
        val sealed = BackupFormat.sealedHeader(sampleHeader())
        val tampered = sealed.copy(payload = sealed.payload.copy(itemCount = 999))

        // فایل از نظر ساختار سالم است، ولی هش دیگر نمی‌خواند.
        assertThat(BackupFormat.verifyHeaderHash(sealed)).isTrue()
        assertThat(BackupFormat.verifyHeaderHash(tampered)).isFalse()
    }

    @Test
    fun `a truncated file is reported as corrupt`() {
        val file = BackupFormat.encode(BackupFormat.sealedHeader(sampleHeader()), ByteArray(32))
        val truncated = file.copyOfRange(0, BackupFormat.MAGIC.size + 2)

        val thrown = runCatching { BackupFormat.parse(truncated) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupCorrupt::class.java)
    }

    @Test
    fun `an empty body is refused`() {
        val file = BackupFormat.encode(BackupFormat.sealedHeader(sampleHeader()), ByteArray(0))

        val thrown = runCatching { BackupFormat.parse(file) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupCorrupt::class.java)
    }

    @Test
    fun `a header length pointing past the end is refused`() {
        val header = BackupJson.encodeToString(BackupHeader.serializer(), sampleHeader())
            .toByteArray(Charsets.UTF_8)
        val out = java.io.ByteArrayOutputStream()
        out.write(BackupFormat.MAGIC)
        // طول اعلام‌شده بزرگ‌تر از کل فایل
        out.write(byteArrayOf(0x7F, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
        out.write(header)
        out.write(ByteArray(16))

        val thrown = runCatching { BackupFormat.parse(out.toByteArray()) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupCorrupt::class.java)
    }

    // ------------------------------------------------------------------
    // فشرده‌سازی
    // ------------------------------------------------------------------

    @Test
    fun `gzip round trip returns the same bytes`() {
        val payload = "{\"a\":\"سلام\"}".toByteArray(Charsets.UTF_8)
        val compressed = BackupFormat.compress(payload)
        val restored = BackupFormat.decompress(compressed, payload.size.toLong())

        assertThat(restored).isEqualTo(payload)
    }

    @Test
    fun `a zip bomb is rejected by the ratio guard`() {
        // ۲ مگابایت صفر → gzip چند کیلوبایت؛ نسبت بسیار بیشتر از ۱۰۰ است.
        val bomb = ByteArray(2 * 1024 * 1024)
        val compressed = BackupFormat.compress(bomb)

        val thrown = runCatching { BackupFormat.decompress(compressed, 0L) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupTooLarge::class.java)
    }

    @Test
    fun `a plain size mismatch means the file lied about itself`() {
        val payload = ByteArray(1024) { 7 }
        val compressed = BackupFormat.compress(payload)

        val thrown = runCatching { BackupFormat.decompress(compressed, 64L) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupCorrupt::class.java)
    }

    @Test
    fun `garbage instead of gzip is corruption, not a crash`() {
        val thrown = runCatching {
            BackupFormat.decompress(ByteArray(64) { 0x41 }, 0L)
        }.exceptionOrNull()

        assertThat(thrown).isInstanceOf(VaultError.BackupCorrupt::class.java)
    }

    // ------------------------------------------------------------------
    // pack / unpack
    // ------------------------------------------------------------------

    @Test
    fun `pack and unpack round trip in password mode`() {
        val payload = samplePayload()
        val file = pack(payload, key, BackupMode.PASSWORD, kdf())

        val (header, restored) = BackupPacker.unpack(file, key)

        assertThat(header.backupMode).isEqualTo(BackupMode.PASSWORD)
        assertThat(header.kdf).isNotNull()
        assertThat(header.payload.containsKeys).isTrue()
        assertThat(header.payload.itemCount).isEqualTo(1)
        assertThat(header.payload.totpCount).isEqualTo(1)
        assertThat(header.payload.plainBytes).isGreaterThan(0L)
        assertThat(restored.items.first().id).isEqualTo("item-1")
        assertThat(restored.items.first().tags).containsExactly("tag-1")
        assertThat(restored.vault.id).isEqualTo(payload.vault.id)
        assertThat(restored.totp.first().id).isEqualTo("totp-1")
        assertThat(restored.keys?.vaultId).isEqualTo("vault-1")
    }

    @Test
    fun `a wrong password is reported as a wrong password, not corruption`() {
        val payload = samplePayload()
        val file = pack(payload, key, BackupMode.PASSWORD, kdf())

        val wrong = ByteArray(32) { 9 }
        val thrown = runCatching { BackupPacker.unpack(file, wrong) }.exceptionOrNull()

        assertThat(thrown).isInstanceOf(VaultError.BackupWrongPassword::class.java)
    }

    @Test
    fun `a vault key file opened with another key says wrong vault`() {
        val payload = samplePayload(keys = null)
        val file = pack(payload, key, BackupMode.VAULT_KEY, null)

        val other = ByteArray(32) { 4 }
        val thrown = runCatching { BackupPacker.unpack(file, other) }.exceptionOrNull()

        assertThat(thrown).isInstanceOf(VaultError.BackupWrongVault::class.java)
    }

    @Test
    fun `a vault key backup carries no keys section`() {
        val payload = samplePayload(keys = null)
        val file = pack(payload, key, BackupMode.VAULT_KEY, null)

        val (header, restored) = BackupPacker.unpack(file, key)

        assertThat(header.payload.containsKeys).isFalse()
        assertThat(restored.keys).isNull()
        assertThat(header.kdf).isNull()
    }

    @Test
    fun `tampering with the body is detected by the gcm tag`() {
        val payload = samplePayload()
        val file = pack(payload, key, BackupMode.PASSWORD, null)

        file[file.size - 1] = (file[file.size - 1] + 1).toByte()

        val thrown = runCatching { BackupPacker.unpack(file, key) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupWrongPassword::class.java)
    }

    @Test
    fun `tampering with header metadata is caught before decryption`() {
        val payload = samplePayload()
        val file = pack(payload, key, BackupMode.PASSWORD, null)

        val parsed = BackupFormat.parse(file)
        val tamperedHeader = parsed.header.copy(vaultId = "attacker")
        val tamperedFile = BackupFormat.encode(tamperedHeader, parsed.ciphertext)

        val thrown = runCatching { BackupPacker.unpack(tamperedFile, key) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupCorrupt::class.java)
    }

    @Test
    fun `copying a good header onto another body is refused`() {
        val first = pack(samplePayload(), key, BackupMode.PASSWORD, null)
        val second = pack(samplePayload(), key, BackupMode.PASSWORD, null)

        // header فایل اول + بدنه‌ی فایل دوم → nonce/AAD نمی‌خواند.
        val a = BackupFormat.parse(first)
        val b = BackupFormat.parse(second)
        val mixed = BackupFormat.encode(a.header, b.ciphertext)

        val thrown = runCatching { BackupPacker.unpack(mixed, key) }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.BackupWrongPassword::class.java)
    }

    @Test
    fun `preview reads metadata without a key`() {
        val payload = samplePayload()
        val file = pack(payload, key, BackupMode.VAULT_KEY, null, appVersion = "1.2.3")

        val preview = BackupPacker.preview(file, "vault-1")

        assertThat(preview.createdAt).isEqualTo(now)
        assertThat(preview.appVersion).isEqualTo("1.2.3")
        assertThat(preview.itemCount).isEqualTo(1)
        assertThat(preview.totpCount).isEqualTo(1)
        assertThat(preview.sameVault).isTrue()
        assertThat(preview.mode).isEqualTo(BackupMode.VAULT_KEY)
        assertThat(preview.containsKeys).isFalse()
    }

    @Test
    fun `preview of a foreign vault is marked as such`() {
        val payload = samplePayload()
        val file = pack(payload, key, BackupMode.PASSWORD, null)

        assertThat(BackupPacker.preview(file, "other-vault").sameVault).isFalse()
        assertThat(BackupPacker.preview(file, null).sameVault).isFalse()
        assertThat(BackupPacker.preview(file, "vault-1").sameVault).isTrue()
    }

    @Test
    fun `file names carry no vault name and no spaces`() {
        val name = BackupNaming.fileName(now, java.time.ZoneId.of("UTC"))
        val emergency = BackupNaming.emergencyFileName(now, java.time.ZoneId.of("UTC"))

        assertThat(name).matches("Vulta-\\d{8}-\\d{6}\\.vulta")
        assertThat(emergency).matches("pre-restore-\\d{8}-\\d{6}\\.vulta")
        assertThat(name).doesNotContain("My Vault")
    }

    // ------------------------------------------------------------------
    // نمونه‌ها
    // ------------------------------------------------------------------

    private fun kdf(): BackupKdf = BackupKeys.kdfDescriptorOf(
        KdfParams.forProfile(KdfProfile.LOW, ByteArray(16) { 3 })
    )

    private fun pack(
        payload: BackupPayload,
        key: ByteArray,
        mode: BackupMode,
        kdf: BackupKdf?,
        appVersion: String = "1.0.0"
    ): ByteArray = BackupPacker.pack(
        payload = payload,
        key = key,
        mode = mode,
        appVersion = appVersion,
        vaultName = payload.vault.name,
        kdf = kdf,
        createdAt = now
    )

    private fun sampleHeader() = BackupHeader(
        createdAt = now,
        appVersion = "1.0.0",
        vaultId = "vault-1",
        vaultName = "My Vault",
        mode = BackupMode.VAULT_KEY.name,
        kdf = null,
        cipher = BackupCipher(nonce = Base64Codec.encode(ByteArray(12))),
        payload = BackupInfo(
            plainSha256 = Base64Codec.encode(ByteArray(32)),
            itemCount = 1,
            totpCount = 0
        )
    )

    private fun samplePayload(keys: KeyBlobs? = sampleKeys()) = BackupPayload(
        createdAt = now,
        appVersion = "1.0.0",
        vault = BackupVault(id = "vault-1", name = "My Vault", createdAt = 1_600_000_000_000L),
        keys = keys,
        items = listOf(
            BackupItem(
                id = "item-1",
                type = "WEBSITE",
                payload = Base64Codec.encode(ByteArray(32) { 1 }),
                nonce = Base64Codec.encode(ByteArray(12) { 2 }),
                createdAt = now,
                updatedAt = now,
                lastWriter = "device-1",
                tags = listOf("tag-1")
            )
        ),
        categories = listOf(
            BackupCategory(
                id = "cat-1",
                name = "Work",
                colorHex = "#2E7BFF",
                iconKey = "briefcase",
                createdAt = now
            )
        ),
        tags = listOf(BackupTag(id = "tag-1", name = "work", colorHex = "#2E7BFF", createdAt = now)),
        totp = listOf(
            BackupTotp(
                id = "totp-1",
                itemId = "item-1",
                issuer = Base64Codec.encode(ByteArray(16) { 5 }),
                account = Base64Codec.encode(ByteArray(16) { 6 }),
                secret = Base64Codec.encode(ByteArray(16) { 7 }),
                nonce = Base64Codec.encode(ByteArray(12) { 8 }),
                createdAt = now,
                updatedAt = now
            )
        ),
        settings = BackupSettings(
            language = "fa",
            theme = "SYSTEM",
            autoLockMinutes = 2,
            lockOnScreenOff = true
        )
    )

    private fun sampleKeys() = KeyBlobs(
        vaultId = "vault-1",
        createdAt = now,
        kdf = KdfDescriptor(
            memoryKiB = 19_456,
            iterations = 2,
            parallelism = 1,
            outputLen = 32,
            salt = Base64Codec.encode(ByteArray(16) { 1 }),
            profile = "LOW"
        ),
        mpWrap = WrapDescriptor(
            nonce = Base64Codec.encode(ByteArray(12)),
            ciphertext = Base64Codec.encode(ByteArray(48)),
            aad = "vulta:v1:mp"
        ),
        recoveryWrap = RecoveryWrapDescriptor(
            nonce = Base64Codec.encode(ByteArray(12)),
            ciphertext = Base64Codec.encode(ByteArray(48)),
            aad = "vulta:v1:rk",
            salt = Base64Codec.encode(ByteArray(16) { 2 })
        ),
        deviceWrap = WrapDescriptor(
            nonce = Base64Codec.encode(ByteArray(12)),
            ciphertext = Base64Codec.encode(ByteArray(48)),
            aad = "vulta:v1:device"
        ),
        verifier = VerifierDescriptor(hmac = Base64Codec.encode(ByteArray(32))),
        rotate = RotateDescriptor(mpChangedAt = now, rkGeneratedAt = now)
    )
}
