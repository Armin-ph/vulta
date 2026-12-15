# Vulta — Database Schema

| | |
|---|---|
| **نسخه سند** | 1.0 |
| **تاریخ** | 2026-12-12 |
| **DB** | Room / SQLite — نام فایل `vulta.db` |
| **نسخه اسکیما** | 1 (اولین انتشار) |

---

## ۱. اصل طراحی: چه چیزی رمز می‌شود و چه چیزی نه

| دسته | رمزنگاری | چه چیزی ذخیره می‌شود |
|---|---|---|
| **محتوای آیتم** (عنوان، یوزرنیم، رمز، URL، یادداشت، فیلدها) | ✅ AES-256-GCM با DEK | یک BLOB + nonce + AAD = `itemId` |
| **متادیتای مسیریابی** (id، نوع، categoryId، علاقه‌مندی، زمان‌ها، نسخه، tombstone) | ❌ بدون رمز | لازم برای ایندکس/فیلتر/همگام‌سازی |
| **نام دسته و تگ** | ❌ بدون رمز | برای فیلتر در UI *(تصمیم آگاهانه — ریسک: نام برچسب می‌تواند اشاره به محتوا کند)* |
| **Secret TOTP** | ✅ جداگانه | BLOB رمزشده |
| **مسیر پیوست** | ❌ + فایل رمزشده | فایل با DEK رمز شده |
| **لاگ فعالیت** | ❌ (بدون محتوا) | فقط نوع رویداد و itemId |

> **چرا عنوان رمز می‌شود ولی نام دسته نه؟** عنوان آیتم عملاً «رمز عبور یک سایت» را لو می‌دهد؛ نام دسته (مثلاً «بانک») سطح افشای پایین‌تری دارد و برای فیلتر کردن نیاز به plaintext است. اگر بخواهید ۱۰۰٪ متادیتا هم رمز شود، باید ایندکس کور (blind index) بسازیم که پیچیدگی و هزینه جستجو را بالا می‌برد — در بخش ۹ توضیح داده شده و **پیشنهاد من فعلاً نیست**.

---

## ۲. ERD

```mermaid
erDiagram
    VAULT ||--o{ VAULT_ITEM : contains
    VAULT ||--o{ CATEGORY : has
    VAULT ||--o{ TOTP_ACCOUNT : has
    VAULT ||--o{ TRUSTED_DEVICE : has
    CATEGORY ||--o{ VAULT_ITEM : groups
    VAULT_ITEM ||--o{ ATTACHMENT : owns
    VAULT_ITEM ||--o{ ITEM_TAG : tagged
    TAG ||--o{ ITEM_TAG : labels
    VAULT_ITEM ||--o{ CHANGE_LOG : tracks
    VAULT_ITEM ||--o{ ITEM_REVISION : history
    VAULT_ITEM ||--o{ SYNC_CONFLICT : conflicts
    VAULT ||--o{ ACTIVITY_LOG : records
    VAULT ||--o{ BACKUP_METADATA : backs_up
    VAULT ||--o{ SYNC_STATE : tracks
```

---

## ۳. تعریف جداول (DDL مرجع)

> این DDL مرجع منطقی است؛ Room آن را از `@Entity`ها می‌سازد. اسامی ستون‌ها در Room با `@ColumnInfo` همین‌ها خواهند بود.

