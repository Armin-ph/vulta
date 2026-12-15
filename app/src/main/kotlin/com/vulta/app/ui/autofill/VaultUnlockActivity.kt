package com.vulta.app.ui.autofill

import android.content.Intent
import android.os.Bundle
import android.os.Parcelable
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.vulta.app.VultaApplication
import com.vulta.app.core.autofill.AutofillMatcher
import com.vulta.app.core.autofill.AutofillPage
import com.vulta.app.core.autofill.AutofillTarget
import com.vulta.app.core.session.SessionState
import com.vulta.app.core.util.Logx
import com.vulta.app.data.repo.toAuditItem
import com.vulta.app.data.repo.toTotpSecret
import com.vulta.app.di.AppGraph
import com.vulta.app.service.autofill.AutofillResponses
import com.vulta.app.service.autofill.FillIds
import com.vulta.app.service.autofill.VultaAutofillService
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Activity باز کردن قفل از مسیر Autofill (`FR-AFL-02`).
 *
 * پروتکل اندروید: سرویس Autofill یک Dataset با `setAuthentication(ids, sender,
 * presentation)` می‌دهد؛ وقتی کاربر روی آن می‌زند، این Activity باز می‌شود. بعد از احراز هویت
 * باید نتیجه را با `AutofillManager.EXTRA_AUTHENTICATION_RESULT` برگردانیم و
 * `finish()` کنیم تا سیستم همان فیلدها را با دادهٔ واقعی پر کند.
 *
 * ⚠️ قاعدهٔ «بعد از پر کردن، قفل برمی‌گردد»: قبل از `finish` نشست را می‌بندیم
 * (اگر تنظیم روشن باشد). دادهٔ واقعی همین حالا داخل پاسخ است، پس بستن نشست
 * چیزی را نمی‌شکند.
 *
 * ⚠️ اگر کاربر انصراف بدهد، `RESULT_CANCELED` می‌فرستیم و **هیچ** داده‌ای
 * برنمی‌گردانیم — حتی اگر لحظه‌ای باز شده باشد.
 */
class VaultUnlockActivity : FragmentActivity() {

    private lateinit var graph: AppGraph
    private lateinit var ids: FillIds
    private var target: AutofillTarget = AutofillTarget.Unknown
    private var finishing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // این صفحه ممکن است رمز و محتوای گاوصندوق را نشان دهد
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )

        graph = (application as VultaApplication).graph

        val parsedIds = readIds(intent)
        if (parsedIds == null || !parsedIds.usable) {
            Logx.e("autofill_unlock", "no-ids")
            cancel()
            return
        }
        ids = parsedIds
        target = readTarget(intent)

        setContent {
            VultaTheme {
                AutofillUnlockScreen(
                    targetLabel = targetLabel(),
                    onCancel = ::cancel
                )
            }
        }

        // مسیر رمز و بیومتریک هر دو در نهایت نشست را باز می‌کنند
        lifecycleScope.launch {
            graph.vaultSession.state.collect { state ->
                if (state is SessionState.Unlocked) complete()
            }
        }
    }

    private fun targetLabel(): String = when (val value = target) {
        is AutofillTarget.Web -> value.host
        is AutofillTarget.App -> value.packageName
        AutofillTarget.Unknown -> getString(com.vulta.app.R.string.autofill_unknown_target)
    }

    /** ساخت پاسخ نهایی و برگشت به اپ مبدأ. */
    private fun complete() {
        if (finishing) return
        finishing = true

        lifecycleScope.launch {
            val result = runCatching { buildAuthenticationResult() }
                .onFailure { error -> Logx.e("autofill_unlock", error::class.simpleName ?: "unknown") }
                .getOrNull()

            if (result != null) {
                setResult(
                    RESULT_OK,
                    Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, result)
                )
            } else {
                Logx.d("autofill_unlock", "empty-response")
                setResult(RESULT_CANCELED)
            }

            relockIfNeeded()
            finish()
        }
    }

    /**
     * `Dataset` برای یک آیتم، `FillResponse` وقتی چند حساب هست.
     *
     * چرا نه همیشه FillResponse؟ چون مستند پلتفرم مشخص می‌کند وقتی یک *Dataset*
     * احراز شده، نتیجه هم باید Dataset باشد. برگرداندن FillResponse در آن حالت
     * به رفتار ROMها وابسته می‌شود.
     */
    private suspend fun buildAuthenticationResult(): Parcelable? {
        val vaultId = graph.vaultSession.currentVaultId() ?: return null

        val items = graph.vaultRepository.observeItems(vaultId).first().map { it.toAuditItem() }
        val totpLinks = graph.totpRepository.observe(vaultId).first().map { it.toTotpSecret() }

        // صفحهٔ خالی کافی است: Matcher فقط به target نگاه می‌کند
        val page = AutofillPage(target = target, fields = emptyList())
        val candidates = AutofillMatcher.match(page, items, totpLinks)

        return AutofillResponses.buildAuthenticationResult(this, ids, candidates)
    }

    private suspend fun relockIfNeeded() {
        val lockAfter = runCatching { graph.settingsStore.settings.first().lockAfterAutofill }
            .getOrDefault(true)
        if (lockAfter) graph.lockController.lockNow()
    }

    private fun cancel() {
        if (finishing) return
        finishing = true
        setResult(RESULT_CANCELED)
        finish()
    }

    /**
     * اگر کاربر با Back بیرون رفت و `complete` اجرا نشد، پاسخ «لغو» بفرستیم تا
     * سیستم منتظر نماند.
     */
    override fun onDestroy() {
        if (!finishing && isFinishing) {
            finishing = true
            setResult(RESULT_CANCELED)
        }
        super.onDestroy()
    }

    // ------------------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun readIds(intent: Intent?): FillIds? {
        val source = intent ?: return null
        val raw = source.getParcelableArrayExtra(EXTRA_IDS) ?: return null
        val roles = source.getIntArrayExtra(EXTRA_ROLES) ?: IntArray(0)

        var username: AutofillId? = null
        var password: AutofillId? = null
        var otp: AutofillId? = null

        for (index in raw.indices) {
            val id = raw[index] as? AutofillId ?: continue
            when (roles.getOrNull(index)) {
                VultaAutofillService.ROLE_USERNAME -> username = id
                VultaAutofillService.ROLE_PASSWORD -> password = id
                VultaAutofillService.ROLE_OTP -> otp = id
            }
        }
        return FillIds(username = username, password = password, otp = otp)
    }

    private fun readTarget(intent: Intent?): AutofillTarget {
        val host = intent?.getStringExtra(EXTRA_WEB_HOST)
        if (!host.isNullOrBlank()) return AutofillTarget.Web(host)

        val packageName = intent?.getStringExtra(EXTRA_PACKAGE)
        if (!packageName.isNullOrBlank()) {
            return AutofillTarget.App(
                packageName = packageName,
                appKey = AutofillMatcher.appKeyOf(packageName)
            )
        }
        return AutofillTarget.Unknown
    }

    companion object {
        const val EXTRA_IDS = "com.vulta.app.extra.AUTOFILL_IDS"
        const val EXTRA_ROLES = "com.vulta.app.extra.AUTOFILL_ROLES"
        const val EXTRA_WEB_HOST = "com.vulta.app.extra.AUTOFILL_WEB_HOST"
        const val EXTRA_PACKAGE = "com.vulta.app.extra.AUTOFILL_PACKAGE"
    }
}
