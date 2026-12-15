package com.vulta.app.data.repo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.vulta.app.core.crypto.SecretBytes
import com.vulta.app.core.session.VaultSession
import com.vulta.app.data.db.VultaDatabase
import com.vulta.app.data.model.ItemType
import com.vulta.app.data.model.payload.ItemPayload
import com.vulta.app.data.prefs.DeviceIdentityStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * تست یکپارچگی روی دستگاه: DB در حافظه + رمزنگاری واقعی.
 * سناریوی کامل: ساخت آیتم → خواندن رمزگشایی‌شده → ویرایش (نسخه + تاریخچه) →
 * علاقه‌مندی → trash → بازگردانی → حذف دائمی با پاکسازی cascade.
 */
@RunWith(AndroidJUnit4::class)
class VaultRepositoryInstrumentedTest {

    private lateinit var db: VultaDatabase
    private lateinit var session: VaultSession
    private lateinit var repository: VaultRepository
    private var vaultId: String = ""

    @Before
    fun setUp(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VultaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        session = VaultSession()
        repository = VaultRepository(
            db = db,
            session = session,
            deviceIdentity = DeviceIdentityStore(context),
            clock = { System.currentTimeMillis() }
        )

        vaultId = "test-vault"
        db.vaultDao().upsert(
            com.vulta.app.data.db.entity.VaultEntity(
                id = vaultId,
                name = "Test Vault",
                createdAt = System.currentTimeMillis()
            )
        )
        // نشست باز با DEK واقعی (همان مسیر برنامه).
        session.unlock(vaultId, SecretBytes.randomKey())
    }

    @After
    fun tearDown() {
        db.close()
        session.lock()
    }

    @Test
    fun createReadUpdateTrashRestorePurgeLifecycle() = runBlocking {
        // --- ساخت ---
        val payload = ItemPayload(
            title = "بانک ملی",
            username = "armin",
            password = "secret-رمز-123",
            url = "https://bank.example.ir"
        )
        val itemId = repository.createItem(
            vaultId = vaultId,
            type = ItemType.BANKING,
            payload = payload,
            categoryId = null,
            tagNames = listOf("مهم", "Work")
        )

        // ciphertext در DB — نه plaintext
        val row = db.vaultItemDao().getById(itemId)!!
        val rowText = row.payload.decodeToString()
        assertThat(rowText.contains("secret-رمز")).isFalse()
        assertThat(rowText.contains("بانک")).isFalse()
        assertThat(row.version).isEqualTo(1)

        // --- خواندن رمزگشایی‌شده ---
        val loaded = repository.getById(itemId)!!
        assertThat(loaded.payload.title).isEqualTo("بانک ملی")
        assertThat(loaded.payload.password).isEqualTo("secret-رمز-123")
        assertThat(loaded.type).isEqualTo(ItemType.BANKING)
        assertThat(loaded.tags.map { it.name }).containsExactly("مهم", "Work")

        // --- ویرایش: نسخه‌ی قبلی به تاریخچه می‌رود ---
        repository.updateItem(
            itemId = itemId,
            payload = payload.copy(password = "new-password-456"),
            categoryId = null
        )
        val v2 = repository.getById(itemId)!!
        assertThat(v2.payload.password).isEqualTo("new-password-456")
        assertThat(v2.version).isEqualTo(2)
        val revisions = db.itemRevisionDao().forItem(itemId)
        assertThat(revisions).hasSize(1)
        assertThat(revisions.first().version).isEqualTo(1)

        // --- trash و بازگردانی ---
        repository.trash(itemId)
        assertThat(repository.getById(itemId)).isNull() // لیست زنده نمی‌بیند
        assertThat(db.vaultItemDao().getById(itemId)!!.deletedAt).isNotNull()

        repository.restore(itemId)
        assertThat(repository.getById(itemId)).isNotNull()

        // --- حذف دائمی + cascade ---
        repository.purge(itemId)
        assertThat(db.vaultItemDao().getById(itemId)).isNull()
        assertThat(db.itemRevisionDao().forItem(itemId)).isEmpty()
        assertThat(db.tagDao().forVault(vaultId)).isNotEmpty() // تگ‌ها سر جایشان
    }

    @Test
    fun itemTagsAreReplacedOnEdit() = runBlocking {
        val payload = ItemPayload(title = "t")
        val itemId = repository.createItem(vaultId, ItemType.NOTE, payload, null, tagNames = listOf("a", "b"))

        repository.updateItem(itemId, payload, null, tagNames = listOf("b", "c"))

        val loaded = repository.getById(itemId)!!
        assertThat(loaded.tags.map { it.name }).containsExactly("b", "c")
        // تگ a حذف شده، تگ‌های بی‌پیوند (a) در جدول tag می‌مانند — پاکسازی با MaintenanceWorker.
    }

    @Test
    fun lockedSessionPreventsReading() = runBlocking {
        val itemId = repository.createItem(vaultId, ItemType.NOTE, ItemPayload(title = "x"), null)
        session.lock()

        val error = runCatching { repository.getById(itemId) }.exceptionOrNull()
        assertThat(error).isInstanceOf(com.vulta.app.core.VaultError.Locked::class.java)
    }

    @Test
    fun purgeDueRemovesExpiredTrash() = runBlocking {
        val itemId = repository.createItem(vaultId, ItemType.NOTE, ItemPayload(title = "x"), null)
        repository.trash(itemId)

        // سررسید گذشته: purgeAfter < now
        val row = db.vaultItemDao().getById(itemId)!!
        db.vaultItemDao().softDelete(itemId, row.deletedAt!!, row.purgeAfter!! - 1)

        val purged = repository.purgeDue()

        assertThat(purged).isAtLeast(1)
        assertThat(db.vaultItemDao().getById(itemId)).isNull()
    }
}