```sql
-- ❶ گاوصندوق (امروز فقط یک ردیف؛ برای پشتیبانی از Decoy/چند Vault از ابتدا پارتیشن‌شده)
CREATE TABLE vault (
    id                TEXT PRIMARY KEY NOT NULL,     -- UUID
    name              TEXT NOT NULL,                 -- نام نمایشی (پیش‌فرض "My Vault")
    created_at        INTEGER NOT NULL,              -- epoch millis
    schema_version    INTEGER NOT NULL DEFAULT 1,
    last_unlock_at    INTEGER
);

-- ❷ آیتم‌ها
CREATE TABLE vault_item (
    id                  TEXT PRIMARY KEY NOT NULL,   -- UUID پایدار بین دستگاه‌ها
    vault_id            TEXT NOT NULL,
    type                TEXT NOT NULL,               -- WEBSITE | EMAIL | SOCIAL | BANKING | SERVER |
                                                     -- SSH_FTP | WIFI | LICENSE | API_KEY | NOTE |
                                                     -- IDENTITY | CUSTOM
    category_id         TEXT,                        -- nullable
    favorite            INTEGER NOT NULL DEFAULT 0,
    payload             BLOB NOT NULL,               -- AES-256-GCM ciphertext
    nonce               BLOB NOT NULL,               -- 12 bytes
    payload_schema      INTEGER NOT NULL DEFAULT 1,
    created_at          INTEGER NOT NULL,
    updated_at          INTEGER NOT NULL,
    last_password_change INTEGER,                    -- epoch millis (برای Security Center)
    version             INTEGER NOT NULL DEFAULT 1,  -- Lamport per-item
    last_writer_device  TEXT NOT NULL,               -- DeviceId
    deleted_at          INTEGER,                     -- tombstone (NULL = زنده)
    purge_after         INTEGER,                     -- deleted_at + 30d
    sort_key            TEXT,                        -- عنوان نرمال‌شده برای مرتب‌سازی الفبایی
    FOREIGN KEY (vault_id) REFERENCES vault(id) ON DELETE CASCADE,
    FOREIGN KEY (category_id) REFERENCES category(id) ON DELETE SET NULL
);
CREATE INDEX idx_item_vault_live   ON vault_item(vault_id, deleted_at);
CREATE INDEX idx_item_type         ON vault_item(type);
CREATE INDEX idx_item_category     ON vault_item(category_id);
CREATE INDEX idx_item_updated      ON vault_item(updated_at DESC);
CREATE INDEX idx_item_favorite     ON vault_item(favorite) WHERE favorite = 1;
CREATE INDEX idx_item_purge        ON vault_item(purge_after) WHERE deleted_at IS NOT NULL;

-- ❸ دسته‌بندی
CREATE TABLE category (
    id         TEXT PRIMARY KEY NOT NULL,
    vault_id   TEXT NOT NULL,
    name       TEXT NOT NULL,          -- «بانک»، «شبکه اجتماعی»
    color_hex  TEXT NOT NULL,          -- #2E7BFF
    icon_key   TEXT NOT NULL,          -- نام آیکون از نقشه آیکون‌ها
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_system  INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL
);

-- ❹ تگ (many-to-many)
CREATE TABLE tag (
    id         TEXT PRIMARY KEY NOT NULL,
    vault_id   TEXT NOT NULL,
    name       TEXT NOT NULL,
    color_hex  TEXT NOT NULL,
    created_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX idx_tag_unique ON tag(vault_id, name);

CREATE TABLE item_tag (
    item_id TEXT NOT NULL,
    tag_id  TEXT NOT NULL,
    PRIMARY KEY (item_id, tag_id),
    FOREIGN KEY (item_id) REFERENCES vault_item(id) ON DELETE CASCADE,
    FOREIGN KEY (tag_id)  REFERENCES tag(id) ON DELETE CASCADE
);
CREATE INDEX idx_item_tag_tag ON item_tag(tag_id);

-- ❺ پیوست
CREATE TABLE attachment (
    id          TEXT PRIMARY KEY NOT NULL,
    item_id     TEXT NOT NULL,
    file_name   TEXT NOT NULL,          -- نام اصلی (ممکن است حساس باشد؛ در ۱٫۱ رمز می‌شود)
    mime_type   TEXT NOT NULL,
    size_bytes  INTEGER NOT NULL,
    sha256      TEXT NOT NULL,          -- برای integrity check
    nonce       BLOB NOT NULL,
    created_at  INTEGER NOT NULL,
    FOREIGN KEY (item_id) REFERENCES vault_item(id) ON DELETE CASCADE
);
CREATE INDEX idx_attachment_item ON attachment(item_id);

-- ❻ TOTP
CREATE TABLE totp_account (
    id            TEXT PRIMARY KEY NOT NULL,
    vault_id      TEXT NOT NULL,
    item_id       TEXT,                 -- اتصال اختیاری به آیتم Vault
    issuer        BLOB NOT NULL,        -- رمزشده: «Google»
    account_name  BLOB NOT NULL,        -- رمزشده: user@gmail.com
    secret        BLOB NOT NULL,        -- رمزشده: کلید Base32
    nonce         BLOB NOT NULL,        -- برای هر سه فیلد بالا (یک nonce، با سه زیرکلید مجزا — ببینید)
    digits        INTEGER NOT NULL DEFAULT 6,
    period        INTEGER NOT NULL DEFAULT 30,
    algorithm     TEXT NOT NULL DEFAULT 'SHA1',  -- SHA1|SHA256|SHA512
    sort_order    INTEGER NOT NULL DEFAULT 0,
    created_at    INTEGER NOT NULL,
    updated_at    INTEGER NOT NULL,
    FOREIGN KEY (item_id) REFERENCES vault_item(id) ON DELETE SET NULL
);
CREATE INDEX idx_totp_vault ON totp_account(vault_id);
CREATE INDEX idx_totp_item  ON totp_account(item_id);

> ⚠️ **اصلاح امنیتی در پیاده‌سازی (2026-12-12):** «یک nonce برای سه فیلد» با یک کلید
> AES یعنی nonce-reuse در GCM (افشای XOR plaintext‌ها) — ممنوع. پیاده‌سازی در
> `TotpRepository` هر سه فیلد را با یک nonce ولی با **سه زیرکلید مجزا** از
> `HKDF(DEK, salt=nonce, info="vulta:v1:totp|id:field")` رمز می‌کند؛ ساختار DDL
> (ستون nonce واحد) حفظ شده و امنیت برقرار است.

-- ❼ تاریخچه (نسخه‌های قبلی یک آیتم، رمزشده)
CREATE TABLE item_revision (
    id           TEXT PRIMARY KEY NOT NULL,
    item_id      TEXT NOT NULL,
    payload      BLOB NOT NULL,        -- نسخه قبلی (ciphertext)
    nonce        BLOB NOT NULL,
    version      INTEGER NOT NULL,
    saved_at     INTEGER NOT NULL,
    device_id    TEXT NOT NULL,
    FOREIGN KEY (item_id) REFERENCES vault_item(id) ON DELETE CASCADE
);
CREATE INDEX idx_revision_item ON item_revision(item_id, saved_at DESC);

-- ❽ تغییرنامه (برای Sync)
CREATE TABLE change_log (
    seq        INTEGER PRIMARY KEY AUTOINCREMENT,
    vault_id   TEXT NOT NULL,
    item_id    TEXT NOT NULL,
    op         TEXT NOT NULL,          -- UPSERT | DELETE | PURGE
    version    INTEGER NOT NULL,
    device_id  TEXT NOT NULL,
    ts         INTEGER NOT NULL,
    payload_digest TEXT               -- SHA-256 کوتاه ciphertext (تشخیص تغییر واقعی)
);
CREATE INDEX idx_change_device_seq ON change_log(device_id, seq);

-- ❾ دستگاه مورد اعتماد
CREATE TABLE trusted_device (
    device_id     TEXT PRIMARY KEY NOT NULL,  -- UUID تولیدی روی دستگاه
    display_name  TEXT NOT NULL,
    model         TEXT,
    os_version    TEXT,
    public_key    BLOB NOT NULL,              -- X25519 pub (32B) — برای auth متقابل
    link_secret   BLOB NOT NULL,              -- PSK 32B (رمزگذاری‌شده با DEK)
    added_at      INTEGER NOT NULL,
    last_sync_at  INTEGER,
    last_seen_ip  TEXT,
    status        TEXT NOT NULL DEFAULT 'TRUSTED', -- TRUSTED | REVOKED
    sync_enabled  INTEGER NOT NULL DEFAULT 1
);

-- ❿ وضعیت sync هر همتا
CREATE TABLE sync_state (
    peer_device_id    TEXT PRIMARY KEY NOT NULL,
    last_local_seq    INTEGER NOT NULL DEFAULT 0,  -- آخرین seq محلی که به همتا داده‌ایم
    last_remote_seq   INTEGER NOT NULL DEFAULT 0,  -- آخرین seq همتا که اعمال کرده‌ایم
    last_sync_at      INTEGER,
    last_result       TEXT,                        -- OK | ABORTED | CONFLICT
    FOREIGN KEY (peer_device_id) REFERENCES trusted_device(device_id) ON DELETE CASCADE
);

-- ⓫ تعارض‌ها (بدون بازنویسی بی‌اطلاع)
CREATE TABLE sync_conflict (
    id             TEXT PRIMARY KEY NOT NULL,
    item_id        TEXT NOT NULL,
    local_version  INTEGER NOT NULL,
    remote_version INTEGER NOT NULL,
    remote_payload BLOB NOT NULL,
    remote_nonce   BLOB NOT NULL,
    remote_device  TEXT NOT NULL,
    created_at     INTEGER NOT NULL,
    resolved_at    INTEGER,
    resolution     TEXT                -- LOCAL | REMOTE | MERGED | DELETED
);
CREATE INDEX idx_conflict_open ON sync_conflict(resolved_at) WHERE resolved_at IS NULL;

-- ⓬ لاگ فعالیت (بدون هیچ مقدار حساس)
CREATE TABLE activity_log (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    vault_id   TEXT NOT NULL,
    event      TEXT NOT NULL,   -- UNLOCK, LOCK, ITEM_CREATED, ITEM_DELETED,
                                -- SYNC_OK, BACKUP_CREATED, MP_CHANGED, ...
    item_id    TEXT,            -- فقط شناسه، بدون عنوان
    meta       TEXT,            -- JSON کوچک: {"count":3} — هرگز محتوا
    device_id  TEXT NOT NULL,
    ts         INTEGER NOT NULL
);
CREATE INDEX idx_activity_ts ON activity_log(ts DESC);

-- ⓭ متادیتای بکاپ
CREATE TABLE backup_metadata (
    id           TEXT PRIMARY KEY NOT NULL,
    file_uri     TEXT NOT NULL,        -- content:// یا مسیر داخلی
    file_name    TEXT NOT NULL,
    size_bytes   INTEGER NOT NULL,
    item_count   INTEGER NOT NULL,
    mode         TEXT NOT NULL,        -- AUTO | MANUAL | EXTERNAL
    enc_mode     TEXT NOT NULL,        -- MASTER_PASSWORD | CUSTOM_PASSWORD
    created_at   INTEGER NOT NULL,
    integrity_ok INTEGER NOT NULL DEFAULT 1,
    note         TEXT
);
```

