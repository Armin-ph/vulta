# Vulta — Security Architecture

| | |
|---|---|
| **نسخه سند** | 1.0 |
| **تاریخ** | 2026-12-12 |
| **هدف** | طراحی دفاعی لایه‌به‌لایه برای یک password manager آفلاین |
| **معیار مرجع** | OWASP MASVS-L2 + الگوهای Bitwarden/KeePassDX (بدون کپی کد) |

---

## ۱. دارایی‌ها (Assets)

| # | دارایی | حساسیت | محل |
|---|---|---|---|
| A1 | رمزهای عبور آیتم‌ها | بحرانی | ciphertext در DB، plaintext فقط در RAM قفل‌باز |
| A2 | Master Password | بحرانی | هرگز ذخیره نمی‌شود |
| A3 | DEK (Vault Key) | بحرانی | wrap‌شده در فایل، plaintext فقط در RAM |
| A4 | Recovery Key | بحرانی | نمایش یک‌باره به کاربر، wrapشده |
| A5 | Secretهای TOTP | بالا | ciphertext |
| A6 | اطلاعات هویتی (کد ملی/پاسپورت) | بالا | ciphertext |
| A7 | متادیتا (تعداد آیتم، زمان‌ها، دسته) | متوسط | plaintext |
| A8 | تاریخچه فعالیت | پایین (بدون محتوا) | plaintext |

---

## ۲. مدل تهدید

مهاجم‌هایی که علیه‌شان طراحی می‌کنیم، به‌ترتیب احتمال:

| # | مهاجم | سناریو | کنترل‌ها | باقی‌مانده ریسک |
|---|---|---|---|---|
| T1 | **شخصی که گوشی را پیدا/می‌دزدد** | گوشی روشن، اپ قفل | MP + Argon2id + قفل خودکار + FLAG_SECURE + رمزگذاری payload | اگر MP ضعیف باشد و دستگاه root شود → شکستن آفلاین ممکن است (Argon2id گران می‌کند) |
| T2 | **بدافزار روی همان دستگاه (بدون root)** | خواندن فایل‌های اپ دیگر ممنوع است؛ ولی کلیپ‌بورد، صفحه‌نمایش، Accessibility | `EXTRA_IS_SENSITIVE` + پاک‌سازی کلیپ‌بورد + FLAG_SECURE + عدم export Activity | Accessibility service می‌تواند تایپ MP را بخواند — **خارج از کنترل ما** (مستند می‌شود) |
| T3 | **بدافزار با root** | دسترسی کامل به فایل‌ها و حافظه | فایل‌ها رمز شده‌اند؛ کلید در Keystore (سخت‌افزاری) | با root، حافظه پروسه قفل‌باز قابل dump است → **شکست** (صادقانه اعلام می‌شود) |
| T4 | **مهاجم در شبکه محلی (Sync)** | MITM در جفت‌سازی/Sync | QR اوت‌آف‌بند + X25519 + PSK + SAS ۶ رقمی + AEAD | اگر کاربر SAS را تأیید نکند و کد را به مهاجم بدهد |
| T5 | **نگاه از روی شانه / ضبط صفحه** | دیدن رمز روی صفحه | رمز پیش‌فرض مخفی + reveal با تأیید کوتاه + FLAG_SECURE | عکس با دوربین دیگر → غیرقابل جلوگیری |
| T6 | **حمله جستجوی فراگیر (brute force)** | تلاش رمز روی دستگاه | Argon2id + تاخیر تصاعدی + قفل موقت + اختیاری پاک‌سازی پس از N تلاش | مهاجم با کپی DB و حمله آفلاین: فقط قدرت MP و Argon2id |
| T7 | **نشت از طریق لاگ/کرش/بکاپ سیستم** | Logcat، Google Backup، crash report | R8 + حذف لاگ در release + `allowBackup=false` + بدون SDK کرش | ابزارهای OEM ممکن است لاگ بگیرند → log را پاک نگه می‌داریم |
| T8 | **فایل بکاپ به سرقت رود** | .vulta در فضای ابری کاربر | Argon2id + AES-GCM + تأیید یکپارچگی | رمز ضعیف فایل بکاپ = شکستن آفلاین |
| T9 | **اپ مخرب با همان package name / deep link** | فریب کاربر برای دادن رمز | بدون deep link حساس، بدون export Activity حساس، `android:exported=false` پیش‌فرض | — |
| T10 | **کد تقلبی (fake app)** | کاربر اپ مشابه نصب می‌کند | نام/آیکون/امضا؛ در اپ فقط لینک رسمی | خارج از کنترل نرم‌افزار |

