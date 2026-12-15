package com.vulta.app.core.security

/**
 * امتیازدهی امنیتی — **کاملاً شفاف**، چون کاربر باید بتواند بفهمد چرا ۶۲ گرفته.
 *
 * قاعده‌ی واحد: هر آیتم رمزدار از ۱۰۰ شروع می‌کند و برای هر مشکل کسر می‌شود.
 * امتیاز کل = میانگین (گرد‌شده). گاوصندوق خالی = ۰ (معیار پذیرش فاز ۷)، ولی
 * UI با `evaluated == 0` می‌فهمد که این صفر یعنی «چیزی نیست»، نه «همه‌چیز بد».
 *
 * چرا کسر و نه جمع امتیاز مثبت؟ چون «نبودِ مشکل» را نمی‌شود اندازه گرفت ولی
 * «مشکل مشخص» را می‌شود؛ و مجموع کسرها مستقیماً همان چیزی است که در توضیح
 * هر آیتم به کاربر نشان می‌دهیم.
 */
object ScoreCalculator {

    const val WEAK_DEDUCTION = 40
    const val REUSED_DEDUCTION = 25
    const val OLD_DEDUCTION = 20
    const val DUPLICATE_DEDUCTION = 15
    const val NO_2FA_DEDUCTION = 10

    /** مجموع کسر برای مجموعه‌ای از مشکلات (سقف ۱۰۰). */
    fun deduction(issues: Set<SecurityIssue>): Int {
        var sum = 0
        if (SecurityIssue.WEAK in issues) sum += WEAK_DEDUCTION
        if (SecurityIssue.REUSED in issues) sum += REUSED_DEDUCTION
        if (SecurityIssue.OLD in issues) sum += OLD_DEDUCTION
        if (SecurityIssue.DUPLICATE in issues) sum += DUPLICATE_DEDUCTION
        if (SecurityIssue.NO_2FA in issues) sum += NO_2FA_DEDUCTION
        return sum.coerceAtMost(100)
    }

    fun weightOf(issue: SecurityIssue): Int = when (issue) {
        SecurityIssue.WEAK -> WEAK_DEDUCTION
        SecurityIssue.REUSED -> REUSED_DEDUCTION
        SecurityIssue.OLD -> OLD_DEDUCTION
        SecurityIssue.DUPLICATE -> DUPLICATE_DEDUCTION
        SecurityIssue.NO_2FA -> NO_2FA_DEDUCTION
    }

    /**
     * میانگین امتیاز آیتم‌ها. فهرست خالی → ۰.
     *
     * از `sum` عدد صحیح استفاده می‌شود تا نتیجه در هر ضربعی یکسان بماند
     * (میانگین اعشاری + گردکردن در دستگاه‌های مختلف یک عدد نمی‌دهد).
     */
    fun score(findings: List<SecurityFinding>): Int {
        if (findings.isEmpty()) return 0
        var sum = 0L
        for (finding in findings) {
            sum += (100 - deduction(finding.issues)).coerceAtLeast(0).toLong()
        }
        return ((sum + findings.size / 2) / findings.size).toInt().coerceIn(0, 100)
    }

    /** برچسب کیفی — UI آن را به رشتهٔ ترجمه‌شده نگاشت می‌کند. */
    enum class Band { EMPTY, POOR, FAIR, GOOD, EXCELLENT }

    fun band(score: Int, evaluated: Int): Band = when {
        evaluated <= 0 -> Band.EMPTY
        score >= 90 -> Band.EXCELLENT
        score >= 70 -> Band.GOOD
        score >= 40 -> Band.FAIR
        else -> Band.POOR
    }
}
