package com.vulta.app.data.backup

import com.vulta.app.core.backup.BackupCategory
import com.vulta.app.core.backup.BackupItem
import com.vulta.app.core.backup.BackupPayload
import com.vulta.app.core.backup.BackupSettings
import com.vulta.app.core.backup.BackupTag
import com.vulta.app.core.backup.BackupTotp
import com.vulta.app.core.backup.BackupVault
import com.vulta.app.core.crypto.Base64Codec
import com.vulta.app.data.db.entity.CategoryEntity
import com.vulta.app.data.db.entity.TagEntity
import com.vulta.app.data.db.entity.TotpAccountEntity
import com.vulta.app.data.db.entity.VaultEntity
import com.vulta.app.data.db.entity.VaultItemEntity
import com.vulta.app.data.prefs.AppSettings

/**
 * نگاشت ردیف‌های دیتابیس ↔ مدل‌های فایل بکاپ.
 *
 * قاعده‌ها:
 *  • هیچ رمزگشایی‌ای این‌جا نیست — ستون‌های ciphertext همان‌طور که هستند
 *    (Base64) کپی می‌شوند. این تنها راهی است که بکاپ بدون DEK ساخته شود.
 *  • `nonce` جدا ذخیره می‌شود؛ بخشی از داده‌ی آیتم است، نه متادیتا.
 */
object BackupMapper {

    fun vaultEntity(dto: BackupVault): VaultEntity = VaultEntity(
        id = dto.id,
        name = dto.name,
        createdAt = dto.createdAt,
        schemaVersion = dto.schemaVersion
    )

    fun vaultDto(row: VaultEntity): BackupVault = BackupVault(
        id = row.id,
        name = row.name,
        createdAt = row.createdAt,
        schemaVersion = row.schemaVersion
    )

    // ------------------------------------------------------------------
    // آیتم
    // ------------------------------------------------------------------

    fun itemDto(row: VaultItemEntity, tagIds: List<String>): BackupItem = BackupItem(
        id = row.id,
        type = row.type,
        categoryId = row.categoryId,
        favorite = row.favorite,
        payload = Base64Codec.encode(row.payload),
        nonce = Base64Codec.encode(row.nonce),
        payloadSchema = row.payloadSchema,
        createdAt = row.createdAt,
        updatedAt = row.updatedAt,
        lastPasswordChange = row.lastPasswordChange,
        version = row.version,
        lastWriter = row.lastWriterDevice,
        deletedAt = row.deletedAt,
        purgeAfter = row.purgeAfter,
        sortKey = row.sortKey,
        tags = tagIds
    )

    fun itemEntity(vaultId: String, dto: BackupItem): VaultItemEntity? {
        val payload = Base64Codec.decodeOrNull(dto.payload) ?: return null
        val nonce = Base64Codec.decodeOrNull(dto.nonce) ?: return null
        return VaultItemEntity(
            id = dto.id,
            vaultId = vaultId,
            type = dto.type,
            categoryId = dto.categoryId,
            favorite = dto.favorite,
            payload = payload,
            nonce = nonce,
            payloadSchema = dto.payloadSchema,
            createdAt = dto.createdAt,
            updatedAt = dto.updatedAt,
            lastPasswordChange = dto.lastPasswordChange,
            version = dto.version,
            lastWriterDevice = dto.lastWriter,
            deletedAt = dto.deletedAt,
            purgeAfter = dto.purgeAfter,
            sortKey = dto.sortKey
        )
    }

    // ------------------------------------------------------------------
    // دسته و تگ
    // ------------------------------------------------------------------

    fun categoryDto(row: CategoryEntity): BackupCategory = BackupCategory(
        id = row.id,
        name = row.name,
        colorHex = row.colorHex,
        iconKey = row.iconKey,
        sortOrder = row.sortOrder,
        isSystem = row.isSystem,
        createdAt = row.createdAt
    )

    fun categoryEntity(vaultId: String, dto: BackupCategory): CategoryEntity = CategoryEntity(
        id = dto.id,
        vaultId = vaultId,
        name = dto.name,
        colorHex = dto.colorHex,
        iconKey = dto.iconKey,
        sortOrder = dto.sortOrder,
        isSystem = dto.isSystem,
        createdAt = dto.createdAt
    )

