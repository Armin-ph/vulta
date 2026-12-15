# Vulta — Software Architecture Document

| | |
|---|---|
| **نسخه سند** | 1.0 |
| **تاریخ** | 2026-12-12 |
| **وضعیت** | منتظر تأیید — مرحله ۲ |
| **مرتبط** | `01-PRD.md` · `03-Database-Schema.md` · `04-Security-Architecture.md` |

---

## ۱. اصول معماری

1. **امنیت یک لایه نیست، یک محور است.** مسیر داده از UI تا دیسک فقط از یک نقطه عبور می‌کند (`VaultCrypto`)، و هیچ‌جای دیگری کلید یا رمز خام نمی‌بیند.
2. **Offline-first واقعی.** هیچ ماژولی بدون شبکه هم‌کار می‌کند؛ شبکه فقط در `data/sync` و آپدیت اختیاری وجود دارد.
3. **قابل تست بودن رمزنگاری.** KDF، AEAD، TOTP و پروتکل sync پشت interfaceهای خالص (بدون Android) قرار می‌گیرند تا با JVM-test قابل آزمون باشند.
4. **بدون جادو.** بدون Hilt، بدون Reflection، بدون Annotation Processing سنگین به‌جز Room/KSP. DI دستی با `AppGraph` (همان الگوی پروژه‌های قبلی شما).
5. **پیچیدگی فقط جایی که ارزش امنیتی دارد.** مثلاً SQLCipher اضافه نمی‌شود؛ ولی AAD و nonce یکتا اضافه می‌شود چون اثر امنیتی مستقیم دارد.

---

## ۲. نمای کلان

```mermaid
flowchart TB
    subgraph UI["ui/ — Jetpack Compose"]
        SCR[Screens + Components]
        NAV[AppRoot / Routes]
        VM[ViewModels + UiState]
    end
    subgraph DOM["domain/ — منطق خالص"]
        AUD[SecurityAuditor]
        GEN[PasswordGenerator]
        TOTP[TotpEngine]
        STR[StrengthEstimator]
    end
    subgraph DATA["data/"]
        REPO[Repositories]
        CRYPTO[VaultCrypto<br/>AEAD + AAD]
        DB[(Room / SQLite)]
        PREFS[DataStore + KeyStore]
        SYNC[SyncEngine / Pairing]
        BKP[BackupManager]
    end
    subgraph CORE["core/"]
        SESS[VaultSession<br/>حالت قفل + کلید در RAM]
        KDF[Argon2id]
        KS[Android Keystore Gateway]
        UTIL[Utils / i18n / Domain]
    end
    subgraph SVC["service/"]
        AF[AutofillService]
        QR[QR Scanner]
    end

    SCR --> VM --> REPO
    VM --> DOM
    REPO --> CRYPTO --> SESS
    REPO --> DB
    SESS --> KDF
    SESS --> KS
    SESS --> PREFS
    REPO --> SYNC
    REPO --> BKP
    AF --> REPO
    QR --> SYNC
    SYNC --> SESS
```

**قاعده وابستگی:** `ui → domain → data → core`. هیچ‌گاه برعکس. `core` به `data` وابسته نیست.

---

## ۳. ساختار پکیج‌ها

