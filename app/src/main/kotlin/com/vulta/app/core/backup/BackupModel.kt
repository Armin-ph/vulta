package com.vulta.app.core.backup

import com.vulta.app.core.crypto.KeyBlobs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * مدل‌های فایل بکاپ (`.vulta`) — آینه‌ی `docs/07` §۳.
 *
 * قاعده‌ی کلی: **هیچ‌چیز حساسی در header نیست.** header قبل از دانستن رمز
 * خوانده می‌شود، پس فقط متادیتایی در آن می‌رود که برای پیش‌نمایش لازم است
 * (تاریخ، نسخه، شمارش‌ها). محتوای آیتم‌ها ciphertext است و در payload می‌نشیند.
 *
 * ⚠️ تغییر نام فیلدهای `@Serializable` = ناسازگاری با فایل‌های بکاپ موجود.
 */
enum class BackupMode {
    /** کلید از DEK مشتق می‌شود؛ بازگردانی روی همین دستگاه (پس از باز بودن). */
    VAULT_KEY,

    /** کلید از رمز دلخواه؛ فایل همه‌جا باز می‌شود و کلیدها را هم دارد. */
    PASSWORD
}

/** سرآیند فایل — خوانا بدون رمز. */
@Serializable
data class BackupHeader(
    val format: String = FORMAT,
    val v: Int = VERSION,
    val createdAt: Long,
    val appVersion: String,
    val vaultId: String,
    val vaultName: String,
    /** `VAULT_KEY` یا `PASSWORD` — رشته تا مقدار ناشناخته اپ را نشکند. */
    val mode: String,
    /** در حالت `VAULT_KEY` خالی است (کلید از DEK می‌آید، KDF لازم نیست). */
    val kdf: BackupKdf? = null,
    val cipher: BackupCipher,
    val payload: BackupInfo,
    /**
     * SHA-256 از header بدون همین فیلد. تشخیص دستکاری متادیتا **قبل** از مصرف
     * KDF — وگرنه یک فایل دستکاری‌شده می‌توانست هزینه‌ی Argon2 را به ما تحمیل کند.
     */
    @SerialName("headerSha256B64") val headerSha256: String = ""
) {
    val backupMode: BackupMode
        get() = if (mode == BackupMode.PASSWORD.name) BackupMode.PASSWORD else BackupMode.VAULT_KEY

    companion object {
        const val FORMAT = "vulta-backup"
        const val VERSION = 1
    }
}

/**
 * پارامترهای KDF حالت `PASSWORD`.
 *
 * اعداد واقعی ذخیره می‌شوند (نه فقط نام پروفایل) تا ارتقای پروفایل در آینده
 * فایل‌های قدیمی را نخواندنی نکند.
 */
@Serializable
data class BackupKdf(
    val algo: String = "ARGON2ID",
    val memoryKiB: Int,
    val iterations: Int,
    val parallelism: Int,
    val outputLen: Int = 32,
    @SerialName("saltB64") val salt: String,
    val profile: String = "BALANCED"
)

@Serializable
data class BackupCipher(
    val algo: String = "AES-256-GCM",
    @SerialName("nonceB64") val nonce: String
)

/** متادیتای payload — همان چیزی که در پیش‌نمایش دیده می‌شود. */
@Serializable
data class BackupInfo(
    val compressed: Boolean = true,
    @SerialName("plainSha256B64") val plainSha256: String,
    /** حجم payload **قبل از** رمز (بعد از gzip) — برای سقف نسبت فشرده‌سازی. */
    val compressedBytes: Long = 0,
    /** حجم payload قبل از gzip — برای کنترل zip bomb. */
    val plainBytes: Long = 0,
    val itemCount: Int = 0,
    val totpCount: Int = 0,
    val attachmentBytes: Long = 0,
    val containsKeys: Boolean = false
)

/**
 * payload رمزگشایی‌شده (JSON → gzip → AES-GCM).
 *
 * آیتم‌ها **ciphertext** خودشان را حمل می‌کنند (`payloadB64`)؛ یعنی حتی اگر
 * کسی رمز فایل را بشکند، بدون DEK چیزی نمی‌خواند. این همان «دو لایه» ی
 * `docs/07` §۳٫۲ است.
 */
