# Vulta — Local Backup & Restore Architecture

| | |
|---|---|
| **نسخه سند** | 1.0 |
| **تاریخ** | 2026-12-12 |
| **دامنه** | بکاپ محلی رمزگذاری‌شده، خودکار، نسخه‌بندی، بازگردانی |
| **استقلال** | کاملاً مستقل از Device Sync (الزام PRD) |

---

## ۱. اصول

1. **بکاپ همیشه رمزگذاری‌شده است.** هیچ فایل plaintext ساخته نمی‌شود، حتی موقت.
2. **بکاپ داخلی کافی نیست.** فایل باید بتواند بیرون از فضای اپ (SAF) ذخیره شود تا با حذف اپ از بین نرود.
3. **بازگردانی = عملیات اتمیک.** یا همه داده برمی‌گردد یا هیچ.
4. **بکاپ مستقل از Sync.** خاموش بودن Sync هیچ اثری روی بکاپ ندارد و برعکس.
5. **قابل بررسی قبل از اعتماد.** دکمه «بررسی بکاپ» بدون تغییر داده.

---

## ۲. دو حالت رمزنگاری

| حالت | کلید از کجا | رمز لازم در بازگردانی | قابل انتقال به گوشی دیگر؟ | کاربرد |
|---|---|---|---|---|
| **`VAULT_KEY`** (پیش‌فرض خودکار) | `HKDF-SHA256(DEK, salt, "vulta/1 backup vault")` | خودِ vault (MP) | ⚠️ فقط اگر DEK همان باشد (دستگاه paired یا همان دستگاه) | بکاپ خودکار روزانه، بکاپ سریع دستی |
| **`PASSWORD`** (قابل انتقال) | `Argon2id(password, salt, params)` | همان رمز بکاپ (یا MP اگر کاربر MP را انتخاب کند) | ✅ هر دستگاه، حتی نصب تازه | انتقال به گوشی جدید، آرشیو بلندمدت، نجات |

> در حالت `PASSWORD`، فایل **کلیدهای vault را هم در خود دارد** (mpWrap/rkWrap)؛ بنابراین بعد از بازگردانی، رمز اصلی قبلی همچنان کار می‌کند و Recovery Key قبلی هم معتبر می‌ماند. این تنها راهی است که «همه‌چیز» منتقل شود.

**چرا حالت خودکار از DEK مشتق می‌شود؟** چون در زمان اجرای WorkManager کاربر حاضر نیست و MP در حافظه نداریم. DEK بعد از باز شدن vault در دسترس است؛ ولی بکاپ خودکار وقتی اجرا می‌شود که کاربر آن را باز کرده **یا** با `VAULT_KEY` حالت «بکاپ خودکار» فقط پس از یک باز شدن موفق در آن روز اجرا می‌شود. طراحی: WorkManager در زمان idle، اگر vault قفل است → بکاپ را به تعویق می‌اندازد تا اولین باز شدن بعدی (رویداد `UNLOCK`) و سپس اجرا.

---

## ۳. فرمت فایل `.vulta`

```
┌──────────┬───────────┬──────────────────────┬───────────────────────┐
│ MAGIC 8B │ hdrLen 4B │ header JSON (UTF-8)  │ ciphertext ‖ tag(16)  │
└──────────┴───────────┴──────────────────────┴───────────────────────┘
```
- `MAGIC` = `VULTA\x00BK1` (۸ بایت)
- `hdrLen` = uint32 big-endian
- کل فایل: `.vulta` (MIME `application/x-vulta-backup`)

### ۳٫۱ Header

```json
{
  "format": "vulta-backup",
  "v": 1,
  "createdAt": 1765000000000,
  "appVersion": "1.0.0",
  "vaultId": "b2d4…",
  "vaultName": "My Vault",
  "mode": "PASSWORD",
  "kdf": {
    "algo": "ARGON2ID",
    "memoryKiB": 65536,
    "iterations": 3,
    "parallelism": 2,
    "saltB64": "…"
  },
  "cipher": { "algo": "AES-256-GCM", "nonceB64": "…12…" },
  "payload": {
    "compressed": true,
    "plainSha256B64": "…32…",
    "itemCount": 124,
    "totpCount": 38,
    "attachmentBytes": 0,
    "containsKeys": true
  },
  "headerSha256B64": "…32…"
}
```

- `headerSha256B64` = SHA-256 از header بدون این فیلد (canonical JSON با کلیدهای مرتب) → تشخیص دستکاری header قبل از مصرف KDF.
- header هیچ داده حساسی ندارد؛ نام vault و تعداد آیتم‌ها افشا می‌شوند (پذیرفته شده؛ اگر بخواهید می‌توانیم در ۱٫۱ این‌ها را هم رمز کنیم).

