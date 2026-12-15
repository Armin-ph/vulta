package com.vulta.app.core

/**
 * خطاهای دامنه‌ی گاوصندوق.
 *
 * قاعده: پیام (message) این کلاس‌ها **هرگز** به کاربر نمایش داده نمی‌شود.
 * UI فقط نوع خطا را می‌بیند و رشته‌ی ترجمه‌شده را نشان می‌دهد؛ بنابراین
 * هیچ داده‌ی کاربر (رمز، محتوا) در پیام‌ها قرار نمی‌گیرد.
 */
sealed class VaultError(
    message: String? = null,
    cause: Throwable? = null
) : Exception(message, cause) {

    /** رمز اصلی نادرست است (تگ GCM باز نشد). */
    class WrongPassword : VaultError("wrong-password")

    /** تعداد تلاش بیش از حد؛ تا رسیدن تایمر نباید تلاش شود. */
    class LockedOut(val retryAfterMillis: Long) : VaultError("locked-out")

    /** فایل کلیدها وجود ندارد یا ساختارش معتبر نیست. */
    class CorruptedVault(cause: Throwable? = null) : VaultError("corrupted-vault", cause)

    /** کلید Keystore با ثبت بیومتریک جدید باطل شده است. */
    class KeyInvalidated : VaultError("key-invalidated")

    /** کتابخانه‌ی Argon2 روی این دستگاه قابل بارگذاری نیست. */
    class KdfUnavailable(cause: Throwable? = null) : VaultError("kdf-unavailable", cause)

    /** خطای نوشتن/خواندن دیسک. */
    class Storage(cause: Throwable? = null) : VaultError("storage", cause)

    /** خطای رمزنگاری (تگ نامعتبر، پارامتر بد). */
    class Crypto(cause: Throwable? = null) : VaultError("crypto", cause)

    /** هنوز گاوصندوقی ساخته نشده است. */
    class NoVault : VaultError("no-vault")

    /** گاوصندوق قبلاً ساخته شده و نباید دوباره ساخته شود. */
    class AlreadyExists : VaultError("already-exists")

    /** ورودی کاربر (مثلاً کلید بازیابی) از نظر قالب نامعتبر است. */
    class InvalidInput(val field: String) : VaultError("invalid-input:$field")

    /** گاوصندوق قفل است و این عملیات به کلید نیاز دارد. */
    class Locked : VaultError("locked")

    // ------------------------------------------------------------------
    // بکاپ (فاز ۹)
    // ------------------------------------------------------------------

    /** فایل انتخاب‌شده بکاپ Vulta نیست (MAGIC یا فرمت خوانا نیست). */
    class BackupNotVulta : VaultError("backup-magic")

    /** نسخه‌ی فایل از این نسخه‌ی اپ جدیدتر است. */
    class BackupVersion(val found: Int) : VaultError("backup-version")

    /** فایل بکاپ آسیب‌دیده یا دست‌کاری‌شده است (هش/ساختار). */
    class BackupCorrupt(cause: Throwable? = null) : VaultError("backup-corrupt", cause)

    /**
     * رمز بکاپ درست نیست.
     *
     * عمداً از [Crypto] جدا است: به کاربر باید «رمز بکاپ نادرست است» گفته شود،
     * نه «خطای رمزنگاری». تگ GCM در هر دو حالت یکسان شکست می‌خورد، پس تفکیک
     * فقط در لایه‌ای معنا دارد که بداند کلید از رمز کاربر آمده است.
     */
    class BackupWrongPassword(cause: Throwable? = null) :
        VaultError("backup-wrong-password", cause)

    /** فایل به گاوصندوق دیگری تعلق دارد (در حالت ادغام یا VAULT_KEY). */
    class BackupWrongVault : VaultError("backup-wrong-vault")

    /** حجم فایل یا نسبت فشرده‌سازی از سقف گذشته است (محافظت از zip bomb). */
    class BackupTooLarge : VaultError("backup-too-large")
}
