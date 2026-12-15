package com.vulta.app.service.autofill

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Parcelable
import android.service.autofill.Dataset
import android.service.autofill.FillResponse
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import com.vulta.app.R
import com.vulta.app.core.autofill.AutofillCandidate
import com.vulta.app.core.autofill.MatchReason
import com.vulta.app.core.totp.TotpEngine

/**
 * شناسهٔ سه فیلدی که پر می‌کنیم.
 *
 * جدا از [com.vulta.app.core.autofill.FieldClassifier.SelectedFields] است چون آن
 * یکی مدل خالص (بدون اندروید) است و این یکی `AutofillId` واقعی پلتفرم.
 */
data class FillIds(
    val username: AutofillId? = null,
    val password: AutofillId? = null,
    val otp: AutofillId? = null
) {
    /** بدون نام کاربری و رمز، Datasetی برای ساختن وجود ندارد. */
    val usable: Boolean get() = username != null || password != null

    /** شناسه‌های غیرخالی — برای احراز هویت Dataset. */
    fun all(): Array<AutofillId> = listOfNotNull(username, password, otp).toTypedArray()
}

/**
 * ساخت `FillResponse` — تنها جایی که پاسخ Autofill تولید می‌شود.
 *
 * دو مسیر، و هر دو این‌جا هستند تا سرویس و Activity بازکردن قفل **دقیقاً یک**
 * منطق داشته باشند:
 *  • [buildUnlockResponse] وقتی گاوصندوق قفل است: یک Dataset بدون هیچ مقداری که
 *    `setAuthentication` را به [com.vulta.app.ui.autofill.VaultUnlockActivity]
 *    وصل می‌کند. دادهٔ واقعی فقط بعد از احراز هویت می‌رسد.
 *  • [buildFillResponse] وقتی باز است: یک Dataset برای هر آیتم منطبق.
 *
 * ⚠️ رمزها فقط داخل مقدار `Dataset` می‌روند و هیچ‌جا لاگ نمی‌شوند.
 */
object AutofillResponses {

    const val REQUEST_UNLOCK = 2601

    /**
     * پاسخ «باز کردن Vulta».
     *
     * از `setAuthentication(AutofillId[], IntentSender, RemoteViews)` (سه‌آرگومانی،
     * API 26) استفاده می‌کنیم، نه نسخهٔ قدیمی که مقدار می‌خواست.
     *
     * چرا مهم است: نسخهٔ قدیمی مجبورمان می‌کرد مقدار ساختگی («••••••») بگذاریم و
     * همان مقدار، لحظه‌ای می‌توانست روی فیلد بنشیند. حالا هیچ داده‌ای — نه واقعی و
     * نه ساختگی — قبل از احراز هویت به فرم نمی‌رود؛ فقط خودِ فهرست شناسه‌ها.
     */
    fun buildUnlockResponse(
        context: Context,
        ids: FillIds,
        unlockIntent: Intent
    ): FillResponse? {
        val fieldIds = ids.all()
        if (fieldIds.isEmpty()) return null

        // FLAG_MUTABLE لازم است: سیستم نتیجه را به همین Intent اضافه می‌کند.
        // Intent صریح است، پس خطر «mutable implicit» وجود ندارد.
        val intentSender = PendingIntent.getActivity(
            context,
            REQUEST_UNLOCK,
            unlockIntent,
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_MUTABLE
        ).intentSender

        val presentation = presentation(
            context = context,
            title = context.getString(R.string.autofill_unlock_dataset_title),
            subtitle = context.getString(R.string.autofill_unlock_dataset_subtitle)
        )

        // احراز هویت در سطح Dataset: «Dataset.Builder» فقط نسخهٔ یک‌آرگومانی دارد
        // (سه‌آرگومانی مال FillResponse.Builder است و API 33+). سیستم برای هر
        // Dataset حداقل یک مقدار می‌خواهد، پس متن خالی می‌گذاریم — قبل از احراز
        // هویت هیچ‌چیز اعمال نمی‌شود (لمس = باز کردن قفل) و بعد از آن، نتیجهٔ
        // پرشدهٔ VaultUnlockActivity جایگزین کل Dataset می‌شود.
        val unlock = Dataset.Builder(presentation)
        fieldIds.forEach { id -> unlock.setValue(id, AutofillValue.forText("")) }
        val dataset = unlock.setAuthentication(intentSender).build()

        return FillResponse.Builder()
            .addDataset(dataset)
            .build()
    }