### ۳٫۲ Payload (plaintext قبل از رمز)

JSON فشرده‌شده با gzip:

```json
{
  "format": "vulta-backup-payload",
  "v": 1,
  "createdAt": 1765000000000,
  "vault": { "id": "…", "name": "My Vault", "createdAt": 0, "schemaVersion": 1 },

  "keys": {
    "kdf": { "…" },
    "mpWrap": { "…" },
    "recoveryWrap": { "…" },
    "verifier": { "…" }
    // deviceWrap عمداً حذف می‌شود (به دستگاه گره خورده و روی دستگاه دیگر بی‌فایده است)
  },

  "items": [
    {
      "id": "…", "type": "WEBSITE", "categoryId": "…",
      "favorite": 1, "payloadSchema": 1,
      "payloadB64": "…ciphertext…", "nonceB64": "…",
      "createdAt": 0, "updatedAt": 0, "lastPasswordChange": 0,
      "version": 4, "lastWriter": "device-uuid",
      "deletedAt": null, "tags": ["tag-uuid"]
    }
  ],
  "categories": [ … ],
  "tags": [ … ],
  "totp": [ { "id": "…", "issuerB64": "…", "nameB64": "…", "secretB64": "…", "nonceB64": "…", "digits": 6, "period": 30, "algorithm": "SHA1", "itemId": null } ],

  "settings": {
    "language": "fa", "theme": "dark",
    "autoLockSeconds": 30, "clipboardClearSeconds": 30,
    "biometricEnabled": false
  },

  "note": "deviceWrap is intentionally omitted"
}
```

**نکته مهم:** آیتم‌ها **به‌صورت ciphertext** ذخیره می‌شوند (نه plaintext). پس فایل بکاپ شامل رمزهای خام نیست، حتی در لایه‌ای که رمز شده. رمزگشایی فقط بعد از بازگردانی + MP انجام می‌شود. این یعنی: بکاپ حتی اگر رمزش شکسته شود، باز هم DEK می‌خواهد (که از MP می‌آید) — **دو لایه**.

**استثنا:** در حالت `VAULT_KEY`، فایل شامل `keys` **نیست** (چون روی دستگاه دیگر بی‌فایده است) — فقط `vault` + `items` + ... .

---

## ۴. اندازه و فشرده‌سازی

| مورد | مقدار |
|---|---|
| فشرده‌سازی | gzip level 6 قبل از رمز |
| حجم تقریبی | ۱۰۰۰ آیتم ≈ ۱۲۰–۲۵۰KB |
| سقف بازگردانی | ۲۰۰MB (جلوگیری از zip bomb) |
| سقف نسبت فشرده‌سازی | ۱۰۰× (اگر بیشتر → رد) |
| پیوست‌ها | در ۱٫۰ داخل بکاپ نیستند (فقط ارجاع)؛ در ۱٫۱ انتخاب «با/بدون پیوست» |

---

## ۵. جریان ساخت بکاپ

```mermaid
flowchart TD
    A[کاربر: Create Backup] --> B{حالت}
    B -->|Auto / Quick| C[VAULT_KEY]
    B -->|Portable| D{PASSWORD}
    D -->|MP| E[درخواست رمز اصلی]
    D -->|Custom| F[تعیین رمز + تأیید + سنجش قدرت]
    E --> G[Argon2id]
    F --> G
    C --> H[HKDF از DEK]
    G --> I[snapshot در حافظه: keys, items, cat, tags, totp, settings]
    H --> I
    I --> J[gzip + SHA-256]
    J --> K[AES-256-GCM]
    K --> L[SAF: ACTION_CREATE_DOCUMENT یا فضای خصوصی]
    L --> M[verify: بازکردن و رمزگشایی هدر + چک sha256]
    M --> N[ثبت backup_metadata]
```

### SAF
```kotlin
// ذخیره
val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
    type = "application/octet-stream"
    putExtra(Intent.EXTRA_TITLE, "Vulta-${date}-${time}.vulta")
}
// بازکردن
Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
    type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE)
}
// دسترسی پایدار برای پوشه بکاپ خودکار (اختیاری)
contentResolver.takePersistableUriPermission(uri, READ or WRITE)
```
- در صورت انتخاب پوشه با `ACTION_OPEN_DOCUMENT_TREE` → بکاپ‌های بعدی همان‌جا (اختیاری، ۱٫۱).
- نام فایل هرگز شامل نام vault یا اطلاعات حساس نیست.

---

## ۶. بکاپ خودکار

