package com.vulta.app.data.repo

import androidx.room.withTransaction
import com.vulta.app.core.VaultError
import com.vulta.app.core.crypto.Aad
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.crypto.VaultCrypto
import com.vulta.app.core.session.VaultSession
import com.vulta.app.data.db.VultaDatabase
import com.vulta.app.data.db.dao.SecurityCandidateRow
import com.vulta.app.data.db.dao.TagAssignmentRow
import com.vulta.app.data.db.dao.TypeCountRow
import com.vulta.app.data.db.entity.ActivityLogEntity
import com.vulta.app.data.db.entity.ChangeLogEntity
import com.vulta.app.data.db.entity.ItemRevisionEntity
import com.vulta.app.data.db.entity.ItemTagEntity
import com.vulta.app.data.db.entity.TagEntity
import com.vulta.app.data.db.entity.VaultEntity
import com.vulta.app.data.db.entity.VaultItemEntity
import com.vulta.app.data.model.ItemType
import com.vulta.app.data.model.payload.ItemPayload
import com.vulta.app.data.model.payload.ItemPayloadCodec
import com.vulta.app.data.model.payload.SortKey
import com.vulta.app.data.prefs.DeviceIdentityStore
import com.vulta.app.core.util.Logx
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

/** آیتم رمزگشایی‌شده برای UI — تنها شکل نمایش payload در کل اپ. */
data class DecryptedItem(
    val id: String,
    val vaultId: String,
    val type: ItemType,
    val categoryId: String?,
    val favorite: Boolean,
    val payload: ItemPayload,
    val createdAt: Long,
    val updatedAt: Long,
    val lastPasswordChange: Long?,
    val version: Int,
    val tags: List<TagAssignmentRow>
)

/** آیتم داخل سطل — با زمان حذف و مهلت پاک‌سازی (برای نمایش «X روز باقی مانده»). */
data class TrashedItem(
    val id: String,
    val type: ItemType,
    val payload: ItemPayload,
    val deletedAt: Long,
    val purgeAfter: Long
) {
    /** روزهای باقی مانده تا حذف دائمی (حداقل ۰). */
    fun daysLeft(now: Long = System.currentTimeMillis()): Long {
        val remaining = purgeAfter - now
        if (remaining <= 0L) return 0L
        return (remaining + MILLIS_PER_DAY - 1) / MILLIS_PER_DAY
    }

    companion object {
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    }
}

/**
 * ریپازیتوری گاوصندوق: observe(decrypt) و save(seal)، trash، restore، purge.
 *
 * قواعد:
 *  • رمزگشایی/رمزگذاری فقط با DEK نشست؛ نشست قفل = خطا، نه رمزگشایی ناقص.
 *  • هر نوشتن، در **یک تراکنش** با change_log و activity_log (قاعده `docs/03` §۵).
 *  • هیچ کوئری جستجوی متنی روی payload وجود ندارد؛ جستجو در RAM (عنوان رمز است).
 */
