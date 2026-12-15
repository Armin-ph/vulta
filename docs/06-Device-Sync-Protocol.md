# Vulta — Device Sync & Pairing Protocol

| | |
|---|---|
| **نسخه پروتکل** | `VULTA-SYNC/1` |
| **نسخه سند** | 1.0 |
| **تاریخ** | 2026-12-12 |
| **دامنه** | انتقال (Transfer) و همگام‌سازی (Sync) مستقیم بین دو دستگاه در شبکه محلی |
| **اصول** | بدون سرور · بدون ابر · E2E · تأیید متقابل · قطع امن |

---

## ۱. اهداف و غیراهداف

### اهداف
- انتقال/همگام‌سازی کامل vault بین دو دستگاه **بدون اینترنت**.
- رمز اصلی و DEK **هرگز به‌صورت آشکار** منتقل نشود.
- MITM در شبکه محلی ممکن نباشد (حتی با QR دزدیده‌شده).
- قطع اتصال هرگز دیتابیس را خراب نکند (اتمیک).
- هیچ داده حساسی در لاگ نرود.

### غیراهداف (در ۱٫۰)
- sync سه‌دستگاهی هم‌زمان (پشتیبانی می‌شود ولی سریالی).
- sync از راه دور (WAN) — نیاز به سرور یا سوراخ‌کردن NAT دارد.
- همگام‌سازی real-time در پس‌زمینه (sync فقط با اقدام کاربر).

---

## ۲. لایه‌ها

```
┌──────────────────────────────────────────────┐
│ 5. Application   SyncProtocol (پیام‌ها، تعارض) │
├──────────────────────────────────────────────┤
│ 4. Channel       SessionChannel (AEAD framing)│
├──────────────────────────────────────────────┤
│ 3. Handshake     X25519 + PSK + SAS           │
├──────────────────────────────────────────────┤
│ 2. Transport     TCP + length-prefixed frames │
├──────────────────────────────────────────────┤
│ 1. Discovery     NSD/mDNS (+ ورود دستی IP)     │
└──────────────────────────────────────────────┘
```

---

## ۳. کشف دستگاه (Discovery)

| مورد | مقدار |
|---|---|
| Service type | `_vulta._tcp.` |
| نام سرویس | `Vulta-<shortId>` |
| پورت | رندوم در بازه ۴۹۱۵۲–۵۰۱۵۲ (`ServerSocket(0)` و خواندن پورت واقعی) |
| TXT | `v=1`, `id=<deviceId کوتاه>`, `mode=pair|sync` |
| طول عمر advertise | فقط وقتی صفحه Sync باز است؛ در `onStop` → `unregisterService` |

قواعد:
- هرگز در شبکه عمومی/خارج از LAN advertise نمی‌شود (در ۱٫۰ sync فقط روی Wi-Fi است؛ اپ بررسی می‌کند `NetworkCapabilities` شامل `TRANSPORT_WIFI` یا `TRANSPORT_ETHERNET` باشد).
- اگر mDNS در شبکه کار نکند (بعضی روترها multicast را بلاک می‌کنند): ورود دستی `IP:PORT` که روی صفحه QR هم چاپ می‌شود (فقط IP محلی).
- **هیچ داده‌ای در TXT record نیست** بجز شناسه تصادفی و نام دستگاه (نام قابل تغییر در Settings).

---

## ۴. جفت‌سازی (Pairing)

دو روش، هر دو با یک state machine.

### ۴٫۱ روش QR

#### محتوای QR (دستگاه A = میزبان)

```
vulta://pair?p=<base64url(JSON)>
```
JSON (حدود ۲۲۰–۲۸۰ بایت):
```json
{
  "v": 1,
  "id": "d7f3a1c2-…",          // DeviceId پایدار A
  "n": "Pixel 8",               // نام نمایشی
  "pk": "<base64 32B>",         // کلید عمومی identity A (X25519)
  "t": "<base64 32B>",          // pairing token یک‌بارمصرف
  "ip": "192.168.1.24",         // اختیاری (اگر mDNS بلاک باشد)
  "port": 49731,
  "exp": 1765001234000          // انقضا: now + 120s
}
```

- `t` با `SecureRandom` تولید می‌شود و **فقط در این QR** وجود دارد.
- QR با کتابخانه ZXing تولید می‌شود (`QRCodeWriter`, EC level M). اندازه نمایش ≥ ۲۴۰dp.
- روشنایی صفحه هنگام نمایش QR به حداکثر می‌رسد (تجربه بهتر اسکن).