---

## ۳. معماری رمزنگاری

```
Master Password ──Argon2id──► KEK ──AES-GCM-unwrap──► DEK ──AES-GCM──► item ciphertext
Recovery Key ──HKDF-SHA256──► RK_key ──AES-GCM-unwrap──► DEK
Keystore key (auth-bound) ──AES-GCM-unwrap──► DEK          (بیومتریک)
```

**قواعد قطعی:**

1. DEK هرگز به‌صورت خام روی دیسک نمی‌رود؛ فقط در سه wrap.
2. هر wrap AAD اختصاصی دارد → یک wrap را نمی‌شود جای دیگری استفاده کرد (cross-context confusion).
3. هر نوشتن آیتم nonce تصادفی جدید ۱۲ بایتی می‌گیرد (احتمال تصادم با ۲۵۶ بیت کلید ناچیز؛ GCM با nonce تصادفی برای ۲^۳۲ پیام امن است).
4. AAD آیتم = `itemId|type|payloadSchema` → جابه‌جایی ciphertext بین آیتم‌ها شکست می‌خورد.
5. هیچ الگوریتم رمزنگاری «سفارشی» نوشته نمی‌شود؛ فقط JCA/Tink.

جزئیات کامل کلیدها: `05-Key-Management.md`.

---

## ۴. احراز هویت و چرخه قفل

### ۴٫۱ ثبت‌نام (Setup)
1. اعتبارسنجی MP (طول ≥ ۱۰، رد ۱۰۰۰ رمز رایج، رد الگوهای تکراری).
2. `benchArgon2()` → انتخاب پارامتر در بازه امن: `19MiB×2` تا `128MiB×4`، هدف ۶۰۰–۹۰۰ms.
3. تولید DEK و Recovery Key.
4. ساخت wrap‌ها، ذخیره blobs، باز کردن نشست.
5. نمایش Recovery Key + تأیید اجباری (چک‌باکس + تایپ ۴ کاراکتر تصادفی از کلید → جلوگیری از «ذخیره نکردم»).

### ۴٫۲ باز شدن
| روش | مکانیزم | شرط |
|---|---|---|
| MP | Argon2id → unwrap mpWrap | همیشه |
| بیومتریک | Keystore key (auth-bound) → unwrap deviceWrap | اگر فعال و کلید معتبر باشد |
| Recovery | Recovery Key → unwrap rkWrap → ورود اجباری MP جدید | اگر MP فراموش شده |

**رفتار خطا:** all failures → «رمز نادرست است». هرگز تفکیک «رمز درست ولی داده خراب» در UI انجام نمی‌شود (جلوگیری از oracle). جزئیات فنی فقط در `Logx.w` بدون داده.

### ۴٫۳ محدودیت تلاش

| تلاش ناموفق (پیاپی) | تاخیر |
|---|---|
| ۱–۳ | ۰ |
| ۴–۵ | ۵ ثانیه |
| ۶–۷ | ۳۰ ثانیه |
| ۸–۹ | ۲ دقیقه |
| ۱۰+ | ۵ دقیقه (تا ری‌استارت اپ) |

- شمارنده در `DataStore` (نه رمزشده، چون حساس نیست) + timestamp آخرین تلاش، مقاوم به force-stop.
- گزینه «پاک‌کردن vault بعد از ۱۰ تلاش» در Settings (پیش‌فرض **خاموش**؛ هشدار صریح).
- تاخیر در UI اعمال می‌شود؛ هسته رمزنگاری همیشه تأخیر دارد (`KeyManager` خودش enforce می‌کند، نه UI).

