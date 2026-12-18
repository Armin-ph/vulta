package com.vulta.app.core.session

import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.Aad
import com.vulta.app.core.crypto.Argon2Kdf
import com.vulta.app.core.crypto.KeyBlobStorage
import com.vulta.app.core.crypto.KeyBlobs
import com.vulta.app.core.crypto.KdfDescriptor
import com.vulta.app.core.crypto.KdfParams
import com.vulta.app.core.crypto.KdfProfile
import com.vulta.app.core.crypto.RecoveryKey
import com.vulta.app.core.crypto.RecoveryWrapDescriptor
import com.vulta.app.core.crypto.RotateDescriptor
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.crypto.VaultCrypto
import com.vulta.app.core.crypto.VerifierDescriptor
import com.vulta.app.core.crypto.WrapDescriptor
import com.vulta.app.core.util.Logx
import com.vulta.app.domain.security.PasswordPolicy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.crypto.Cipher

/**
 * مدیر کلیدها: تنها جایی که چرخه‌ی عمر DEK و wrap‌ها مدیریت می‌شود.
 *
 * جریان‌ها:
 *  • [createVault]            → DEK و RK تولید، دو wrap ساخته، نشست باز
 *  • [unlockWithPassword]     → Argon2id(MP) → unwrap(mpWrap) → DEK
 *  • [unlockWithRecoveryKey]  → HKDF(RK) → unwrap(rkWrap) → DEK → رمز جدید
 *  • [changeMasterPassword]   → بازچیدن mpWrap (داده دوباره رمز نمی‌شود)
 *  • [regenerateRecoveryKey]  → RK جدید
 *
 * تصمیم مهم: DEK هرگز از رمز مشتق نمی‌شود. به همین دلیل تغییر رمز فقط
 * چند عملیات AES است، نه رمزگذاری مجدد هزاران آیتم.
 *
 * هیچ متدی روی main thread سنگینی نمی‌کند: همه روی [dispatcher] اجرا می‌شوند.
 */