    fun tagDto(row: TagEntity): BackupTag = BackupTag(
        id = row.id,
        name = row.name,
        colorHex = row.colorHex,
        createdAt = row.createdAt
    )

    fun tagEntity(vaultId: String, dto: BackupTag): TagEntity = TagEntity(
        id = dto.id,
        vaultId = vaultId,
        name = dto.name,
        colorHex = dto.colorHex,
        createdAt = dto.createdAt
    )

    // ------------------------------------------------------------------
    // TOTP
    // ------------------------------------------------------------------

    fun totpDto(row: TotpAccountEntity): BackupTotp = BackupTotp(
        id = row.id,
        itemId = row.itemId,
        issuer = Base64Codec.encode(row.issuer),
        account = Base64Codec.encode(row.accountName),
        secret = Base64Codec.encode(row.secret),
        nonce = Base64Codec.encode(row.nonce),
        digits = row.digits,
        period = row.period,
        algorithm = row.algorithm,
        sortOrder = row.sortOrder,
        createdAt = row.createdAt,
        updatedAt = row.updatedAt
    )

    fun totpEntity(vaultId: String, dto: BackupTotp): TotpAccountEntity? {
        val issuer = Base64Codec.decodeOrNull(dto.issuer) ?: return null
        val account = Base64Codec.decodeOrNull(dto.account) ?: return null
        val secret = Base64Codec.decodeOrNull(dto.secret) ?: return null
        val nonce = Base64Codec.decodeOrNull(dto.nonce) ?: return null
        return TotpAccountEntity(
            id = dto.id,
            vaultId = vaultId,
            itemId = dto.itemId,
            issuer = issuer,
            accountName = account,
            secret = secret,
            nonce = nonce,
            digits = dto.digits,
            period = dto.period,
            algorithm = dto.algorithm,
            sortOrder = dto.sortOrder,
            createdAt = dto.createdAt,
            updatedAt = dto.updatedAt
        )
    }

    // ------------------------------------------------------------------
    // تنظیمات
    // ------------------------------------------------------------------

    fun settingsDto(settings: AppSettings): BackupSettings = BackupSettings(
        language = settings.language.name,
        theme = settings.themeMode.name,
        autoLockMinutes = settings.autoLockMinutes,
        lockOnScreenOff = settings.lockOnScreenOff
    )

    // ------------------------------------------------------------------
    // پاک‌سازی برای بازگردانی
    // ------------------------------------------------------------------

    /**
     * payload را قبل از نوشتن «قابل اعتماد» می‌کند.
     *
     * چرا لازم است؟ چون فایل از بیرون می‌آید و ممکن است ارجاعی داشته باشد که
     * وجود ندارد (دسته‌ی حذف‌شده، تگ گم‌شده). بدون این مرحله، درج در تراکنش
     * به‌خاطر کلید خارجی می‌شکند و کل بازگردانی به‌هم می‌ریزد.
     *
     * کارهایی که انجام می‌دهد:
     *  • شناسه‌های تکراری آیتم/تگ/دسته را حذف می‌کند (اولی می‌ماند).
     *  • ارجاع دسته‌ی ناموجود را `null` می‌کند.
     *  • لینک تگ ناموجود را دور می‌ریزد.
     *  • `totp.itemId` ناموجود را `null` می‌کند.
     */
    fun sanitize(payload: BackupPayload): BackupPayload {
        val categories = payload.categories.distinctBy { it.id }
        val categoryIds = categories.mapTo(HashSet()) { it.id }

        val tags = payload.tags.distinctBy { it.id }
        val tagIds = tags.mapTo(HashSet()) { it.id }

        val items = ArrayList<BackupItem>(payload.items.size)
        val seenItems = HashSet<String>(payload.items.size)
        payload.items.forEach { item ->
            if (!seenItems.add(item.id)) return@forEach
            items += item.copy(
                categoryId = item.categoryId?.takeIf { it in categoryIds },
                tags = item.tags.filter { it in tagIds }.distinct()
            )
        }
        val itemIds = seenItems

        val totp = payload.totp
            .distinctBy { it.id }
            .map { account -> account.copy(itemId = account.itemId?.takeIf { it in itemIds }) }

        return payload.copy(categories = categories, tags = tags, items = items, totp = totp)
    }
}
