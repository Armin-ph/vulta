<div align="center">

<img src="assets/branding/icon-512.png" width="128" alt="Vulta icon"/>

# Vulta

**Secure Digital Vault** — your data. your control.

A local-first, offline-first password manager and digital vault for Android.
No cloud. No account. No telemetry. Everything stays on your device, encrypted.

</div>

---

## Why Vulta

Most password managers ask you to trust their servers. Vulta doesn't have any.

- **No cloud, ever.** There is no backend, no sync server, no account to create.
- **Encrypted at rest, per item.** Every vault entry is sealed with AES-256-GCM before it touches the database.
- **Your master password is never stored.** Keys are derived with Argon2id; the vault key is wrapped, not hashed.
- **Device-to-device transfer over your own Wi-Fi.** Move a vault to a new phone with a QR code — works with no internet at all.
- **Bilingual by design.** Full Persian (RTL) and English interfaces, matching Android's locale.

---

## Features

### Vault
- 12 item types: website, email, social, banking, server, SSH/FTP/VPS, Wi-Fi, software license, API key, secure note, identity, and fully custom items.
- Multiple separate accounts per website.
- Per-type fields: recovery email, card and IBAN details, host/port/private key, license keys, TOTP secrets, and so on.
- Custom fields (text or hidden), tags, categories, favorites, attachments.
- Instant local search with Persian text normalization (Arabic yeh/kaf, Persian digits, half-space).
- Trash with 30-day recovery, activity history, and per-item revision history.

### Security
- Master password + **Argon2id** (memory-hard KDF, benchmarked per device).
- **AES-256-GCM** for every payload, with AAD binding each ciphertext to its item.
- **Recovery Key** independent from the master password — printed once, checked by re-entry.
- **Biometric unlock** through an auth-bound Android Keystore key; the app key is only unwrapped after authentication.
- Auto-lock on timeout, screen-off, and background.
- Clipboard auto-clear, sensitive-clip marking, screenshot blocking, and no sensitive content in the recents thumbnail.
- Rate-limited unlock attempts and an optional wipe-after-failures policy.
- Panic lock from anywhere.

### Password tools
- Generator from 8 to 128 characters, with guaranteed character classes and ambiguous-character filtering.
- Passphrase mode with a local wordlist.
- Entropy-based strength estimation, not length-based.

### Authenticator
- TOTP (RFC 6238) with SHA-1/256/512, 6 or 8 digits, 30 or 60 second periods.
- Add accounts by QR scan or manual Base32 secret.
- Secrets stored encrypted; codes can be copied with one tap.
- Optional link between a TOTP account and a vault item.

### Security Center
- Weak, reused, old, duplicate, and 2FA-less accounts — all analyzed **locally**.
- A 0–100 security score with a transparent weighting.
- Actionable suggestions that jump straight to the item that needs fixing.

### Device-to-device
- **Transfer:** copy a complete vault to a new phone with a QR pairing flow.
- **Sync:** incremental, two-way sync between trusted devices on the same network.
- End-to-end encrypted channel: X25519 key agreement, a one-time pairing secret, and a 6-digit confirmation code shown on both screens.
- Change log with tombstones and explicit conflict resolution — nothing is overwritten silently.
- Trusted device list with last-sync time and revocation.
- Works entirely offline over LAN, including manual IP entry when mDNS is blocked.

### Local backup
- Encrypted `.vulta` files, either bound to your vault key (fast, automatic) or protected by a separate password (portable to any device).
- Manual and scheduled automatic backups, with a kept-versions policy.
- Restore is transactional: an interrupted restore changes nothing.
- Integrity verification before every restore.

### Autofill
- Native Android Autofill service for apps and browsers.
- Domain matching (public suffix aware) so credentials are never offered on a look-alike site.
- If the vault is locked, autofill prompts for unlock and returns you to the field.

---

## Design direction

<div align="center">
<img src="assets/branding/design-reference.jpg" width="720" alt="Vulta design reference"/>
</div>

Dark navy surfaces, blue-to-violet gradients, one accent color per module, and generous spacing. The full specification — colors, typography, components, and every screen — lives in [`docs/08-UIUX-Design-Spec.md`](docs/08-UIUX-Design-Spec.md).

---

## How it is built

```
Master Password ──Argon2id──► KEK ──AES-GCM unwrap──► Vault Key ──AES-GCM──► item payloads
Recovery Key ────HKDF────────► key ──AES-GCM unwrap──► Vault Key
Keystore key ────────────────► key ──AES-GCM unwrap──► Vault Key
```

- The vault key is random and never derived from a password, so changing the master password only re-wraps one small blob — no data is re-encrypted.
- The master password, the recovery key, and the device keystore are three independent paths to the same vault key; losing all three means the data is genuinely unrecoverable, and the app says so instead of pretending otherwise.
- Everything is documented before it is coded: see [`docs/`](docs).

| Layer | Choice |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Material 3 |
| Architecture | MVVM, Clean-ish layering, manual DI |
| Storage | Room (SQLite), DataStore |
| Crypto | Argon2id (`argon2kt`), AES-256-GCM, Tink (X25519) |
| Auth | BiometricPrompt + Android Keystore |
| QR | CameraX + ZXing |
| Transfer | NSD/mDNS + TCP with an AEAD record layer |
| Background | WorkManager |

---

## Documentation

