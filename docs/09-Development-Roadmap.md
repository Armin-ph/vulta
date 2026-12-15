# Vulta — Development Roadmap

| | |
|---|---|
| **نسخه سند** | 1.0 |
| **تاریخ** | 2026-12-12 |
| **واحد برآورد** | روز کاری توسعه‌دهنده (نه تقویمی) |
| **قاعده اجرا** | کد را می‌نویسم؛ build و تست روی دستگاه با شما |

---

## ۱. ترتیب اجرا (وابستگی‌ها)

```mermaid
flowchart LR
    P0[0. اسکلت پروژه] --> P1[1. هسته رمزنگاری]
    P1 --> P2[2. دیتابیس و ریپازیتوری]
    P2 --> P3[3. نشست و قفل]
    P3 --> P4[4. دیزاین‌سیستم]
    P4 --> P5[5. Vault کامل]
    P5 --> P6[6. ابزارها]
    P5 --> P9[9. بکاپ]
    P6 --> P7[7. Security Center]
    P5 --> P8[8. Autofill]
    P9 --> P10[10. انتقال دستگاه]
    P10 --> P11[11. Sync افزایشی]
    P11 --> P12[12. پالایش]
    P12 --> P13[13. انتشار]
```

> **چرا رمزنگاری اول؟** اگر KDF یا مدل کلید بعداً عوض شود، همه لایه‌ها باید بازنویسی شوند. این مرحله ریسک‌ترین است و باید اول اثبات شود.

---

## ۲. فازها

### فاز ۰ — اسکلت پروژه (۲ روز)

| مورد | خروجی |
|---|---|
| Gradle + version catalog | `libs.versions.toml`, `app/build.gradle.kts` |
| Manifest + Application + MainActivity خالی | اپ روی دستگاه باز می‌شود |
| `AppGraph` (DI دستی) | ساخت db/repos/session |
| تم پایه (باز/تیره) + فونت‌ها | Vazirmatn + Inter |
| `.gitignore`, `README` (تکمیل نهایی در فاز ۱۳) | — |
| CI محلی (بدون سرور) | اسکریپت `check` محلی |

**معیار پذیرش:** اپ نصب می‌شود، Splash ساده نشان می‌دهد، تم عوض می‌شود.

---

### فاز ۱ — هسته رمزنگاری (۵ روز) ⚠️ ریسک بالا

| فایل | کار |
|---|---|
| `Argon2Kdf` | Argon2id با پروفایل‌ها + bench |
| `VaultCrypto` | seal/open، wrap/unwrap، AAD، wipe |
| `KeystoreGateway` | کلید auth-bound + StrongBox fallback |
| `RecoveryKey` | encode/decode/validate |
| `KeyManager` | create/unlock/changeMp/recovery |
| `SecretBytes` | صفرسازی |

**تست‌ها:** K1–K8 از `05-Key-Management.md` بخش ۹ (JVM unit).

**معیار پذیرش:**
- [ ] تست برداری AES-GCM و HKDF پاس
- [ ] Argon2id روی دستگاه واقعی < ۱ ثانیه (BALANCED)
- [ ] unwrap با داده دستکاری‌شده `AEADBadTagException` می‌دهد
- [ ] هیچ کلیدی در log دیده نمی‌شود

---

### فاز ۲ — دیتابیس و ریپازیتوری (۴ روز)

| مورد | کار |
|---|---|
| Entityها | ۱۳ جدول طبق `03` |
| DAOها | کوئری‌های بخش ۷ |
| `Converters` | Instant/Long، enum، ByteArray |
| `VaultRepository` | observe(decrypt)، save(seal)، trash، restore، purge |
| `TotpRepository`, `CategoryRepository`, `TagRepository`, `ActivityRepository` | — |
| MigrationTest | اسکیمای ۱ ثبت |

**معیار پذیرش:**
- [ ] CRUD آیتم با ciphertext در DB و plaintext در UI
- [ ] تراکنش اتمیک (kill وسط نوشتن → هیچ ردیف نیمه‌کاره)
- [ ] ۵۰۰۰ آیتم seed → باز شدن < ۴۰۰ms

---

### فاز ۳ — نشست، قفل، Setup/Unlock (۳ روز)

| مورد | کار |
|---|---|
| `VaultSession` | StateFlow + wipe |
| `LockController` | تایمر، screen-off، lifecycle |
| Onboarding + Setup + RecoveryKey + Biometric | ۴ صفحه |
| Unlock | MP + بیومتریک + Recovery + rate limit |
| Panic Lock | — |

**معیار پذیرش:**
- [ ] ساخت vault → نمایش RK → باز شدن
- [ ] kill اپ → قفل
- [ ] بیومتریک با ثبت اثر جدید باطل می‌شود (تست دستی)
- [ ] ۵ تلاش ناموفق → تاخیر

---

### فاز ۴ — دیزاین‌سیستم و ناوبری (۴ روز)

