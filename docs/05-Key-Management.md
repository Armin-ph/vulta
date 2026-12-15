# Vulta — Key Management Design

| | |
|---|---|
| **نسخه سند** | 1.0 |
| **تاریخ** | 2026-12-12 |
| **دامنه** | تولید، ذخیره، مشتق‌سازی، پیچیدن (wrap) و چرخش کلیدها |

---

## ۱. سلسله‌مراتب کلید

```mermaid
flowchart TD
    MP["Master Password<br/>(ذهن کاربر — هرگز ذخیره نمی‌شود)"]
    RK["Recovery Key<br/>160-bit · نمایان به کاربر"]
    BIO["Keystore Key<br/>AES-256-GCM · auth-bound"]
    BP["Backup Password<br/>(اختیاری، مستقل)"]

    KEK["KEK<br/>Argon2id(MP)"]
    RKK["RK Key<br/>HKDF-SHA256(RecoveryKey)"]
    BKK["Backup Key<br/>Argon2id(password)"]

    DEK["DEK / Vault Key — 256-bit random"]
    ITEM["AES-256-GCM<br/>item payloads · attachments · TOTP secrets · link secrets"]
    BKP["AES-256-GCM<br/>فایل بکاپ"]

    MP --> KEK -->|"wrap #1"| DEK
    RK --> RKK -->|"wrap #2"| DEK
    BIO -->|"wrap #3"| DEK
    DEK --> ITEM
    BP --> BKK -->|"encrypts"| BKP
    DEK -. "payload داخل بکاپ" .-> BKP
```

**اصل:** DEK تنها کلیدی است که داده را می‌شکند. همهٔ بقیه «راه رسیدن به DEK» هستند. DEK هیچ‌گاه با MP مشتق نمی‌شود (یک بار تصادفی تولید می‌شود)، پس تغییر MP نیاز به رمزگذاری مجدد داده ندارد — فقط wrap عوض می‌شود.

---

## ۲. بلاب‌های ذخیره‌شده

فایل: `noBackupFilesDir/vault.keys.json` (بدون رمز، ولی محتوایش بی‌ارزش بدون MP/Keystore است)

```json
{
  "format": "vulta-keys",
  "version": 1,
  "vaultId": "b2d4…-uuid",
  "createdAt": 1765000000000,
  "payloadSchema": 1,

  "kdf": {
    "algorithm": "ARGON2ID",
    "version": 19,
    "memoryKiB": 65536,
    "iterations": 3,
    "parallelism": 2,
    "saltB64": "…16 bytes…",
    "outputLen": 32,
    "profile": "BALANCED"
  },

  "mpWrap": {
    "nonceB64": "…12…",
    "ctB64": "…32+16…",
    "aad": "vulta:v1:mp"
  },

  "recoveryWrap": {
    "nonceB64": "…12…",
    "ctB64": "…48…",
    "aad": "vulta:v1:rk",
    "kdf": { "algorithm": "HKDF-SHA256", "saltB64": "…16…", "info": "vulta-recovery-key-v1" }
  },

  "deviceWrap": {
    "nonceB64": "…12…",
    "ctB64": "…48…",
    "aad": "vulta:v1:device",
    "alias": "vulta_device_wrap_v1",
    "strongBox": true,
    "biometricId": "fp+face"
  },

  "verifier": {
    "hmacB64": "…32…",
    "note": "HMAC-SHA256(KEK, 'vulta-verify-v1' || vaultId) — تنها برای بررسی سریع"
  },

  "rotate": {
    "mpChangedAt": 1765000000000,
    "rkGeneratedAt": 1765000000000,
    "deviceKeyCreatedAt": 1765000000000
  }
}
```

### نکته درباره verifier