| Document | Contents |
|---|---|
| [`01-PRD`](docs/01-PRD.md) | Scope, functional and non-functional requirements, risks |
| [`02-Architecture`](docs/02-Software-Architecture.md) | Modules, data flow, dependencies, build setup |
| [`03-Database`](docs/03-Database-Schema.md) | Schema, indexes, per-type payload definitions |
| [`04-Security`](docs/04-Security-Architecture.md) | Threat model, controls, OWASP MASVS mapping |
| [`05-Key Management`](docs/05-Key-Management.md) | Key hierarchy, blobs, rotation, recovery flows |
| [`06-Sync Protocol`](docs/06-Device-Sync-Protocol.md) | Pairing, wire format, conflict rules |
| [`07-Backup`](docs/07-Local-Backup.md) | `.vulta` file format, restore guarantees |
| [`08-UI/UX`](docs/08-UIUX-Design-Spec.md) | Design system and screen specifications |
| [`09-Roadmap`](docs/09-Development-Roadmap.md) | Phases, milestones, definition of done |
| [`10-Testing`](docs/10-Testing-Strategy.md) | Test matrix, security checklist, release gate |

---

## Build from source

Requirements: Android Studio (Ladybug or newer), JDK 21, Android SDK 35.

```bash
git clone https://github.com/Armin-ph/vulta.git
cd vulta
./gradlew :app:assembleDebug
```

Release builds require a `keystore.properties` file that is **not** part of this repository:

```properties
storeFile=../vulta-release.jks
storePassword=…
keyAlias=vulta
keyPassword=…
```

---

## Roadmap

| Version | Focus |
|---|---|
| 1.0 | Vault, crypto, authenticator, security center, backup, transfer between devices |
| 1.1 | Incremental sync, secure attachments, importers, conflict UI |
| 1.2 | Duress / decoy vault |
| 2.0 | Passkey support (Credential Provider) |

---

## Privacy

- No analytics, no crash reporting, no advertising, no device identifiers.
- The only network operations are local-network transfers you start yourself, and an optional update check that is **off by default**.
- `android:allowBackup` is disabled, so Android never uploads the vault to a cloud backup.

## Security disclosure

Vulta is a security product, and honest reporting matters. If you find a vulnerability, please open a private security advisory on this repository rather than a public issue. Please include reproduction steps and the affected version. There is no bug bounty, but every report is read and credited if you want to be.

## What Vulta does not protect against

Rooted devices, malicious keyboards or accessibility services, someone photographing the screen, or an attacker who has both your master password and your unlocked device. No Android app can defend against those, and Vulta does not claim to.

---

<div dir="rtl">

## فارسی

**Vulta** یک گاوصندوق دیجیتال برای اندروید است: رمزهای عبور، اطلاعات حساب‌ها، کلیدهای دسترسی، کدهای دومرحله‌ای و یادداشت‌های حساس را در یک جای امن و رمزنگاری‌شده نگه می‌دارد.

**بدون ابر، بدون حساب، بدون اینترنت.** هیچ سروری وجود ندارد؛ هیچ داده‌ای از گوشی شما خارج نمی‌شود.

### امکانات

- **گاوصندوق:** ۱۲ نوع آیتم (وب‌سایت، ایمیل، شبکه اجتماعی، بانک، سرور، SSH/FTP، وای‌فای، لایسنس نرم‌افزار، کلید API، یادداشت امن، اطلاعات هویتی و آیتم سفارشی)، چند حساب برای یک سایت، فیلد سفارشی، تگ، دسته‌بندی، علاقه‌مندی و پیوست.
- **جستجوی فوری فارسی** با نرمال‌سازی «ی/ک» عربی و ارقام.
- **سطل بازیافت** با بازگردانی تا ۳۰ روز و تاریخچه فعالیت.
- **امنیت:** رمز اصلی با Argon2id، رمزنگاری AES-256-GCM، کلید بازیابی مستقل، باز شدن با اثر انگشت/چهره، قفل خودکار، پاک‌سازی کلیپ‌بورد، جلوگیری از اسکرین‌شات، قفل اضطراری.
- **ابزار رمز:** تولید رمز ۸ تا ۱۲۸ کاراکتری، جمله عبور، نمایش قدرت واقعی رمز.
- **Authenticator داخلی:** کدهای TOTP با اسکن QR یا ورود دستی، همراه با تایمر.
- **مرکز امنیت:** شناسایی رمزهای ضعیف، تکراری، قدیمی و حساب‌های بدون ۲FA — کاملاً روی گوشی.
- **انتقال بین گوشی‌ها:** با QR، روی وای‌فای مشترک و بدون اینترنت.
- **همگام‌سازی مستقیم:** بین دستگاه‌های مورد اعتماد، رمزنگاری‌شده سرتاسری، با حل تعارض شفاف.
- **بکاپ محلی:** فایل رمزگذاری‌شده `.vulta`، بکاپ خودکار، بازگردانی امن.
- **پر کردن خودکار:** در مرورگر و اپ‌های سازگار، با بررسی دامنه برای جلوگیری از فیشینگ.

### نصب

```bash
git clone https://github.com/Armin-ph/vulta.git
cd vulta
./gradlew :app:assembleDebug
```

### مستندات

طراحی کامل محصول، معماری، رمزنگاری و پروتکل انتقال در پوشه [`docs`](docs) آمده است.

### آنچه Vulta محافظت نمی‌کند

گوشی root‌شده، کیبورد یا سرویس دسترس‌پذیری مخرب، عکس گرفتن از صفحه با دوربین، یا کسی که هم رمز اصلی و هم گوشی باز را دارد. هیچ اپ اندرویدی در برابر این‌ها محافظت نمی‌کند و Vulta هم ادعایش را ندارد.

</div>

---

<div align="center">

© 2026 Armin. All rights reserved.

</div>