@Serializable
data class BackupPayload(
    val format: String = FORMAT,
    val v: Int = VERSION,
    val createdAt: Long,
    val appVersion: String,
    val vault: BackupVault,
    /** فقط در حالت `PASSWORD` پر می‌شود؛ `deviceWrap` عمداً حذف شده است. */
    val keys: KeyBlobs? = null,
    val items: List<BackupItem> = emptyList(),
    val categories: List<BackupCategory> = emptyList(),
    val tags: List<BackupTag> = emptyList(),
    val totp: List<BackupTotp> = emptyList(),
    val settings: BackupSettings? = null,
    val note: String? = null
) {
    companion object {
        const val FORMAT = "vulta-backup-payload"
        const val VERSION = 1
    }
}

@Serializable
data class BackupVault(
    val id: String,
    val name: String,
    val createdAt: Long,
    val schemaVersion: Int = 1
)

@Serializable
data class BackupItem(
    val id: String,
    val type: String,
    val categoryId: String? = null,
    val favorite: Boolean = false,
    @SerialName("payloadB64") val payload: String,
    @SerialName("nonceB64") val nonce: String,
    val payloadSchema: Int = 1,
    val createdAt: Long,
    val updatedAt: Long,
    val lastPasswordChange: Long? = null,
    val version: Int = 1,
    val lastWriter: String,
    val deletedAt: Long? = null,
    val purgeAfter: Long? = null,
    val sortKey: String? = null,
    /** شناسه‌ی تگ‌ها؛ نام‌ها در بخش `tags` هستند. */
    val tags: List<String> = emptyList()
)

@Serializable
data class BackupCategory(
    val id: String,
    val name: String,
    val colorHex: String,
    val iconKey: String,
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
    val createdAt: Long
)

@Serializable
data class BackupTag(
    val id: String,
    val name: String,
    val colorHex: String,
    val createdAt: Long
)

@Serializable
data class BackupTotp(
    val id: String,
    val itemId: String? = null,
    @SerialName("issuerB64") val issuer: String,
    @SerialName("accountB64") val account: String,
    @SerialName("secretB64") val secret: String,
    @SerialName("nonceB64") val nonce: String,
    val digits: Int = 6,
    val period: Int = 30,
    val algorithm: String = "SHA1",
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * تنظیمات داخل فایل.
 *
 * ⚠️ در ۱٫۰ فقط **ذخیره** می‌شود و بازگردانی آن اعمال نمی‌شود: عوض‌کردن
 * ناگهانی زبان/تم بعد از بازگردانی گیج‌کننده است. برای انتقال دستگاه (فاز ۱۰)
 * همین بخش استفاده می‌شود.
 */
@Serializable
data class BackupSettings(
    val language: String,
    val theme: String,
    val autoLockMinutes: Int,
    val lockOnScreenOff: Boolean
)

/** پیش‌نمایش فایل — بدون رمز و بدون نوشتن هیچ چیزی. */
data class BackupPreview(
    val createdAt: Long,
    val appVersion: String,
    val vaultId: String,
    val vaultName: String,
    val mode: BackupMode,
    val itemCount: Int,
    val totpCount: Int,
    val containsKeys: Boolean,
    val sizeBytes: Long,
    /** آیا این فایل به گاوصندوق فعلی همین دستگاه تعلق دارد؟ */
    val sameVault: Boolean
)

/** نتیجه‌ی «بررسی سلامت» — هر لایه جدا گزارش می‌شود. */
data class BackupVerification(
    val preview: BackupPreview,
    val headerHashOk: Boolean,
    val decryptOk: Boolean,
    val payloadHashOk: Boolean,
    val payloadShapeOk: Boolean,
    /** لایه ۶ (نمونه‌برداری رمزگشایی آیتم با DEK) نیاز به رمز اصلی دارد. */
    val sampleSkipped: Boolean,
    /** نتیجه‌ی لایه ۶؛ `null` = اجرا نشد (گاوصندوق قفل بود). */
    val sampleOk: Boolean? = null
) {
    val allOk: Boolean
        get() = headerHashOk && decryptOk && payloadHashOk && payloadShapeOk && sampleOk != false
}

/**
 * JSON مشترک.
 *
 * `encodeDefaults = true` حیاتی است: هش header روی همین شکل محاسبه می‌شود،
 * پس خواندن و نوشتن دوباره باید بایت‌به‌بایت یکسان باشد.
 */
val BackupJson: Json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    prettyPrint = false
}
