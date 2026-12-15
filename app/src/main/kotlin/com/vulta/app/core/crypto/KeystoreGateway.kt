package com.vulta.app.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.security.keystore.UserNotAuthenticatedException
import com.vulta.app.core.VaultError
import com.vulta.app.core.util.Logx
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * کلید «دستگاه» در Android Keystore.
 *
 * نقش در معماری کلید: سومین راه رسیدن به DEK (کنار رمز اصلی و کلید بازیابی).
 * این کلید فقط برای **unwrap** استفاده می‌شود، نه رمزگذاری داده.
 *
 * مشخصات:
 *  • AES-256-GCM، غیرقابل export (در TEE/StrongBox)
 *  • `setUserAuthenticationRequired(true)` → هر بار احراز هویت بیومتریک
 *  • `setInvalidatedByBiometricEnrollment(true)` → با ثبت اثر انگشت جدید باطل می‌شود
 *
 * ⚠️ این کلاس روی emulator رفتار واقعی ندارد؛ تست فقط روی دستگاه.
 */
class KeystoreGateway(private val alias: String = DEFAULT_ALIAS) {

    private val keyStore: KeyStore by lazy {
        KeyStore.getInstance(PROVIDER).apply { load(null) }
    }

    fun hasKey(): Boolean = runCatching { keyStore.containsAlias(alias) }.getOrDefault(false)

    /**
     * ساخت کلید (idempotent). اگر StrongBox پشتیبانی نشود، به TEE عادی برمی‌گردد.
     */
    fun createKey(strongBoxPreferred: Boolean = true): Boolean {
        if (hasKey()) return true

        if (strongBoxPreferred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val strongBoxAttempt = runCatching { generate(strongBox = true) }
            if (strongBoxAttempt.isSuccess) {
                Logx.d("keystore_key", "strongbox")
                return true
            }
            if (strongBoxAttempt.exceptionOrNull() !is StrongBoxUnavailableException) {
                Logx.w("keystore_key", "strongbox-fallback")
            }
        }

        return try {
            generate(strongBox = false)
            Logx.d("keystore_key", "tee")
            true
        } catch (t: Throwable) {
            Logx.e("keystore_key", "failed")
            false
        }
    }

    fun deleteKey() {
        runCatching { keyStore.deleteEntry(alias) }
    }

    /**
     * Cipher برای پیچیدن DEK. باید همراه [androidx.biometric.BiometricPrompt.CryptoObject]
     * به کاربر نشان داده شود؛ بدون احراز هویت، `doFinal` خطا می‌دهد.
     */
    fun cipherForWrap(): Cipher = initCipher(Cipher.ENCRYPT_MODE, nonce = null)

    /** Cipher برای باز کردن DEK با nonce ذخیره‌شده. */
    fun cipherForUnwrap(nonce: ByteArray): Cipher = initCipher(Cipher.DECRYPT_MODE, nonce)

    private fun initCipher(mode: Int, nonce: ByteArray?): Cipher {
        val key = getKey() ?: throw VaultError.KeyInvalidated()
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            if (nonce == null) {
                cipher.init(mode, key)
            } else {
                cipher.init(mode, key, GCMParameterSpec(TAG_BITS, nonce))
            }
            cipher
        } catch (e: KeyPermanentlyInvalidatedException) {
            // بیومتریک دستگاه عوض شده؛ این wrap دیگر قابل استفاده نیست.
            deleteKey()
            throw VaultError.KeyInvalidated()
        } catch (e: UserNotAuthenticatedException) {
            // طبیعی است: باید از طریق BiometricPrompt احراز هویت شود.
            throw VaultError.Locked()
        } catch (t: Throwable) {
            throw VaultError.Crypto(t)
        }
    }

    private fun getKey(): SecretKey? = runCatching {
        keyStore.getKey(alias, null) as? SecretKey
    }.getOrNull()

    private fun generate(strongBox: Boolean) {
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                0, // معتبر فقط برای همان عملیات
                KeyProperties.AUTH_BIOMETRIC_STRONG
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }

        if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setIsStrongBoxBacked(true)
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(builder.build())
        generator.generateKey()
    }

    companion object {
        const val DEFAULT_ALIAS = "vulta_device_wrap_v1"

        private const val PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
    }
}