#### توالی

```mermaid
sequenceDiagram
    participant A as Device A (host)
    participant B as Device B (scanner)
    Note over A: نمایش QR (t, pkA, port)
    B->>B: اسکن QR → (t, pkA, ip:port)
    B->>B: ephB = X25519.generate()
    B->>A: HELLO{v, idB, nB, ephB_pub, nonceB}
    A->>A: ephA = X25519.generate()
    A->>B: HELLO_ACK{v, idA, nA, ephA_pub, nonceA}
    Note over A,B: dh = X25519(eph_priv, peer_eph_pub)<br/>prk = HKDF-Extract(dh, salt=SHA256(nonceA‖nonceB))<br/>kAB/kBA/sasKey از HKDF-Expand
    A->>B: CONFIRM_A = HMAC(kAB, transcript)
    B->>B: verify CONFIRM_A
    B->>A: CONFIRM_B = HMAC(kBA, transcript)
    Note over A,B: هر دو SAS = 6 رقم از sasKey → نمایش
    Note over A,B: کاربر در هر دو دستگاه تأیید می‌کند
    A->>B: LINK{linkSecret, vaultId, nameA, pkA}   (در کانال AEAD)
    B->>A: READY
    Note over A,B: هر دو TrustedDevice را ذخیره می‌کنند → بستن اتصال
```

#### نکته درباره SAS و MITM

مهاجم MITM باید دو تونل جدا بسازد؛ `dh` هر طرف متفاوت می‌شود ⇒ `SAS` در دو دستگاه **متفاوت** نمایش داده می‌شود ⇒ کاربر رد می‌کند. احتمال تصادفی هم‌خوانی ۱۰⁻⁶ است. SAS باید **عددی و بزرگ** نمایش داده شود (نه ۶ حرف).

### ۴٫۲ روش کد (بدون دوربین)

```
A: «اتصال با کد» → تولید کد ۸ کاراکتری از الفبای Crockford Base32
   مثال: K7QX-4M2P   (۴۰ بیت آنتروپی)
   کد ۱۲۰ ثانیه معتبر و یک‌بارمصرف است.
B: «ورود کد» → کد را وارد می‌کند
```
- کد به‌عنوان `pairingToken` استفاده می‌شود: `t = HKDF-SHA256(code, "vulta-pair-code-v1", 32)` (چون کد کوتاه است، ECDH الزامی است و SAS اجباری).
- پس از ۵ تلاش ناموفق، کد باطل می‌شود (نرخ‌محدودسازی روی A).
- A هنگام نمایش کد، IP و پورت را هم نشان می‌دهد (برای شبکه‌هایی که mDNS ندارند).

### ۴٫۳ انقضا و ابطال

| رویداد | نتیجه |
|---|---|
| `exp` گذشت | A اتصال را با خطای `E_EXPIRED` رد می‌کند |
| `CONFIRM` نامعتبر (۳ بار) | بستن + ابطال token |
| تأیید SAS رد شد | بستن + ابطال token + پاک‌سازی کلیدها |
| بستن صفحه QR | ابطال فوری |
| جفت‌سازی موفق | token مصرف می‌شود و از حافظه پاک می‌شود |

---

## ۵. لایه رمزنگاری کانال

### ۵٫۱ مشتق‌سازی کلید

```
dh        = X25519(own_eph_priv, peer_eph_pub)                 // 32B — Tink subtle.X25519
salt      = SHA-256(nonceA ‖ nonceB ‖ 0x01)                    // 32B
prk       = HKDF-Extract(salt, ikm = dh)                        // RFC 5869
kA2B      = HKDF-Expand(prk, "vulta/1 c2s", 32)
kB2A      = HKDF-Expand(prk, "vulta/1 s2c", 32)
kSas      = HKDF-Expand(prk, "vulta/1 sas", 8)
kConfirmA = HKDF-Expand(prk, "vulta/1 confirm-a", 32)
kConfirmB = HKDF-Expand(prk, "vulta/1 confirm-b", 32)
```

> **چرا دو کلید جهت‌دار؟** جلوگیری از بازتاب (reflection) و سادگی شمارنده nonce.

### ۵٫۲ تأیید هویت

- `CONFIRM_A = HMAC-SHA256(kConfirmA, transcriptHash)`، `transcriptHash = SHA-256(HELLO ‖ HELLO_ACK)`.
- اگر `t` (PSK) اشتباه باشد، `dh` هنوز درست است ولی `kConfirm` متفاوت ⇒ تأیید شکست می‌خورد. **پس PSK با DH ترکیب نمی‌شود؟** بله می‌شود:

