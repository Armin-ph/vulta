package com.vulta.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.util.UUID

private val Context.deviceDataStore by preferencesDataStore(name = "vulta_device")

/**
 * شناسه‌ی پایدار دستگاه (UUID) — برای `last_writer_device`، change_log و
 * activity_log. یک بار تولید و تا پاک شدن داده‌ی اپ ثابت می‌ماند.
 *
 * عمداً شامل هیچ داده‌ی حساس نیست و برای Sync قابل اشتراک است.
 */
class DeviceIdentityStore(private val context: Context) {

    private val KEY_DEVICE_ID = stringPreferencesKey("device_id")

    suspend fun id(): String {
        val current = context.deviceDataStore.data.first()[KEY_DEVICE_ID]
        if (current != null) return current
        // edit اتمیک است؛ حتی با دو فراخوانی هم‌زمان فقط یک UUID ثبت می‌شود.
        context.deviceDataStore.edit { prefs ->
            if (prefs[KEY_DEVICE_ID] == null) {
                prefs[KEY_DEVICE_ID] = UUID.randomUUID().toString()
            }
        }
        return context.deviceDataStore.data.first()[KEY_DEVICE_ID]!!
    }
}