| مورد | کار |
|---|---|
| `Tokens`/`Color`/`Type`/`Shape` | ۲ تم |
| ۱۸ کامپوننت بخش ۵ از `08` | Storybook-like preview screen (debug) |
| `AppRoot` + BottomBar + Routes | ۴ تب |
| آیکون اپ (adaptive/monochrome/splash) | از فایل پیوست |

**معیار پذیرش:**
- [ ] هر کامپوننت در هر دو تم و دو زبان درست است
- [ ] هیچ رنگ hardcode در صفحه‌ها
- [ ] BottomBar در RTL آینه است

---

### فاز ۵ — Vault کامل (۶ روز)

| مورد | کار |
|---|---|
| Dashboard | Score card + ۶ تایل + کارت بکاپ |
| My Vault | لیست، جستجو، فیلتر، sort، swipe، FAB |
| Item Editor | ۱۲ فرم + فیلد سفارشی |
| Item Details | FieldRow، reveal، copy، open site |
| Categories | شبکه + دسته جدید |
| Trash | بازگردانی/حذف |
| Phishing check | `DomainMatcher` |

**معیار پذیرش:**
- [ ] هر ۱۲ نوع آیتم ذخیره/خوانده می‌شود
- [ ] جستجوی فارسی با نیم‌فاصله و ی/ک عربی کار می‌کند
- [ ] کپی رمز بعد از ۳۰ ثانیه پاک می‌شود
- [ ] باز کردن `javascript:` مسدود است

---

### فاز ۶ — ابزارها: Generator + TOTP (۴ روز)

| مورد | کار |
|---|---|
| `PasswordGenerator` | رمز + passphrase + ambiguity + entropy |
| `StrengthEstimator` | امتیاز + زمان کرک |
| `TotpEngine` | RFC 6238 + base32 |
| Generator Screen | لغزنده، گزینه‌ها، استفاده/ذخیره |
| Authenticator Screen | لیست + ring + کپی |
| QR Scanner | CameraX + ZXing |

**معیار پذیرش:**
- [ ] RFC 6238 vectors پاس
- [ ] اسکن QR روی گوشی واقعی < ۲ ثانیه
- [ ] کد در ۵ ثانیه آخر amber می‌شود

---

### فاز ۷ — Security Center (۲ روز)

| مورد | کار |
|---|---|
| `SecurityAuditor` | weak/reused/old/dup/no2fa |
| `ScoreCalculator` | وزن‌دهی + توضیح |
| Screen + فیلترها | — |
| `WeakPasswordList` | ۱۰۰۰ رمز رایج (asset) |

**معیار پذیرش:**
- [ ] امتیاز ۰ برای vault خالی، ۱۰۰ برای همه سالم
- [ ] هیچ رمزی در فایل/لاگ نوشته نمی‌شود
- [ ] لیست ۱۰۰۰ رمز حجم < ۲۰KB

---

### فاز ۸ — Autofill (۳ روز)

| مورد | کار |
|---|---|
| `VultaAutofillService` | parse، match، dataset |
| `VaultUnlockActivity` | مسیر قفل → بازگشت |
| Phishing در autofill | فقط دامنه منطبق |
| Save Info (۱٫۱) | — |

**معیار پذیرش:**
- [ ] در Chrome و یک اپ native کار می‌کند
- [ ] تطبیق دامنه اشتباه پیشنهاد نمی‌دهد
- [ ] بعد از پر کردن، قفل برمی‌گردد

---

### فاز ۹ — بکاپ (۳ روز)

| مورد | کار |
|---|---|
| `BackupContainer` | فرمت `.vulta` (header+body) |
| `BackupManager` | create (VAULT_KEY/PASSWORD)، restore، verify |
| SAF | ایجاد/خواندن فایل |
| `BackupWorker` | زمان‌بندی + نگه‌داری ۵ نسخه |
| Screen | لیست، پیش‌نمایش، بازگردانی |

**معیار پذیرش:**
- [ ] بکاپ/بازگردانی round-trip کامل (شامل TOTP و تگ)
- [ ] فایل دستکاری‌شده → خطای روشن
- [ ] قطع در وسط بازگردانی → هیچ تغییری
- [ ] رمز اشتباه → پیام، بدون crash

---

### فاز ۱۰ — انتقال دستگاه (Transfer) (۶ روز) ⚠️ ریسک بالا

| مورد | کار |
|---|---|
| `Discovery` | NSD + manual IP |
| `Transport` | TCP framing |
| `Handshake` | X25519 + PSK + SAS |
| `SessionChannel` | AEAD record layer |
| QR Pairing UI | نمایش/اسکن + کد |
| Transfer | MANIFEST/ITEM/COMMIT/ACK |
| Trusted Devices | لیست، لغو |

**معیار پذیرش:**
- [ ] دو گوشی واقعی، ۱۰۰ آیتم، < ۶۰ ثانیه
- [ ] QR منقضی رد می‌شود
- [ ] SAS متفاوت در MITM (تست با پروکسی ساده)
- [ ] قطع وسط → DB دست‌نخورده
- [ ] vault قفل → خطای روشن

---

### فاز ۱۱ — Sync افزایشی (۵ روز)