class VaultRepository(
    private val db: VultaDatabase,
    private val session: VaultSession,
    private val deviceIdentity: DeviceIdentityStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {

    companion object {
        const val TRASH_DAYS = 30L
        const val TRASH_MILLIS = TRASH_DAYS * 24L * 60L * 60L * 1000L
        const val MAX_REVISIONS = 10
        private val TAG_PALETTE = listOf(
            "#2E7BFF", "#7C5CFF", "#00A98F", "#E86A6A", "#D99A2B",
            "#3BAA7A", "#9468C9", "#2B8FD9"
        )
    }

    // ------------------------------------------------------------------
    // خواندن
    // ------------------------------------------------------------------

    fun observeItems(vaultId: String): Flow<List<DecryptedItem>> =
        combine(
            db.vaultItemDao().observeLive(vaultId),
            db.tagDao().observeAssignments(vaultId)
        ) { rows, tags ->
            decryptAll(rows, tags.groupBy { it.item_id })
        }.flowOn(io)

    fun observeItem(itemId: String): Flow<DecryptedItem?> =
        db.vaultItemDao().observeById(itemId).map { row ->
            row?.let { decryptAll(listOf(it), emptyMap()).first() }
        }.flowOn(io)
    fun countsByType(vaultId: String): Flow<List<TypeCountRow>> =
        db.vaultItemDao().countsByType(vaultId)

    /**
     * سطل. رمزگشایی با همان DEK نشست انجام می‌شود؛ اگر رمزگشایی یک آیتم بشکند،
     * به‌جای ترکاندن کل لیست، آن آیتم نادیده گرفته می‌شود (بقیه‌ی سطل باید
     * قابل بازگردانی بمانند).
     */
    fun observeTrashed(vaultId: String): Flow<List<TrashedItem>> =
        db.vaultItemDao().observeTrashed(vaultId).map { rows ->
            val dek = session.requireDek()
            rows.mapNotNull { row ->
                runCatching {
                    val bytes = VaultCrypto.open(
                        dek,
                        VaultCrypto.SealedBox(row.nonce, row.payload),
                        Aad.item(row.id, row.type, row.payloadSchema)
                    )
                    val payload = try {
                        ItemPayloadCodec.decode(bytes)
                    } finally {
                        SecretBytes.wipe(bytes)
                    }
                    TrashedItem(
                        id = row.id,
                        type = ItemType.fromName(row.type),
                        payload = payload,
                        deletedAt = row.deletedAt ?: row.updatedAt,
                        purgeAfter = row.purgeAfter ?: (row.updatedAt + TRASH_MILLIS)
                    )
                }.getOrNull()
            }
        }.flowOn(io)
    suspend fun getById(itemId: String): DecryptedItem? = withContext(io) {        val row = db.vaultItemDao().getById(itemId) ?: return@withContext null
        decryptAll(listOf(row), emptyMap()).first()
    }

    suspend fun securityCandidates(vaultId: String): List<SecurityCandidateRow> =
        db.vaultItemDao().securityCandidates(vaultId)

    suspend fun liveCount(vaultId: String): Int = db.vaultItemDao().countLive(vaultId)

    // ------------------------------------------------------------------
    // نوشتن — ساخت
    // ------------------------------------------------------------------

    suspend fun createItem(
        vaultId: String,
        type: ItemType,
        payload: ItemPayload,
        categoryId: String?,
        tagNames: List<String> = emptyList(),
        favorite: Boolean = false
    ): String = withContext(io) {
        val dek = session.requireDek()
        val id = UUID.randomUUID().toString()
        val now = clock()
        val device = deviceIdentity.id()
        val sealed = sealPayload(dek, id, type, payload)

        try {
            db.withTransaction {
                db.vaultItemDao().upsert(
                    VaultItemEntity(
                        id = id,
                        vaultId = vaultId,
                        type = type.name,
                        categoryId = categoryId,
                        favorite = favorite,
                        payload = sealed.ciphertext,
                        nonce = sealed.nonce,
                        payloadSchema = 1,
                        createdAt = now,
                        updatedAt = now,
                        lastPasswordChange = if (payload.password != null) now else null,
                        version = 1,
                        lastWriterDevice = device,
                        sortKey = SortKey.of(payload.title)
                    )
                )
                syncTags(vaultId, id, tagNames)
                db.changeLogDao().insert(
                    ChangeLogEntity(
                        vaultId = vaultId,
                        itemId = id,
                        op = "UPSERT",
                        version = 1,
                        deviceId = device,
                        ts = now,
                        payloadDigest = digest(sealed.ciphertext)
                    )
                )
                db.activityDao().insert(activity(vaultId, "ITEM_CREATED", id, device))
            }
        } finally {
            SecretBytes.wipe(sealed.ciphertext)
        }
        id
    }

    // ------------------------------------------------------------------
    // نوشتن — ویرایش
    // ------------------------------------------------------------------

    suspend fun updateItem(
        itemId: String,
        payload: ItemPayload,
        categoryId: String?,
        tagNames: List<String> = emptyList(),
        favorite: Boolean? = null
    ): Unit = withContext(io) {
        val dek = session.requireDek()
        val existing = db.vaultItemDao().getById(itemId)
            ?: throw VaultError.InvalidInput("item_id")
        if (existing.deletedAt != null) throw VaultError.InvalidInput("item_deleted")

        val type = ItemType.fromName(existing.type)
        val now = clock()
        val device = deviceIdentity.id()
        val newVersion = existing.version + 1
        val sealed = sealPayload(dek, itemId, type, payload)

        try {
            db.withTransaction {
                // نسخه‌ی قبلی → تاریخچه، و نگه‌داشتن حداکثر ۱۰ نسخه.
                db.itemRevisionDao().insert(
                    ItemRevisionEntity(
                        id = UUID.randomUUID().toString(),
                        itemId = itemId,
                        payload = existing.payload,
                        nonce = existing.nonce,
                        version = existing.version,
                        savedAt = existing.updatedAt,
                        deviceId = existing.lastWriterDevice
                    )
                )
                db.itemRevisionDao().trimTo(itemId, MAX_REVISIONS)

                db.vaultItemDao().upsert(
                    existing.copy(
                        categoryId = categoryId,
                        favorite = favorite ?: existing.favorite,
                        payload = sealed.ciphertext,
                        nonce = sealed.nonce,
                        payloadSchema = 1,
                        updatedAt = now,
                        lastPasswordChange = if (payload.password != null) now else existing.lastPasswordChange,
                        version = newVersion,
                        lastWriterDevice = device,
                        sortKey = SortKey.of(payload.title)
                    )
                )
                syncTags(existing.vaultId, itemId, tagNames)
                db.changeLogDao().insert(
                    ChangeLogEntity(
                        vaultId = existing.vaultId,
                        itemId = itemId,
                        op = "UPSERT",
                        version = newVersion,
                        deviceId = device,
                        ts = now,
                        payloadDigest = digest(sealed.ciphertext)
                    )
                )
                db.activityDao().insert(activity(existing.vaultId, "ITEM_UPDATED", itemId, device))
            }
        } finally {
            SecretBytes.wipe(sealed.ciphertext)
        }
    }

    suspend fun setFavorite(itemId: String, favorite: Boolean): Unit = withContext(io) {
        val existing = db.vaultItemDao().getById(itemId)
            ?: throw VaultError.InvalidInput("item_id")
        db.vaultItemDao().upsert(existing.copy(favorite = favorite))
    }

    // ------------------------------------------------------------------
    // Trash
    // ------------------------------------------------------------------

    suspend fun trash(itemId: String): Unit = withContext(io) {
        val now = clock()
        val device = deviceIdentity.id()
        db.withTransaction {
            val existing = db.vaultItemDao().getById(itemId)
                ?: return@withTransaction
            if (existing.deletedAt != null) return@withTransaction
            db.vaultItemDao().softDelete(itemId, now, now + TRASH_MILLIS)
            db.changeLogDao().insert(
                ChangeLogEntity(
                    vaultId = existing.vaultId,
                    itemId = itemId,
                    op = "DELETE",
                    version = existing.version,
                    deviceId = device,
                    ts = now
                )
            )
            db.activityDao().insert(activity(existing.vaultId, "ITEM_DELETED", itemId, device))
        }
    }

    suspend fun restore(itemId: String): Unit = withContext(io) {
        val now = clock()
        val device = deviceIdentity.id()
        db.withTransaction {
            val existing = db.vaultItemDao().getById(itemId)
                ?: return@withTransaction
            if (existing.deletedAt == null) return@withTransaction
            db.vaultItemDao().restore(itemId)
            db.changeLogDao().insert(
                ChangeLogEntity(
                    vaultId = existing.vaultId,
                    itemId = itemId,
                    op = "UPSERT",
                    version = existing.version + 1,
                    deviceId = device,
                    ts = now
                )
            )
            db.activityDao().insert(activity(existing.vaultId, "ITEM_RESTORED", itemId, device))
        }
    }

    // ------------------------------------------------------------------
    // حذف دائمی
    // ------------------------------------------------------------------

    suspend fun purge(itemId: String): Unit = withContext(io) {
        val now = clock()
        val device = deviceIdentity.id()
        db.withTransaction {
            val existing = db.vaultItemDao().getById(itemId)
                ?: return@withTransaction
            db.vaultItemDao().purge(itemId) // attachments/tags/revisions با FK CASCADE
            db.changeLogDao().insert(
                ChangeLogEntity(
                    vaultId = existing.vaultId,
                    itemId = itemId,
                    op = "PURGE",
                    version = existing.version,
                    deviceId = device,
                    ts = now
                )
            )
            db.activityDao().insert(activity(existing.vaultId, "ITEM_PURGED", itemId, device))
        }
    }

    /** حذف دائمی همه‌ی trashهای سررسید؛ برای MaintenanceWorker. */
    suspend fun purgeDue(): Int = withContext(io) {
        val now = clock()
        val due = db.vaultItemDao().idsDueForPurge(now)
        due.forEach { purge(it) }
        due.size
    }

    // ------------------------------------------------------------------
    // Vault row و seed (از فاز ۳ صدا زده می‌شود)
    // ------------------------------------------------------------------

    suspend fun ensureVaultRow(vaultId: String, name: String = "My Vault") = withContext(io) {
        if (db.vaultDao().getById(vaultId) == null) {
            db.vaultDao().upsert(
                VaultEntity(id = vaultId, name = name, createdAt = clock())
            )
        }
    }

    // ------------------------------------------------------------------
    // داخلی
    // ------------------------------------------------------------------

    private fun decryptAll(
        rows: List<VaultItemEntity>,
        tagsByItem: Map<String, List<TagAssignmentRow>>
    ): List<DecryptedItem> {
        val dek = session.requireDek()
        try {
            return rows.map { row ->
                val aad = Aad.item(row.id, row.type, row.payloadSchema)
                val bytes = VaultCrypto.open(dek, VaultCrypto.SealedBox(row.nonce, row.payload), aad)
                val payload = try {
                    ItemPayloadCodec.decode(bytes)
                } catch (t: Throwable) {
                    throw VaultError.CorruptedVault(t)
                } finally {
                    SecretBytes.wipe(bytes)
                }
                DecryptedItem(
                    id = row.id,
                    vaultId = row.vaultId,
                    type = ItemType.fromName(row.type),
                    categoryId = row.categoryId,
                    favorite = row.favorite,
                    payload = payload,
                    createdAt = row.createdAt,
                    updatedAt = row.updatedAt,
                    lastPasswordChange = row.lastPasswordChange,
                    version = row.version,
                    tags = tagsByItem[row.id].orEmpty()
                )
            }
        } finally {
            SecretBytes.wipe(dek)
        }
    }

    private fun sealPayload(
        dek: ByteArray,
        itemId: String,
        type: ItemType,
        payload: ItemPayload
    ): VaultCrypto.SealedBox {
        val bytes = ItemPayloadCodec.encode(payload)
        try {
            return VaultCrypto.seal(
                dek,
                bytes,
                Aad.item(itemId, type.name, payload.schema)
            )
        } finally {
            SecretBytes.wipe(bytes)
        }
    }

    /** یافتن/ساختن تگ‌ها و جایگزینی کامل تگ‌های آیتم. داخل تراکنش فراخوانی می‌شود. */
    private suspend fun syncTags(vaultId: String, itemId: String, tagNames: List<String>) {
        if (tagNames.isEmpty()) {
            db.tagDao().clearTagsForItem(itemId)
            return
        }
        val now = clock()
        val links = ArrayList<ItemTagEntity>(tagNames.size)
        val seen = HashSet<String>()
        tagNames.forEachIndexed { index, rawName ->
            val name = rawName.trim()
            if (name.isEmpty() || !seen.add(name.lowercase())) return@forEachIndexed
            val tag = db.tagDao().byName(vaultId, name)
                ?: TagEntity(
                    id = UUID.randomUUID().toString(),
                    vaultId = vaultId,
                    name = name,
                    colorHex = TAG_PALETTE[index % TAG_PALETTE.size],
                    createdAt = now
                ).also { db.tagDao().upsert(it) }
            links += ItemTagEntity(itemId = itemId, tagId = tag.id)
        }
        db.tagDao().replaceItemTags(itemId, links)
    }

    private fun activity(vaultId: String, event: String, itemId: String?, deviceId: String) =
        ActivityLogEntity(
            vaultId = vaultId,
            event = event,
            itemId = itemId,
            deviceId = deviceId,
            ts = clock()
        )

    private fun digest(ciphertext: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(ciphertext)
            .take(16).joinToString("") { "%02x".format(it) }
}
