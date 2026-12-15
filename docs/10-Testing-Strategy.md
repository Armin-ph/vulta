# Vulta — Testing Strategy

| | |
|---|---|
| **نسخه سند** | 1.0 |
| **تاریخ** | 2026-12-12 |
| **مالک اجرا** | توسعه‌دهنده (شما) — من کد را می‌نویسم و بررسی می‌کنم؛ اجرای build/test با شما |
| **اولویت** | امنیت > صحت داده > UX > کارایی |

---

## ۱. هرم تست

```
        ┌─────────────────┐
        │   Manual QA     │  ← دستگاه واقعی، دو گوشی، ۵ برند
        ├─────────────────┤
        │ Instrumentation │  ← Room, Keystore, Biometric, Autofill
        ├─────────────────┤
        │   UI (Compose)  │  ← جریان‌های بحرانی، RTL، a11y
        ├─────────────────┤
        │   Unit (JVM)    │  ← رمزنگاری، TOTP، پروتکل، منطق
        └─────────────────┘
```

هدف پوشش: **unit ≥ 80٪** در `core/crypto`, `domain/*`, `data/sync`؛ بقیه بر اساس جریان‌های بحرانی.

---

## ۲. ابزارها

| لایه | ابزار |
|---|---|
| Unit | JUnit4 + Truth + `kotlinx-coroutines-test` + Turbine (Flow) |
| Room | Room Testing (`MigrationTestHelper`, in-memory DB) |
| Crypto | تست برداری NIST/RFC؛ Robolectric برای Keystore در CI |
| Compose UI | `compose-ui-test-junit4` + `createAndroidComposeRule` |
| Autofill | `espresso` + سرویس تست (شبیه‌سازی `AssistStructure`) |
| Performance | Macrobenchmark (باز شدن، اسکرول) — اختیاری |
| Static | Android Lint + بررسی دستی `grep` برای لاگ/secret |

---

## ۳. تست‌های واحد — ماتریس

### ۳٫۱ رمزنگاری (`core/crypto`)

| # | تست | ورودی | انتظار |
|---|---|---|---|
| C1 | AES-GCM NIST vector | key=0, iv=0, pt="" | tag = `58e2fccefa7e3061367f1d57a4e7455a` |
| C2 | seal/open round-trip | ۱MB random | برابر بودن |
| C3 | tamper ciphertext | تغییر ۱ بایت | `AEADBadTagException` |
| C4 | wrong AAD | aad متفاوت | استثنا |
| C5 | wrong nonce | nonce متفاوت | استثنا |
| C6 | wrap/unwrap با KEK | — | DEK برابر |
| C7 | HKDF RFC 5869 TC1 | ikm=0x0b×22 | okm مطابق |
| C8 | Argon2id KAT | m=64K,t=3,p=2 | هش ثابت مرجع |
| C9 | RecoveryKey encode/decode | 32B random ×۱۰۰۰ | round-trip + نرمال‌سازی خط تیره |
| C10 | RecoveryKey نامعتبر | `OOOO`, طول بد | خطای قالب |
| C11 | wipe | `SecretBytes.clear()` | همه صفر |
| C12 | bench | دستگاه | زمان در بازه هدف |

### ۳٫۲ TOTP

| # | تست | انتظار |
|---|---|---|
| T1 | RFC 6238 SHA1، T=59 | `94287082` (8 رقم) |
| T2 | RFC 6238 SHA256/512 | مقادیر مرجع |
| T3 | ۶ رقم | برش صحیح |
| T4 | period=60 | بازه درست |
| T5 | Base32 با padding/بدون | یکسان |
| T6 | secret نامعتبر | خطای صریح |
| T7 | otpauth URI کامل | parse صحیح (issuer/account/algorithm/digits/period) |

### ۳٫۳ Generator و Strength

| # | تست | انتظار |
|---|---|---|
| G1 | طول ۸..۱۲۸ | طول دقیق |
| G2 | exclude ambiguous | هیچ‌کدام از `0O1lI` نیست |
| G3 | حداقل‌ها | از هر مجموعه انتخابی حداقل ۱ |
| G4 | entropy | `len * log2(pool)` |
| G5 | passphrase ۴..۸ کلمه | تعداد درست + جداکننده |
| G6 | توزیع | ۱۰٬۰۰۰ نمونه، هر کاراکتر در بازه ±20٪ |
| G7 | رمز ضعیف | `123456` → score ≤ 1 |

### ۳٫۴ Sync (بدون شبکه)

| # | تست | انتظار |
|---|---|---|
| S1 | frame encode/decode | round-trip |
| S2 | nonce تکراری | بستن/خطا |
| S3 | طول فریم > سقف | `E_TOO_LARGE` |
| S4 | HKDF سناریو | کلید ثابت برای ورودی ثابت |
| S5 | SAS محاسبه | ۶ رقم، پایدار |
| S6 | ماتریس تعارض (۹ حالت بخش ۸٫۳) | عمل درست |
| S7 | tombstone vs edit | تعارض |
| S8 | idempotent apply | دوبار اعمال = یکسان |
| S9 | digest mismatch | رد کل بچ |
| S10 | cursor | از سر گرفته می‌شود |
| S11 | نسخه ناشناخته آیتم | رد آیتم، بقیه اعمال |

