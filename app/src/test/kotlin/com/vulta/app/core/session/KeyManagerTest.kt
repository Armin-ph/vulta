package com.vulta.app.core.session

import com.google.common.truth.Truth.assertThat
import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.Argon2Kdf
import com.vulta.app.core.crypto.KeyBlobStorage
import com.vulta.app.core.crypto.KeyBlobs
import com.vulta.app.core.crypto.KdfParams
import com.vulta.app.core.crypto.KdfProfile
import com.vulta.app.domain.security.PasswordPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.security.MessageDigest

/**
 * تست‌های منطق مدیریت کلید روی JVM (بدون Android).
 *
 * چرا این تست‌ها مهم‌اند؟ چون همه‌ی جریان‌های حساس (ساخت، باز کردن، تغییر رمز،
 * بازیابی) اینجا بدون نیاز به دستگاه و بدون Argon2 واقعی سنجیده می‌شوند.
 *
 * Argon2 واقعی در تست instrumentation جداگانه سنجیده می‌شود (کتابخانه native).
 */
class KeyManagerTest {

    private var now = 1_700_000_000_000L

    private val storage = InMemoryKeyBlobStorage()
    private val session = VaultSession()
    private val guard = InMemoryAttemptGuard { now }

    private val keyManager = KeyManager(
        storage = storage,
        kdf = DeterministicTestKdf(),
        session = session,
        guard = guard,
        clock = { now },
        dispatcher = Dispatchers.Unconfined
    )

    private val password = "correct horse battery".toCharArray()

    // ---------------------------------------------------------------------

    @Test
    fun `createVault produces a recovery key and unlocks the session`() = runBlocking {
        val result = keyManager.createVault(password, KdfProfile.LOW)

        assertThat(result).isInstanceOf(CreateResult.Created::class.java)
        val created = result as CreateResult.Created
        assertThat(created.recoveryKey.length).isEqualTo(39) // 32 کاراکتر + ۷ خط تیره
        assertThat(keyManager.hasVault()).isTrue()
        assertThat(session.isUnlocked).isTrue()
    }

    @Test
    fun `createVault rejects a weak password`() = runBlocking {
        val result = keyManager.createVault("123".toCharArray(), KdfProfile.LOW)

        assertThat(result).isInstanceOf(CreateResult.Rejected::class.java)
        assertThat((result as CreateResult.Rejected).issue).isEqualTo(PasswordPolicy.Issue.TOO_SHORT)
        assertThat(keyManager.hasVault()).isFalse()
    }

    @Test
    fun `unlock succeeds with the right password and fails with a wrong one`() = runBlocking {
        keyManager.createVault(password, KdfProfile.LOW)
        keyManager.lock()

        val ok = keyManager.unlockWithPassword(password)
        assertThat(ok).isInstanceOf(UnlockResult.Success::class.java)
        assertThat(session.isUnlocked).isTrue()

        keyManager.lock()
        val bad = keyManager.unlockWithPassword("wrong password here".toCharArray())
        assertThat(bad).isInstanceOf(UnlockResult.WrongPassword::class.java)
        assertThat(session.isUnlocked).isFalse()
    }

    @Test
    fun `repeated failures trigger a lockout window`() = runBlocking {
        keyManager.createVault(password, KdfProfile.LOW)
        keyManager.lock()

        val wrong = "wrong password here".toCharArray()
        repeat(4) { keyManager.unlockWithPassword(wrong) }

        val blocked = keyManager.unlockWithPassword(wrong)
        assertThat(blocked).isInstanceOf(UnlockResult.TooManyAttempts::class.java)
        assertThat((blocked as UnlockResult.TooManyAttempts).retryAfterMillis).isGreaterThan(0L)

        // گذشت زمان → تلاش دوباره مجاز است.
        now += 6_000L
        val afterWait = keyManager.unlockWithPassword(wrong)
        assertThat(afterWait).isInstanceOf(UnlockResult.WrongPassword::class.java)
    }

    @Test
    fun `a successful unlock clears the failure counter`() = runBlocking {
        keyManager.createVault(password, KdfProfile.LOW)
        keyManager.lock()

        keyManager.unlockWithPassword("wrong password here".toCharArray())
        keyManager.unlockWithPassword(password)

        assertThat(guard.remainingDelayMillis()).isEqualTo(0L)
    }

    @Test
    fun `changing the master password rotates the wrap and invalidates the old one`() = runBlocking {
        keyManager.createVault(password, KdfProfile.LOW)
        val oldBlobs = storage.read()

        val newPassword = "a brand new passphrase".toCharArray()
        val changed = keyManager.changeMasterPassword(password, newPassword)
        assertThat(changed).isEqualTo(ChangeResult.Success)

        val newBlobs = storage.read()
        assertThat(newBlobs.mpWrap.ciphertext).isNotEqualTo(oldBlobs.mpWrap.ciphertext)
        assertThat(newBlobs.kdf.salt).isNotEqualTo(oldBlobs.kdf.salt)
        // داده‌ی گاوصندوق دست‌نخورده است؛ فقط wrap عوض شده.
        assertThat(newBlobs.vaultId).isEqualTo(oldBlobs.vaultId)

        keyManager.lock()
        assertThat(keyManager.unlockWithPassword(password))
            .isInstanceOf(UnlockResult.WrongPassword::class.java)
        assertThat(keyManager.unlockWithPassword(newPassword))
            .isInstanceOf(UnlockResult.Success::class.java)
    }