```
prk = HKDF-Extract(salt, ikm = dh ‖ t)      // ترکیب PSK و DH — مثل Noise-PSK
```
این کار امنیت را در برابر مهاجمی که QR را دیده ولی DH را نشکسته **و** در برابر ضعف DH حفظ می‌کند. برای کد ۴۰ بیتی، PSK ضعیف است ولی DH قوی؛ برای QR، PSK قوی است. RFC 5869 اجازه می‌دهد `ikm` ترکیبی باشد.

### ۵٫۳ Record Layer

```
+--------+--------+-------------+------------------+
| len:4B | nonce:12B| ciphertext+N tag (len bytes) |
+--------+--------+-------------+------------------+
```
| فیلد | اندازه | توضیح |
|---|---|---|
| `len` | ۴ بایت big-endian | طول `ciphertext‖tag`؛ حداکثر ۱٬۰۴۸٬۵۷۶ |
| `nonce` | ۱۲ بایت | `4B sessionSalt ‖ 8B counter` (counter از ۰، هر جهت جدا) |
| payload | متغیر | AES-256-GCM(plaintext) با AAD = `len` |

- شمارنده هر جهت یکنواخت افزایش می‌یابد؛ **nonce تکراری = بستن فوری اتصال**.
- پیام‌های بزرگ به فریم‌های ≤ ۶۴KB شکسته می‌شوند (`CHUNK`).
- پس از ۲^۳۱ فریم (عملاً ممکن نیست) بستن اتصال.
- هیچ padding لازم نیست (طول پیام‌های Vault حساسیت بالایی ندارد؛ ولی برای مخفی‌کردن اندازه تعداد آیتم، batchها اندازه ثابت chunk دارند).

### ۵٫۴ پایان جلسه

- `CLOSE{reason}` → هر دو `Socket.close()` و صفر کردن کلیدهای نشست.
- سرور پس از ۳۰ ثانیه بی‌فعالیتی خودش را می‌بندد (`SO_TIMEOUT`).

---

## ۶. پیام‌ها (Application Layer)

همه پیام‌ها JSON (kotlinx.serialization) با فیلد `t` نوع و `sid` شناسه جلسه.

| نوع | جهت | بدنه |
|---|---|---|
| `HELLO` | B→A | `{v, deviceId, name, ephPub, nonce, mode}` |
| `HELLO_ACK` | A→B | `{v, deviceId, name, ephPub, nonce}` |
| `CONFIRM` | هر دو | `{role: "A"|"B", mac}` |
| `READY` | A→B | `{}` |
| `LINK` | A→B | `{linkSecret, vaultId, peerName, peerPk}` |
| `SYNC_REQ` | A→B | `{cursor, fullTransfer}` |
| `MANIFEST` | B→A | `{vaultId, items, totps, categories, tags, createdAt}` |
| `CHANGES` | B→A | `{fromSeq, toSeq, entries:[{itemId, op, version, deviceId, ts, digest}]}` |
| `ITEM` | B→A | `{itemId, type, payloadCt, nonce, version, updatedAt, createdAt, lastWriter, deletedAt, tags[], categoryId, favorite}` |
| `TOTP` | B→A | `{id, issuerCt, nameCt, secretCt, nonce, digits, period, algorithm, itemId}` |
| `META` | B→A | دسته‌ها و تگ‌ها (همان‌طور که برای هر دو دستگاه یکسان‌اند) |
| `COMMIT` | B→A | `{count, sha256(plaintexts ‖ salt)}` |
| `ACK` | A→B | `{applied, newCursor, conflicts}` |
| `CONFLICTS` | A→B | `{list:[{itemId, localVersion, remoteVersion}]}` |
| `ERROR` | هر دو | `{code, msg}` — `msg` هرگز داده ندارد |
| `CLOSE` | هر دو | `{reason}` |

### کدهای خطا
`E_VERSION` · `E_EXPIRED` · `E_AUTH` · `E_BAD_FRAME` · `E_TOO_LARGE` · `E_STORAGE` · `E_LOCKED` (vault قفل است) · `E_CONFLICT_BLOCK` · `E_ABORTED`

---

## ۷. الگوریتم انتقال کامل (Transfer — نسخه ۱٫۰)