### ۳٫۵ بکاپ

| # | تست | انتظار |
|---|---|---|
| B1 | container round-trip | items برابر |
| B2 | header tamper | رد |
| B3 | body tamper | `AEADBadTag` |
| B4 | رمز اشتباه | `err_backup_wrong_password` |
| B5 | zip bomb (نسبت ۱۰۰۰×) | رد |
| B6 | نسخه بالاتر | `err_backup_version` |
| B7 | restore اتمیک | خطای وسط → هیچ تغییری |
| B8 | VAULT_KEY روی vault دیگر | `err_backup_wrong_vault` |
| B9 | PASSWORD با keys | بعد از restore، MP قبلی کار می‌کند |

### ۳٫۶ امنیت داخلی

| # | تست | انتظار |
|---|---|---|
| S1 | `SecurityAuditor` با vault نمونه | شمارش دقیق هر دسته |
| S2 | امتیاز | ۱۰۰ برای سالم، ۰ برای خالی/همه ضعیف |
| S3 | rate limit | تاخیرهای جدول |
| S4 | domain matcher | `google.com` vs `evil-google.com` → عدم تطابق |
| S5 | domain matcher | `mail.google.com` → `google.com` ✅ |
| S6 | URL scheme | `javascript:alert(1)` رد |
| S7 | password normalization | ی/ک عربی در جستجو |

---

## ۴. تست‌های Instrumentation

| # | ناحیه | سناریو |
|---|---|---|
| I1 | Room | CRUD + migration 1→1 (فقط ثبت اسکیما) |
| I2 | Room | تراکنش اتمیک با `RuntimeException` وسط |
| I3 | Keystore | ساخت/خواندن/حذف کلید (دستگاه واقعی؛ emulator محدود) |
| I4 | Biometric | با `BiometricTestRule` mock: موفق/خطا/invalidate |
| I5 | Autofill | ساخت `AssistStructure` مصنوعی → dataset درست |
| I6 | Compose | Setup → Unlock → ساخت آیتم → بازیابی پس از kill |
| I7 | Compose | RTL: چیدمان آینه، متن‌ها بریده نمی‌شوند |
| I8 | Compose | fontScale 1.3 بدون overflow |
| I9 | SAF | Mock `ContentResolver` برای backup/restore |
| I10 | WorkManager | `TestDriver` برای BackupWorker |

---

## ۵. ماتریس دستگاه‌ها (Manual)

| مورد | حداقل |
|---|---|
| Android 8 (API 26) | ۱ دستگاه یا emulator |
| Android 10 (API 29) | emulator |
| Android 13 (API 33) | گوشی واقعی (EXTRA_IS_SENSITIVE, themed icon) |
| Android 15 (API 35) | گوشی واقعی |
| برندها | Samsung / Xiaomi (MIUI) / Google / Pixel-like / یک برند چینی دیگر |
| صفحه | ۵٫۵" کوچک + ۶٫۸" بزرگ + تبلت (اگر ممکن) |
| حالت | Dark، Light، فونت بزرگ، RTL، LTR |

> درس پروژه‌های قبلی شما: MIUI در رسم دایره با `Surface+shadow` مشکل داشت → همه دایره‌ها با `drawBehind { drawCircle }`؛ در تست ظاهری روی MIUI دقت شود.

---

## ۶. تست‌های امنیتی (چک‌لیست دستی)

| # | تست | ابزار |
|---|---|---|
| SEC1 | `grep -r "Log\." app/src` = صفر | rg |
| SEC2 | `grep -ri "password\|secret\|token" --glob "*.kt" -A0` → فقط نام متغیر، بدون literal | rg |
| SEC3 | `adb logcat` در جریان کامل (unlock، copy، sync، backup) → بدون رمز | adb |
| SEC4 | `adb shell dumpsys package` → هیچ exported ناخواسته | adb |
| SEC5 | FLAG_SECURE: اسکرین‌شات مسدود + Recents سیاه | دستی |
| SEC6 | clipboard: خالی شدن بعد از ۳۰ث | دستی |
| SEC7 | `adb backup` → هیچ داده‌ای (allowBackup=false) | adb |
| SEC8 | فایل DB: `strings vulta.db` → بدون عنوان/رمز | strings |
| SEC9 | فایل بکاپ: باز کردن با text editor → binary | — |
| SEC10 | MITM در جفت‌سازی → SAS متفاوت | تست دستی/اسکریپت |
| SEC11 | تلاش ۱۰ بار رمز → قفل موقت | دستی |
| SEC12 | اثر انگشت جدید → کلید باطل | دستی |
| SEC13 | release build: `strings libapp.so` برای کلید hardcode | — |
| SEC14 | ProGuard: no `-keep class **` گسترده | بررسی فایل |
| SEC15 | Autofill در دامنه اشتباه → پیشنهاد نمی‌شود | دستی |

