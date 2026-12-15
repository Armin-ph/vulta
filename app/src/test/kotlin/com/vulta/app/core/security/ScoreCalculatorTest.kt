package com.vulta.app.core.security

import com.google.common.truth.Truth.assertThat
import com.vulta.app.data.model.ItemType
import org.junit.Test

/**
 * امتیازدهی — معیارهای پذیرش فاز ۷:
 *  • «امتیاز ۰ برای vault خالی»
 *  • «۱۰۰ برای همه سالم»
 *  • وزن‌ها شفاف و جمع‌شدنی
 */
class ScoreCalculatorTest {

    private fun finding(vararg issues: SecurityIssue) = SecurityFinding(
        itemId = "id",
        title = "t",
        type = ItemType.WEBSITE,
        issues = issues.toSet(),
        strengthBits = 80.0,
        ageDays = 1,
        reusedWith = 0,
        duplicateOfTitle = null,
        hasTwoFactor = true
    )

    @Test
    fun emptyVaultIsZero() {
        assertThat(ScoreCalculator.score(emptyList())).isEqualTo(0)
        assertThat(ScoreCalculator.band(0, 0)).isEqualTo(ScoreCalculator.Band.EMPTY)
    }

    @Test
    fun allHealthyIsHundred() {
        val items = List(5) { finding() }
        assertThat(ScoreCalculator.score(items)).isEqualTo(100)
        assertThat(ScoreCalculator.band(100, 5)).isEqualTo(ScoreCalculator.Band.EXCELLENT)
    }

    @Test
    fun singleWeakItemDropsToSixty() {
        assertThat(ScoreCalculator.score(listOf(finding(SecurityIssue.WEAK)))).isEqualTo(60)
    }

    @Test
    fun weightsAddUp() {
        assertThat(ScoreCalculator.deduction(setOf(SecurityIssue.WEAK))).isEqualTo(40)
        assertThat(
            ScoreCalculator.deduction(setOf(SecurityIssue.WEAK, SecurityIssue.REUSED))
        ).isEqualTo(65)
        assertThat(
            ScoreCalculator.deduction(SecurityIssue.entries.toSet())
        ).isEqualTo(100) // سقف
    }

    @Test
    fun itemScoreNeverGoesBelowZero() {
        assertThat(ScoreCalculator.deduction(SecurityIssue.entries.toSet())).isEqualTo(100)
        val item = finding(*SecurityIssue.entries.toTypedArray())
        assertThat(item.itemScore).isEqualTo(0)
    }

    @Test
    fun averageIsRoundedNotFloored() {
        // ۱۰۰ و ۶۰ → ۸۰
        val score = ScoreCalculator.score(
            listOf(finding(), finding(SecurityIssue.WEAK))
        )
        assertThat(score).isEqualTo(80)
    }

    @Test
    fun averageRoundsHalfUp() {
        // ۱۰۰، ۱۰۰، ۶۰ → ۸۶.۶۷ → ۸۷
        val score = ScoreCalculator.score(
            listOf(finding(), finding(), finding(SecurityIssue.WEAK))
        )
        assertThat(score).isEqualTo(87)
    }

    @Test
    fun bandsMatchThresholds() {
        assertThat(ScoreCalculator.band(95, 3)).isEqualTo(ScoreCalculator.Band.EXCELLENT)
        assertThat(ScoreCalculator.band(90, 3)).isEqualTo(ScoreCalculator.Band.EXCELLENT)
        assertThat(ScoreCalculator.band(89, 3)).isEqualTo(ScoreCalculator.Band.GOOD)
        assertThat(ScoreCalculator.band(70, 3)).isEqualTo(ScoreCalculator.Band.GOOD)
        assertThat(ScoreCalculator.band(69, 3)).isEqualTo(ScoreCalculator.Band.FAIR)
        assertThat(ScoreCalculator.band(40, 3)).isEqualTo(ScoreCalculator.Band.FAIR)
        assertThat(ScoreCalculator.band(39, 3)).isEqualTo(ScoreCalculator.Band.POOR)
        assertThat(ScoreCalculator.band(0, 3)).isEqualTo(ScoreCalculator.Band.POOR)
        assertThat(ScoreCalculator.band(0, 0)).isEqualTo(ScoreCalculator.Band.EMPTY)
    }

    @Test
    fun weightOfMatchesDeductionTable() {
        assertThat(ScoreCalculator.weightOf(SecurityIssue.WEAK)).isEqualTo(40)
        assertThat(ScoreCalculator.weightOf(SecurityIssue.REUSED)).isEqualTo(25)
        assertThat(ScoreCalculator.weightOf(SecurityIssue.OLD)).isEqualTo(20)
        assertThat(ScoreCalculator.weightOf(SecurityIssue.DUPLICATE)).isEqualTo(15)
        assertThat(ScoreCalculator.weightOf(SecurityIssue.NO_2FA)).isEqualTo(10)
    }

    @Test
    fun scoreIsAlwaysWithinRange() {
        val items = listOf(
            finding(SecurityIssue.WEAK, SecurityIssue.OLD),
            finding(),
            finding(SecurityIssue.REUSED)
        )
        val score = ScoreCalculator.score(items)
        assertThat(score).isAtLeast(0)
        assertThat(score).isAtMost(100)
    }
}