---

## ۴. اسکیمای payload هر نوع آیتم

payload یک JSON است (`kotlinx.serialization`) که **کاملاً داخل ciphertext** قرار می‌گیرد. نسخه‌بندی با `schema` و `ignoreUnknownKeys = true` برای سازگاری آینده.

### ۴٫۱ پایه مشترک (همه انواع)

```json
{
  "schema": 1,
  "title": "Google",
  "url": "https://accounts.google.com",
  "username": "john.doe@gmail.com",
  "password": "…",
  "email": "recovery@gmail.com",
  "phone": "+989123456789",
  "notes": "…",
  "customFields": [
    { "label": "Recovery PIN", "value": "4821", "sensitive": true, "kind": "TEXT" }
  ],
  "attachments": ["att-uuid-1"]
}
```

### ۴٫۲ فیلدهای اختصاصی هر نوع

| نوع | فیلدهای اضافه |
|---|---|
| **WEBSITE** | `registrationDate`, `lastPasswordChange`, `twoFactorEnabled`, `serviceId` (گروه‌بندی چند حساب یک سایت) |
| **EMAIL** | `provider`, `imapHost`, `imapPort`, `smtpHost`, `smtpPort`, `appPassword` |
| **SOCIAL** | `platform` (instagram/telegram/…), `handle`, `recoveryEmail` |
| **BANKING** | `bankName`, `cardNumber`, `iban`, `accountNumber`, `cvv`, `cardExpiry`, `holderName`, `onlineBankingUrl` |
| **SERVER** | `host`, `port`, `protocol` (ssh/rdp/vnc), `username`, `password`, `privateKey`, `passphrase` |
| **SSH_FTP** | `host`, `port`, `protocol` (ssh/ftp/sftp), `username`, `password`, `privateKey`, `fingerprint` |
| **WIFI** | `ssid`, `password`, `security` (WPA2/WPA3/WEP), `hidden` |
| **LICENSE** | `productName`, `licenseKey`, `licensedTo`, `purchaseDate`, `expiryDate`, `vendor`, `orderId` |
| **API_KEY** | `service`, `keyId`, `secretKey`, `environment` (prod/staging/dev), `scopes`, `expiryDate`, `endpoint` |
| **NOTE** | `content` (Markdown سبک)، `isPinned` |
| **IDENTITY** | `firstName`, `lastName`, `nationalId`, `passportNumber`, `birthDate`, `address`, `city`, `postalCode`, `country` |
| **CUSTOM** | فقط `fields[]` آزاد + `iconKey` |