```
com.vulta.app
├── VultaApplication.kt           ← ساخت AppGraph، ثبت Lifecycle
├── MainActivity.kt               ← تنها Activity اصلی (Compose host)
├── VaultUnlockActivity.kt        ← Activity شفاف برای بازگشت از Autofill
│
├── di/
│   └── AppGraph.kt               ← سرویس‌لوکیتور: db, repos, session, sync, backup
│
├── core/
│   ├── crypto/
│   │   ├── Argon2Kdf.kt          ← Argon2id → KEK (پارامترها + bench)
│   │   ├── VaultCrypto.kt        ← AES-256-GCM، wrap/unwrap کلید، seal/open آیتم
│   │   ├── KeyBlob.kt            ← ساختار سریال‌شده wraps (JSON)
│   │   ├── KeystoreGateway.kt    ← کلید دستگاه در AndroidKeyStore
│   │   ├── RecoveryKey.kt        ← تولید/فرمت/نرمال‌سازی Recovery Key
│   │   └── SecretBytes.kt        ← صفرکردن بافرها (wipe)
│   ├── session/
│   │   ├── VaultSession.kt       ← StateFlow<SessionState>، نگه‌داری DEK
│   │   ├── KeyManager.kt         ← unlock/create/change password/recovery
│   │   └── LockController.kt     ← تایمر، screen-off، background
│   ├── util/
│   │   ├── Logx.kt               ← لاگ امن (release = no-op)
│   │   ├── PersianText.kt        ← نرمال‌سازی، ارقام، RTL helpers
│   │   ├── DomainMatcher.kt      ← eTLD+1 با PSL (Guava)
│   │   ├── ClipboardSafe.kt      ← کپی حساس + پاک‌سازی
│   │   └── Time.kt
│   └── update/UpdateChecker.kt   ← اختیاری، دستی، بدون شناسه
│
├── data/
│   ├── db/
│   │   ├── VultaDatabase.kt
│   │   ├── entity/*.kt
│   │   ├── dao/*.kt
│   │   └── Converters.kt
│   ├── model/
│   │   ├── ItemType.kt           ← ۱۲ نوع + Custom
│   │   ├── payload/              ← payload هر نوع (kotlinx.serialization)
│   │   └── DomainModels.kt
│   ├── repo/
│   │   ├── VaultRepository.kt
│   │   ├── CategoryRepository.kt
│   │   ├── TagRepository.kt
│   │   ├── TotpRepository.kt
│   │   ├── ActivityRepository.kt
│   │   └── TrustedDeviceRepository.kt
│   ├── prefs/
│   │   ├── SettingsStore.kt      ← DataStore (تم، زبان، قفل، …)
│   │   └── KeyBlobStore.kt       ← ذخیرهٔ wraps در noBackupFilesDir
│   ├── backup/
│   │   ├── BackupContainer.kt    ← فرمت فایل .vulta
│   │   ├── BackupManager.kt
│   │   └── BackupWorker.kt       ← WorkManager
│   └── sync/
│       ├── Discovery.kt          ← NSD/mDNS
│       ├── Transport.kt          ← TCP + framing
│       ├── Handshake.kt          ← X25519 + PSK + SAS
│       ├── SessionChannel.kt     ← AEAD record layer
│       ├── SyncProtocol.kt       ← پیام‌ها و state machine
│       ├── SyncEngine.kt         ← اعمال تغییرات اتمیک
│       └── ConflictResolver.kt
│
├── domain/
│   ├── security/{SecurityAuditor, ScoreCalculator, WeakPasswordList}.kt
│   ├── generator/{PasswordGenerator, PassphraseGenerator, Wordlist}.kt
│   └── totp/TotpEngine.kt
│
├── ui/
│   ├── theme/{Color, Type, Shape, Theme, Tokens}.kt
│   ├── components/*.kt
│   ├── nav/{AppRoot, Routes}.kt
│   └── screens/<feature>/{*Screen.kt, *ViewModel.kt}
│
└── service/
    ├── autofill/{VultaAutofillService, AutofillModel, DatasetBuilder}.kt
    └── qr/{QrScannerScreen.kt, QrAnalyzer.kt}
```

---

## ۴. جریان داده‌های کلیدی

### ۴٫۱ ساخت Vault (Setup)

```mermaid
sequenceDiagram
    participant U as Setup UI
    participant K as KeyManager
    participant A as Argon2Kdf
    participant C as VaultCrypto
    participant S as KeyBlobStore
    U->>K: createVault(masterPassword)
    K->>K: DEK = random(32), recoveryKey = random(32)
    K->>A: deriveKEK(mp, salt, params)
    A-->>K: KEK (32B)
    K->>C: wrap(DEK, KEK, aad="vulta:v1:mp")
    C-->>K: mpWrap{nonce, ct, tag}
    K->>C: wrap(DEK, HKDF(recoveryKey), aad="vulta:v1:rk")
    C-->>K: rkWrap
    K->>S: persist(vaultId, kdfParams, mpWrap, rkWrap, verifier)
    K->>S: (اختیاری) deviceWrap با کلید AndroidKeyStore
    K-->>U: RecoveryKey (نمایش یک‌باره)
    K->>K: session.unlock(DEK)
```