| مورد | کار |
|---|---|
| `SyncProtocol` کامل | CHANGES/COMMIT/CONFLICTS |
| `SyncEngine` | apply اتمیک + cursors |
| `ConflictResolver` + UI | صفحه مقایسه |
| ادغام vault موجود | re-encrypt با DEK مشترک |
| Tombstones | — |

**معیار پذیرش:**
- [ ] تغییر هم‌زمان یک آیتم → تعارض، نه بازنویسی
- [ ] حذف در A و ویرایش در B → تعارض
- [ ] سه دستگاه سریالی sync می‌شوند
- [ ] idempotent: sync دوباره تغییری نمی‌دهد

---

### فاز ۱۲ — پالایش (۴ روز)

| مورد | کار |
|---|---|
| a11y | contentDescription، کنتراست، fontScale |
| i18n | ۱۰۰٪ رشته‌ها، plurals، RTL review |
| عملکرد | macrobenchmark، باز شدن، لیست |
| حالت‌های خالی/خطا | همه صفحات |
| FLAG_SECURE، clipboard | تست دستی |
| R8 | قواعد keep + تست release build |

**معیار پذیرش:**
- [ ] هیچ رشته hardcode
- [ ] ۶۰fps در لیست ۵۰۰۰ آیتمی
- [ ] حجم AAB < ۲۵MB

---

### فاز ۱۳ — مستندات و انتشار (۲ روز)

| مورد | کار |
|---|---|
| `README.md` | جامع، انگلیسی + فارسی، یک‌بار برای همیشه |
| `CHANGELOG.md` | نسخه ۱٫۰٫۰ |
| `DEVELOPER.md` | به‌روزرسانی با نکات واقعی پیاده‌سازی |
| امضا و نسخه | `versionName 1.0.0`, `versionCode 1` |
| GitHub Release | tag `v1.0.0` + APK/AAB |

---

## ۳. میل‌استون‌ها

| نسخه | شامل | قابل استفاده برای |
|---|---|---|
| **0.1** | فاز ۰–۳ | تست رمزنگاری و قفل (داخلی) |
| **0.2** | + فاز ۴–۵ | استفاده روزمره به‌عنوان vault |
| **0.3** | + فاز ۶–۷ | جایگزین کامل اپ‌های رمز |
| **0.4** | + فاز ۸–۹ | Autofill و بکاپ |
| **0.5** | + فاز ۱۰ | انتقال به گوشی جدید |
| **0.6** | + فاز ۱۱ | چنددستگاهی |
| **1.0** | + فاز ۱۲–۱۳ | انتشار عمومی |

---

## ۴. Definition of Done (برای هر آیتم)

- [ ] کد خوانده و بازبینی شده (نه فقط نوشته)
- [ ] هیچ `TODO` باقی‌نمانده که کارکرد را ناقص کند
- [ ] خطاها به `VaultError` نگاشت شده‌اند
- [ ] هیچ لاگ حساس ندارد
- [ ] رشته‌ها در fa و en موجودند
- [ ] حالت خالی/خطا/لودینگ پیاده شده
- [ ] RTL بررسی شده
- [ ] توسط شما build و تست شده (کد من، تست شما)
- [ ] در `DEVELOPER.md` نکته غیرشهودی ثبت شده

---

## ۵. برآورد کل

| فاز | روز |
|---|---|
| ۰–۴ (پایه) | ۱۸ |
| ۵–۷ (هسته محصول) | ۱۲ |
| ۸–۹ (یکپارچگی سیستم) | ۶ |
| ۱۰–۱۱ (شبکه و sync) | ۱۱ |
| ۱۲–۱۳ (پالایش و انتشار) | ۶ |
| **جمع** | **۵۳ روز** ±۲۰٪ |

> ریسک‌های افزاینده زمان: ناسازگاری Keystore روی OEMهای خاص (۱–۲ روز)، پروتکل sync در تست میدانی (۲–۳ روز)، تنظیم دقیق انیمیشن و ظاهر (۲ روز).

---

## ۶. آنچه در نسخه ۱٫۰ نخواهد بود (تکرار صریح)

| قابلیت | نسخه |
|---|---|
| Passkey / Credential Provider | ۲٫۰ |
| Decoy Vault | ۱٫۲ |
| پیوست فایل | ۱٫۱ |
| Sync سه‌دستگاهی هم‌زمان (parallel) | ۱٫۱ |
| Wi-Fi Direct | ۱٫۳ |
| تقویم جلالی در کل UI | ۱٫۱ |
| اندازه فونت قابل تنظیم | ۱٫۱ |

---

## ۷. چک‌لیست شروع هر فاز

1. `git status` — کارهای نیمه‌کاره نداشته باشیم
2. خواندن بخش مرتبط در `docs/`
3. بررسی فایل‌های موجود (قاعده «قبل از تغییر هر فایل، ساختار فعلی را بررسی کن»)
4. اجرای تست‌های موجود (baseline)
5. نوشتن کد
6. گزارش: چه فایل‌هایی تغییر کرد، چه چیزی تست نشده