> نمونه کامل JSON هر نوع در کد (`data/model/payload/`) خواهد بود؛ این جدول مرجع فیلدهاست.

---

## ۵. تراکنش‌ها و اتمیک بودن

هیچ‌گاه یک آیتم بدون ثبت `change_log` نوشته نمی‌شود:

```kotlin
db.withTransaction {
    itemDao.upsert(newRow)
    changeLogDao.insert(ChangeLogEntry(op = UPSERT, itemId = id, version = v + 1, deviceId = me))
    activityDao.insert(ActivityEvent(ITEM_UPDATED, itemId = id))
}
```

| عملیات | جدول‌های درگیر (یک تراکنش) |
|---|---|
| ساخت آیتم | `vault_item`, `item_tag`, `change_log`, `activity_log` |
| ویرایش | `vault_item`, `item_revision` (نسخه قبلی), `item_tag`, `change_log`, `activity_log` |
| حذف نرم | `vault_item(deleted_at, purge_after)`, `change_log(op=DELETE)` |
| حذف دائمی | `vault_item`, `attachment`, `item_tag`, `item_revision`, `change_log(op=PURGE)` |
| بازگردانی از Trash | `vault_item(deleted_at=NULL)`, `change_log(op=UPSERT)` |
| اعمال sync | `vault_item`(ها), `item_tag`, `change_log`, `sync_state`, `sync_conflict` — **یک تراکنش برای کل بچ** |
| بازگردانی بکاپ | همه جدول‌ها — یک تراکنش یا rollback کامل |