### ۴٫۲ باز شدن قفل

```
Unlock UI → KeyManager.unlockWithPassword(mp)
              ├─ KeyBlobStore.read() → kdfParams, salt, mpWrap
              ├─ Argon2id(mp) → KEK
              ├─ VaultCrypto.unwrap(mpWrap, KEK) → DEK  ✅ GCM tag = تأیید رمز
              ├─ در صورت خطای tag → UnlockError.WrongPassword (+ شمارنده تلاش)
              └─ session.unlock(DEK) → StateFlow(Unlocked) → UI به Dashboard
```

هیچ «هش رمز» جداگانه‌ای ذخیره نمی‌شود؛ **تگ GCM همان تأییدکننده** است (جزئیات در `05-Key-Management.md`).

### ۴٫۳ خواندن لیست Vault

```
VaultRepository.observeItems()
  → DAO (SELECT id,type,categoryId,fav,updatedAt,payload,nonce FROM vault_item WHERE deletedAt IS NULL)
  → map { VaultCrypto.open(it.payload, DEK, aad=id) }   ← روی Dispatchers.Default
  → List<VaultItem> (decrypted, in-memory only)
  → ViewModel: filter/sort/search → UiState
```

*رمزگشایی **یک‌بار** به‌ازای هر تغییر انجام می‌شود، نه در هر فیلتر.* نتیجه در یک `StateFlow` کش می‌شود تا جستجو و فیلتر در RAM انجام شود (NFR-03).

### ۴٫۴ نوشتن آیتم

```
Editor → ViewModel.validate() → VaultRepository.save(item)
  → payloadJson = encode(type-specific payload)
  → (ct, nonce) = VaultCrypto.seal(payloadJson, DEK, aad=itemId)
  → db.withTransaction {
        upsert(vault_item ciphertext, version=version+1, updatedAt, lastWriterDeviceId)
        insert(change_log{seq, itemId, op=UPSERT, version})
        insert(activity_log{type=ITEM_UPDATED, itemId})   // بدون محتوای حساس
    }
```

---

## ۵. مدل نشست (Session)

```kotlin
sealed interface SessionState {
    data object Locked : SessionState
    data object Unlocking : SessionState
    data class Unlocked(val vaultId: String, val unlockedAt: Long) : SessionState
    data object Locking : SessionState
}
```

| ویژگی | تصمیم |
|---|---|
| نگه‌داری کلید | `SecretKeySpec` در RAM داخل `VaultSession` (singleton). در `lock()` با `Arrays.fill(keyBytes, 0)` صفر می‌شود. |
| طول عمر | تا قفل دستی/خودکار/مرگ پروسه. هیچ‌گاه در `SavedStateHandle` یا فایل ذخیره نمی‌شود. |
| دسترسی | فقط `VaultCrypto` به DEK دسترسی دارد (getter داخلی، `internal`). |
| چند پنجره | یک نشست مشترک؛ قفل در هر Activity نتیجه را به همه broadcast می‌کند (`StateFlow`). |
| مرگ پروسه | نشست Locked؛ بازیابی خودکار وجود ندارد (امنیت > راحتی). |
| Autofill | اگر قفل باشد → `Authentication` dataset → `VaultUnlockActivity` → بازگشت با `PendingIntent`؛ پس از پر کردن، قفل دوباره اعمال می‌شود. |

### LockPolicy

| رویداد | پیش‌فرض | قابل تنظیم |
|---|---|---|
| رفتن به پس‌زمینه | ۳۰ ثانیه بعد از `ON_STOP` | فوری / ۱۵ث / ۳۰ث / ۱د / ۵د / هرگز (فقط با هشدار) |
| خاموشی صفحه | فوری | — |
| تایم‌اوت بی‌کاری داخل اپ | ندارد (کاربر در حال کار است) | — |
| تلاش ناموفق بیومتریک ۳ بار | سقوط به MP | — |
| Panic Lock | فوری + پاک‌سازی کلیپ‌بورد | — |

