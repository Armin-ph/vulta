package com.vulta.app.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.vulta.app.core.VaultError
import com.vulta.app.core.backup.BackupFormat
import com.vulta.app.core.backup.BackupKdf
import com.vulta.app.core.backup.BackupKeys
import com.vulta.app.core.backup.BackupMode
import com.vulta.app.core.backup.BackupNaming
import com.vulta.app.core.backup.BackupPacker
import com.vulta.app.core.backup.BackupPayload
import com.vulta.app.core.backup.BackupPreview
import com.vulta.app.core.backup.BackupVerification
import com.vulta.app.core.backup.BackupVault
import com.vulta.app.core.crypto.Argon2Kdf
import com.vulta.app.core.crypto.Aad
import com.vulta.app.core.crypto.Base64Codec
import com.vulta.app.core.crypto.KdfParams
import com.vulta.app.core.crypto.KdfProfile
import com.vulta.app.core.crypto.KeyBlobStorage
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.crypto.VaultCrypto
import com.vulta.app.core.session.VaultSession
import com.vulta.app.core.util.Logx
import com.vulta.app.data.db.VultaDatabase
import com.vulta.app.data.db.entity.ActivityLogEntity
import com.vulta.app.data.db.entity.BackupMetadataEntity
import com.vulta.app.data.db.entity.CategoryEntity
import com.vulta.app.data.db.entity.ItemTagEntity
import com.vulta.app.data.db.entity.TagEntity
import com.vulta.app.data.db.entity.TotpAccountEntity
import com.vulta.app.data.db.entity.VaultEntity
import com.vulta.app.data.prefs.DeviceIdentityStore
import com.vulta.app.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** یک ردیف بکاپ داخلی، آماده‌ی نمایش. */
data class BackupRecord(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val itemCount: Int,
    /** AUTO | MANUAL */
    val mode: String,
    /** VAULT_KEY | PASSWORD */
    val encMode: String,
    val createdAt: Long,
    /** آیا فایل هنوز روی دیسک هست؟ (کاربر می‌تواند از فایل‌منیجر پاکش کند) */
    val fileExists: Boolean,
    val integrityOk: Boolean
)

/** نتیجه‌ی بازگردانی — برای نمایش صادقانه‌ی «چه تغییری کرد». */
data class RestoreReport(
    val vaultId: String,
    val itemsAdded: Int,
    val itemsUpdated: Int,
    val itemsKept: Int,
    val categoriesAdded: Int,
    val tagsAdded: Int,
    val totpSaved: Int,
    val keysReplaced: Boolean,
    val emergencyBackup: String?,
    /**
     * آیا نشست در پایان کار قفل شد؟
     *
     * فقط وقتی رخ می‌دهد که کلیدها با کلیدهای گاوصندوق دیگری جایگزین شده باشند
     * (بازگردانی حالت PASSWORD روی گاوصندوق متفاوت)؛ در آن حالت DEK داخل
     * حافظه دیگر به داده‌های تازه نمی‌خورد و نگه‌داشتن نشست، صفحه‌های خراب
     * می‌سازد.
     */
    val sessionLocked: Boolean = false
)

enum class RestorePolicy {
    /** همه‌ی داده‌ی فعلی پاک و با بکاپ جایگزین می‌شود. */
    REPLACE,

    /** فقط چیزهایی که جدیدترند اضافه/جایگزین می‌شوند؛ داده‌ی محلی پاک نمی‌شود. */
    MERGE
}

/**
 * مدیر بکاپ — تنها جایی که بکاپ به دیسک و دیتابیس می‌رسد.
 *
 * تقسیم مسئولیت:
 *  • `core/backup` = فرمت/رمزنگاری خالص (تست‌پذیر روی JVM)
 *  • این کلاس = دیتابیس + فایل + نشست
 *
 * قواعد سخت:
 *  • هیچ فایل plaintext ساخته نمی‌شود.
 *  • بازگردانی یک تراکنش است؛ قطع در وسط = هیچ تغییری.
 *  • قبل از هر بازگردانی که گاوصندوق باز است، یک بکاپ اضطراری گرفته می‌شود.
 *  • رمز بکاپ هرگز ذخیره نمی‌شود.
 */