---

## ۶. مهاجرت (Migration)

| قاعده | توضیح |
|---|---|
| `exportSchema = true` | اسکیمای JSON در `app/schemas/` کامیت می‌شود (برای تست migration) |
| Migration دستی | هیچ `fallbackToDestructiveMigration()` — هرگز. از دست رفتن داده = فاجعه. |
| الگوی نام‌گذاری | `MIGRATION_1_2`, `MIGRATION_2_3`, … |
| تست | `MigrationTestHelper` با اسکیمای واقعی |
| تغییر payload | نیازی به migration DB ندارد؛ در mapper با `schema` handle شود |
| تغییر ستون رمزی | اگر AAD عوض شود، نیاز به re-encrypt همه آیتم‌ها (اسکریپت یک‌باره در migration) |

---

## ۷. پرس‌وجوهای کلیدی

```sql
-- لیست زنده یک vault
SELECT * FROM vault_item
WHERE vault_id = ? AND deleted_at IS NULL
ORDER BY favorite DESC, updated_at DESC;

-- حذف خودکار Trash (روزانه)
DELETE FROM vault_item WHERE purge_after IS NOT NULL AND purge_after < ?;

-- تغییرات برای همتا (cursor)
SELECT seq, item_id, op, version, payload_digest
FROM change_log WHERE seq > ? ORDER BY seq LIMIT 200;

-- تعداد به‌ازای نوع (برای Categories)
SELECT type, COUNT(*) FROM vault_item
WHERE vault_id = ? AND deleted_at IS NULL GROUP BY type;

-- آخرین بکاپ
SELECT * FROM backup_metadata ORDER BY created_at DESC LIMIT 1;

-- آیتم‌های نیازمند رسیدگی امنیتی (بدون رمزگشایی: فقط کاندیدها)
SELECT id, last_password_change FROM vault_item
WHERE deleted_at IS NULL AND type IN ('WEBSITE','EMAIL','SOCIAL','BANKING','SERVER','SSH_FTP');
```

