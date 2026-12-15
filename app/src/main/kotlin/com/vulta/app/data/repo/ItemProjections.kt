package com.vulta.app.data.repo

import com.vulta.app.core.autofill.TotpSecret
import com.vulta.app.core.security.AuditItem

/**
 * نگاشت آیتم‌های رمزگشایی‌شده به «نمای امنیتی» — یک منبع، سه مصرف‌کننده.
 *
 * صفحهٔ خانه، مرکز امنیت و Autofill هر سه فقط به چهار-پنج فیلد آیتم نیاز دارند
 * (عنوان، آدرس، نام کاربری، رمز، تاریخ تغییر). اگر هر کدام نسخهٔ خودشان را
 * بنویسند، دیر یا زود یکی «`twoFactorEnabled`» را جا می‌اندازد و همان صفحه
 * همه‌چیز را «بدون ۲FA» می‌بیند.
 *
 * جای درست این نگاشت لایهٔ data است، نه core: `core` اجازه ندارد به `data`
 * وابسته شود (قاعدهٔ وابستگی در `docs/02`).
 */
fun DecryptedItem.toAuditItem(): AuditItem = AuditItem(
    id = id,
    title = payload.title,
    type = type,
    url = payload.url,
    username = payload.username,
    password = payload.password,
    twoFactorClaimed = payload.twoFactorEnabled,
    lastPasswordChange = lastPasswordChange,
    createdAt = createdAt
)

/** نگاشت حساب TOTP به نمای موردنیاز Autofill (بدون وابستگی به Room). */
fun DecryptedTotp.toTotpSecret(): TotpSecret = TotpSecret(
    itemId = itemId,
    issuer = issuer,
    accountName = accountName,
    secretBase32 = secretBase32,
    digits = digits,
    period = period,
    algorithm = algorithm
)
