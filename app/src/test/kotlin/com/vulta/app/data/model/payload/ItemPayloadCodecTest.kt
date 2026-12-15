package com.vulta.app.data.model.payload

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * تست‌های JVM برای کدک payload و کلید مرتب‌سازی.
 * (JSON روی JVM کاملاً قابل تست است — همین کد روی دستگاه هم اجرا می‌شود.)
 */
class ItemPayloadCodecTest {

    @Test
    fun `encode-decode round-trip keeps all fields`() {
        val payload = ItemPayload(
            title = "بانک تجاری — حساب اصلی",
            username = "armin@example.com",
            password = "p@ss و رد 123!",
            url = "https://bank.example.ir/login",
            notes = "یادداشت چند\nخطی",
            customFields = listOf(
                CustomField("Recovery PIN", "4821", sensitive = true),
                CustomField("Landing", "https://x.example", kind = "URL")
            )
        )

        val decoded = ItemPayloadCodec.decode(ItemPayloadCodec.encode(payload))

        assertThat(decoded).isEqualTo(payload)
        assertThat(decoded.schema).isEqualTo(1)
    }

    @Test
    fun `unknown keys are ignored for forward compatibility`() {
        // خروجی یک نسخه‌ی فرضی آینده با فیلد جدید — نباید کرش کند.
        val futureJson = """
            {"schema":1,"title":"Google","futureField":"x","username":"u"}
        """.trimIndent()

        val decoded = ItemPayloadCodec.decode(futureJson.toByteArray(Charsets.UTF_8))

        assertThat(decoded.title).isEqualTo("Google")
        assertThat(decoded.username).isEqualTo("u")
    }

    @Test
    fun `missing optional fields decode to null`() {
        val decoded = ItemPayloadCodec.decode("""{"schema":1,"title":"Only"}""".toByteArray())

        assertThat(decoded.password).isNull()
        assertThat(decoded.customFields).isEmpty()
        assertThat(decoded.attachmentIds).isEmpty()
    }

    @Test
    fun `explicit nulls are not written into json`() {
        val json = ItemPayloadCodec.json
            .encodeToString(ItemPayload.serializer(), ItemPayload(title = "t"))

        // encodeDefaults=true ولی explicitNulls=false → nullها نوشته نمی‌شوند.
        assertThat(json).doesNotContain("\"password\":")
        assertThat(json).contains("\"schema\":1")
    }

    @Test
    fun `multiline and unicode survive the round-trip`() {
        val payload = ItemPayload(
            title = "🔐 کلید",
            notes = "line1\nline2\ttab — یِ شُ کَ"
        )

        val decoded = ItemPayloadCodec.decode(ItemPayloadCodec.encode(payload))

        assertThat(decoded.title).isEqualTo(payload.title)
        assertThat(decoded.notes).isEqualTo(payload.notes)
    }

    @Test
    fun `sort key normalizes case and whitespace`() {
        assertThat(SortKey.of("  Google   Drive ")).isEqualTo("google drive")
        assertThat(SortKey.of("بانک")).isEqualTo("بانک")
        assertThat(SortKey.of("   ")).isEqualTo("~")
    }
}