جستجوی متنی **در SQL انجام نمی‌شود** (چون عنوان رمز است) → در RAM روی لیست رمزگشایی‌شده.

---

## ۸. اندازه و نگهداری

| جدول | رشد | سیاست |
|---|---|---|
| `change_log` | هر ویرایش | نگه‌داشتن آخرین ۹۰ روز **یا** ۱۰٬۰۰۰ ردیف؛ فشرده‌سازی هنگام sync کامل |
| `item_revision` | هر ویرایش | حداکثر ۱۰ نسخه هر آیتم (قدیمی‌ترها حذف) |
| `activity_log` | هر رویداد | حداکثر ۵۰۰۰ ردیف / ۹۰ روز |
| `sync_conflict` | نادر | حل‌شده‌ها پس از ۳۰ روز حذف |
| `backup_metadata` | هر بکاپ | ۵۰ ردیف آخر |
| `vault_item` | — | Trash ۳۰ روز |

یک `WorkManager` روزانه (`MaintenanceWorker`) این پاک‌سازی‌ها را انجام می‌دهد.

---

## ۹. گزینه‌های رد‌شده (با دلیل)

| گزینه | چرا رد شد |
|---|---|
| **SQLCipher روی کل DB** | افزایش حجم ~۴MB، کاهش کارایی، و مهم‌تر: کلید آن باید جایی باز شود ⇒ همان مسئله کلید با یک لایه اضافه. مزیت واقعی‌اش پنهان‌کردن متادیتا (تعداد آیتم، زمان‌ها) است. برای ۱٫x به‌عنوان «حالت سخت‌گیرانه» قابل بررسی است. |
| **Blind index برای جستجوی عنوان** | HMAC هر توکن با کلید جستجو → جستجوی سریع روی ciphertext. اما: نشتی آماری (تکرار توکن‌ها)، پیچیدگی index، و نیاز به بازسازی index در هر تغییر کلید. با ۵۰۰۰ آیتم، جستجو در RAM کافی است. |
| **CustomField به‌صورت جدول جدا** | فیلدها همیشه با آیتم خوانده/نوشته می‌شوند؛ جدول جدا فقط join و تراکنش اضافه می‌کند بدون مزیت. |
| **Favorite به‌صورت جدول** | یک ستون boolean کافی است. |
| **ذخیره رمز به‌صورت hash** | برای Security Center به رمز خام در RAM نیاز داریم (تشخیص تکرار)؛ hash بی‌نمک قابل حمله دیکشنری است و hash باسalt قابل مقایسه نیست. راه‌حل: مقایسه در RAM با SHA-256 + salt ثابت vault، هرگز ذخیره نمی‌شود. |

---

## ۱۰. داده‌های seed (اولین اجرا)

| جدول | محتوا |
|---|---|
| `vault` | ۱ ردیف: `id=UUID`, `name="My Vault"` |
| `category` | ۸ دسته سیستمی: بانک، ایمیل، شبکه اجتماعی، سرور، وای‌فای، لایسنس، API، شخصی |
| `tag` | ۳ تگ پیشنهادی: Personal, Important, Work |

دسته‌ها و تگ‌ها در `assets/seed.json` تعریف می‌شوند تا ترجمه‌پذیر باشند (`name_key` به جای متن؟) → تصمیم: نام دسته سیستمی با `id` ثابت و ترجمه در UI، نه متن ذخیره‌شده. ستون `is_system=1` این حالت را مشخص می‌کند.