تأیید اصلی رمز، **تگ GCM** در `mpWrap` است. `verifier` فقط برای این است که در جریان «تغییر رمز» بتوانیم بدون باز کردن DEK بفهمیم رمز فعلی درست است، و از oracle شدن unwrap در مسیرهای ثانویه جلوگیری کنیم. اگر حذف شود، امنیت کم نمی‌شود؛ نگه‌داشتنش ساده‌تر است.

---

## ۳. پارامترهای Argon2id

| پروفایل | Memory | Iterations | Parallelism | زمان هدف (میان‌رده) | کاربرد |
|---|---|---|---|---|---|
| **LOW** (کف مطلق) | 19 MiB | 2 | 1 | ~200ms | دستگاه‌های خیلی ضعیف |
| **BALANCED** (پیش‌فرض) | 64 MiB | 3 | 2 | ~700ms | اکثر گوشی‌ها |
| **STRONG** | 128 MiB | 4 | 2 | ~1.5s | گوشی‌های قوی / کاربر نگران |

انتخاب پروفایل:
```
1. bench با 19MiB×2 (کم‌هزینه) → زمان t0
2. تخمین خطی: t_balanced = t0 * (64*3)/(19*2) ≈ t0 * 5.05
3. اگر t_balanced ≤ 900ms → BALANCED ؛ وگرنه LOW
4. اگر t_balanced ≤ 350ms → STRONG پیشنهاد می‌شود
5. کاربر می‌تواند در Settings پروفایل را عوض کند (بازسازی wrap ها)
```
سقف زمان باز شدن: ۳ ثانیه (NFR-01). کف امنیتی هرگز پایین‌تر از `19MiB×2` نمی‌رود.

> Argon2id با `argon2kt` روی NDK اجرا می‌شود. اگر کتابخانه روی ABI موجود نبود → **خطای صریح**، نه fallback به PBKDF2 (سکوت امنیتی بد است).

---

## ۴. فرمت Recovery Key

```
نمایش:  7F3K-9QMX-2BTR-V8ND-4CWL-H6PZ-J5YA-3EUQ   (۸ گروه ۴ کاراکتری = ۳۲ کاراکتر = ۱۶۰ بیت)
الفبا:  Crockford Base32 بدون I, L, O, U  → 32 نماد
ورودی:  حروف کوچک/بزرگ، فاصله، خط تیره نادیده گرفته می‌شود؛ O→0 و I/L→1
```

> **چرا ۱۶۰ بیت و نه ۲۵۶؟** (تصمیم ثبت‌شده — مغایر با نسخه‌ی اولیه‌ی همین سند)
> ۲۵۶ بیت با Crockford Base32 می‌شد ۵۲ کاراکتر (۱۳ گروه) — نوشتن و تایپ دستی آن
> عملاً غیرممکن است و کاربر را به خطا می‌اندازد. کلید روی کاغذ نوشته می‌شود،
> پس خطای انسانی خطر واقعی‌تری از ۹۶ بیت آنتروپی کمتر است: ۲^۱۶۰ همچنان
> از هر حمله‌ی عملی بسیار دور است و بالاتر از کف ۱۱۲ بیتی NIST می‌ماند.
> کد: `RecoveryKey.ENTROPY_BYTES = 20`، `CHAR_COUNT = 32`.

- تولید: `SecureRandom(20 bytes)` → encode.
- کلید خام هرگز مستقیم به AES نمی‌رود؛ اول HKDF-SHA256 با salt تازه‌ی ۱۶ بایتی.
- فقط یک بار در Setup و یک بار در «تولید مجدد» نمایش داده می‌شود.
- تولید مجدد = کلید جدید، `recoveryWrap` قبلی جایگزین می‌شود (کلید قدیمی باطل).
- بررسی: چک‌سام ۴ بیتی در آخرین نماد? → **نه**؛ سادگی بیشتر. ورودی نامعتبر → خطای قالب. خطای رمزگشایی → «کلید بازیابی نامعتبر».
- چاپ/ذخیره PDF اختیاری در همان صفحه (تولید PDF محلی با `PdfDocument`، بدون شبکه).