پیاده‌سازی: `LockController` روی `ProcessLifecycleOwner` + `ACTION_SCREEN_OFF` + `ACTION_USER_PRESENT` گوش می‌دهد و تایمر با `Handler`/`coroutine delay` نگه می‌دارد. همه مقادیر در `SettingsStore`.

---

## ۶. لایه رمزنگاری (خلاصه معماری)

| عملیات | الگوریتم | جزئیات |
|---|---|---|
| KDF | **Argon2id** v1.3 | `m=64MiB, t=3, p=2` (پروفایل Balanced) — bench در ستاپ، کف `19MiB×2` |
| رمز آیتم | **AES-256-GCM** | nonce تصادفی ۱۲ بایت برای هر نوشتن، AAD = `itemId | typeCode | schemaVersion` |
| Wrap کلید | **AES-256-GCM** | AAD اختصاصی هر wrap (`vulta:v1:mp` / `:rk` / `:dev` / `:bkp`) |
| بیومتریک | Keystore AES-256-GCM | `setUserAuthenticationRequired(true)`، `setInvalidatedByBiometricEnrollment(true)` |
| هش passphrase واژه‌نامه / مقایسه رمز تکراری | SHA-256 + salt ثابت vault | فقط برای تشخیص تکرار، در RAM |
| TOTP | HMAC-SHA1/256/512 | RFC 6238، دوره ۳۰/۶۰ |
| Sync | X25519 + HKDF-SHA256 + AES-256-GCM | Tink برای X25519، جزئیات `06` |
| فایل بکاپ | Argon2id + AES-256-GCM | `07` |

کلیدها هرگز به‌صورت `String` نگه‌داری نمی‌شوند؛ فقط `ByteArray`/`SecretKeySpec`.

---

## ۷. لایه ذخیره‌سازی

| داده | محل | رمزنگاری |
|---|---|---|
| آیتم‌ها، دسته‌ها، تگ‌ها، TOTP، تاریخچه | Room (`vulta.db`) | payload با DEK؛ نام/متادیتا بدون رمز |
| wraps کلیدها (mp/rk/device/backup) | `noBackupFilesDir/keys.json` | خودشان رمزشده‌اند؛ فایل بدون رمز ولی بی‌ارزش بدون کلید |
| تنظیمات | DataStore (`settings.preferences_pb`) | بدون رمز (اطلاعات حساس ندارد) |
| پیوست‌ها | `filesDir/attachments/<uuid>.bin` | هر فایل جداگانه با DEK + nonce در DB |
| بکاپ خودکار | `filesDir/backups/*.vulta` | رمزشده |
| لاگ فعالیت | Room (`activity_log`) | بدون محتوای حساس |

`android:allowBackup="false"` و `dataExtractionRules` خالی → **هیچ داده‌ای به Google Backup نمی‌رود** (الزام «بدون ابر»).

---

## ۸. مدیریت خطا

```kotlin
sealed class VaultError : Throwable() {
    data object WrongPassword : VaultError()
    data class LockedOut(val retryAfterMs: Long) : VaultError()
    data object CorruptedVault : VaultError()
    data object KeyInvalidated : VaultError()       // بیومتریک باطل شده
    data class Storage(val cause: String) : VaultError()
    data class Sync(val code: SyncErrorCode) : VaultError()
    data class Backup(val code: BackupErrorCode) : VaultError()
}
```

قواعد:
- هیچ `message` خطا شامل رمز، کلید، محتوای آیتم یا URL کامل نباشد.
- خطای رمزنگاری همیشه به پیام کاربرپسند نگاشت می‌شود؛ GCM tag failure هرگز «داده خراب است» را لو نمی‌دهد (فقط «رمز اشتباه» — تا oracle نسازیم).
- خطاهای غیرمنتظره در release فقط به `Logx.e(code)` بدون payload.