### ۴٫۴ Auto Lock
- تایمر از `ON_STOP` + خاموشی صفحه.
- `LOCK_ON_SCREEN_OFF` همیشه فعال (حتی اگر کاربر «هرگز» انتخاب کند? نه — اگر «هرگز»، screen-off هم قفل نمی‌کند ولی با هشدار قرمز در UI).
- پیش‌فرض: ۳۰ ثانیه.

### ۴٫۵ Panic Lock
- از Dashboard (آیکون قفل در هدر) و از نوتیفیکیشن Quick Settings Tile (اختیاری ۱٫۱).
- اثر: `session.lock()` فوری، پاک‌سازی کلیپ‌بورد، پاک‌سازی بافرها، بستن UI حساس، بازگشت به صفحه قفل.
- هیچ اثری روی داده ندارد؛ فقط نشست را می‌بندد.

---

## ۵. حفاظت‌های UI

| کنترل | پیاده‌سازی | محدودیت صادقانه |
|---|---|---|
| **FLAG_SECURE** | در `MainActivity.onCreate` وقتی setting فعال است (پیش‌فرض روشن) | در Recents تصویر سیاه می‌شود؛ اسکرین‌شات ممکن نیست. برخی OEMها در حالت خاص دور می‌زنند. |
| **Recents** | FLAG_SECURE + `setRecentsScreenshotEnabled(false)` (API 33+) | — |
| **کلیپ‌بورد** | `ClipDescription.EXTRA_IS_SENSITIVE=true` (API 33+)، پاک‌سازی بعد از ۳۰/۶۰/۱۲۰ ثانیه، پیام «کپی شد، ۳۰ ثانیه دیگر پاک می‌شود» | اندروید ۱۳ پیش‌نمایش کلیپ‌بورد را نشان می‌دهد (با EXTRA_IS_SENSITIVE مخفی می‌شود). کیبوردهای شخص ثالث ممکن است تاریخچه داشته باشند. |
| **پوشاندن رمز** | پیش‌فرض `••••••`، reveal با نگه‌داشتن (press-and-hold) نه تپ | — |
| **NaN / حافظه UI** | هیچ رمزی در `rememberSaveable` یا navigation argument قرار نمی‌گیرد | — |
| **Screenshot در Dialogها** | Dialogهای حساس (نمایش Recovery Key) با FLAG_SECURE جداگانه | — |

---

## ۶. سطح حمله شبکه

اپ **فقط** در این موارد سوکت باز می‌کند:

| مورد | پورت | چه زمانی | داده |
|---|---|---|---|
| Sync server (همتا) | رندوم ۴۹۱۵۲–۵۰۱۵۲ | فقط وقتی صفحه Sync باز است و کاربر «اتصال» زده | فقط بسته‌های AEAD |
| Sync client | خروجی | فقط هنگام جفت‌سازی/Sync | همان |
| آپدیت اختیاری | HTTPS 443 | فقط با تپ دستی کاربر، پیش‌فرض خاموش | فقط GET به `api.github.com` بدون شناسه |

قواعد:
- سرور فقط تا پایان جلسه زنده است (`ServerSocket.close()` فوری).
- فقط یک نشست هم‌زمان (`Semaphore(1)`).
- timeout اتصال ۱۵ ثانیه، timeout خواندن ۳۰ ثانیه، حداکثر فریم ۱MB.
- آدرس IP در لاگ **نمی‌آید**.
- هیچ discovery خارج از شبکه محلی (بررسی `isSiteLocalAddress`).

---

## ۷. ورودی‌های خارجی و اعتبارسنجی

| ورودی | ریسک | کنترل |
|---|---|---|
| فایل بکاپ (.vulta) | فایل مخرب/بمب | بررسی header magic + نسخه قبل از رمزگشایی؛ سقف حجم ２００MB؛ decompress با سقف (zip bomb) |
| CSV import | تزریق فرمول در Excel (کاربر خودش باز می‌کند) + داده بدشکل | escape ستون‌ها؛ رد ردیف‌های بی‌اعتبار؛ سقف ۵۰٬۰۰۰ ردیف |
| QR code | payload جعلی/بزرگ | سقف ۴KB؛ parse سخت‌گیرانه؛ رد نسخه ناشناخته |
| otpauth:// | secret نامعتبر | Base32 validate، طول ۱۶–۱۲۸ |
| URL آیتم | `javascript:` / `intent:` / `file:` | فقط `http`/`https` مجاز برای باز کردن؛ بقیه با هشدار رد |
| نام فایل پیوست | path traversal | نام فقط برای نمایش؛ فایل با UUID ذخیره می‌شود |
| clipboard paste | داده بزرگ | محدودیت طول فیلد |
| Intentهای خارجی | Activity hijack | `exported=false` روی همه به‌جز AutofillService و FileProvider محدود |

