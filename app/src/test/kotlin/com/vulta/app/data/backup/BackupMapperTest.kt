package com.vulta.app.data.backup

import com.google.common.truth.Truth.assertThat
import com.vulta.app.core.backup.BackupCategory
import com.vulta.app.core.backup.BackupItem
import com.vulta.app.core.backup.BackupPayload
import com.vulta.app.core.backup.BackupTag
import com.vulta.app.core.backup.BackupTotp
import com.vulta.app.core.backup.BackupVault
import com.vulta.app.core.crypto.Base64Codec
import org.junit.Test

/**
 * تست قواعد پاک‌سازی فایل بکاپ (`BackupMapper.sanitize`).
 *
 * چرا لازم است؟ فایل بکاپ از بیرون می‌آید و ممکن است دستکاری‌شده باشد. اگر
 * شناسه‌ی تکراری یا ارجاع به دسته‌ی ناموجود مستقیم به دیتابیس برود، در بهترین
 * حالت کلید خارجی می‌شکند و در بدترین حالت آیتم بی‌دسته ثبت می‌شود.
 */
class BackupMapperTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `duplicate categories and tags are collapsed`() {
        val payload = base(
            categories = listOf(category("cat-1"), category("cat-1", name = "dup")),
            tags = listOf(tag("tag-1"), tag("tag-1", name = "dup"))
        )

        val clean = BackupMapper.sanitize(payload)

        assertThat(clean.categories).hasSize(1)
        assertThat(clean.categories.first().name).isEqualTo("Work")
        assertThat(clean.tags).hasSize(1)
        assertThat(clean.tags.first().name).isEqualTo("work")
    }

    @Test
    fun `duplicate items are collapsed and the first one wins`() {
        val payload = base(
            items = listOf(item("item-1", version = 1), item("item-1", version = 9))
        )

        val clean = BackupMapper.sanitize(payload)

        assertThat(clean.items).hasSize(1)
        assertThat(clean.items.first().version).isEqualTo(1)
    }

    @Test
    fun `a missing category reference becomes null instead of a broken foreign key`() {
        val payload = base(items = listOf(item("item-1", categoryId = "ghost")))

        val clean = BackupMapper.sanitize(payload)

        assertThat(clean.items.first().categoryId).isNull()
    }

    @Test
    fun `unknown tag links are dropped and duplicates removed`() {
        val payload = base(
            items = listOf(item("item-1", tags = listOf("tag-1", "ghost", "tag-1")))
        )

        val clean = BackupMapper.sanitize(payload)

        assertThat(clean.items.first().tags).containsExactly("tag-1")
    }

    @Test
    fun `a totp pointing at a missing item is kept but unlinked`() {
        val payload = base(
            items = listOf(item("item-1")),
            totp = listOf(totp("totp-1", itemId = "ghost"), totp("totp-2", itemId = "item-1"))
        )

        val clean = BackupMapper.sanitize(payload)

        assertThat(clean.totp).hasSize(2)
        assertThat(clean.totp[0].itemId).isNull()
        assertThat(clean.totp[1].itemId).isEqualTo("item-1")
    }

    @Test
    fun `a healthy payload is left untouched`() {
        val payload = base(
            items = listOf(item("item-1", categoryId = "cat-1", tags = listOf("tag-1")))
        )

        val clean = BackupMapper.sanitize(payload)

        assertThat(clean).isEqualTo(payload)
    }

    // ------------------------------------------------------------------

    private fun base(
        items: List<BackupItem> = emptyList(),
        categories: List<BackupCategory> = listOf(category("cat-1")),
        tags: List<BackupTag> = listOf(tag("tag-1")),
        totp: List<BackupTotp> = emptyList()
    ) = BackupPayload(
        createdAt = now,
        appVersion = "1.0.0",
        vault = BackupVault(id = "vault-1", name = "My Vault", createdAt = now),
        keys = null,
        items = items,
        categories = categories,
        tags = tags,
        totp = totp,
        settings = null
    )

    private fun item(
        id: String,
        version: Int = 1,
        categoryId: String? = null,
        tags: List<String> = emptyList()
    ) = BackupItem(
        id = id,
        type = "WEBSITE",
        categoryId = categoryId,
        payload = Base64Codec.encode(ByteArray(32)),
        nonce = Base64Codec.encode(ByteArray(12)),
        createdAt = now,
        updatedAt = now,
        version = version,
        lastWriter = "device-1",
        tags = tags
    )

    private fun category(id: String, name: String = "Work") = BackupCategory(
        id = id,
        name = name,
        colorHex = "#2E7BFF",
        iconKey = "briefcase",
        createdAt = now
    )

    private fun tag(id: String, name: String = "work") = BackupTag(
        id = id,
        name = name,
        colorHex = "#2E7BFF",
        createdAt = now
    )

    private fun totp(id: String, itemId: String?) = BackupTotp(
        id = id,
        itemId = itemId,
        issuer = Base64Codec.encode(ByteArray(16)),
        account = Base64Codec.encode(ByteArray(16)),
        secret = Base64Codec.encode(ByteArray(16)),
        nonce = Base64Codec.encode(ByteArray(12)),
        createdAt = now,
        updatedAt = now
    )
}
