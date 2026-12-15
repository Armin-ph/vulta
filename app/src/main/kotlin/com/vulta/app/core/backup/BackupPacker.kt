package com.vulta.app.core.backup

import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.Aad
import com.vulta.app.core.crypto.Argon2Kdf
import com.vulta.app.core.crypto.Base64Codec
import com.vulta.app.core.crypto.Hkdf
import com.vulta.app.core.crypto.KdfParams
import com.vulta.app.core.crypto.KdfProfile
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.crypto.VaultCrypto
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * مشتق‌سازی کلیدهای فایل بکاپ.
 *
 * دو حالت (`docs/07` §۲):
 *  • `VAULT_KEY` → HKDF(DEK) با salt مستقل و info ثابت. هیچ رمزی در کار نیست،
 *    ولی نتیجه فقط روی همان گاوصندوق معنا دارد.
 *  • `PASSWORD` → Argon2id روی رمز دلخواه؛ همان مسیری که برای رمز اصلی داریم.
 *
 * هیچ‌کدام از این کلیدها ذخیره نمی‌شوند؛ بعد از هر عملیات صفر می‌شوند.
 */
object BackupKeys {

    /** info ثابت HKDF — تغییرش = ناخوانا شدن بکاپ‌های حالت VAULT_KEY. */
    const val HKDF_INFO = "vulta/1 backup vault"

    /**
     * کلید حالت `VAULT_KEY`.
     *
     * salt به `vaultId` گره می‌خورد تا کلید یک گاوصندوق روی گاوصندوق دیگر
     * (حتی با DEK تصادفیاً یکسان) استفاده نشود.
     */
    fun vaultKey(dek: ByteArray, vaultId: String): ByteArray {
        val salt = "vulta/1 backup salt|$vaultId".toByteArray(Charsets.UTF_8)
        return try {
            Hkdf.derive(
                salt = salt,
                ikm = dek,
                info = HKDF_INFO.toByteArray(Charsets.UTF_8),
                length = SecretBytes.KEY_SIZE
            )
        } finally {
            salt.fill(0)
        }
    }

    /**
     * کلید حالت `PASSWORD` — مستقیم از Argon2id.
     *
     * @return بافر ۳۲ بایتی؛ مسئولیت صفر کردن با فراخوان است.
     */
    fun passwordKey(kdf: Argon2Kdf, password: CharArray, params: KdfParams): ByteArray =
        kdf.deriveKek(password, params)

    /** پارامترهای KDF را از header بازمی‌سازد؛ خطای قالب = فایل خراب. */
    fun kdfParamsOf(header: BackupHeader): KdfParams {
        val kdf = header.kdf ?: throw VaultError.BackupCorrupt()
        val salt = Base64Codec.decodeOrNull(kdf.salt) ?: throw VaultError.BackupCorrupt()
        return try {
            KdfParams(
                profile = KdfProfile.fromName(kdf.profile),
                memoryKiB = kdf.memoryKiB,
                iterations = kdf.iterations,
                parallelism = kdf.parallelism,
                salt = salt,
                outputLength = kdf.outputLen
            )
        } catch (t: Throwable) {
            throw VaultError.BackupCorrupt(t)
        }
    }

    fun kdfDescriptorOf(params: KdfParams): BackupKdf = BackupKdf(
        memoryKiB = params.memoryKiB,
        iterations = params.iterations,
        parallelism = params.parallelism,
        outputLen = params.outputLength,
        salt = Base64Codec.encode(params.salt),
        profile = params.profile.name
    )
}

/** نام فایل بکاپ — هرگز نام گاوصندوق یا اطلاعات حساس در آن نیست. */
object BackupNaming {

    private val FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

    /** `Vulta-20261213-020647.vulta` */
    fun fileName(createdAt: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val stamp = FORMATTER.format(Instant.ofEpochMilli(createdAt).atZone(zone))
        return "Vulta-$stamp.vulta"
    }

    /** نام فایل اضطراری قبل از بازگردانی — با پیشوند مشخص تا با نسخه‌ها قاطی نشود. */
    fun emergencyFileName(createdAt: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val stamp = FORMATTER.format(Instant.ofEpochMilli(createdAt).atZone(zone))
        return "pre-restore-$stamp.vulta"
    }
}

/**
 * بسته‌بندی و بازکردن payload.
 *
 * همه‌ی مراحل این‌جا خالص است (بدون Android) تا روی JVM تست شود؛ نوشتن فایل
 * و دیتابیس کار `data/backup/BackupManager` است.
 */
object BackupPacker {

