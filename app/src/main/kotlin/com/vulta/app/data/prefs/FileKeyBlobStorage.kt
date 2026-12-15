package com.vulta.app.data.prefs

import android.content.Context
import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.KeyBlobStorage
import com.vulta.app.core.crypto.KeyBlobs
import com.vulta.app.core.util.Logx
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * پیاده‌سازی فایلی [KeyBlobStorage].
 *
 * محل: `noBackupFilesDir/vault/` — این پوشه در Google Backup و انتقال دستگاه
 * شرکت نمی‌کند (در کنار `allowBackup=false`).
 *
 * نوشتن اتمیک:
 * ```
 *   keys.json.tmp  →  write + fsync  →  keys.json.bak (نسخه قبلی)  →  rename
 * ```
 * اگر در میانه برق قطع شود، یا فایل قدیمی سالم می‌ماند یا فایل جدید کامل؛
 * فایل نیمه‌نوشته هرگز به‌عنوان `keys.json` دیده نمی‌شود.
 */
class FileKeyBlobStorage(context: Context) : KeyBlobStorage {

    private val directory: File = File(context.noBackupFilesDir, "vault")
    private val file: File = File(directory, FILE_NAME)
    private val tempFile: File = File(directory, "$FILE_NAME.tmp")
    private val backupFile: File = File(directory, "$FILE_NAME.bak")

    override fun exists(): Boolean = file.exists() && file.length() > 0

    override fun read(): KeyBlobs {
        if (!exists()) throw VaultError.NoVault()
        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (e: IOException) {
            throw VaultError.Storage(e)
        }
        return try {
            val blobs = KeyBlobs.json.decodeFromString(KeyBlobs.serializer(), text)
            if (blobs.format != KeyBlobs.FORMAT || blobs.version > KeyBlobs.CURRENT_VERSION) {
                throw VaultError.CorruptedVault()
            }
            blobs
        } catch (e: VaultError) {
            throw e
        } catch (t: Throwable) {
            throw VaultError.CorruptedVault(t)
        }
    }

    override fun write(blobs: KeyBlobs) {
        val payload = KeyBlobs.json.encodeToString(KeyBlobs.serializer(), blobs)

        try {
            if (!directory.exists() && !directory.mkdirs()) {
                throw VaultError.Storage(IOException("cannot create vault directory"))
            }

            FileOutputStream(tempFile).use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }

            // نسخه‌ی سالم قبلی را برای بازگردانی نگه می‌داریم.
            if (file.exists()) {
                file.copyTo(backupFile, overwrite = true)
            }

            if (!tempFile.renameTo(file)) {
                // برخی فایل‌سیستم‌ها rename روی فایل موجود را قبول نمی‌کنند.
                if (!file.delete() || !tempFile.renameTo(file)) {
                    throw VaultError.Storage(IOException("cannot commit key file"))
                }
            }
            Logx.d("keys_written")
        } catch (e: VaultError) {
            tempFile.delete()
            throw e
        } catch (e: IOException) {
            tempFile.delete()
            throw VaultError.Storage(e)
        }
    }

    override fun delete() {
        tempFile.delete()
        backupFile.delete()
        file.delete()
        Logx.d("keys_deleted")
    }

    override fun hasBackupCopy(): Boolean = backupFile.exists() && backupFile.length() > 0

    override fun restoreBackupCopy(): Boolean {
        if (!hasBackupCopy()) return false
        return try {
            backupFile.copyTo(tempFile, overwrite = true)
            if (!tempFile.renameTo(file)) {
                file.delete()
                tempFile.renameTo(file)
            } else true
        } catch (e: IOException) {
            Logx.e("keys_restore", "storage")
            false
        }
    }

    private companion object {
        const val FILE_NAME = "vault.keys.json"
    }
}