```
A (گیرنده) ← B (فرستنده)      // در QR، A میزبان است؛ در Transfer، گیرنده initiate می‌کند
1. جفت‌سازی انجام شده (linkSecret مشترک)
2. A: SYNC_REQ{cursor: -1, fullTransfer: true}
3. B: MANIFEST{counts} → A نمایش پیش‌نمایش: «۱۲۴ آیتم، ۳۸ TOTP، بکاپ قبل از ادامه؟»
4. B: META → A upsert دسته/تگ
5. B: ITEM×N (chunk 128) → A در حافظه بافر (نه DB)
6. B: TOTP×N
7. B: COMMIT{count, sha256}
8. A: بازبینی کل بافر:
      - sha256 مطابق؟ (اگر نه → E_BAD_FRAME، هیچ چیز اعمال نمی‌شود)
      - هر item قابل رمزگشایی با DEK خود؟ (اگر نه → رد آیتم، گزارش)
9. A: db.withTransaction { upsert همه + change_log + sync_state }
10. A: ACK{applied, newCursor}  → B نمایش «انجام شد»
11. CLOSE
```

**Transactional:** تا مرحله ۸ هیچ چیز در DB نوشته نمی‌شود. اگر اتصال قطع شود، فقط حافظه از بین می‌رود.

**محدودیت حافظه:** برای ۵۰۰۰ آیتم × ~۱KB ≈ ۵MB — قابل قبول. برای مقادیر بزرگ‌تر (`fullTransfer` با پیوست‌ها)، در ۱٫۱ به «staging file رمزشده» تغییر می‌کند.

---

## ۸. الگوریتم Sync افزایشی

### ۸٫۱ مدل داده
- هر دستگاه `change_log(seq)` محلی دارد (AUTOINCREMENT).
- `sync_state(peer).last_remote_seq` = آخرین seq همتا که اعمال شده.
- `sync_state(peer).last_local_seq` = آخرین seq محلی که به همتا داده شده.

### ۸٫۲ جریان

```
A → B: SYNC_REQ{cursor = state.last_remote_seq}
B: entries = change_log WHERE seq > cursor ORDER BY seq LIMIT 500
B → A: CHANGES{fromSeq, toSeq, entries}
B → A: ITEM … برای هر entry (نسخه فعلی)
B → A: COMMIT{digest}
A: validate + db.withTransaction {
      برای هر entry:
        local = item(id)
        اگر local == null یا local.version < entry.version → اعمال
        اگر local.version == entry.version و digest یکسان → no-op
        اگر local.version >= entry.version و digest متفاوت:
            اگر local.lastWriter == me و entry.deviceId != me → تعارض
              → sync_conflict insert (نسخه راه دور ذخیره)، local دست‌نخورده
        اگر entry.op == DELETE و local.version <= entry.version → حذف نرم محلی
      sync_state.last_remote_seq = toSeq
   }
A → B: ACK{applied, newCursor, conflicts}
// سپس نقش‌ها برعکس در همان اتصال (half-duplex، دو فاز)
B: درخواست تغییرات A از cursor خودش → اعمال → ACK
A → B: CONFLICTS{...}  (اگر تعارض ماند)
CLOSE
```

### ۸٫۳ قواعد حل تعارض (ماتریس)

| نسخه محلی | نسخه راه دور | محتوا | عمل |
|---|---|---|---|
| — | n | هر | درج |
| m < n | n | هر | جایگزینی (نسخه بالاتر برنده) |
| m == n | n | digest یکسان | هیچ (idempotent) |
| m == n | n | digest متفاوت | **تعارض** → `sync_conflict` |
| m > n | n | هر | نگه‌داشتن محلی + **تعارض** (نسخه دور بایگانی) |
| حذف‌شده (tombstone) | ویرایش | — | تعارض: «آیتم حذف شده ولی در دستگاه دیگر ویرایش شده» → کاربر انتخاب |
| ویرایش | حذف | — | تعارض با پیام «حذف شد در دستگاه دیگر» |
| هر دو حذف | — | — | حذف نهایی (purge) |

**هیچ‌گاه بازنویسی بی‌اطلاع:** اگر تعارض باشد، آیتم محلی دست‌نخورده می‌ماند و بنر «۲ مورد نیاز به بررسی دارد» در Vault ظاهر می‌شود.

### ۸٫۴ حل تعارض در UI

صفحه `ConflictResolve`:
- دو کارت کنار هم: «این دستگاه» / «دستگاه دیگر» با فیلدهای رمزگشایی‌شده (بعد از تأیید هویت).
- دکمه‌ها: «این نسخه را نگه دار» / «نسخه دیگر را نگه دار» / «ادغام دستی» (باز کردن فرم با مقادیر هر دو).
- پس از انتخاب: نسخه بازنده در `item_revision` آرشیو می‌شود (نه دور ریخته).