class KeyManager(
    private val storage: KeyBlobStorage,
    private val kdf: Argon2Kdf,
    private val session: VaultSession,
    private val guard: AttemptGuard,
    private val clock: () -> Long = System::currentTimeMillis,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default
) {

    // ---------------------------------------------------------------------
    // وضعیت
    // ---------------------------------------------------------------------

    /**
     * آیا تا حالا گاوصندوقی ساخته شده است؟
     *
     * suspend است چون فایل را لمس می‌کند؛ هیچ I/O روی main thread.
     */
    suspend fun hasVault(): Boolean = withContext(dispatcher) { storage.exists() }

    /** اطلاعات غیرحساس برای UI (صفحه قفل و تنظیمات). */
    suspend fun metadata(): VaultMetadata? = withContext(dispatcher) {
        runCatching {
            val blobs = storage.read()
            VaultMetadata(
                vaultId = blobs.vaultId,
                createdAt = blobs.createdAt,
                kdfProfile = KdfProfile.fromName(blobs.kdf.profile),
                hasBiometricWrap = blobs.deviceWrap != null,
                masterPasswordChangedAt = blobs.rotate.mpChangedAt,
                recoveryKeyGeneratedAt = blobs.rotate.rkGeneratedAt
            )
        }.getOrNull()
    }

    /**
     * بارگذاری کتابخانه‌ی native گران است؛ در main thread صدا زده نشود.
     */
    suspend fun isKdfAvailable(): Boolean = withContext(dispatcher) { kdf.isAvailable() }

    // ---------------------------------------------------------------------
    // ساخت گاوصندوق
    // ---------------------------------------------------------------------

    suspend fun createVault(password: CharArray, profile: KdfProfile): CreateResult =
        withContext(dispatcher) {
            PasswordPolicy.validate(password)?.let { return@withContext CreateResult.Rejected(it) }
            if (storage.exists()) return@withContext CreateResult.Failed(VaultError.AlreadyExists())

            val secrets = SecretScope()
            try {
                val vaultId = UUID.randomUUID().toString()
                val now = clock()
                val params = KdfParams.forProfile(profile)

                val dek = secrets.track(VaultCrypto.newKey())
                val kek = secrets.track(kdf.deriveKek(password, params))
                val recoveryRaw = secrets.track(RecoveryKey.generate())
                val recoverySalt = SecretBytes.randomSalt()

                val mpWrap = VaultCrypto.wrapKey(kek, dek, Aad.MASTER_PASSWORD)

                val rkKey = RecoveryKey.deriveWrapKey(recoveryRaw, recoverySalt)
                val rkWrap = try {
                    VaultCrypto.wrapKey(rkKey, dek, Aad.RECOVERY)
                } finally {
                    SecretBytes.wipe(rkKey)
                }

                val blobs = KeyBlobs(
                    vaultId = vaultId,
                    createdAt = now,
                    kdf = KdfDescriptor.from(params),
                    mpWrap = WrapDescriptor.from(mpWrap, AAD_TAG_MASTER),
                    recoveryWrap = RecoveryWrapDescriptor.from(rkWrap, AAD_TAG_RECOVERY, recoverySalt),
                    deviceWrap = null,
                    verifier = VerifierDescriptor.from(VaultCrypto.kekVerifier(kek, vaultId)),
                    rotate = RotateDescriptor(mpChangedAt = now, rkGeneratedAt = now)
                )

                storage.write(blobs)
                session.unlock(vaultId, dek)
                guard.reset()
                Logx.i("vault_created")

                CreateResult.Created(
                    vaultId = vaultId,
                    recoveryKey = RecoveryKey.format(recoveryRaw)
                )
            } catch (e: VaultError) {
                CreateResult.Failed(e)
            } catch (t: Throwable) {
                CreateResult.Failed(VaultError.Storage(t))
            } finally {
                secrets.close()
            }
        }

    // ---------------------------------------------------------------------
    // باز کردن
    // ---------------------------------------------------------------------

    suspend fun unlockWithPassword(password: CharArray): UnlockResult = withContext(dispatcher) {
        val wait = guard.remainingDelayMillis()
        if (wait > 0L) return@withContext UnlockResult.TooManyAttempts(wait)

        val blobs = try {
            storage.read()
        } catch (e: VaultError) {
            return@withContext UnlockResult.Failure(e)
        }

        val params = try {
            blobs.kdf.toParams()
        } catch (e: VaultError) {
            return@withContext UnlockResult.Failure(e)
        }

        val secrets = SecretScope()
        try {
            val kek = secrets.track(kdf.deriveKek(password, params))
            val dek = secrets.track(VaultCrypto.unwrapKey(kek, blobs.mpWrap.toBox(), Aad.MASTER_PASSWORD))

            // لایه‌ی دوم بازبینی؛ تگ GCM از قبل تأیید کرده است.
            val expected = VaultCrypto.kekVerifier(kek, blobs.vaultId)
            if (!SecretBytes.constantTimeEquals(expected, blobs.verifier.bytes())) {
                throw VaultError.CorruptedVault()
            }

            session.unlock(blobs.vaultId, dek)
            guard.reset()
            Logx.i("unlock_ok", "password")
            UnlockResult.Success(blobs.vaultId)
        } catch (e: VaultError.Crypto) {
            val retry = guard.recordFailure()
            Logx.w("unlock_failed", "password")
            UnlockResult.WrongPassword(retry)
        } catch (e: VaultError) {
            UnlockResult.Failure(e)
        } catch (t: Throwable) {
            UnlockResult.Failure(VaultError.Crypto(t))
        } finally {
            secrets.close()
        }
    }

    /**
     * بازیابی با کلید بازیابی + تعیین رمز اصلی جدید (اجباری).
     */
    suspend fun unlockWithRecoveryKey(input: String, newPassword: CharArray): UnlockResult =
        withContext(dispatcher) {
            val wait = guard.remainingDelayMillis()
            if (wait > 0L) return@withContext UnlockResult.TooManyAttempts(wait)

            val rawKey = RecoveryKey.decodeOrNull(input)
                ?: return@withContext UnlockResult.Failure(VaultError.InvalidInput(FIELD_RECOVERY_KEY))

            if (PasswordPolicy.validate(newPassword) != null) {
                SecretBytes.wipe(rawKey)
                return@withContext UnlockResult.Failure(VaultError.InvalidInput(FIELD_NEW_PASSWORD))
            }

            val blobs = try {
                storage.read()
            } catch (e: VaultError) {
                SecretBytes.wipe(rawKey)
                return@withContext UnlockResult.Failure(e)
            }

            val secrets = SecretScope()
            try {
                secrets.track(rawKey)

                // ── گام ۱: باز کردن DEK با کلید بازیابی ──
                // فقط شکستِ همین گام «کلید بازیابی نامعتبر» است؛ مراحل بعد جدا
                // مدیریت می‌شوند تا پیام گمراه‌کننده‌ی «رمز اصلی نادرست» ساخته نشود.
                val dek = try {
                    val rkKey = RecoveryKey.deriveWrapKey(rawKey, blobs.recoveryWrap.saltBytes())
                    try {
                        secrets.track(
                            VaultCrypto.unwrapKey(rkKey, blobs.recoveryWrap.toBox(), Aad.RECOVERY)
                        )
                    } finally {
                        SecretBytes.wipe(rkKey)
                    }
                } catch (e: VaultError.Crypto) {
                    val retry = guard.recordFailure()
                    Logx.w("unlock_failed", "recovery_key")
                    return@withContext UnlockResult.WrongRecoveryKey(retry)
                }

                val params = KdfParams.forProfile(
                    KdfProfile.fromName(blobs.kdf.profile),
                    SecretBytes.randomSalt()
                )
                val kek = secrets.track(kdf.deriveKek(newPassword, params))

                val mpWrap = VaultCrypto.wrapKey(kek, dek, Aad.MASTER_PASSWORD)

                // همان RK، salt تازه؛ کلید چاپ‌شده‌ی کاربر معتبر می‌ماند.
                val newSalt = SecretBytes.randomSalt()
                val newRkKey = RecoveryKey.deriveWrapKey(rawKey, newSalt)
                val rkWrap = try {
                    VaultCrypto.wrapKey(newRkKey, dek, Aad.RECOVERY)
                } finally {
                    SecretBytes.wipe(newRkKey)
                }

                val now = clock()
                val updated = blobs.copy(
                    kdf = KdfDescriptor.from(params),
                    mpWrap = WrapDescriptor.from(mpWrap, AAD_TAG_MASTER),
                    recoveryWrap = RecoveryWrapDescriptor.from(rkWrap, AAD_TAG_RECOVERY, newSalt),
                    verifier = VerifierDescriptor.from(VaultCrypto.kekVerifier(kek, blobs.vaultId)),
                    rotate = blobs.rotate.copy(mpChangedAt = now)
                )
                storage.write(updated)

                session.unlock(blobs.vaultId, dek)
                guard.reset()
                Logx.i("unlock_ok", "recovery")
                UnlockResult.Success(blobs.vaultId)
            } catch (e: VaultError.Crypto) {
                // بعد از باز شدن کلید رخ داده (مرحله‌ی بازچیدن)؛ تلاشی مصرف نمی‌کند
                UnlockResult.Failure(e)
            } catch (e: VaultError) {
                UnlockResult.Failure(e)
            } catch (t: Throwable) {
                UnlockResult.Failure(VaultError.Crypto(t))
            } finally {
                secrets.close()
            }
        }

    // ---------------------------------------------------------------------
    // تغییر رمز / کلید بازیابی
    // ---------------------------------------------------------------------

    suspend fun changeMasterPassword(current: CharArray, new: CharArray): ChangeResult =
        withContext(dispatcher) {
            PasswordPolicy.validate(new)?.let { return@withContext ChangeResult.Rejected(it) }

            val blobs = try {
                storage.read()
            } catch (e: VaultError) {
                return@withContext ChangeResult.Failure(e)
            }

            val secrets = SecretScope()
            try {
                val oldKek = secrets.track(kdf.deriveKek(current, blobs.kdf.toParams()))
                val dek = secrets.track(
                    VaultCrypto.unwrapKey(oldKek, blobs.mpWrap.toBox(), Aad.MASTER_PASSWORD)
                )

                val params = KdfParams.forProfile(
                    KdfProfile.fromName(blobs.kdf.profile),
                    SecretBytes.randomSalt()
                )
                val newKek = secrets.track(kdf.deriveKek(new, params))
                val mpWrap = VaultCrypto.wrapKey(newKek, dek, Aad.MASTER_PASSWORD)

                val updated = blobs.copy(
                    kdf = KdfDescriptor.from(params),
                    mpWrap = WrapDescriptor.from(mpWrap, AAD_TAG_MASTER),
                    verifier = VerifierDescriptor.from(VaultCrypto.kekVerifier(newKek, blobs.vaultId)),
                    rotate = blobs.rotate.copy(mpChangedAt = clock())
                )
                storage.write(updated)
                Logx.i("master_password_changed")
                ChangeResult.Success
            } catch (e: VaultError.Crypto) {
                ChangeResult.WrongPassword
            } catch (e: VaultError) {
                ChangeResult.Failure(e)
            } finally {
                secrets.close()
            }
        }

    /** تولید کلید بازیابی جدید؛ کلید قبلی باطل می‌شود. */
    suspend fun regenerateRecoveryKey(currentPassword: CharArray): RecoveryResult =
        withContext(dispatcher) {
            val blobs = try {
                storage.read()
            } catch (e: VaultError) {
                return@withContext RecoveryResult.Failure(e)
            }

            val secrets = SecretScope()
            try {
                val kek = secrets.track(kdf.deriveKek(currentPassword, blobs.kdf.toParams()))
                val dek = secrets.track(
                    VaultCrypto.unwrapKey(kek, blobs.mpWrap.toBox(), Aad.MASTER_PASSWORD)
                )

                val newRaw = secrets.track(RecoveryKey.generate())
                val salt = SecretBytes.randomSalt()
                val rkKey = RecoveryKey.deriveWrapKey(newRaw, salt)
                val rkWrap = try {
                    VaultCrypto.wrapKey(rkKey, dek, Aad.RECOVERY)
                } finally {
                    SecretBytes.wipe(rkKey)
                }

                val updated = blobs.copy(
                    recoveryWrap = RecoveryWrapDescriptor.from(rkWrap, AAD_TAG_RECOVERY, salt),
                    rotate = blobs.rotate.copy(rkGeneratedAt = clock())
                )
                storage.write(updated)
                Logx.i("recovery_key_regenerated")
                RecoveryResult.Success(RecoveryKey.format(newRaw))
            } catch (e: VaultError.Crypto) {
                RecoveryResult.WrongPassword
            } catch (e: VaultError) {
                RecoveryResult.Failure(e)
            } finally {
                secrets.close()
            }
        }

    /** بررسی رمز بدون تغییر وضعیت نشست (برای صفحه تنظیمات). */
    suspend fun verifyMasterPassword(password: CharArray): Boolean = withContext(dispatcher) {
        val blobs = runCatching { storage.read() }.getOrNull() ?: return@withContext false
        val secrets = SecretScope()
        try {
            val kek = secrets.track(kdf.deriveKek(password, blobs.kdf.toParams()))
            secrets.track(VaultCrypto.unwrapKey(kek, blobs.mpWrap.toBox(), Aad.MASTER_PASSWORD))
            true
        } catch (t: Throwable) {
            false
        } finally {
            secrets.close()
        }
    }

    fun lock() = session.lock()

    // ---------------------------------------------------------------------
    // باز کردن با کلید دستگاه (بیومتریک)
    // ---------------------------------------------------------------------

    /**
     * nonce ذخیره‌شده‌ی deviceWrap (همان IV رمز Keystore) برای مقداردهی اولیه‌ی
     * Cipher قبل از BiometricPrompt. اگر wrap وجود نداشته باشد null.
     */
    suspend fun deviceWrapNonce(): ByteArray? = withContext(dispatcher) {
        runCatching { storage.read().deviceWrap?.toBox()?.nonce }.getOrNull()
    }

    /**
     * فعال‌سازی باز کردن با اثر انگشت.
     *
     * @param cipher یک Cipher از KeystoreGateway که **قبلاً توسط BiometricPrompt
     *        احراز هویت شده** و در حالت ENCRYPT_MODE است. KeyManager خودش هیچ
     *        رمزی از Keystore نمی‌بیند؛ فقط DEK نشست را با آن می‌پیچد.
     *
     * ⚠️ عمداً AAD نمی‌فرستیم: کلید Keystore مخصوص همین alias و غیرقابل export
     * است، بنابراین جابه‌جایی بلاب با wrapهای دیگر رمزگشایی نمی‌شود.
     */
    suspend fun enableDeviceUnlock(cipher: Cipher): DeviceWrapResult = withContext(dispatcher) {
        val dek = try {
            session.requireDek()
        } catch (e: VaultError) {
            return@withContext if (e is VaultError.Locked) DeviceWrapResult.Locked
            else DeviceWrapResult.Failure(e)
        }

        try {
            val blobs = storage.read()
            val box = VaultCrypto.SealedBox(
                nonce = cipher.iv,
                ciphertext = cipher.doFinal(dek)
            )
            storage.write(
                blobs.copy(
                    deviceWrap = WrapDescriptor.from(box, DEVICE_WRAP_LABEL),
                    rotate = blobs.rotate.copy(deviceKeyCreatedAt = clock())
                )
            )
            Logx.i("device_wrap_enabled")
            DeviceWrapResult.Success
        } catch (e: VaultError) {
            DeviceWrapResult.Failure(e)
        } catch (t: Throwable) {
            DeviceWrapResult.Failure(VaultError.Crypto(t))
        } finally {
            SecretBytes.wipe(dek)
        }
    }

    /** حذف deviceWrap؛ کلید Keystore را خودِ فراخوان پاک می‌کند ([KeystoreGateway.deleteKey]). */
    suspend fun disableDeviceUnlock(): Boolean = withContext(dispatcher) {
        try {
            val blobs = storage.read()
            if (blobs.deviceWrap == null) return@withContext true
            storage.write(blobs.copy(deviceWrap = null, rotate = blobs.rotate.copy(deviceKeyCreatedAt = 0L)))
            Logx.i("device_wrap_disabled")
            true
        } catch (e: VaultError) {
            false
        }
    }

    /**
     * باز کردن با اثر انگشت.
     *
     * @param cipher یک Cipher از KeystoreGateway در حالت DECRYPT_MODE که با
     *        [deviceWrapNonce] مقداردهی و توسط BiometricPrompt احراز هویت شده است.
     *
     * هیچ شمارنده‌ی تلاشی مصرف نمی‌شود: تعداد تلاش بیومتریک را خود سیستم‌عامل
     * مدیریت می‌کند و خطای کلید یعنی کاربر باید با رمز اصلی وارد شود.
     */
    suspend fun unlockWithDeviceCipher(cipher: Cipher): UnlockResult = withContext(dispatcher) {
        val blobs = try {
            storage.read()
        } catch (e: VaultError) {
            return@withContext UnlockResult.Failure(e)
        }

        val deviceWrap = blobs.deviceWrap ?: return@withContext UnlockResult.Failure(VaultError.KeyInvalidated())

        val dek = try {
            cipher.doFinal(deviceWrap.toBox().ciphertext)
        } catch (t: Throwable) {
            Logx.e("device_unwrap", "failed")
            return@withContext UnlockResult.Failure(VaultError.KeyInvalidated())
        }

        if (dek.size != SecretBytes.KEY_SIZE) {
            SecretBytes.wipe(dek)
            return@withContext UnlockResult.Failure(VaultError.KeyInvalidated())
        }

        try {
            session.unlock(blobs.vaultId, dek)
            guard.reset()
            Logx.i("unlock_ok", "device")
            UnlockResult.Success(blobs.vaultId)
        } finally {
            SecretBytes.wipe(dek)
        }
    }

    // ---------------------------------------------------------------------

    private companion object {
        // متن AAD از خودِ ثابت‌های Aad گرفته می‌شود تا هرگز از آن جدا نیفتد.
        val AAD_TAG_MASTER = String(Aad.MASTER_PASSWORD, Charsets.UTF_8)
        val AAD_TAG_RECOVERY = String(Aad.RECOVERY, Charsets.UTF_8)
        const val FIELD_RECOVERY_KEY = "recovery_key"
        const val FIELD_NEW_PASSWORD = "new_password"

        /** برچسب مستندسازی در JSON؛ AAD عملاً اعمال نمی‌شود (کلید Keystore یکتاست). */
        const val DEVICE_WRAP_LABEL = "vulta:v1:device"
    }
}

