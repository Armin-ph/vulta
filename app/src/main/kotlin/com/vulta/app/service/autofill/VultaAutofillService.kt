package com.vulta.app.service.autofill

import android.app.assist.AssistStructure
import android.content.Intent
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import com.vulta.app.VultaApplication
import com.vulta.app.core.autofill.AutofillMatcher
import com.vulta.app.core.autofill.AutofillTarget
import com.vulta.app.core.autofill.FieldClassifier
import com.vulta.app.core.util.Logx
import com.vulta.app.data.repo.toAuditItem
import com.vulta.app.data.repo.toTotpSecret
import com.vulta.app.ui.autofill.VaultUnlockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * سرویس Autofill اندروید (`FR-AFL-01..05`).
 *
 * جریان کار:
 *  ۱. `AssistStructure` خوانده می‌شود → فیلدهای فرم و دامنهٔ وب/نام بستهٔ اپ.
 *  ۲. نقش فیلدها تشخیص داده می‌شود (نام کاربری/رمز/کد یک‌بارمصرف).
 *  ۳. گاوصندوق قفل است → Dataset «باز کردن Vulta» با احراز هویت (IntentSender)
 *     برمی‌گردد و کار به [VaultUnlockActivity] می‌رود.
 *  ۴. باز است → آیتم‌های منطبق می‌آیند و Dataset ساخته می‌شود.
 *
 * **قاعدهٔ ضد فیشینگ:** در فرم وب فقط آیتمی پیشنهاد می‌شود که دامنه‌اش با دامنهٔ
 * صفحه یکی باشد (یا همان eTLD+1). آیتم بدون آدرس در فرم وب پیشنهاد **نمی‌شود**.
 *
 * ⚠️ هیچ رمزی در لاگ نمی‌رود؛ لاگ فقط شمارش و وضعیت دارد.
 */
class VultaAutofillService : AutofillService() {

    /** خواندن دیتابیس و رمزگشایی نباید رشتهٔ اصلی را بلاک کند. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess(null)
            return
        }

        var cancelled = false
        cancellationSignal.setOnCancelListener { cancelled = true }

        scope.launch {
            val response = runCatching { buildResponse(structure) }
                .onFailure { error ->
                    Logx.e("autofill_fill", error::class.simpleName ?: "unknown")
                }
                .getOrNull()

            // اگر سیستم درخواست را لغو کرده باشد، پاسخ دادنش خطای پروتکل است
            if (cancelled) return@launch
            callback.onSuccess(response)
        }
    }

    private suspend fun buildResponse(structure: AssistStructure): FillResponse? {
        val parsed = AutofillStructureReader.read(structure)
        val selected = FieldClassifier.select(parsed.page)

        if (!selected.isFillable) {
            Logx.d("autofill_fill", "no-fields")
            return null
        }

        val ids = FillIds(
            username = parsed.autofillIdOf(selected.username),
            password = parsed.autofillIdOf(selected.password),
            otp = parsed.autofillIdOf(selected.otp)
        )
        if (!ids.usable) return null

        val graph = (application as VultaApplication).graph
        val settings = graph.settingsStore.settings.first()
        if (!settings.autofillEnabled) {
            Logx.d("autofill_fill", "disabled")
            return null
        }

        val vaultId = graph.vaultSession.currentVaultId()
        if (vaultId == null) {
            if (!graph.keyManager.hasVault()) return null
            Logx.d("autofill_fill", "locked")
            return AutofillResponses.buildUnlockResponse(
                context = this,
                ids = ids,
                unlockIntent = unlockIntent(parsed, ids)
            )
        }

        val items = graph.vaultRepository.observeItems(vaultId).first()
            .map { it.toAuditItem() }
        val totpLinks = graph.totpRepository.observe(vaultId).first()
            .map { it.toTotpSecret() }

        val candidates = AutofillMatcher.match(parsed.page, items, totpLinks)
        Logx.d("autofill_fill", "candidates=${candidates.size}")

        val response = AutofillResponses.buildFillResponse(this, ids, candidates)

        /*
         * «بعد از پر کردن، قفل برمی‌گردد» (معیار پذیرش فاز ۸).
         *
         * مقادیر همین حالا داخل Dataset هستند و سیستم بدون ما پرشان می‌کند، پس
         * قفل‌کردن نشست این‌جا چیزی را نمی‌شکند — فقط مطمئن می‌شویم گاوصندوق
         * باز نمی‌ماند. تنظیم `lockAfterAutofill` اجازهٔ خاموش‌کردنش را می‌دهد.
         */
        if (response != null && settings.lockAfterAutofill) {
            graph.lockController.lockNow()
        }

        return response
    }

    /**
     * Intent بازکردن قفل.
     *
     * فقط شناسه‌ها و مقصد می‌روند، نه کل `AssistStructure`: ساختار فرم می‌تواند
     * از سقف Binder (۱ مگابایت) بگذرد و `PendingIntent` با
     * `TransactionTooLarge` بشکند.
     */
    private fun unlockIntent(
        parsed: AutofillStructureReader.ParsedForm,
        ids: FillIds
    ): Intent {
        val order = ArrayList<AutofillId>(3)
        val roles = ArrayList<Int>(3)

        ids.username?.let { order += it; roles += ROLE_USERNAME }
        ids.password?.let { order += it; roles += ROLE_PASSWORD }
        ids.otp?.let { order += it; roles += ROLE_OTP }

        return Intent(this, VaultUnlockActivity::class.java).apply {
            putExtra(VaultUnlockActivity.EXTRA_IDS, order.toTypedArray())
            putExtra(VaultUnlockActivity.EXTRA_ROLES, roles.toIntArray())
            when (val target = parsed.page.target) {
                is AutofillTarget.Web ->
                    putExtra(VaultUnlockActivity.EXTRA_WEB_HOST, target.host)

                is AutofillTarget.App ->
                    putExtra(VaultUnlockActivity.EXTRA_PACKAGE, target.packageName)

                AutofillTarget.Unknown -> Unit
            }
        }
    }

    /**
     * Save Info (FR-AFL-04) عمداً پیاده نشده — در `docs/09` فاز ۸ آن را «۱٫۱»
     * علامت زده‌اند.
     *
     * تا آن موقع هیچ چیزی ذخیره نمی‌کنیم و هیچ رمزی از فرم نمی‌خوانیم؛ ذخیرهٔ
     * نیمه‌کارهٔ رمز بدتر از ذخیره‌نکردن است.
     */
    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        Logx.d("autofill_save", "ignored")
        callback.onSuccess()
    }

    companion object {
        const val ROLE_USERNAME = 0
        const val ROLE_PASSWORD = 1
        const val ROLE_OTP = 2
    }
}