    /**
     * @param now زمان حال برای محاسبهٔ کد TOTP
     * @return `null` اگر هیچ Candidate قابل‌استفاده‌ای نبود.
     */
    fun buildFillResponse(
        context: Context,
        ids: FillIds,
        candidates: List<AutofillCandidate>,
        now: Long = System.currentTimeMillis()
    ): FillResponse? {
        if (!ids.usable) return null

        val response = FillResponse.Builder()
        var added = 0
        for (candidate in candidates) {
            val dataset = buildDataset(context, candidate, ids, now) ?: continue
            response.addDataset(dataset)
            added++
        }
        return if (added == 0) null else response.build()
    }

    /**
     * نتیجهٔ احراز هویت برای `EXTRA_AUTHENTICATION_RESULT`.
     *
     * مستند رسمی پلتفرم می‌گوید این extra «یا یک `FillResponse` کامل است یا یک
     * `Dataset` کامل — بسته به اینکه چه چیزی احراز می‌شود»:
     *
     * > Intent extra: The result of an authentication operation. It is either a
     * > fully populated FillResponse or a fully populated Dataset if a response
     * > or a dataset is being authenticated respectively.
     *
     * ما Dataset را احراز می‌کنیم، پس حالت «یک آیتم» دقیقاً `Dataset` برمی‌گرداند
     * (وفادار به مستند و سازگار با همهٔ ROMها). ولی اگر چند حساب برای همان سایت
     * باشد، برگرداندن یک Dataset یعنی **انتخاب بی‌صدای یکی از آن‌ها**؛ آن‌وقت
     * `FillResponse` می‌فرستیم تا کاربر خودش انتخاب کند. این تنها جایی است که
     * به حالت دوم پناه می‌بریم و دلیلش نگه‌داشتن انتخاب کاربر است.
     *
     * @return `null` اگر هیچ Candidate قابل‌استفاده‌ای نبود (یعنی «لغو»).
     */
    fun buildAuthenticationResult(
        context: Context,
        ids: FillIds,
        candidates: List<AutofillCandidate>,
        now: Long = System.currentTimeMillis()
    ): Parcelable? {
        if (!ids.usable) return null

        val datasets = candidates.mapNotNull { buildDataset(context, it, ids, now) }
        return when (datasets.size) {
            0 -> null
            1 -> datasets.first()
            else -> FillResponse.Builder().apply {
                datasets.forEach { addDataset(it) }
            }.build()
        }
    }

    private fun buildDataset(
        context: Context,
        candidate: AutofillCandidate,
        ids: FillIds,
        now: Long
    ): Dataset? {
        val builder = Dataset.Builder(
            presentation(
                context = context,
                title = candidate.title,
                subtitle = subtitleFor(context, candidate)
            )
        )

        var values = 0
        if (ids.username != null && !candidate.username.isNullOrBlank()) {
            builder.setValue(ids.username, AutofillValue.forText(candidate.username))
            values++
        }
        if (ids.password != null && candidate.password != null) {
            builder.setValue(ids.password, AutofillValue.forText(candidate.password))
            values++
        }
        if (ids.otp != null && !candidate.totpSecretBase32.isNullOrBlank()) {
            val code = runCatching {
                TotpEngine.code(
                    secretBase32 = candidate.totpSecretBase32,
                    timeMillis = now,
                    config = TotpEngine.Config(
                        digits = candidate.totpDigits,
                        period = candidate.totpPeriod,
                        algorithm = TotpEngine.Algorithm.fromName(candidate.totpAlgorithm)
                    ).sanitized()
                )
            }.getOrNull()
            if (code != null) {
                builder.setValue(ids.otp, AutofillValue.forText(code))
                values++
            }
        }

        if (values == 0) return null
        return builder.build()
    }

    private fun subtitleFor(context: Context, candidate: AutofillCandidate): String {
        val parts = ArrayList<String>(3)
        candidate.username?.takeIf { it.isNotBlank() }?.let(parts::add)

        when (candidate.reason) {
            MatchReason.DOMAIN -> Unit
            MatchReason.SUBDOMAIN -> parts += context.getString(R.string.autofill_reason_subdomain)
            MatchReason.APP_NAME -> parts += context.getString(R.string.autofill_reason_app)
            MatchReason.NO_DOMAIN -> parts += context.getString(R.string.autofill_reason_no_domain)
        }

        if (!candidate.totpSecretBase32.isNullOrBlank()) {
            parts += context.getString(R.string.autofill_reason_otp)
        }

        return if (parts.isEmpty()) {
            context.getString(R.string.autofill_reason_no_username)
        } else {
            parts.joinToString(" · ")
        }
    }

    private fun presentation(context: Context, title: String, subtitle: String): RemoteViews =
        RemoteViews(context.packageName, R.layout.autofill_dataset).apply {
            setTextViewText(R.id.autofill_item_title, title)
            setTextViewText(R.id.autofill_item_subtitle, subtitle)
        }
}