    /**
     * ساخت فایل کامل.
     *
     * ترتیب دقیق: JSON → gzip → SHA-256 → header → هش header → AES-GCM با
     * AAD = هش header → چسباندن container.
     *
     * @param key کلید AES؛ مسئولیت صفر کردن با فراخوان است.
     */
    fun pack(
        payload: BackupPayload,
        key: ByteArray,
        mode: BackupMode,
        appVersion: String,
        vaultName: String,
        kdf: BackupKdf?,
        createdAt: Long
    ): ByteArray {
        val payloadJson = BackupJson.encodeToString(BackupPayload.serializer(), payload)
            .toByteArray(Charsets.UTF_8)

        // هش روی payload **بدون فشرده‌سازی** است (لایه ۴ در `docs/07` §۸).
        val plainSha = BackupFormat.sha256(payloadJson)
        val plainBytes = payloadJson.size.toLong()

        val compressed = try {
            BackupFormat.compress(payloadJson)
        } finally {
            payloadJson.fill(0)
        }

        val nonce = SecretBytes.randomNonce()

        val header = BackupHeader(
            createdAt = createdAt,
            appVersion = appVersion,
            vaultId = payload.vault.id,
            vaultName = vaultName,
            mode = mode.name,
            kdf = kdf,
            cipher = BackupCipher(nonce = Base64Codec.encode(nonce)),
            payload = BackupInfo(
                compressed = true,
                plainSha256 = Base64Codec.encode(plainSha),
                compressedBytes = compressed.size.toLong(),
                plainBytes = plainBytes,
                itemCount = payload.items.size,
                totpCount = payload.totp.size,
                attachmentBytes = 0L,
                containsKeys = payload.keys != null
            )
        ).let { BackupFormat.sealedHeader(it) }

        val aad = Aad.backup(header.headerSha256)
        val sealed = VaultCrypto.seal(key, compressed, aad, nonce)

        return BackupFormat.encode(header, sealed.ciphertext)
    }

    /**
     * خواندن کامل فایل.
     *
     * @throws VaultError.BackupWrongPassword اگر تگ GCM در حالت PASSWORD نخواند
     * @throws VaultError.BackupCorrupt در هر ناسازگاری ساختاری/هشی
     */
    fun unpack(bytes: ByteArray, key: ByteArray): Pair<BackupHeader, BackupPayload> {
        val parsed = BackupFormat.parse(bytes)
        val header = parsed.header

        if (!BackupFormat.verifyHeaderHash(header)) throw VaultError.BackupCorrupt()

        val nonce = Base64Codec.decodeOrNull(header.cipher.nonce) ?: throw VaultError.BackupCorrupt()
        val plainSha = Base64Codec.decodeOrNull(header.payload.plainSha256)
            ?: throw VaultError.BackupCorrupt()

        val compressed = try {
            VaultCrypto.open(key, VaultCrypto.SealedBox(nonce, parsed.ciphertext), Aad.backup(header.headerSha256))
        } catch (e: VaultError.Crypto) {
            throw if (header.backupMode == BackupMode.PASSWORD) {
                VaultError.BackupWrongPassword(e)
            } else {
                VaultError.BackupWrongVault()
            }
        }

        val payloadBytes = try {
            BackupFormat.decompress(compressed, header.payload.plainBytes)
        } finally {
            compressed.fill(0)
        }

        try {
            val actual = BackupFormat.sha256(payloadBytes)
            if (!actual.contentEquals(plainSha)) throw VaultError.BackupCorrupt()

            val payload = try {
                BackupJson.decodeFromString(BackupPayload.serializer(), String(payloadBytes, Charsets.UTF_8))
            } catch (t: Throwable) {
                throw VaultError.BackupCorrupt(t)
            }
            if (payload.format != BackupPayload.FORMAT) throw VaultError.BackupCorrupt()
            if (payload.v > BackupPayload.VERSION) throw VaultError.BackupVersion(payload.v)

            return header to payload
        } finally {
            payloadBytes.fill(0)
            plainSha.fill(0)
            nonce.fill(0)
        }
    }

    /** پیش‌نمایش — بدون کلید، بدون رمز. */
    fun preview(bytes: ByteArray, currentVaultId: String?): BackupPreview {
        val header = BackupFormat.parse(bytes).header
        return BackupPreview(
            createdAt = header.createdAt,
            appVersion = header.appVersion,
            vaultId = header.vaultId,
            vaultName = header.vaultName,
            mode = header.backupMode,
            itemCount = header.payload.itemCount,
            totpCount = header.payload.totpCount,
            containsKeys = header.payload.containsKeys,
            sizeBytes = bytes.size.toLong(),
            sameVault = currentVaultId != null && currentVaultId == header.vaultId
        )
    }
}
