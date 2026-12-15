package com.vulta.app.data.model.payload

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.vulta.app.core.util.PersianText

/**
 * payload رمزشده‌ی آیتم.
 *
 * یک کلاس flat با فیلدهای اختیاری برای همه‌ی انواع (تصمیم ثبت‌شده: به‌جای
 * کلاس جدا per-type). نسخه‌بندی با `schema` و `ignoreUnknownKeys = true`
 * سازگاری آینده را تضمین می‌کند (`docs/03` §۴).
 *
 * ⚠️ هر تغییر در این کلاس = تغییر payload_schema یا patch نسخه‌ی فعلی؛
 * از حذف/تغییر نام فیلد خودداری شود (ignoreUnknownKeys فقط اضافه را می‌پوشاند).
 */
@Serializable
data class ItemPayload(
    val schema: Int = 1,
    val title: String = "",
    val url: String? = null,
    val username: String? = null,
    val password: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val notes: String? = null,
    val customFields: List<CustomField> = emptyList(),

    // --- WEBSITE ---
    val registrationDate: String? = null,
    val twoFactorEnabled: Boolean? = null,
    val serviceId: String? = null,

    // --- EMAIL ---
    val provider: String? = null,
    val imapHost: String? = null,
    val imapPort: Int? = null,
    val smtpHost: String? = null,
    val smtpPort: Int? = null,
    val appPassword: String? = null,

    // --- SOCIAL ---
    val platform: String? = null,
    val handle: String? = null,
    val recoveryEmail: String? = null,

    // --- BANKING ---
    val bankName: String? = null,
    val cardNumber: String? = null,
    val iban: String? = null,
    val accountNumber: String? = null,
    val cvv: String? = null,
    val cardExpiry: String? = null,
    val holderName: String? = null,
    val onlineBankingUrl: String? = null,

    // --- SERVER ---
    val host: String? = null,
    val port: Int? = null,
    /** ssh | rdp | vnc | ftp | sftp */
    val protocol: String? = null,
    val privateKey: String? = null,
    val passphrase: String? = null,
    val fingerprint: String? = null,

    // --- WIFI ---
    val ssid: String? = null,
    /** WPA2 | WPA3 | WEP */
    val security: String? = null,
    val hidden: Boolean? = null,

    // --- LICENSE ---
    val productName: String? = null,
    val licenseKey: String? = null,
    val licensedTo: String? = null,
    val purchaseDate: String? = null,
    val expiryDate: String? = null,
    val vendor: String? = null,
    val orderId: String? = null,

    // --- API_KEY ---
    val service: String? = null,
    val keyId: String? = null,
    val secretKey: String? = null,
    /** prod | staging | dev */
    val environment: String? = null,
    val scopes: List<String>? = null,
    val endpoint: String? = null,

    // --- NOTE ---
    val content: String? = null,
    val isPinned: Boolean? = null,

    // --- IDENTITY ---
    val firstName: String? = null,
    val lastName: String? = null,
    val nationalId: String? = null,
    val passportNumber: String? = null,
    val birthDate: String? = null,
    val address: String? = null,
    val city: String? = null,
    val postalCode: String? = null,
    val country: String? = null,

    // --- CUSTOM ---
    val iconKey: String? = null,

    // --- پیوست‌ها (شناسه‌ها؛ محتوا جدا رمز می‌شود) ---
    @SerialName("attachments") val attachmentIds: List<String> = emptyList()
)

@Serializable
data class CustomField(
    val label: String,
    val value: String,
    val sensitive: Boolean = false,
    /** TEXT | PASSWORD | URL | DATE | NUMBER */
    val kind: String = "TEXT"
)

/** نمایش JSON بدون رفت‌وبرگشت رمز (مثلاً برای اشتراک‌گذاری امن آینده). */
enum class PayloadKind { TEXT, PASSWORD, URL, DATE, NUMBER }

/**
 * کدک payload. تنها نقطه‌ی تبدیل JSON↔بایت.
 */
object ItemPayloadCodec {

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encode(payload: ItemPayload): ByteArray =
        json.encodeToString(ItemPayload.serializer(), payload).toByteArray(Charsets.UTF_8)

    fun decode(bytes: ByteArray): ItemPayload =
        json.decodeFromString(ItemPayload.serializer(), String(bytes, Charsets.UTF_8))
}

/**
 * کلید مرتب‌سازی الفبایی (`sort_key` در DB).
 * مرتب‌سازی واقعی در RAM انجام می‌شود؛ این ستون فقط همین نرمال‌سازی را
 * ذخیره می‌کند تا SQL هم بتواند یک مرتب‌سازی پایدار بدهد.
 */
object SortKey {

    /**
     * نرمال‌سازی با [PersianText] انجام می‌شود تا ترتیب الفبایی فارسی درست باشد
     * (ي/ك عربی، نیم‌فاصله، اعراب، ارقام فارسی — همه یکسان می‌شوند).
     */
    fun of(title: String): String = PersianText.sortKey(title).ifEmpty { "~" }
}