---

## ۸. سیاست لاگ و کرش

- `Logx` تنها راه لاگ. در release هیچ خروجی ندارد.
- هیچ Crash reporter (Firebase Crashlytics/Sentry) **نصب نمی‌شود** (منع ارسال داده).
- `StrictMode` در debug برای تشخیص I/O روی main thread.
- تست دوره‌ای: `adb logcat | Select-String -Pattern "(password|secret|token|bearer)"` باید صفر نتیجه بدهد.

---

## ۹. حفاظت در برابر Phishing

```
ذخیره:  url → registrable domain (eTLD+1) با PSL گوگل (Guava InternetDomainName)
پر کردن Autofill / باز کردن لینک:
   domain(مقصد) == domain(ذخیره) → ok
   subdomain یا parent domain     → ok با آیکون اطلاع
   domain متفاوت                  → هشدار قرمز + نیاز به تأیید صریح
```
- در Autofill، آیتم‌های با دامنه نامنطبق **پیشنهاد نمی‌شوند** (فقط در حالت جستجوی دستی).
- هشدارها هرگز به‌صورت خودکار «نادیده گرفته» نمی‌شوند.

**محدودیت:** برای اپ‌های native (بدون دامنه) تطبیق با `packageName` انجام می‌شود و اگر کاربر آدرس وارد کرده باشد، مقایسه ممکن نیست → پیشنهاد با برچسب «بدون تأیید دامنه».

---

## ۱۰. مدیریت کلید دستگاه (Keystore)

| مورد | مقدار |
|---|---|
| Alias | `vulta_device_wrap_v1` |
| الگوریتم | `KeyProperties.KEY_ALGORITHM_AES` / 256 / `BLOCK_MODE_GCM` / `ENCRYPTION_PADDING_NONE` |
| `setUserAuthenticationRequired` | `true` |
| `setInvalidatedByBiometricEnrollment` | `true` |
| `setUserAuthenticationParameters` | `0` (هر بار احراز هویت) |
| StrongBox | تلاش می‌شود، در صورت `StrongBoxUnavailableException` → TEE عادی |
| نتیجه invalidation | `KeyPermanentlyInvalidatedException` → حذف deviceWrap، پیام «بیومتریک تغییر کرده، با رمز اصلی وارد شوید» |

هیچ کلید Keystore برای رمزگذاری داده استفاده نمی‌شود؛ فقط برای **unwrap یک کلید** (defense in depth).

---

## ۱۱. حذف و پاک‌سازی

| عملیات | جزئیات |
|---|---|
| حذف آیتم | حذف نرم ۳۰ روز → سپس حذف ciphertext از DB (SQLite صفحه را zero نمی‌کند؛ `VACUUM` دوره‌ای + `PRAGMA secure_delete=ON`) |
| حذف Vault | `DELETE` همه جدول‌ها + حذف `filesDir/attachments` + حذف `keys.json` + حذف workها + `VACUUM` + `secure_delete` |
| حذف بکاپ | حذف فایل + ردیف |
| لغو دستگاه همتا | `status=REVOKED` + حذف `link_secret` + چرخش کد |
| پاک‌کردن کلیپ‌بورد | `setPrimaryClip(ClipData.newPlainText("", ""))` |

> **صداقت فنی:** روی حافظه فلش، بازنویسی فیزیکی تضمین‌شده نیست (wear leveling). ادعای «پاک‌سازی کامل» نمی‌کنیم؛ رمزنگاری همان چیزی است که داده را بی‌ارزش می‌کند.