---

## ۵. جریان‌های کلیدی

### ۵٫۱ ساخت Vault

```
1. validate(MP)
2. kdfProfile = bench()
3. salt = random(16)
4. KEK = Argon2id(MP, salt, params)            → 32B
5. DEK = random(32)
6. RK  = random(20)                             → ۱۶۰ بیت (۳۲ کاراکتر Crockford)
7. mpWrap = AESGCM.seal(KEK, DEK, aad="vulta:v1:mp", nonce=random(12))
8. rkKey  = HKDF-SHA256(ikm=RK, salt=random(16), info="vulta-recovery-key-v1") → 32B
9. rkWrap = AESGCM.seal(rkKey, DEK, aad="vulta:v1:rk")
10. ذخیره blobs + ساخت vault row + seed دسته‌ها
11. اگر بیومتریک فعال شد: deviceWrap
12. session.unlock(DEK)؛ نمایش RK
```

### ۵٫۲ باز شدن با MP

```
1. blobs = read()
2. KEK = Argon2id(MP, blobs.salt, blobs.kdf)
3. DEK = AESGCM.open(mpWrap, KEK)   → AEADBadTagException = رمز اشتباه
4. اگر deviceWrap موجود و باطل → حذف آن (best effort)
5. session.unlock(DEK)
6. activity_log(UNLOCK, method=PASSWORD)
```

### ۵٫۳ باز شدن با بیومتریک

```
1. blobs.deviceWrap موجود؟ نه → فقط MP
2. Cipher = keystore.getCipher(alias)      // init با CryptoObject
3. BiometricPrompt(CryptoObject=Cipher)
   onAuthenticationSucceeded:
4. DEK = cipher.doFinal(deviceWrap.ct)     // AAD همان vulta:v1:device
5. session.unlock(DEK)
   onAuthenticationError(KEY_INVALIDATED):
6. حذف deviceWrap، پیام «بیومتریک تغییر کرده…»، سقوط به MP
```

نکته: `deviceWrap` برای همه دستگاه‌ها یکی است؛ در **Sync** هیچ دستگاهی deviceWrap دیگری را نمی‌گیرد.

### ۵٫۴ تغییر Master Password

```
1. verify(oldMp) → DEK
2. kdfProfile = bench()  (یا همان قبلی)
3. salt' = random(16)
4. KEK' = Argon2id(newMp, salt', params')
5. mpWrap' = seal(KEK', DEK, "vulta:v1:mp")
6. deviceWrap' = seal(keystoreKey, DEK, "vulta:v1:device")   ← بازسازی
7. verifier' = HMAC(KEK', …)
8. نوشتن اتمیک فایل blobs (write temp + fsync + rename)
9. activity_log(MP_CHANGED)
```
**هزینه:** فقط دو عملیات AES-GCM. هیچ آیتمی دوباره رمز نمی‌شود. (اگر AAD آیتم‌ها به MP وابسته بود، اینجا فاجعه بود — به همین دلیل AAD فقط به `itemId` بسته است.)

### ۵٫۵ بازیابی با Recovery Key

```
1. rkKey = HKDF(RK input)
2. DEK = open(rkWrap, rkKey)
3. اگر موفق: صفحه «تعیین رمز اصلی جدید» (اجباری)
4. بعد از تعیین: mpWrap جدید ساخته می‌شود، رکورد بازیابی در activity_log
5. **توصیه:** تولید Recovery Key جدید و نمایش آن (چون ممکن است قبلی لو رفته باشد)
6. نکته‌ی پیاده‌سازی (KeyManager): در همین مسیر، `recoveryWrap` با همان RK و **salt تازه** بازچیده می‌شود؛ بنابراین کلید چاپ‌شده‌ی کاربر معتبر می‌ماند.
```

### ۵٫۶ چه زمانی داده واقعاً غیرقابل بازیابی است؟