| مورد | مقدار |
|---|---|
| ابزار | `WorkManager` — `BackupWorker` |
| زمان‌بندی | روزانه (پیش‌فرض) یا هفتگی؛ `setRequiresBatteryNotLow(true)` |
| اجرا | فقط بعد از یک `UNLOCK` موفق در همان روز (چون DEK لازم است) |
| محل | `filesDir/backups/Vulta-YYYYMMDD-HHmmss.vulta` |
| نگه‌داری | ۵ نسخه آخر (قابل تنظیم ۳–۱۰) |
| پاک‌سازی | قدیمی‌ترها و ردیفشان در `backup_metadata` حذف |
| نمایش | کارت «آخرین بکاپ: ۲ ساعت پیش» در Dashboard؛ هشدار بالای ۷ روز |
| خطا | نوتیفیکیشن کوتاه با پیام روشن (بدون جزئیات حساس) |

> بکاپ خودکار در فضای خصوصی اپ است و با حذف اپ از بین می‌رود — این را در UI کنارش می‌نویسیم و دکمه «ذخیره در محل دلخواه» پیشنهاد می‌شود.

---

## ۷. بازگردانی

### ۷٫۱ توالی

```
1. انتخاب فایل (SAF) → خواندن header (بدون رمز)
2. اعتبارسنجی: MAGIC، v، headerSha256، mode، ابعاد
3. نمایش پیش‌نمایش:
      تاریخ ساخت · تعداد آیتم · تعداد TOTP · حالت رمز · نسخه اپ سازنده
      «این فایل شامل کلیدهای vault است» / «فقط روی همین vault کار می‌کند»
4. انتخاب عملیات:
      (الف) Replace کامل — «همه داده فعلی پاک می‌شود»
      (ب) Merge — «آیتم‌های هم‌شناسه با تعارض نمایش داده می‌شوند»
5. درخواست رمز (بر اساس mode)
6. Argon2id → decrypt → gunzip (با سقف) → چک sha256
7. اگر PASSWORD و containsKeys:
      نوشتن keys blob (اتمیک) — بعد از این مرحله MP فعلی عوض می‌شود اگر فایل از vault دیگری باشد!
      → به کاربر صریح گفته می‌شود: «پس از بازگردانی، با رمز اصلی همان بکاپ وارد شوید»
8. db.withTransaction {
      (Replace) DELETE همه + درج از بکاپ
      (Merge)  upsert + تعارض‌ها → sync_conflict
      درج دسته/تگ/TOTP
   }
9. بازسازی state: قفل اجباری vault (unlock دوباره لازم است)
10. activity_log(BACKUP_RESTORED) + toast نتیجه
```

### ۷٫۲ حالت `VAULT_KEY`

- رمز لازم نیست (DEK در نشست موجود است) — ولی vault باید باز باشد.
- اگر فایل روی دستگاه دیگری ساخته شده و DEK متفاوت است → `err_backup_wrong_vault`.

### ۷٫۳ اتمیک بودن

- نوشتن فایل کلیدها با `temp + fsync + rename` (POSIX atomic rename).
- اگر مرحله ۸ شکست بخورد، فایل کلیدها هم rollback می‌شود (کپی قبلی نگه داشته می‌شود تا پایان موفقیت).
- اگر برق قطع شود: یا فایل کلید قدیمی است (DB قدیمی) یا جدید (DB جدید) — با ترتیب: **اول DB در تراکنش، بعد rename کلیدها**؛ در بدترین حالت کاربر باید MP جدید (از بکاپ) را امتحان کند و پیام راهنما می‌گیرد. برای حذف این ریسک، قبل از هر بازگردانی یک بکاپ اضطراری خودکار از وضعیت فعلی گرفته می‌شود (`pre-restore-<ts>.vulta`).

---

## ۸. بررسی یکپارچگی

| لایه | چه چیزی بررسی می‌شود |
|---|---|
| ۱ | MAGIC + نسخه + طول header منطقی |
| ۲ | `headerSha256` (دستکاری در متادیتا) |
| ۳ | GCM tag (رمز/کلید اشتباه یا دستکاری بدنه) |
| ۴ | `plainSha256` بعد از gunzip |
| ۵ | schema payload (`format == "vulta-backup-payload"`) |
| ۶ | قابل رمزگشایی بودن ۱۰٪ نمونه آیتم‌ها با DEK (فقط در حالت PASSWORD با کلیدها) |

دکمه «Verify backup» این ۶ مرحله را بدون نوشتن چیزی اجرا می‌کند و نتیجه را نشان می‌دهد.

---

## ۹. خطاها و پیام‌ها