### ۸٫۵ Tombstone

- حذف نرم = `deleted_at` + `change_log(op=DELETE)`.
- Tombstoneها ۹۰ روز نگه داشته می‌شوند (بیشتر از Trash ۳۰ روزه) تا دستگاه گم‌شده هم حذف را بگیرد.
- `PURGE` پس از انقضا پخش می‌شود تا فضای همه پاک شود.

### ۸٫۶ هم‌زمانی
- فقط یک sync هم‌زمان (`Mutex`). درخواست دوم → `E_BUSY`.
- vault باید در هر دو طرف قفل‌باز باشد (`E_LOCKED` در غیر این صورت). این تصمیم صریح است: نمی‌خواهیم کلید را برای سرویس پس‌زمینه باز نگه داریم.

---

## ۹. اشتراک Vault Key (تصمیم کلیدی)

**وضعیت:** پیشنهاد — نیازمند تأیید شما (بند ۹٫۱ در `01-PRD`).

| گزینه | نحوه کار | مزیت | عیب |
|---|---|---|---|
| **A. کلید مشترک (پیشنهاد)** | در جفت‌سازی، A کل `DEK` را با کلید کانال می‌پیچد و به B می‌دهد. هر دو دستگاه همان DEK را دارند ولی **هر کدام wrap مستقل خودش** را با MP خودش دارد. | انتقال بدون رمزگشایی مجدد؛ sync فقط جابجایی ciphertext؛ کارایی بالا | اگر DEK دستگاه B لو برود، همان کلید همه‌جاست (ولی هر دو دستگاه به‌هرحال همان داده را دارند) |
| B. رمزگشایی-رمزگذاری | هر آیتم روی فرستنده باز و با DEK گیرنده بسته می‌شود | هیچ کلیدی جابجا نمی‌شود | CPU بالا، طولانی، ریسک نشت در حافظه، و sync افزایشی عملاً غیرممکن (ciphertext قابل مقایسه نیست) |

**تصمیم پیشنهادی: A.** با این قیدها:
- `DEK` فقط داخل کانال AEAD و فقط پس از تأیید SAS منتقل می‌شود.
- `LINK` پیام حاوی `linkSecret` **و** `DEK` است، هر دو در یک بسته.
- دریافت‌کننده DEK را بلافاصله با wrap خودش ذخیره می‌کند و بافر را صفر می‌کند.
- اگر دستگاه B قبلاً vault داشت → **ادغام اجباری** (بخش ۱۰).

---

## ۱۰. ادغام vault موجود (Join with existing data)

وقتی B از قبل vault دارد و با A جفت می‌شود:

```
1. نمایش هشدار: «داده‌های این دستگاه با دستگاه دیگر ادغام می‌شود. قبل از ادامه بکاپ بگیرید.»
2. بکاپ خودکار اجباری روی B
3. A → B: DEK مشترک
4. B: همه آیتم‌های محلی را با DEK مشترک دوباره رمز می‌کند (re-encrypt) — در یک تراکنش، با نسخه‌بندی payload
5. سپس sync کامل دوطرفه (cursor = -1 در هر جهت)
6. آیتم‌های هم‌id → تعارض نسخه (بخش ۸٫۳)
```

این عملیات سنگین است (۵۰۰۰ آیتم ≈ چند ثانیه) و **قابل قطع نیست** — اگر قطع شود، تراکنش rollback و vault محلی دست‌نخورده می‌ماند (ولی DEK مشترک ذخیره نشده → باید از نو).

---

## ۱۱. مدیریت دستگاه‌های مورد اعتماد

| صفحه | عملکرد |
|---|---|
| Trusted Devices | لیست با نام، مدل، تاریخ افزودن، آخرین sync، وضعیت |
| «قطع اتصال» | `status=REVOKED` + حذف `linkSecret` + حذف ردیف `sync_state` |
| «حذف دستگاه» | همان + تلاش برای notify (اگر آنلاین بود) |
| «Sync اکنون» | شروع جلسه با آن دستگاه |
| «تغییر نام» | فقط برچسب محلی |

