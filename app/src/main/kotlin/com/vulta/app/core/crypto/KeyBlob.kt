package com.vulta.app.core.crypto

import com.vulta.app.core.VaultError
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * ساختار فایل کلیدها (`noBackupFilesDir/vault/vault.keys.json`).
 *
 * ⚠️ این فایل خودش رمزنگاری‌شده نیست، اما محتوایش فقط «کلید پیچیده‌شده» است؛
 * بدون رمز اصلی (یا کلید Keystore، یا کلید بازیابی) هیچ ارزشی ندارد.
 *
 * ⚠️ تغییر نام فیلدها یا AAD = ناسازگاری با گاوصندوق‌های موجود.
 */
@Serializable
data class KeyBlobs(
    val format: String = FORMAT,
    val version: Int = 1,
    val vaultId: String,
    val createdAt: Long,
    val payloadSchema: Int = 1,
    val kdf: KdfDescriptor,
    val mpWrap: WrapDescriptor,
    val recoveryWrap: RecoveryWrapDescriptor,
    val deviceWrap: WrapDescriptor? = null,
    val verifier: VerifierDescriptor,
    val rotate: RotateDescriptor = RotateDescriptor()
) {
    companion object {
        const val FORMAT = "vulta-keys"
        const val CURRENT_VERSION = 1

        val json: Json = Json {
            prettyPrint = true
            encodeDefaults = true
            ignoreUnknownKeys = true
            isLenient = false
        }
    }
}

@Serializable
data class KdfDescriptor(
    val algorithm: String = "ARGON2ID",
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int,
    val outputLen: Int,
    @SerialName("saltB64") val salt: String,
    val profile: String
) {
    fun toParams(): KdfParams {
        val saltBytes = Base64Codec.decodeOrNull(salt)
            ?: throw VaultError.CorruptedVault()
        return try {
            KdfParams(
                profile = KdfProfile.fromName(profile),
                memoryKiB = memoryKiB,
                iterations = iterations,
                parallelism = parallelism,
                salt = saltBytes,
                outputLength = outputLen
            )
        } catch (t: IllegalArgumentException) {
            throw VaultError.CorruptedVault(t)
        }
    }

    companion object {
        fun from(params: KdfParams): KdfDescriptor = KdfDescriptor(
            memoryKiB = params.memoryKiB,
            iterations = params.iterations,
            parallelism = params.parallelism,
            outputLen = params.outputLength,
            salt = Base64Codec.encode(params.salt),
            profile = params.profile.name
        )
    }
}

@Serializable
data class WrapDescriptor(
    @SerialName("nonceB64") val nonce: String,
    @SerialName("ctB64") val ciphertext: String,
    val aad: String
) {
    fun toBox(): VaultCrypto.SealedBox {
        val n = Base64Codec.decodeOrNull(nonce) ?: throw VaultError.CorruptedVault()
        val c = Base64Codec.decodeOrNull(ciphertext) ?: throw VaultError.CorruptedVault()
        return VaultCrypto.SealedBox(nonce = n, ciphertext = c)
    }

    companion object {
        fun from(box: VaultCrypto.SealedBox, aad: String): WrapDescriptor = WrapDescriptor(
            nonce = Base64Codec.encode(box.nonce),
            ciphertext = Base64Codec.encode(box.ciphertext),
            aad = aad
        )
    }
}

/**
 * پیچیدن کلید بازیابی، salt مستقل خودش را دارد چون از HKDF عبور می‌کند
 * (Recovery Key خام یک عدد ۱۶۰ بیتی است، نه لزوماً یک کلید AES).
 */
@Serializable
data class RecoveryWrapDescriptor(
    @SerialName("nonceB64") val nonce: String,
    @SerialName("ctB64") val ciphertext: String,
    val aad: String,
    @SerialName("saltB64") val salt: String,
    val info: String = HKDF_INFO
) {
    fun toBox(): VaultCrypto.SealedBox {
        val n = Base64Codec.decodeOrNull(nonce) ?: throw VaultError.CorruptedVault()
        val c = Base64Codec.decodeOrNull(ciphertext) ?: throw VaultError.CorruptedVault()
        return VaultCrypto.SealedBox(nonce = n, ciphertext = c)
    }

    fun saltBytes(): ByteArray = Base64Codec.decodeOrNull(salt) ?: throw VaultError.CorruptedVault()

    companion object {
        const val HKDF_INFO = "vulta-recovery-key-v1"

        fun from(box: VaultCrypto.SealedBox, aad: String, salt: ByteArray): RecoveryWrapDescriptor =
            RecoveryWrapDescriptor(
                nonce = Base64Codec.encode(box.nonce),
                ciphertext = Base64Codec.encode(box.ciphertext),
                aad = aad,
                salt = Base64Codec.encode(salt),
                info = HKDF_INFO
            )
    }
}

@Serializable
data class VerifierDescriptor(
    @SerialName("hmacB64") val hmac: String
) {
    fun bytes(): ByteArray = Base64Codec.decodeOrNull(hmac) ?: throw VaultError.CorruptedVault()

    companion object {
        fun from(hmac: ByteArray): VerifierDescriptor = VerifierDescriptor(Base64Codec.encode(hmac))
    }
}

@Serializable
data class RotateDescriptor(
    val mpChangedAt: Long = 0L,
    val rkGeneratedAt: Long = 0L,
    val deviceKeyCreatedAt: Long = 0L
)
