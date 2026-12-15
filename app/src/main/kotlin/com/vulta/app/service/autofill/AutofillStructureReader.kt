package com.vulta.app.service.autofill

import android.app.assist.AssistStructure
import android.os.Build
import android.view.View
import android.view.autofill.AutofillId
import com.vulta.app.core.autofill.AutofillPage
import com.vulta.app.core.autofill.AutofillTarget
import com.vulta.app.core.autofill.AutofillTargets
import com.vulta.app.core.autofill.FieldSpec

/**
 * خواندن `AssistStructure` و تبدیلش به مدل خالص [AutofillPage].
 *
 * این کلاس تنها نقطهٔ تماس منطق Autofill با اندروید است؛ هر تصمیمی (کدام فیلد
 * چیست، کدام آیتم پیشنهاد شود) بیرون از این‌جا گرفته می‌شود تا تست‌پذیر باشد.
 */
object AutofillStructureReader {

    /** نتیجهٔ خواندن: مدل خالص + نگاشت شناسهٔ محلی به [AutofillId] واقعی. */
    class ParsedForm(
        val page: AutofillPage,
        val ids: Map<Int, AutofillId>
    ) {
        val target: AutofillTarget get() = page.target

        /**
         * شناسهٔ واقعی یک فیلد انتخاب‌شده.
         *
         * مقایسه با **همان نمونهای** که `select` برگردانده (identity)، نه با
         * برابری داده‌ای: دو فیلد می‌توانند `FieldSpec` یکسان داشته باشند
         * (مثلاً هر دو `id = 0`) ولی `AutofillId` مختلف.
         */
        fun autofillIdOf(spec: FieldSpec?): AutofillId? {
            if (spec == null) return null
            val index = page.fields.indexOfFirst { it === spec }
            return if (index >= 0) ids[index] else null
        }
    }

    fun read(structure: AssistStructure): ParsedForm {
        val fields = ArrayList<FieldSpec>(8)
        val ids = HashMap<Int, AutofillId>(8)

        val packageName: String? = structure.activityComponent?.packageName
        var webHost: String? = null
        var inWebView = false

        for (windowIndex in 0 until structure.windowNodeCount) {
            val root = structure.getWindowNodeAt(windowIndex).rootViewNode ?: continue
            traverse(root, fields, ids) { host ->
                if (webHost == null) webHost = host
                inWebView = true
            }
        }

        val target = AutofillTargets.of(packageName, webHost)

        return ParsedForm(
            page = AutofillPage(target = target, fields = fields, inWebView = inWebView),
            ids = ids
        )
    }

    private fun traverse(
        node: AssistStructure.ViewNode,
        fields: MutableList<FieldSpec>,
        ids: MutableMap<Int, AutofillId>,
        onWebDomain: (String) -> Unit
    ) {
        // دامنهٔ وب‌ویو: مرجع تطبیق در صفحات وب داخل اپ
        node.webDomain?.takeIf { it.isNotBlank() }?.let(onWebDomain)

        val autofillId = node.autofillId
        val inputType = node.inputType
        val hints = node.autofillHints

        val looksEditable = inputType != 0 || !hints.isNullOrEmpty()
        if (autofillId != null && looksEditable) {
            val hint = buildHint(node)
            val spec = FieldSpec(
                id = node.id,
                hint = hint,
                className = node.className,
                inputType = inputType,
                text = node.text?.toString(),
                isFocused = node.isFocused,
                // isEnabled() فقط از API 28 هست؛ روی 26/27 «فعال» فرض می‌شود
                isEnabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.P || node.isEnabled,
                isVisible = node.visibility == View.VISIBLE
            )
            fields += spec
            // id داخلی ممکن است برای چند فیلد ۰ باشد؛ AutofillId جدا نگه می‌دارد
            ids[fields.size - 1] = autofillId
        }

        for (childIndex in 0 until node.childCount) {
            node.getChildAt(childIndex)?.let { child ->
                traverse(child, fields, ids, onWebDomain)
            }
        }
    }

    /**
     * ساخت رشتهٔ راهنما از همهٔ منابع موجود.
     *
     * اندروید `resource-id` فیلد را در `idEntry` می‌دهد و خیلی از سایت‌ها/اپ‌ها
     * `autofillHints` نمی‌گذارند — پس `idEntry` بیشترین بار را دارد.
     */
    private fun buildHint(node: AssistStructure.ViewNode): String {
        val parts = ArrayList<String>(4)
        node.idEntry?.takeIf { it.isNotBlank() }?.let(parts::add)
        node.hint?.takeIf { it.isNotBlank() }?.let(parts::add)
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let(parts::add)
        node.autofillHints?.filter { it.isNotBlank() }?.let { parts.addAll(it) }
        return parts.joinToString(" ")
    }
}