/**
 * بافرهای حساسی که در پایان یک عملیات باید صفر شوند.
 *
 * نکته‌ی کاتلین: upper bound نمی‌تواند آرایه باشد (`<T : ByteArray>` کامپایل نمی‌شود)،
 * پس بدون جنریک نوشته شده؛ همه‌ی فراخوان‌ها هم ByteArray برمی‌گردانند.
 */
internal class SecretScope {
    private val buffers = ArrayList<ByteArray>(8)

    fun track(buffer: ByteArray): ByteArray {
        buffers += buffer
        return buffer
    }

    fun close() {
        buffers.forEach { it.fill(0) }
        buffers.clear()
    }
}

// -------------------------------------------------------------------------
// نتایج
// -------------------------------------------------------------------------

data class VaultMetadata(
    val vaultId: String,
    val createdAt: Long,
    val kdfProfile: KdfProfile,
    val hasBiometricWrap: Boolean,
    val masterPasswordChangedAt: Long,
    val recoveryKeyGeneratedAt: Long
)

sealed interface CreateResult {
    data class Created(val vaultId: String, val recoveryKey: String) : CreateResult
    data class Rejected(val issue: PasswordPolicy.Issue) : CreateResult
    data class Failed(val error: VaultError) : CreateResult
}

sealed interface UnlockResult {
    data class Success(val vaultId: String) : UnlockResult
    data class WrongPassword(val retryAfterMillis: Long) : UnlockResult

    /** کلید بازیابی اشتباه/نامعتبر است (rkWrap باز نشد) — جدا از رمز اصلی. */
    data class WrongRecoveryKey(val retryAfterMillis: Long) : UnlockResult
    data class TooManyAttempts(val retryAfterMillis: Long) : UnlockResult
    data class Failure(val error: VaultError) : UnlockResult
}

sealed interface ChangeResult {
    data object Success : ChangeResult
    data object WrongPassword : ChangeResult
    data class Rejected(val issue: PasswordPolicy.Issue) : ChangeResult
    data class Failure(val error: VaultError) : ChangeResult
}

sealed interface RecoveryResult {
    data class Success(val recoveryKey: String) : RecoveryResult
    data object WrongPassword : RecoveryResult
    data class Failure(val error: VaultError) : RecoveryResult
}

sealed interface DeviceWrapResult {
    data object Success : DeviceWrapResult

    /** نشست قفل است؛ اول باید با رمز باز شود. */
    data object Locked : DeviceWrapResult

    data class Failure(val error: VaultError) : DeviceWrapResult
}