---

## ۱۲. نگاشت به OWASP MASVS (خودارزیابی)

| دسته | وضعیت هدف | یادداشت |
|---|---|---|
| MASVS-STORAGE | ✅ | payload رمز، بکاپ سیستم خاموش، فایل‌های temp حذف |
| MASVS-CRYPTO | ✅ | AES-256-GCM، Argon2id، Tink برای X25519، بدون الگوریتم دستی |
| MASVS-AUTH | ✅ | MP + بیومتریک + قفل خودکار + محدودیت تلاش |
| MASVS-NETWORK | ✅ | فقط LAN + AEAD؛ هیچ HTTP غیر TLS (به‌جز آپدیت اختیاری HTTPS) |
| MASVS-PLATFORM | ✅ | exported=false، FileProvider محدود، بدون WebView |
| MASVS-CODE | ⚠️ | R8، بدون eval/reflection، SAST دستی؛ تست خودکار محدود |
| MASVS-RESILIENCE | ⚠️ | هدف: سخت‌کردن در برابر reverse؛ بدون ادعای anti-tamper کامل |
| MASVS-PRIVACY | ✅ | بدون تلمتری، بدون شناسه، بدون ads |

---

## ۱۳. آنچه محافظت نمی‌کنیم (بیانیه صریح)

این‌ها را در «درباره» و DEVELOPER می‌نویسیم تا انتظار غلط ساخته نشود:

1. دستگاه **root شده** یا با bootloader باز — حافظه قابل dump است.
2. **کیبورد مخرب** یا سرویس Accessibility مخرب — تایپ MP دیده می‌شود.
3. **دوربین/عکس گرفتن از صفحه**.
4. **کد مخرب در سطح سیستم/ROM** (مثلاً OEM جاسوس).
5. کسی که MP و Recovery Key و دستگاه باز را هم‌زمان دارد.
6. حملات **فیزیکی با تجهیزات** (chip-off) — Argon2id هزینه را بالا می‌برد ولی صفر نیست.

---

## ۱۴. قوانین بازبینی کد (Security Do/Don't)

**Do**
- هر عملیات رمزنگاری از `VaultCrypto`/`KeyManager`.
- هر فایل حساس در `noBackupFilesDir`.
- هر استثنا در `VaultError` نگاشت شود، نه پیام خام.
- هر رشته حساس فقط در `CharArray`/`ByteArray` که قابل wipe است.

**Don't**
- ❌ `String` برای رمز در متغیرهای طولانی‌عمر (محدودیت JVM — تا حد امکان کوتاه).
- ❌ `Log.d(TAG, "item=$item")`.
- ❌ `SharedPreferences` برای کلید.
- ❌ `getExternalStorageDirectory()` برای داده.
- ❌ ذخیره MP برای «مرا به خاطر بسپار».
- ❌ `WebView` در هیچ نقطه (حتی برای لینک).
- ❌ `allowBackup=true`، `debuggable=true` در release، `android:exported=true` ناخواسته.

---

## ۱۵. چک‌لیست پیش از انتشار نسخه ۱٫۰

- [ ] `Log.` خام در کد وجود ندارد (grep).
- [ ] `allowBackup=false` و `dataExtractionRules` خالی تست شده (adb backup).
- [ ] `FLAG_SECURE` در Recents تأیید چشمی.
- [ ] کلیپ‌بورد پس از ۳۰ ثانیه خالی می‌شود (تست دستی).
- [ ] MP اشتباه ۵ بار → تاخیر اعمال می‌شود.
- [ ] بیومتریک با ثبت اثر انگشت جدید باطل می‌شود (تست روی دستگاه واقعی).
- [ ] فایل بکاپ با رمز اشتباه → پیام «رمز نامعتبر»، بدون crash.
- [ ] جفت‌سازی با QR جعلی → شکست تمیز.
- [ ] SAS در دو دستگاه یکسان است و در MITM متفاوت.
- [ ] هیچ درخواست شبکه‌ای در حالت عادی (Charles/mitm proxy) دیده نمی‌شود.
- [ ] `adb shell dumpsys activity` → هیچ Activity حساس exported نیست.