| وضعیت | نتیجه |
|---|---|
| MP را می‌داند | ✅ باز می‌شود |
| MP را ندارد، RK دارد | ✅ باز می‌شود و MP جدید می‌گذارد |
| هیچ‌کدام را ندارد، دستگاه باز و بیومتریک فعال | ✅ با بیومتریک (اگر اثر انگشت ثبت‌شده معتبر) |
| هیچ‌کدام + بیومتریک باطل/غیرفعال | ❌ **غیرقابل بازیابی** — پیام صریح، بدون وعده الکی |
| فایل blobs پاک شده ولی DB مانده | ❌ غیرقابل بازیابی (DEK رفته) — به همین دلیل بکاپ .vulta شامل payload رمزشده است و DEK را نمی‌خواهد (رمز خودش را دارد) |

> بکاپ با «رمز اختصاصی» مستقل از MP است: اگر MP گم شود، فایل بکاپ با رمز خودش قابل بازگردانی است و یک vault تازه می‌سازد. این تنها مسیر نجات در بدترین حالت است — باید در UI برجسته شود.

---

## ۶. چرخه عمر کلید دستگاه

| رویداد | عمل |
|---|---|
| فعال‌سازی بیومتریک | ساخت کلید Keystore (`setUserAuthenticationRequired(true)`) + `deviceWrap` جدید |
| غیرفعال‌سازی | حذف `deviceWrap` + `KeyStore.deleteEntry(alias)` |
| ثبت اثر انگشت/چهره جدید | سیستم کلید را باطل می‌کند → `KeyPermanentlyInvalidatedException` → حذف wrap + پیام |
| تغییر MP | بازسازی `deviceWrap` (چون DEK عوض نشده، ولی بهتر است nonce تازه بگیرد) |
| تغییر قفل صفحه به «هیچ» | کلید باطل می‌شود (رفتار سیستم) → fallback MP |
| ریست دستگاه/حذف اپ | همه چیز از بین می‌رود (به‌جز بکاپ فایل) |

---

## ۷. چرخش و انقضا

| کلید | عمر | وضعیت |
|---|---|---|
| DEK | عملاً بی‌نهایت | چرخش فقط با «ایجاد Vault جدید + انتقال» یا در ۱٫۲ (re-encrypt همه) |
| mpWrap / KEK | هر تغییر MP یا تغییر پروفایل KDF | — |
| Recovery Key | تا تولید مجدد | توصیه: هر ۱۲ ماه یادآوری |
| Keystore key | تا invalidation | خودکار |
| `link_secret` همتا | تا لغو دستگاه | چرخش با re-pair |
| Backup Key | هر بکاپ (salt جدید) | — |

> DEK را عمداً چرخش نمی‌دهیم: چرخش نیاز به رمزگذاری مجدد هزاران آیتم دارد و مزیت امنیتی‌اش در نبود نشت DEK تقریباً صفر است. اگر DEK لو رفت (یعنی MP/دستگاه لو رفته) چرخش کمکی نمی‌کند.

---

## ۸. مدیریت حافظه و wipe

| داده | نوع نگه‌داری | پاک‌سازی |
|---|---|---|
| DEK | `ByteArray(32)` در `SecretBytes` | `Arrays.fill(0)` در lock + در `finally` همه‌جا |
| KEK | `ByteArray(32)` موقت | fill فوری بعد از unwrap |
| رمز آیتم در فرم | `TextFieldValue` (String) | `rememberSaveable` استفاده نشود؛ در onDispose پاک شود (بهترین تلاش) |
| Secret TOTP | `ByteArray` رمزگشایی‌شده در محاسبه | fill بعد از HMAC |
| کلیپ‌بورد | سیستم | پاک‌سازی زمان‌بندی‌شده |

