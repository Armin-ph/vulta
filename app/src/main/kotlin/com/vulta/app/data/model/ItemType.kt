package com.vulta.app.data.model

/**
 * انواع آیتم گاوصندوق — مطابق `docs/03` §۳.
 * در DB به‌صورت TEXT ذخیره می‌شود؛ تبدیل فقط اینجا.
 */
enum class ItemType {
    WEBSITE,
    EMAIL,
    SOCIAL,
    BANKING,
    SERVER,
    SSH_FTP,
    WIFI,
    LICENSE,
    API_KEY,
    NOTE,
    IDENTITY,
    CUSTOM;

    companion object {
        /** مقادیر نامعلوم (نسخه‌ی جدیدتر اپ) → CUSTOM، نه کرش. */
        fun fromName(name: String?): ItemType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: CUSTOM
    }
}