    @Test
    fun `changing the password with a wrong current password is refused`() = runBlocking {
        keyManager.createVault(password, KdfProfile.LOW)
        val before = storage.read().mpWrap.ciphertext

        val result = keyManager.changeMasterPassword("not my password".toCharArray(), "another passphrase".toCharArray())

        assertThat(result).isEqualTo(ChangeResult.WrongPassword)
        assertThat(storage.read().mpWrap.ciphertext).isEqualTo(before)
    }

    @Test
    fun `recovery key unlocks and installs a new master password`() = runBlocking {
        val created = keyManager.createVault(password, KdfProfile.LOW) as CreateResult.Created
        keyManager.lock()

        val recovered = keyManager.unlockWithRecoveryKey(created.recoveryKey, "recovered pass 1".toCharArray())
        assertThat(recovered).isInstanceOf(UnlockResult.Success::class.java)
        assertThat(session.isUnlocked).isTrue()

        keyManager.lock()
        assertThat(keyManager.unlockWithPassword("recovered pass 1".toCharArray()))
            .isInstanceOf(UnlockResult.Success::class.java)
        keyManager.lock()
        assertThat(keyManager.unlockWithPassword(password))
            .isInstanceOf(UnlockResult.WrongPassword::class.java)
    }

    @Test
    fun `a malformed recovery key is rejected without consuming attempts`() = runBlocking {
        keyManager.createVault(password, KdfProfile.LOW)
        keyManager.lock()

        val result = keyManager.unlockWithRecoveryKey("not-a-real-key", "recovered pass 1".toCharArray())

        assertThat(result).isInstanceOf(UnlockResult.Failure::class.java)
        assertThat((result as UnlockResult.Failure).error)
            .isInstanceOf(VaultError.InvalidInput::class.java)
        assertThat(guard.remainingDelayMillis()).isEqualTo(0L)
    }

    @Test
    fun `regenerating the recovery key invalidates the previous one`() = runBlocking {
        val created = keyManager.createVault(password, KdfProfile.LOW) as CreateResult.Created

        val regenerated = keyManager.regenerateRecoveryKey(password)
        assertThat(regenerated).isInstanceOf(RecoveryResult.Success::class.java)
        val newKey = (regenerated as RecoveryResult.Success).recoveryKey
        assertThat(newKey).isNotEqualTo(created.recoveryKey)

        keyManager.lock()
        val old = keyManager.unlockWithRecoveryKey(created.recoveryKey, "recovered pass 1".toCharArray())
        assertThat(old).isInstanceOf(UnlockResult.WrongRecoveryKey::class.java)

        keyManager.lock()
        val fresh = keyManager.unlockWithRecoveryKey(newKey, "recovered pass 2".toCharArray())
        assertThat(fresh).isInstanceOf(UnlockResult.Success::class.java)
    }

    @Test
    fun `verifyMasterPassword does not change the session`() = runBlocking {
        keyManager.createVault(password, KdfProfile.LOW)
        keyManager.lock()

        assertThat(keyManager.verifyMasterPassword(password)).isTrue()
        assertThat(keyManager.verifyMasterPassword("wrong password here".toCharArray())).isFalse()
        assertThat(session.isUnlocked).isFalse()
    }

    @Test
    fun `metadata exposes profile and timestamps`() = runBlocking {
        keyManager.createVault(password, KdfProfile.STRONG)

        val meta = keyManager.metadata()
        assertThat(meta).isNotNull()
        assertThat(meta!!.kdfProfile).isEqualTo(KdfProfile.STRONG)
        assertThat(meta.hasBiometricWrap).isFalse()
        assertThat(meta.createdAt).isEqualTo(now)
    }

    @Test
    fun `a corrupted key file is reported instead of crashing`() = runBlocking {
        storage.rawText = "{ not json"
        val result = keyManager.unlockWithPassword(password)

        assertThat(result).isInstanceOf(UnlockResult.Failure::class.java)
        assertThat((result as UnlockResult.Failure).error)
            .isInstanceOf(VaultError.CorruptedVault::class.java)
    }

    @Test
    fun `lock wipes the session key`() = runBlocking {
        keyManager.createVault(password, KdfProfile.LOW)
        keyManager.lock()

        assertThat(session.isUnlocked).isFalse()
        val thrown = runCatching { session.requireDek() }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(VaultError.Locked::class.java)
    }
}

// -------------------------------------------------------------------------
// جایگزین‌های تست
// -------------------------------------------------------------------------

/** KDF قطعی و سریع: Argon2 واقعی روی JVM بارگذاری نمی‌شود. */
private class DeterministicTestKdf : Argon2Kdf {
    override fun deriveKek(password: CharArray, params: KdfParams): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(Argon2Kdf.passwordToBytes(password))
        digest.update(params.salt)
        digest.update(params.memoryKiB.toString().toByteArray())
        digest.update(params.iterations.toString().toByteArray())
        return digest.digest()
    }

    override fun isAvailable(): Boolean = true
}

private class InMemoryKeyBlobStorage : KeyBlobStorage {
    private var blobs: KeyBlobs? = null
    var rawText: String? = null

    override fun exists(): Boolean = blobs != null || rawText != null

    override fun read(): KeyBlobs {
        rawText?.let { throw VaultError.CorruptedVault() }
        return blobs ?: throw VaultError.NoVault()
    }

    override fun write(blobs: KeyBlobs) {
        this.blobs = blobs
        rawText = null
    }

    override fun delete() {
        blobs = null
        rawText = null
    }

    override fun hasBackupCopy(): Boolean = false

    override fun restoreBackupCopy(): Boolean = false
}
