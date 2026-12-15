package com.vulta.app.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * تست migration — نسخه‌ی ۱ اولین اسکیماست؛ فعلاً فقط «ساخت از صفر» را می‌سنجد.
 *
 * با هر migration آینده (MIGRATION_1_2 و ...) این کلاس الگوی اصلی می‌شود:
 *   helper.createDatabase(name, 1) → داده‌ی آزمایشی → helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2)
 *
 * ⚠️ نیازمند schemas/1.json — بعد از اولین کامپایل موفق (KSP) ساخته می‌شود و
 * از مسیر app/schemas به assetهای androidTest اضافه شده است.
 */
@RunWith(AndroidJUnit4::class)
class VultaDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        VultaDatabase::class.java
    )

    @Test
    fun schema1_canBeCreatedFromScratch() {
        val dbName = "migration-test.db"

        // ساخت با اسکیمای ۱ و اجرای یک کوئری ساده روی هر جدول اصلی.
        val db = helper.createDatabase(dbName, 1)

        db.execSQL(
            """
            INSERT INTO vault (id, name, created_at, schema_version)
            VALUES ('v-1', 'My Vault', 1700000000000, 1)
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO category (id, vault_id, name, color_hex, icon_key, sort_order, is_system, created_at)
            VALUES ('sys.bank', 'v-1', 'بانک', '#2E7BFF', 'bank', 0, 1, 1700000000000)
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO vault_item (id, vault_id, type, payload, nonce, created_at, updated_at, version, last_writer_device)
            VALUES ('i-1', 'v-1', 'WEBSITE', x'00', x'000000000000000000000000', 1700000000000, 1700000000000, 1, 'dev-1')
            """.trimIndent()
        )

        // اگر جداول/ایندکس‌ها با اسکیمای ثبت‌شده نمی‌خواندند، همین خطا می‌داد.
        db.execSQL("SELECT COUNT(*) FROM vault_item WHERE vault_id = 'v-1' AND deleted_at IS NULL")
        db.close()
    }
}
