package com.vulta.app.core.crypto

/**
 * ذخیره‌گاه فایل کلیدها.
 *
 * interface جدا شده تا منطق [com.vulta.app.core.session.KeyManager] روی JVM
 * (بدون Android) قابل تست باشد.
 *
 * قواعد پیاده‌سازی:
 *  • نوشتن باید اتمیک باشد (temp → fsync → rename).
 *  • نسخه‌ی قبلی به‌عنوان `.bak` نگه داشته شود تا بازگردانی نیمه‌کاره ممکن شود.
 *  • فایل باید در `noBackupFilesDir` باشد تا Google Backup نبیند.
 */
interface KeyBlobStorage {

    fun exists(): Boolean

    /** @throws com.vulta.app.core.VaultError.CorruptedVault اگر فایل یا JSON معتبر نباشد. */
    fun read(): KeyBlobs

    /** @throws com.vulta.app.core.VaultError.Storage در صورت خطای دیسک. */
    fun write(blobs: KeyBlobs)

    fun delete()

    /** آیا نسخه‌ی پشتیبان دستی موجود است؟ */
    fun hasBackupCopy(): Boolean

    /** بازگردانی از نسخه‌ی پشتیبان؛ اگر نبود false. */
    fun restoreBackupCopy(): Boolean
}