| کد | فارسی | انگلیسی |
|---|---|---|
| `err_backup_magic` | فایل بکاپ Vulta نیست | Not a Vulta backup file |
| `err_backup_version` | نسخه فایل پشتیبانی نمی‌شود | Unsupported backup version |
| `err_backup_corrupt` | فایل آسیب دیده است | Backup file is corrupted |
| `err_backup_wrong_password` | رمز بکاپ نادرست است | Incorrect backup password |
| `err_backup_wrong_vault` | این بکاپ متعلق به vault دیگری است | This backup belongs to another vault |
| `err_backup_too_large` | فایل بیش از حد بزرگ است | File too large |
| `err_backup_storage` | فضای کافی نیست | Not enough storage |
| `err_no_space_preview` | فضای لازم: {x} — موجود: {y} | Required {x}, available {y} |
| `msg_restore_locks_vault` | پس از بازگردانی باید دوباره وارد شوید | You must unlock again after restoring |
| `msg_restore_mp_changed` | رمز اصلی همان بکاپ معتبر است | The backup's master password now applies |

---

## ۱۰. Import / Export

| جهت | فرمت | قواعد |
|---|---|---|
| Export | `.vulta` (رمزگذاری‌شده) | تنها فرمت پیشنهادی؛ هرگز CSV plaintext پیشنهاد نمی‌شود |
| Export (پیشرفته) | CSV رمزشده؟ | نه — CSV ذاتاً plaintext است. اگر کاربر اصرار کرد: هشدار قرمز دو مرحله‌ای |
| Import | `.vulta` | همان بازگردانی |
| Import | CSV از Bitwarden/1Password/Chrome | فقط ستون‌های شناخته‌شده؛ پیش‌نمایش ۱۰ ردیف؛ هشدار «فایل اصلی روی دستگاه شما plaintext است، بعد از import آن را امن حذف کنید»؛ سقف ۵۰٬۰۰۰ ردیف |
| Import | JSON اختصاصی | برای ابزارهای داخلی/تست |

---

## ۱۱. امنیت

| ریسک | کنترل |
|---|---|
| فایل بکاپ در فضای ابری کاربر | Argon2id + AES-256-GCM + (در حالت PASSWORD) کلیدهای داخل فایل |
| حدس رمز بکاپ | KDF هزینه‌بر + سنجش قدرت هنگام تعیین رمز + هشدار رمز ضعیف |
| فایل دستکاری‌شده | header hash + GCM tag + payload hash |
| Zip bomb | سقف حجم و نسبت |
| نشت در temp | هیچ فایل temp plaintext؛ جریان در حافظه با سقف ۲۰۰MB |
| ذخیره رمز بکاپ | **هرگز** ذخیره نمی‌شود؛ حتی در حالت خودکار |
| نمایش مسیر فایل | فقط نام فایل، نه مسیر کامل (کاهش افشا) |

---

## ۱۲. UI (صفحه Backup & Restore)

```
┌─────────────────────────────────────┐
│  ←  Local Backup                     │
│  ┌───────────────────────────────┐  │
│  │ ⏱ آخرین بکاپ: ۲ ساعت پیش      │  │
│  │ ۱٫۲MB · ۱۲۴ آیتم              │  │
│  │ [ بکاپ‌گیری اکنون ]            │  │
│  └───────────────────────────────┘  │
│  بکاپ خودکار            [toggle]    │
│  نگه‌داری نسخه‌ها         ۵ ▾        │
│  ───────────────────────────────    │
│  بکاپ‌های موجود                     │
│  • Vulta-20261212-0812.vulta  ۱٫۲MB │
│  • Vulta-20261211-0812.vulta  ۱٫۲MB │
│  ───────────────────────────────    │
│  [ بازگردانی از فایل ]              │
│  [ بررسی سلامت بکاپ ]               │
└─────────────────────────────────────┘
```

حالت‌های خالی/خطا/در حال انجام در `08-UIUX` تعریف شده‌اند.

---

## ۱۳. تصمیم‌های ثبت‌شده

| تصمیم | دلیل |
|---|---|
| فایل بکاپ شامل ciphertext آیتم‌ها است، نه plaintext | حتی با شکستن رمز فایل، DEK لازم است (دو لایه) |
| کلیدها فقط در حالت PASSWORD داخل فایل می‌روند | در حالت VAULT_KEY روی دستگاه دیگر بی‌فایده‌اند و افشای بی‌دلیلند |
| پیش‌بکاپ اضطراری قبل از هر بازگردانی | حذف ریسک «بازگردانی اشتباه» |
| پیوست‌ها در ۱٫۰ بکاپ نمی‌شوند | حجم و پیچیدگی؛ در ۱٫۱ با انتخاب کاربر |
| CSV plaintext به‌عنوان خروجی پیش‌فرض نیست | منع نشت؛ فقط با هشدار دو مرحله‌ای |