---

## ۷. تست کارایی

| معیار | روش | هدف |
|---|---|---|
| باز شدن با MP | Macrobenchmark `StartupTimingMetric` | < ۳ث |
| باز شدن با بیومتریک | دستی/benchmark | < ۸۰۰ms |
| رمزگشایی ۵۰۰۰ آیتم | تست unit زمان‌دار | < ۴۰۰ms |
| اسکرول لیست | Macrobenchmark `FrameTimingMetric` | ≥ ۹۵٪ فریم < 16ms |
| جستجو (۵۰۰۰ آیتم) | unit | < ۱۵۰ms |
| حجم APK | `analyzeRelease` | < ۲۵MB |
| مصرف RAM قفل | `dumpsys meminfo` | < ۶۰MB |
| Sync ۱۰۰ آیتم | زمان‌دار | < ۶۰ث |

---

## ۸. سناریوهای End-to-End (Manual QA)

### E2E-1: کاربر جدید
```
نصب → Onboarding → ساخت رمز → ذخیره Recovery Key → بیومتریک →
ساخت آیتم Website → مشاهده رمز → کپی → بستن اپ → باز کردن → بیومتریک → آیتم سرجایش
```

### E2E-2: تعویض گوشی
```
گوشی A: بکاپ قابل انتقال (رمز اختصاصی) → انتقال فایل به B →
گوشی B: نصب → بازگردانی → رمز فایل → باز شدن با رمز اصلی A →
همه آیتم‌ها + TOTP + تگ‌ها سرجایشان
```

### E2E-3: Sync دو گوشی
```
A و B در یک Wi-Fi → A: نمایش QR → B: اسکن → SAS یکسان → تأیید →
انتقال ۱۲۴ آیتم → هر دو لیست کامل دارند
تغییر آیتم در A → sync → B تغییر را می‌بیند
```

### E2E-4: تعارض
```
هر دو آفلاین، یک آیتم را ویرایش کنند → sync →
بنر تعارض → مقایسه → انتخاب نسخه → نتیجه درست
```

### E2E-5: حذف و بازیابی
```
حذف آیتم → Trash → بازگردانی → سرجایش
حذف دائمی → sync → در دستگاه دیگر هم حذف
```

### E2E-6: Autofill
```
Chrome: accounts.google.com → پیشنهاد آیتم → باز کردن Vault → پر شدن → قفل مجدد
سایت دیگر → پیشنهاد آیتم Google نمایش داده نشود
```

### E2E-7: بدترین حالت
```
رمز اصلی فراموش → کلید بازیابی → رمز جدید → داده سالم
رمز + کلید گم → پیام صریح «غیرقابل بازیابی» بدون crash
```

---

## ۹. قالب گزارش باگ (داخلی)

```markdown
### باگ: [عنوان کوتاه]
- **نسخه:** 0.x.y (versionCode)
- **دستگاه:** برند مدل، Android xx
- **تم/زبان:**
- **مراحل بازتولید:** ۱… ۲… ۳…
- **نتیجه فعلی:**
- **نتیجه انتظاری:**
- **لاگ/اسکرین‌شات:** (بدون داده حساس)
- **تکرارپذیری:** همیشه / گاهی (۳ از ۵)
```

---

## ۱۰. ترتیب اجرای تست در هر فاز

1. `./gradlew test` (unit) — باید سبز
2. `./gradlew lint` — بدون خطای جدید
3. `./gradlew connectedAndroidTest` (اگر دستگاه وصل است)
4. تست دستی سناریوی همان فاز
5. ثبت نتیجه در گزارش فاز

> **قاعده:** تست قرمز را با حذف/تغییر assertion سبز نمی‌کنیم. اگر assertion غلط است، دلیلش نوشته می‌شود.

---

## ۱۱. آنچه تست نمی‌شود (و چرا)

| مورد | دلیل |
|---|---|
| Keystore روی emulator | رفتار واقعی ندارد؛ فقط دستگاه |
| Biometric واقعی | نیاز به اثر انگشت ثبت‌شده؛ mock + تست دستی |
| mDNS در emulator | multicast محدود؛ تست روی دستگاه واقعی با روتر واقعی |
| مقاومت در برابر root | ادعا نمی‌کنیم |
| حمله سخت‌افزاری | خارج از دامنه |

---

## ۱۲. چک‌لیست انتشار

- [ ] همه تست‌های unit سبز
- [ ] Lint بدون warning جدید در فایل‌های تغییر‌یافته
- [ ] E2E-1 تا E2E-7 روی حداقل ۲ دستگاه
- [ ] چک‌لیست SEC1–SEC15
- [ ] نسخه و versionCode به‌روز
- [ ] CHANGELOG نوشته شد
- [ ] README نیازی به تغییر ندارد (قاعده: تنها یک‌بار)
- [ ] APK امضاشده ساخته شد
- [ ] Release با tag مناسب
