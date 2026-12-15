package com.vulta.app.data.repo

import androidx.room.withTransaction
import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.Aad
import com.vulta.app.core.crypto.Hkdf
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.crypto.VaultCrypto
import com.vulta.app.core.session.VaultSession
import com.vulta.app.core.util.Logx
import com.vulta.app.data.db.VultaDatabase
import com.vulta.app.data.db.entity.ActivityLogEntity
import com.vulta.app.data.db.entity.TotpAccountEntity
import com.vulta.app.data.prefs.DeviceIdentityStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** حساب TOTP رمزگشایی‌شده برای UI. */
data class DecryptedTotp(
    val id: String,
    val vaultId: String,
    val itemId: String?,
    val issuer: String,
    val accountName: String,
    val secretBase32: String,
    val digits: Int,
    val period: Int,
    val algorithm: String,
    val sortOrder: Int
)

/**
 * ریپازیتوری TOTP.
 *
 * رمزنگاری: سه فیلد حساس (issuer، account_name، secret) هر کدام با **کلید
 * زیرمجموعه‌ی مجزا** از HKDF(DEK, salt=nonce, info=Aad.totp(id)+":field")
 * رمز می‌شوند و همه با یک nonce ذخیره می‌شوند.
 *
 * چرا این طراحی؟ DDL مرجع می‌گفت «یک nonce برای سه فیلد»؛ با یک کلید AES این
 * یعنی nonce-reuse در GCM که افشای XOR plaintext‌هاست. زیرکلیدهای مجزا همان
 * ساختار DDL را نگه می‌دارند و ایمن می‌کنند. (توضیح در DEVELOPER.md و یادداشت
 * `docs/03`.)
 */
class TotpRepository(
    private val db: VultaDatabase,
    private val session: VaultSession,
    private val deviceIdentity: DeviceIdentityStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {

    fun observe(vaultId: String): Flow<List<DecryptedTotp>> =
        db.totpDao().observeForVault(vaultId).map { rows ->
            val dek = session.requireDek()
            try {
                rows.map { decrypt(it, dek) }
            } finally {
                SecretBytes.wipe(dek)
            }
        }.flowOn(io)

    suspend fun save(
        vaultId: String,
        itemId: String?,
        issuer: String,
        accountName: String,
        secretBase32: String,
        digits: Int = 6,
        period: Int = 30,
        algorithm: String = "SHA1",
        sortOrder: Int = 0
    ): String = withContext(io) {
        val dek = session.requireDek()
        val id = java.util.UUID.randomUUID().toString()
        val now = clock()
        val device = deviceIdentity.id()
        val nonce = SecretBytes.randomNonce()

        val issuerCt = sealField(dek, nonce, id, FIELD_ISSUER, issuer.toByteArray(Charsets.UTF_8))
        val accountCt = sealField(dek, nonce, id, FIELD_ACCOUNT, accountName.toByteArray(Charsets.UTF_8))
        val secretCt = sealField(dek, nonce, id, FIELD_SECRET, secretBase32.toByteArray(Charsets.UTF_8))

        try {
            db.withTransaction {
                db.totpDao().upsert(
                    TotpAccountEntity(
                        id = id,
                        vaultId = vaultId,
                        itemId = itemId,
                        issuer = issuerCt,
                        accountName = accountCt,
                        secret = secretCt,
                        nonce = nonce,
                        digits = digits,
                        period = period,
                        algorithm = algorithm,
                        sortOrder = sortOrder,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                db.activityDao().insert(
                    ActivityLogEntity(
                        vaultId = vaultId,
                        event = "TOTP_SAVED",
                        itemId = itemId,
                        deviceId = device,
                        ts = now
                    )
                )
            }
        } finally {
            SecretBytes.wipe(issuerCt, accountCt, secretCt)
        }
        Logx.i("totp_saved")
        id
    }

    suspend fun delete(id: String): Unit = withContext(io) {
        val device = deviceIdentity.id()
        val now = clock()
        db.withTransaction {
            val account = db.totpDao().getById(id)
            db.totpDao().delete(id)
            if (account != null) {
                db.activityDao().insert(
                    ActivityLogEntity(
                        vaultId = account.vaultId,
                        event = "TOTP_DELETED",
                        itemId = account.itemId,
                        deviceId = device,
                        ts = now
                    )
                )
            }
        }
    }

    // ------------------------------------------------------------------

    private fun decrypt(row: TotpAccountEntity, dek: ByteArray): DecryptedTotp {
        val issuer = openField(dek, row.nonce, row.id, FIELD_ISSUER, row.issuer)
        val account = openField(dek, row.nonce, row.id, FIELD_ACCOUNT, row.accountName)
        val secret = openField(dek, row.nonce, row.id, FIELD_SECRET, row.secret)
        return try {
            DecryptedTotp(
                id = row.id,
                vaultId = row.vaultId,
                itemId = row.itemId,
                issuer = String(issuer, Charsets.UTF_8),
                accountName = String(account, Charsets.UTF_8),
                secretBase32 = String(secret, Charsets.UTF_8),
                digits = row.digits,
                period = row.period,
                algorithm = row.algorithm,
                sortOrder = row.sortOrder
            )
        } finally {
            SecretBytes.wipe(issuer, account, secret)
        }
    }

    private fun subKey(dek: ByteArray, nonce: ByteArray, totpId: String, field: String): ByteArray {
        val info = (String(Aad.totp(totpId), Charsets.UTF_8) + ":$field").toByteArray(Charsets.UTF_8)
        return try {
            Hkdf.derive(salt = nonce, ikm = dek, info = info, length = SecretBytes.KEY_SIZE)
        } finally {
            SecretBytes.wipe(info)
        }
    }

    private fun sealField(
        dek: ByteArray,
        nonce: ByteArray,
        totpId: String,
        field: String,
        plaintext: ByteArray
    ): ByteArray {
        val key = subKey(dek, nonce, totpId, field)
        try {
            return VaultCrypto.seal(key, plaintext, Aad.totp(totpId)).ciphertext
        } finally {
            SecretBytes.wipe(key)
        }
    }

    private fun openField(
        dek: ByteArray,
        nonce: ByteArray,
        totpId: String,
        field: String,
        ciphertext: ByteArray
    ): ByteArray {
        val key = subKey(dek, nonce, totpId, field)
        try {
            return VaultCrypto.open(key, VaultCrypto.SealedBox(nonce, ciphertext), Aad.totp(totpId))
        } catch (t: Throwable) {
            throw VaultError.Crypto(t)
        } finally {
            SecretBytes.wipe(key)
        }
    }

    private companion object {
        const val FIELD_ISSUER = "issuer"
        const val FIELD_ACCOUNT = "account"
        const val FIELD_SECRET = "secret"
    }
}