**اثر لغو:** دستگاه لغوشده دیگر نمی‌تواند متصل شود (link secret پاک شده). ولی داده‌ای که قبلاً گرفته، نزد خودش می‌ماند — این را در UI صریح می‌گوییم: «لغو دسترسی، داده‌های قبلاً همگام‌شده را از آن دستگاه پاک نمی‌کند؛ برای پاک‌سازی، از آن دستگاه حذف کنید.»

**Rotation:** با هر لغو، `linkSecret` جدید برای دستگاه‌های باقی‌مانده لازم نیست (هر همتا secret جدا دارد).

---

## ۱۲. تحلیل امنیتی پروتکل

| حمله | دفاع | باقی‌مانده |
|---|---|---|
| **استراق سمع (passive)** | AEAD با کلید مشتق از DH+PSK | — |
| **MITM فعال** | SAS ۶ رقمی + PSK | اگر کاربر SAS را چک نکند و تایید کند |
| **Replay** | nonce شمارنده‌ای + session key یکتا per session | در یک session، شمارنده مانع تکرار است |
| **Reflection** | کلید جهت‌دار جدا برای هر مسیر | — |
| **Downgrade** | `v` در HELLO؛ نسخه پایین‌تر پشتیبانی نمی‌شود | — |
| **Brute force کد ۴۰ بیتی** | ۵ تلاش + انقضای ۱۲۰ث + نرخ‌محدودسازی + SAS | عملاً غیرممکن |
| **QR دزدیده‌شده (عکس از راه دور)** | `exp` ۱۲۰ث + SAS + یک‌بارمصرف + تأیید دستی روی هر دو دستگاه | اگر مهاجم همان لحظه QR را ببیند و کاربر تأیید کند → شکست (خطای کاربر) |
| **همتای مخرب (trusted ولی malicious)** | محدودیت اندازه پیام، اعتبارسنجی schema، AAD، حداکثر batch | یک دستگاه trusted به‌هرحال به داده دسترسی دارد (باگ طراحی نیست، تعریف trust است) |
| **DoS (flood)** | سقف ۱MB فریم، ۳۰ث timeout، ۵ اتصال ناموفق → ۶۰ث مسدودسازی | — |
| **نشت از لاگ** | لاگ بدون payload؛ فقط کدهای رویداد | — |
| **حملات cross-protocol** | AAD شامل `vulta/1` و نقش؛ `v` در هر فریم | — |

---

## ۱۳. موارد لبه‌ای (Edge cases)

| حالت | رفتار |
|---|---|
| vault یک طرف قفل است | `E_LOCKED` + پیام «دستگاه دیگر باید باز باشد» |
| ساعت دستگاه‌ها اختلاف دارد | نسخه‌بندی Lamport مبناست، نه timestamp؛ timestamp فقط نمایش |
| حافظه پر است | `E_STORAGE` قبل از شروع (بررسی فضای آزاد > ۳ برابر حجم تقریبی) |
| آیتم با نوع ناشناخته (نسخه جدیدتر) | رد آیتم + گزارش «۲ آیتم از نسخه جدیدتر نادیده گرفته شد» |
| wifi قطع در میانه | اتصال بسته، تراکنش rollback، پیام «انتقال نیمه‌کاره لغو شد، چیزی تغییر نکرد» |
| هر دو دستگاه هم‌زمان sync | `E_BUSY` |
| نام دستگاه تکراری | مجاز؛ شناسه UUID ملاک است |
| دامنه/دستگاه در لیست دو بار | ممکن نیست (deviceId کلید اصلی) |
| انتقال به دستگاهی که vault دارد | بخش ۱۰ (ادغام) |

---

## ۱۴. قواعد لاگ

| مجاز | ممنوع |
|---|---|
| `sync_start{peer=ab12}` (۴ کاراکتر اول id) | IP، نام کامل، deviceId کامل |
| `sync_done{items=124, conflicts=2, ms=8400}` | عنوان/رمز/URL آیتم |
| `sync_error{code=E_AUTH}` | پیام خام استثنا |

---

## ۱۵. مسیر آینده

| نسخه | قابلیت |
|---|---|
| ۱٫۱ | Sync افزایشی پایدار + صفحه تعارض + staging file برای حجم بالا |
| ۱٫۲ | Hotspot خودکار (راهنمای گام‌به‌گام روشن‌کردن هات‌اسپات + اتصال خودکار به SSID) |
| ۱٫۳ | Wi-Fi Direct (فقط اگر تست میدانی روی ۵ برند موفق بود) |
| ۲٫۰ | Relay رمزگذاری‌شده برای sync از راه دور (سرور فقط بسته‌های کور را رد می‌کند) — همچنان E2EE |