---

## ۹. سیاست لاگ

| محیط | رفتار |
|---|---|
| Debug | `Logx` فعال؛ فقط رویداد (`unlock_success`, `sync_commit`) بدون هیچ مقدار کاربر |
| Release | `Logx` no-op کامل (کد با R8 حذف/کوتاه می‌شود) |
| ممنوع مطلق | لاگ کردن `password`, `secret`, `token`, `key`, `payload`, `url`, `username`, `email` |

چک‌لیست بازبینی: هر `Log.` خام در کد = خطای بازبینی. فقط `Logx`.

---

## ۱۰. رشته‌ها، زبان و RTL

- همه متن‌ها در `res/values/strings.xml` (fa) و `res/values-en/strings.xml` (en). **هیچ متن فارسی/انگلیسی داخل کد UI نیست.**
- زبان با `AppCompatDelegate.setApplicationLocales()` + `autoStoreLocales`؛ تغییر زبان بدون ری‌استارت Activity.
- شناسه‌های کلید: `snake_case` با پیشوند ماژول (`vault_`, `sync_`, `bkp_`, `sec_`).
- اعداد فارسی: `PersianText.localizeDigits()` فقط در نمایش؛ ذخیره همیشه ASCII. رمز عبور هرگز تغییر ارقام نمی‌دهد.
- `android:supportsRtl="true"`؛ در Compose از `LayoutDirection` و `start/end` استفاده شود، نه `left/right`.
- فونت: **Vazirmatn** برای فارسی، **Inter** برای انگلیسی (به‌صورت `FontFamily` با fallback).

---

## ۱۱. وابستگی‌ها و دلیل انتخاب

| کتابخانه | نسخه پیشنهادی | چرا | جایگزین و معایبش |
|---|---|---|---|
| Kotlin + KSP | 2.x | زبان پروژه | — |
| Compose BOM + Material3 | آخرین سازگار | UI مدرن، انیمیشن آسان | Views = کد بیشتر، انیمیشن سخت‌تر |
| Room | 2.7.x | تراکنش، Flow، migration | SQLDelight = تنظیمات بیشتر، اکوسیستم کمتر |
| DataStore | 1.1.x | تنظیمات بدون بلاکینگ | SharedPreferences = قدیمی و ناامن‌تر |
| `com.lambdapioneer.argon2kt` | 1.6.0 | Argon2id واقعی (JNI reference impl) | پیاده‌سازی Kotlin = کند و خطرناک؛ PBKDF2 = ضعیف‌تر در برابر GPU |
| `com.google.crypto.tink:tink-android` | 1.15+ | X25519، HKDF، AEAD استاندارد و audited | پیاده‌سازی دستی X25519 = ریسک بالا |
| `androidx.biometric` | 1.1+ | BiometricPrompt + CryptoObject | — |
| `androidx.camera` + `com.google.zxing:core` | 1.4.x / 3.5.x | اسکن QR سبک و آفلاین | ML Kit = +۲٫۵MB و وابستگی GMS |
| `kotlinx.serialization` | 1.7+ | payload JSON | Gson = reflection، کندتر |
| `androidx.work` | 2.10 | بکاپ خودکار | AlarmManager = Doze را نمی‌فهمد |
| `com.google.guava:guava` | 33.x-android | PSL برای تشخیص دامنه (Phishing) | نگه‌داشتن PSL دستی = به‌روزرسانی دردناک |
| `androidx.biometric` + `androidx.security`? | — | **نه**؛ `EncryptedSharedPreferences` استفاده نمی‌شود | خودمان wrap می‌کنیم تا کنترل کامل داشته باشیم |

> نسخه‌ها هنگام شروع پیاده‌سازی با آخرین نسخه سازگار جایگزین شوند (این سند قصد pin کردن ندارد).

### چرا Tink و نه پیاده‌سازی دستی؟
X25519 در Android فقط از API 33 به `KeyAgreement` اضافه شده؛ minSdk 26 است. Tink پلتفرم‌مستقل، constant-time و audited است. Noise دستی ننوشتیم (توضیح در `06`).

