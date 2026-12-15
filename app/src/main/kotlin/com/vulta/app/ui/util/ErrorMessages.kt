package com.vulta.app.ui.util

import androidx.annotation.StringRes
import com.vulta.app.R
import com.vulta.app.core.VaultError
import com.vulta.app.domain.security.PasswordPolicy

/**
 * تبدیل خطاهای دامنه به رشته‌ی ترجمه‌شده.
 *
 * قاعده: پیام استثنا **هرگز** نمایش داده نمی‌شود (ممکن است داده‌ی کاربر داشته باشد)؛
 * فقط نوع خطا به یک رشته‌ی ثابت نگاشت می‌شود.
 *
 * `when`ها عمداً بدون `else` هستند: افزودن نوع خطای جدید باید کامپایل را بشکند
 * تا مجبور شویم متن کاربرپسند برایش بنویسیم.
 */
@get:StringRes
val PasswordPolicy.Issue.messageRes: Int
    get() = when (this) {
        PasswordPolicy.Issue.TOO_SHORT -> R.string.err_password_short
        PasswordPolicy.Issue.TOO_LONG -> R.string.err_password_long
        PasswordPolicy.Issue.TOO_COMMON -> R.string.err_password_common
        PasswordPolicy.Issue.SINGLE_REPEATED_CHARACTER -> R.string.err_password_repeated
        PasswordPolicy.Issue.ALL_DIGITS -> R.string.err_password_digits
    }

@get:StringRes
val VaultError.messageRes: Int
    get() = when (this) {
        is VaultError.WrongPassword -> R.string.err_wrong_password
        is VaultError.LockedOut -> R.string.err_locked_out
        is VaultError.CorruptedVault -> R.string.err_corrupted_vault
        is VaultError.KeyInvalidated -> R.string.err_biometric_invalidated
        is VaultError.KdfUnavailable -> R.string.err_kdf_unavailable
        is VaultError.Storage -> R.string.err_storage
        is VaultError.Crypto -> R.string.err_crypto
        is VaultError.NoVault -> R.string.err_no_vault
        is VaultError.InvalidInput -> R.string.err_invalid_input
        is VaultError.Locked -> R.string.err_locked
        is VaultError.AlreadyExists -> R.string.err_already_exists
        is VaultError.BackupNotVulta -> R.string.err_backup_magic
        is VaultError.BackupVersion -> R.string.err_backup_version
        is VaultError.BackupCorrupt -> R.string.err_backup_corrupt
        is VaultError.BackupWrongPassword -> R.string.err_backup_wrong_password
        is VaultError.BackupWrongVault -> R.string.err_backup_wrong_vault
        is VaultError.BackupTooLarge -> R.string.err_backup_too_large
    }