class BackupManager(
    private val context: Context,
    private val db: VultaDatabase,
    private val session: VaultSession,
    private val keyBlobStorage: KeyBlobStorage,
    private val kdf: Argon2Kdf,
    private val deviceIdentity: DeviceIdentityStore,
    private val settingsStore: SettingsStore,
    private val appVersion: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {

    // ------------------------------------------------------------------
    // محل ذخیره
    // ------------------------------------------------------------------

    private val backupsDir: File
        get() = File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun fileOf(record: BackupRecord): File = File(backupsDir, record.fileName)

    // ------------------------------------------------------------------
    // ساخت
    // ------------------------------------------------------------------

    /**
     * ساخت فایل بکاپ در حافظه.
     *
     * @param password فقط برای [BackupMode.PASSWORD] لازم است؛ در حالت
     *        [BackupMode.VAULT_KEY] نادیده گرفته می‌شود.
     */
    suspend fun create(mode: BackupMode, password: CharArray? = null): ByteArray = withContext(io) {
        val vaultId = session.currentVaultId() ?: throw VaultError.Locked()
        val now = clock()

        val payload = snapshot(vaultId = vaultId, includeKeys = mode == BackupMode.PASSWORD, now = now)

        var kdfDescriptor: BackupKdf? = null
        val key: ByteArray = when (mode) {
            BackupMode.VAULT_KEY -> BackupKeys.vaultKey(session.requireDek(), vaultId)

            BackupMode.PASSWORD -> {
                val secret = password ?: throw VaultError.InvalidInput(FIELD_BACKUP_PASSWORD)
                val params = KdfParams.forProfile(KdfProfile.BALANCED)
                kdfDescriptor = BackupKeys.kdfDescriptorOf(params)
                BackupKeys.passwordKey(kdf, secret, params)
            }
        }

        try {
            val bytes = BackupPacker.pack(
                payload = payload,
                key = key,
                mode = mode,
                appVersion = appVersion,
                vaultName = payload.vault.name,
                kdf = kdfDescriptor,
                createdAt = now
            )
            Logx.i("backup_created", mode.name)
            bytes
        } finally {
            SecretBytes.wipe(key)
        }
    }

    /**
     * عکس لحظه‌ای از دیتابیس.
     *
     * عمداً **ciphertext** کپی می‌شود: بدون DEK هم می‌توان بکاپ ساخت.
     */
    suspend fun snapshot(vaultId: String, includeKeys: Boolean, now: Long): BackupPayload {
        val items = db.vaultItemDao().allRows(vaultId)
        val linksByItem = db.tagDao().assignments(vaultId).groupBy { it.item_id }
        val categories = db.categoryDao().forVault(vaultId)
        val tags = db.tagDao().forVault(vaultId)
        val totp = db.totpDao().forVault(vaultId)
        val settings = settingsStore.settings.first()

        val vaultRow = db.vaultDao().getById(vaultId)
            ?: VaultEntity(id = vaultId, name = DEFAULT_VAULT_NAME, createdAt = now)

        return BackupPayload(
            createdAt = now,
            appVersion = appVersion,
            vault = BackupMapper.vaultDto(vaultRow),
            // deviceWrap عمداً حذف می‌شود: به Keystore همین دستگاه گره خورده است.
            keys = if (includeKeys) keyBlobStorage.read().copy(deviceWrap = null) else null,
            items = items.map { row ->
                BackupMapper.itemDto(
                    row = row,
                    tagIds = linksByItem[row.id].orEmpty().map { it.tag_id }
                )
            },
            categories = categories.map(BackupMapper::categoryDto),
            tags = tags.map(BackupMapper::tagDto),
            totp = totp.map(BackupMapper::totpDto),
            settings = BackupMapper.settingsDto(settings),
            note = if (includeKeys) null else "deviceWrap is intentionally omitted"
        )
    }

    // ------------------------------------------------------------------
    // ذخیره در فضای خصوصی اپ
    // ------------------------------------------------------------------

    /**
     * نوشتن اتمیک در `filesDir/backups` + ثبت متادیتا.
     *
     * نوشتن با `temp + fsync + rename` است تا فایل نیمه‌نوشته هرگز دیده نشود.
     */
    suspend fun saveToInternal(
        bytes: ByteArray,
        mode: BackupMode,
        source: String,
        createdAt: Long,
        itemCount: Int,
        emergency: Boolean = false
    ): BackupRecord = withContext(io) {
        if (bytes.size > BackupFormat.MAX_FILE_BYTES) throw VaultError.BackupTooLarge()

        val name = if (emergency) {
            BackupNaming.emergencyFileName(createdAt)
        } else {
            BackupNaming.fileName(createdAt)
        }
        val target = File(backupsDir, name)
        val temp = File(backupsDir, "$name.tmp")

        try {
            FileOutputStream(temp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) throw VaultError.Storage()
        } catch (e: VaultError) {
            temp.delete()
            throw e
        } catch (t: Throwable) {
            temp.delete()
            throw VaultError.Storage(t)
        }

        val record = BackupMetadataEntity(
            id = UUID.randomUUID().toString(),
            fileUri = target.absolutePath,
            fileName = name,
            sizeBytes = target.length(),
            itemCount = itemCount,
            mode = source,
            encMode = mode.name,
            createdAt = createdAt,
            integrityOk = true,
            note = null
        )
        db.backupMetadataDao().upsert(record)
        Logx.i("backup_saved", source)
        record.toRecord(fileExists = true)
    }

    /** بکاپ اضطراری قبل از بازگردانی — فقط وقتی گاوصندوق باز است. */
    private suspend fun emergencyBackup(): String? {
        if (!session.isUnlocked) return null
        return runCatching {
            val bytes = create(BackupMode.VAULT_KEY)
            val record = saveToInternal(
                bytes = bytes,
                mode = BackupMode.VAULT_KEY,
                source = SOURCE_MANUAL,
                createdAt = clock(),
                itemCount = session.currentVaultId()?.let { db.vaultItemDao().countLive(it) } ?: 0,
                emergency = true
            )
            record.fileName
        }.onFailure { Logx.w("backup_emergency_failed") }.getOrNull()
    }

    // ------------------------------------------------------------------
    // فهرست و حذف
    // ------------------------------------------------------------------

    suspend fun list(): List<BackupRecord> = withContext(io) {
        db.backupMetadataDao().all().map { meta ->
            meta.toRecord(fileExists = File(meta.fileUri).exists())
        }
    }

    suspend fun latest(): BackupRecord? = withContext(io) {
        db.backupMetadataDao().latest()?.let { meta ->
            meta.toRecord(fileExists = File(meta.fileUri).exists())
        }
    }

    suspend fun delete(record: BackupRecord): Boolean = withContext(io) {
        val file = fileOf(record)
        val removed = if (file.exists()) file.delete() else true
        db.backupMetadataDao().deleteById(record.id)
        Logx.i("backup_deleted", record.mode)
        removed
    }

    /**
     * نگه‌داری نسخه‌ها.
     *
     * فقط بکاپ‌های **خودکار** هرس می‌شوند؛ بکاپ دستی و اضطراری تا وقتی خود
     * کاربر حذف نکند می‌مانند — حذف بی‌صدای کاری که کاربر خودش ساخته، بدترین
     * رفتار ممکن است.
     */
    suspend fun trimAutoBackups(retention: Int): Int = withContext(io) {
        val autos = db.backupMetadataDao().all().filter { it.mode == SOURCE_AUTO }
        val extra = autos.drop(retention)
        extra.forEach { meta ->
            runCatching { File(meta.fileUri).delete() }
            db.backupMetadataDao().deleteById(meta.id)
        }
        extra.size
    }

    // ------------------------------------------------------------------
    // بررسی
    // ------------------------------------------------------------------

    suspend fun preview(bytes: ByteArray): BackupPreview = withContext(io) {
        BackupPacker.preview(bytes, session.currentVaultId())
    }

    /**
     * بررسی سلامت بدون نوشتن هیچ چیزی (`docs/07` §۸).
     *
     * لایه ۶ (نمونه‌برداری رمزگشایی آیتم‌ها با DEK) این‌جا اجرا می‌شود فقط اگر
     * گاوصندوق باز باشد و بکاپ کلیدها را داشته باشد؛ وگرنه صادقانه
     * `sampleSkipped = true` برمی‌گردد.
     */
    suspend fun verify(bytes: ByteArray, password: CharArray? = null): BackupVerification =
        withContext(io) {
            val parsed = BackupFormat.parse(bytes)
            val header = parsed.header
            val preview = BackupPacker.preview(bytes, session.currentVaultId())

            val headerOk = BackupFormat.verifyHeaderHash(header)

            val key: ByteArray = try {
                when (header.backupMode) {
                    BackupMode.VAULT_KEY -> BackupKeys.vaultKey(session.requireDek(), header.vaultId)

                    BackupMode.PASSWORD -> {
                        val secret = password ?: throw VaultError.InvalidInput(FIELD_BACKUP_PASSWORD)
                        BackupKeys.passwordKey(kdf, secret, BackupKeys.kdfParamsOf(header))
                    }
                }
            } catch (e: VaultError) {
                // کلید نشد (قفل یا رمز نبود) → بقیه‌ی لایه‌ها قابل اجرا نیستند
                return@withContext BackupVerification(
                    preview = preview,
                    headerHashOk = headerOk,
                    decryptOk = false,
                    payloadHashOk = false,
                    payloadShapeOk = false,
                    sampleSkipped = true
                )
            }

            try {
                val payload = BackupPacker.unpack(bytes, key).second
                val sample = decryptSample(payload)
                BackupVerification(
                    preview = preview,
                    headerHashOk = headerOk,
                    decryptOk = true,
                    payloadHashOk = true,
                    payloadShapeOk = payload.vault.id.isNotBlank() &&
                        payload.format == BackupPayload.FORMAT,
                    sampleSkipped = sample == null,
                    sampleOk = sample
                )
            } catch (e: VaultError) {
                BackupVerification(
                    preview = preview,
                    headerHashOk = headerOk,
                    decryptOk = false,
                    payloadHashOk = false,
                    payloadShapeOk = false,
                    sampleSkipped = true
                )
            } finally {
                SecretBytes.wipe(key)
            }
        }

    // ------------------------------------------------------------------
    // بازگردانی
    // ------------------------------------------------------------------

    /**
     * لایه ۶ بررسی: آیا با DEK فعلی می‌توان یک آیتم را واقعاً رمزگشایی کرد؟
     *
     * `null` = اجرا نشد: گاوصندوق قفل است، فایل آیتمی ندارد، یا مال گاوصندوق
     * دیگری است (در آن حالت DEK ما به آن داده نمی‌خورد و «شکست» گفتن دروغ
     * است).
     */
    private fun decryptSample(payload: BackupPayload): Boolean? {
        val item = payload.items.firstOrNull() ?: return null
        val currentVault = session.currentVaultId() ?: return null
        if (payload.vault.id != currentVault) return null

        val dek = runCatching { session.requireDek() }.getOrNull() ?: return null
        val nonce = Base64Codec.decodeOrNull(item.nonce) ?: return false
        val cipher = Base64Codec.decodeOrNull(item.payload) ?: return false

        val plain = runCatching {
            VaultCrypto.open(
                dek,
                VaultCrypto.SealedBox(nonce, cipher),
                Aad.item(item.id, item.type, item.payloadSchema)
            )
        }.getOrNull() ?: return false

        plain.fill(0)
        return true
    }

    /**
     * بازگردانی کامل.
     *
     * ترتیب (`docs/07` §۷٫۳):
     *  ۱. بکاپ اضطراری از وضعیت فعلی (اگر گاوصندوق باز و هم‌شناسه باشد)
     *  ۲. تراکنش دیتابیس
     *  ۳. نوشتن فایل کلیدها (فقط حالت PASSWORD با `containsKeys`)
     *  ۴. قفل نشست — فقط اگر هویت گاوصندوق عوض شده باشد
     */
    suspend fun restore(
        bytes: ByteArray,
        policy: RestorePolicy,
        password: CharArray? = null
    ): RestoreReport = withContext(io) {
        val header = BackupFormat.parse(bytes).header
        if (!BackupFormat.verifyHeaderHash(header)) throw VaultError.BackupCorrupt()

        val key: ByteArray = when (header.backupMode) {
            BackupMode.VAULT_KEY -> BackupKeys.vaultKey(session.requireDek(), header.vaultId)

            BackupMode.PASSWORD -> {
                val secret = password ?: throw VaultError.InvalidInput(FIELD_BACKUP_PASSWORD)
                BackupKeys.passwordKey(kdf, secret, BackupKeys.kdfParamsOf(header))
            }
        }

        val payload = try {
            BackupMapper.sanitize(BackupPacker.unpack(bytes, key).second)
        } finally {
            SecretBytes.wipe(key)
        }

        val currentVaultId = session.currentVaultId()
        if (policy == RestorePolicy.MERGE && payload.vault.id != currentVaultId) {
            throw VaultError.BackupWrongVault()
        }

        val emergency = emergencyBackup()

        val previousKeys = if (payload.keys != null) {
            runCatching { keyBlobStorage.read() }.getOrNull()
        } else {
            null
        }

        val counts = try {
            db.withTransaction { applyPayload(payload, policy) }
        } catch (e: VaultError) {
            throw e
        } catch (t: Throwable) {
            throw VaultError.Storage(t)
        }

        var keysReplaced = false
        if (payload.keys != null) {
            val written = runCatching { keyBlobStorage.write(payload.keys) }.isSuccess
            keysReplaced = written
            if (!written) {
                // برگشت به کلیدهای قبلی تا دیتابیس تازه با کلید قدیمی نماند
                previousKeys?.let { runCatching { keyBlobStorage.write(it) } }
                throw VaultError.Storage()
            }
        }

        // قفل فقط وقتی اجباری است که هویت گاوصندوق عوض شده باشد؛ وگرنه DEK
        // همان است و قفل‌کردن کاربر را بی‌دلیل بیرون می‌اندازد (و گزارش
        // بازگردانی هم دیده نمی‌شود).
        val identityChanged = payload.vault.id != currentVaultId
        val mustLock = keysReplaced && identityChanged
        if (mustLock) session.lock()
        db.activityDao().insert(
            ActivityLogEntity(
                vaultId = payload.vault.id,
                event = "BACKUP_RESTORED",
                itemId = null,
                meta = "{\"items\":${payload.items.size}}",
                deviceId = deviceIdentity.id(),
                ts = clock()
            )
        )
        Logx.i("backup_restored", policy.name)

        RestoreReport(
            vaultId = payload.vault.id,
            itemsAdded = counts.added,
            itemsUpdated = counts.updated,
            itemsKept = counts.kept,
            categoriesAdded = counts.categories,
            tagsAdded = counts.tags,
            totpSaved = counts.totp,
            keysReplaced = keysReplaced,
            emergencyBackup = emergency,
            sessionLocked = mustLock
        )
    }

    private data class Counts(
        var added: Int = 0,
        var updated: Int = 0,
        var kept: Int = 0,
        var categories: Int = 0,
        var tags: Int = 0,
        var totp: Int = 0
    )

    /**
     * نوشتن payload در دیتابیس — تنها جایی که داده‌ی کاربر با هم جابه‌جا می‌شود.
     *
     * همه‌ی این تابع داخل یک تراکنش اجرا می‌شود؛ اگر هر خطی بشکند، دیتابیس به
     * وضعیت قبل برمی‌گردد.
     */
    private suspend fun applyPayload(payload: BackupPayload, policy: RestorePolicy): Counts {
        val counts = Counts()
        val vaultId = payload.vault.id

        if (policy == RestorePolicy.REPLACE) {
            // ترتیب حذف: فرزند → والد تا کلید خارجی نشکند
            db.tagDao().clearAllLinks()
            db.vaultItemDao().deleteAll()
            db.totpDao().deleteAll()
            db.tagDao().deleteAll()
            db.categoryDao().deleteAll()
            db.changeLogDao().deleteAll()
            db.vaultDao().deleteAll()
        }

        val existingVault = db.vaultDao().getById(vaultId)
        if (existingVault == null) {
            db.vaultDao().upsert(BackupMapper.vaultEntity(payload.vault))
        }

        // --- دسته‌ها ---
        val existingCategories = db.categoryDao().forVault(vaultId).mapTo(HashSet()) { it.id }
        val newCategories = ArrayList<CategoryEntity>()
        payload.categories.forEach { dto ->
            if (dto.id in existingCategories) return@forEach
            newCategories += BackupMapper.categoryEntity(vaultId, dto)
        }
        if (newCategories.isNotEmpty()) db.categoryDao().insertAll(newCategories)
        counts.categories = newCategories.size

        // --- تگ‌ها (ادغام بر اساس نام، چون ایندکس یکتا روی name است) ---
        val tagIdByName = db.tagDao().forVault(vaultId).associate { it.name to it.id }.toMutableMap()
        val remappedTagIds = HashMap<String, String>(payload.tags.size)
        val newTags = ArrayList<TagEntity>()
        payload.tags.forEach { dto ->
            val existing = tagIdByName[dto.name]
            if (existing != null) {
                remappedTagIds[dto.id] = existing
            } else {
                newTags += BackupMapper.tagEntity(vaultId, dto)
                tagIdByName[dto.name] = dto.id
                remappedTagIds[dto.id] = dto.id
            }
        }
        if (newTags.isNotEmpty()) db.tagDao().insertAll(newTags)
        counts.tags = newTags.size

        // --- آیتم‌ها ---
        val existingItems = db.vaultItemDao().allRows(vaultId).associateBy { it.id }
        val toInsert = ArrayList<com.vulta.app.data.db.entity.VaultItemEntity>()
        val toUpdate = ArrayList<com.vulta.app.data.db.entity.VaultItemEntity>()
        val links = ArrayList<ItemTagEntity>()

        payload.items.forEach { dto ->
            val entity = BackupMapper.itemEntity(vaultId, dto) ?: return@forEach
            val existing = existingItems[dto.id]

            val write = when {
                existing == null -> { counts.added++; toInsert += entity; true }
                policy == RestorePolicy.REPLACE -> { counts.updated++; toUpdate += entity; true }
                dto.version > existing.version -> { counts.updated++; toUpdate += entity; true }
                else -> { counts.kept++; false }
            }

            if (write) {
                dto.tags.forEach { backupTagId ->
                    val localTagId = remappedTagIds[backupTagId] ?: return@forEach
                    links += ItemTagEntity(itemId = dto.id, tagId = localTagId)
                }
            }
        }

        if (toInsert.isNotEmpty()) db.vaultItemDao().insertAll(toInsert)
        if (toUpdate.isNotEmpty()) db.vaultItemDao().insertAll(toUpdate)
        links.map { it.itemId }.distinct().forEach { db.tagDao().clearTagsForItem(it) }
        if (links.isNotEmpty()) db.tagDao().assignTags(links)

        // --- TOTP ---
        val totpEntities = ArrayList<TotpAccountEntity>()
        payload.totp.forEach { dto ->
            BackupMapper.totpEntity(vaultId, dto)?.let { totpEntities += it }
        }
        if (totpEntities.isNotEmpty()) db.totpDao().insertAll(totpEntities)
        counts.totp = totpEntities.size

        return counts
    }

    // ------------------------------------------------------------------
    // بکاپ خودکار
    // ------------------------------------------------------------------

    /**
     * بکاپ خودکار اگر «سررسید» شده باشد.
     *
     * شرط‌ها: تنظیم روشن، گاوصندوق باز (DEK لازم است)، و آخرین بکاپ خودکار
     * بیش از [AUTO_INTERVAL_MILLIS] قبل باشد.
     *
     * @return نام فایل ساخته‌شده یا null اگر کاری لازم نبود.
     */
    suspend fun autoBackupIfDue(): String? = withContext(io) {
        val settings = settingsStore.settings.first()
        if (!settings.autoBackupEnabled) return@withContext null
        if (!session.isUnlocked) return@withContext null

        val last = db.backupMetadataDao().latestAuto()
        val now = clock()
        if (last != null && now - last.createdAt < AUTO_INTERVAL_MILLIS) return@withContext null

        val bytes = create(BackupMode.VAULT_KEY)
        val vaultId = session.currentVaultId()
        val record = saveToInternal(
            bytes = bytes,
            mode = BackupMode.VAULT_KEY,
            source = SOURCE_AUTO,
            createdAt = now,
            itemCount = vaultId?.let { db.vaultItemDao().countLive(it) } ?: 0
        )
        trimAutoBackups(settings.backupRetention)
        record.fileName
    }

    // ------------------------------------------------------------------

    private fun BackupMetadataEntity.toRecord(fileExists: Boolean) = BackupRecord(
        id = id,
        fileName = fileName,
        sizeBytes = sizeBytes,
        itemCount = itemCount,
        mode = mode,
        encMode = encMode,
        createdAt = createdAt,
        fileExists = fileExists,
        integrityOk = integrityOk
    )

    companion object {
        const val DIR_NAME = "backups"
        const val SOURCE_AUTO = "AUTO"
        const val SOURCE_MANUAL = "MANUAL"

        /** فاصله‌ی بکاپ خودکار: ۲۰ ساعت (نه ۲۴) تا عقب‌افتادن زمان‌بندی روز بعد را نشکند. */
        const val AUTO_INTERVAL_MILLIS = 20L * 60 * 60 * 1000

        private const val DEFAULT_VAULT_NAME = "My Vault"
        private const val FIELD_BACKUP_PASSWORD = "backup_password"
    }
}