### چرا ML Kit نه؟
QR Code با ZXing core روی `ImageAnalysis` در ~۱۲۰ خط انجام می‌شود، حجم اضافه ندارد، و هیچ Play Services لازم نیست (مهم برای کاربران بدون GMS).

---

## ۱۲. ساختار Build

```
Vulta/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle/libs.versions.toml        ← version catalog
├── gradle.properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/{java,res,AndroidManifest.xml}
```

| تنظیم | مقدار | دلیل |
|---|---|---|
| `minSdk` | 26 | Autofill + BiometricPrompt + Keystore قابل اتکا |
| `targetSdk` | 35 | الزامات فروشگاه |
| `compileSdk` | 35 | — |
| `buildTypes.release` | `isMinifyEnabled=true`, `isShrinkResources=true` | کاهش سطح حمله و حجم |
| `ndk.abiFilters` | `arm64-v8a`, `armeabi-v7a`, `x86_64` | Argon2 native lib |
| `packaging` | `jniLibs.useLegacyPackaging=false` | حجم کمتر |
| امضا | `keystore.properties` (gitignore) | مانند Contax |
| `android:allowBackup` | `false` | بدون ابر |
| `android:debuggable` | فقط debug | — |

> **قانون:** من (AutoClaw) Gradle اجرا نمی‌کنم. کد را می‌نویسم، خودتان build/test می‌کنید.

---

## ۱۳. عملکرد

| ریسک عملکردی | راهکار |
|---|---|
| Argon2id کند | bench یک‌بار در ستاپ و کش پارامتر؛ نمایش پیشرفت با درصد |
| رمزگشایی ۵۰۰۰ آیتم در باز شدن | رمزگشایی موازی روی `Dispatchers.Default` با `chunked(64)` و `awaitAll`؛ هدف < ۴۰۰ms |
| جستجو | ایندکس در RAM با `lowercase` نرمال‌شده؛ debounce 80ms؛ بدون query به DB |
| اسکرول لیست | `LazyColumn` + `key=item.id` + `contentType=item.type`؛ آواتارها بدون تصویر شبکه |
| TOTP | محاسبه در `derivedStateOf` با tick یک‌ثانیه‌ای مشترک (`SharedTicker`) نه یک Timer برای هر ردیف |
| Sync حجم بالا | streaming chunk 256KB + gzip + progress |

---

## ۱۴. قابلیت گسترش

- **نوع آیتم جدید:** افزودن `ItemType` + `@Serializable` payload + فرم در `ui/screens/editor/forms/`. هیچ تغییری در DB لازم نیست (payload JSON).
- **فیلد جدید در آیتم:** در payload schema با `ignoreUnknownKeys = true` و نسخه‌بندی payload؛ سازگاری عقب‌رو حفظ می‌شود.
- **روش انتقال جدید (مثلاً Wi-Fi Direct):** پیاده‌سازی `Transport` interface و ثبت در `SyncProtocol`. بقیه پروتکل تغییر نمی‌کند.
- **نسخه ۲ سرور (اگر روزی):** فقط `SyncTransport` عوض می‌شود؛ کلیدها همچنان هرگز به سرور نمی‌روند.

---

## ۱۵. مسیرهای آینده که معماری باید تحمل کند

| قابلیت | نیاز معماری امروز |
|---|---|
| Passkey Provider | `CredentialProviderService` + همان `VaultRepository`. payload جدید. ✅ آماده |
| Decoy Vault | دو `vaultId` مستقل با دو `KeyBlobStore`؛ `AppGraph` باید `activeVaultId` داشته باشد → **در طراحی دیده شده** |
| چند Vault | همان `vaultId` به‌عنوان پارتیشن‌کننده در جدول‌ها → ستون `vaultId` از ابتدا وجود دارد |
| Sync سرور (E2EE) | پروتکل پیام‌محور جدا از transport → `SyncTransport` قابل تعویض |
