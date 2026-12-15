package com.vulta.app.ui.screens.backup

import android.content.Context
import android.net.Uri
import com.vulta.app.core.VaultError
import com.vulta.app.core.backup.BackupFormat
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * خواندن/نوشتن فایل بکاپ از مسیرهای سیستم (SAF) یا فضای اپ.
 *
 * چرا این‌جا و نه در `BackupManager`؟ چون `ContentResolver` و `Uri` مال لایه‌ی
 * UI/Android است و می‌خواهیم `BackupManager` تا حد امکان ساده بماند.
 *
 * ⚠️ خواندن با سقف است: یک فایل ۲ گیگابایتی نباید حافظه را ببلعد.
 */
object BackupIo {

    /** خواندن کامل با سقف [BackupFormat.MAX_FILE_BYTES]. */
    fun read(context: Context, uri: Uri): ByteArray {
        val resolver = context.contentResolver
        val input = resolver.openInputStream(uri) ?: throw VaultError.Storage()

        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > BackupFormat.MAX_FILE_BYTES) throw VaultError.BackupTooLarge()
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    fun read(file: File): ByteArray {
        if (!file.exists()) throw VaultError.Storage()
        if (file.length() > BackupFormat.MAX_FILE_BYTES) throw VaultError.BackupTooLarge()
        return file.readBytes()
    }

    /** نوشتن در مقصد انتخاب‌شده‌ی کاربر. */
    fun write(context: Context, uri: Uri, bytes: ByteArray) {
        val output = context.contentResolver.openOutputStream(uri) ?: throw VaultError.Storage()
        output.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
    }
}

/** حجم خوانا — بدون وابستگی به Locale تا در هر زبان یک شکل داشته باشد. */
fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0)
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