**محدودیت صادقانه:** JVM اجازهٔ پاک‌کردن قطعی `String` را نمی‌دهد (immutable + GC moving). بنابراین: عمر Stringهای حساس را کوتاه نگه می‌داریم و از `CharArray`/`ByteArray` در لایه رمزنگاری استفاده می‌کنیم. این را در DEVELOPER هم می‌نویسیم تا کسی انتظار «wipe کامل حافظه» نداشته باشد.

---

## ۹. تست‌های برداری (KAT) لازم

| # | تست | مقدار انتظاری |
|---|---|---|
| K1 | `AESGCM.seal(key=00..00, nonce=00..00, plaintext="")` | ct خالی، tag = `58e2fccefa7e3061367f1d57a4e7455a` (NIST) |
| K2 | Argon2id با پارامتر ثابت و ورودی `"password"`, salt `"somesalt"` (m=65536,t=3,p=2,32B) | هش مرجع از `argon2` CLI — در تست JVM ذخیره شود |
| K3 | HKDF-SHA256 RFC 5869 Test Case 1 | `okm` مرجع |
| K4 | Recovery Key encode/decode round-trip + خطای نماد نامعتبر | — |
| K5 | `unwrap` با nonce/AAD اشتباه | `AEADBadTagException` |
| K6 | تغییر یک بیت ciphertext | `AEADBadTagException` |
| K7 | TOTP RFC 6238 vectors (SHA1/SHA256/SHA512) | 8 رقم، T=59 → `94287082` |
| K8 | KDF پارامترهای ذخیره‌شده در blobs با آنچه استفاده شد یکی باشد | خطای صریح اگر نباشد |

---

## ۱۰. پیام‌های کاربری مرتبط

| کد | فارسی | انگلیسی |
|---|---|---|
| `err_wrong_password` | رمز اصلی نادرست است | Incorrect master password |
| `err_locked_out` | تلاش بیش از حد. {n} ثانیه دیگر تلاش کنید | Too many attempts. Try again in {n}s |
| `err_biometric_invalidated` | اثر انگشت/چهره تغییر کرده است. با رمز اصلی وارد شوید | Biometrics changed. Unlock with your master password |
| `err_recovery_invalid` | کلید بازیابی نامعتبر است | Invalid recovery key |
| `err_kdf_unavailable` | پردازش امن روی این دستگاه پشتیبانی نمی‌شود | Secure KDF is not supported on this device |
| `msg_recovery_last_chance` | بدون رمز اصلی و کلید بازیابی، داده قابل بازگردانی نیست | Without your master password or recovery key, data cannot be recovered |
| `msg_mp_changed` | رمز اصلی تغییر کرد. کلید بازیابی قبلی همچنان معتبر است | Master password changed. Your recovery key still works |
| `msg_rk_rotated` | کلید بازیابی جدید ساخته شد. کلید قبلی دیگر کار نمی‌کند | New recovery key created. The old one no longer works |

---

## ۱۱. تصمیم‌های طراحی و دلیل

| تصمیم | دلیل | جایگزینی که رد شد |
|---|---|---|
| DEK تصادفی جدا از MP | تغییر MP ارزان، پشتیبانی از چند مسیر باز شدن | مشتق‌کردن مستقیم از MP → تغییر MP = رمزگذاری مجدد همه |
| هر مسیر باز شدن یک wrap مستقل | جداسازی دامنه با AAD، حذف یک مسیر بدون اثر روی بقیه | یک کلید برای همه |
| Keystore فقط برای unwrap | Keystore نمی‌تواند داده بزرگ را با کارایی خوب رمز کند و کلیدش غیرقابل export است | رمزگذاری داده مستقیم با Keystore |
| روشن بودن verifier | جلوگیری از oracle در مسیر تغییر رمز | حذف کامل |
| بدون seed phrase ۱۲ کلمه‌ای | Recovery Key باینری ساده‌تر و بدون ابهام زبانی است | BIP39 (نیاز به واژه‌نامه، خطای ترجمه) |
| KDF پارامترها در فایل | ارتقای پارامتر بدون migration دیتابیس | ثابت‌کردن در کد |
