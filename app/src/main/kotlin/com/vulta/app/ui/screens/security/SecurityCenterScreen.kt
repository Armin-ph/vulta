package com.vulta.app.ui.screens.security

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.core.security.SecurityFinding
import com.vulta.app.core.security.SecurityIssue
import com.vulta.app.core.security.ScoreCalculator
import com.vulta.app.core.security.WeakPasswordList
import com.vulta.app.ui.components.EmptyState
import com.vulta.app.ui.components.GhostButton
import com.vulta.app.ui.components.NoticeBox
import com.vulta.app.ui.components.NoticeSeverity
import com.vulta.app.ui.components.PillChip
import com.vulta.app.ui.components.ScoreGauge
import com.vulta.app.ui.components.SectionHeader
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaTopBar
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.delay

/**
 * مرکز امنیت (`docs/08` §۷٫۱۳).
 *
 * سه لایه دارد و هر لایه یک سؤال کاربر را جواب می‌دهد:
 *  ۱. **گیج** — «وضعیت کلی چطور است؟» (امتیاز + برچسب کیفی)
 *  ۲. **کارت‌های شمارشی** — «چند تا از چه مشکلی دارم؟» (کلیک = فیلتر)
 *  ۳. **پیشنهادها** — «الان چه کاری بکنم؟» (هر ردیف دلیل + دکمهٔ اصلاح)
 *
 * امتیاز ۰ برای گاوصندوق خالی هم نمایش داده می‌شود (معیار پذیرش)، ولی متن
 * توضیحی کنارش می‌گوید «هنوز چیزی برای بررسی نیست» تا عدد گمراه‌کننده نباشد.
 */
@Composable
fun SecurityCenterScreen(
    onBack: () -> Unit,
    onOpenItem: (String) -> Unit,
    onOpenVault: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: SecurityCenterViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val report = state.report
    val colors = VultaTheme.colors

    // «آخرین بررسی» باید کهنه شود، پس هر دقیقه یک بار بازمحاسبه می‌شود
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(report.checkedAt) {
        now = System.currentTimeMillis()
        while (true) {
            delay(60_000L)
            now = System.currentTimeMillis()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        VultaTopBar(
            title = stringResource(R.string.security_title),
            subtitle = stringResource(
                R.string.security_last_checked,
                relativeTime(report.checkedAt, now)
            ),
            onBack = onBack,
            actions = {
                GhostButton(
                    text = stringResource(R.string.security_refresh),
                    onClick = vm::refresh,
                    enabled = !state.loading
                )
            }
        )

        if (state.loading && report.evaluated == 0) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(
                start = VultaSpacing.screenHorizontal,
                end = VultaSpacing.screenHorizontal,
                bottom = VultaSpacing.xxl
            ),
            verticalArrangement = Arrangement.spacedBy(VultaSpacing.m),
            modifier = Modifier.fillMaxSize()
        ) {
            // ── ۱. امتیاز ──
            item(key = "score") {
                VultaCard {
                    Column(modifier = Modifier.padding(VultaSpacing.l)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = bandColor(state.band),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(VultaSpacing.s))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bandLabel(state.band),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = stringResource(
                                        R.string.security_evaluated,
                                        report.evaluated
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textTertiary
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.security_score_fraction,
                                    report.score
                                ),
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                        }

                        Spacer(Modifier.height(VultaSpacing.s))

                        ScoreGauge(score = report.score)

                        if (report.evaluated == 0) {
                            Spacer(Modifier.height(VultaSpacing.s))
                            Text(
                                text = stringResource(R.string.security_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textTertiary
                            )
                        }
                    }
                }
            }

            // ── هشدار لیست ناقص (فقط اگر واقعاً ناقص باشد) ──
            if (state.weakListSize in 1 until WeakPasswordList.EXPECTED_SIZE) {
                item(key = "weaklist_warning") {
                    NoticeBox(
                        text = stringResource(
                            R.string.security_weaklist_warning,
                            state.weakListSize
                        ),
                        severity = NoticeSeverity.WARNING
                    )
                }
            }

            // ── ۲. کارت‌های شمارشی ──
            item(key = "counts") {
                Column(verticalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                        IssueCountCard(
                            issue = SecurityIssue.WEAK,
                            count = report.count(SecurityIssue.WEAK),
                            selected = state.filter == SecurityIssue.WEAK,
                            onClick = { vm.setFilter(SecurityIssue.WEAK) },
                            modifier = Modifier.weight(1f)
                        )
                        IssueCountCard(
                            issue = SecurityIssue.REUSED,
                            count = report.count(SecurityIssue.REUSED),
                            selected = state.filter == SecurityIssue.REUSED,
                            onClick = { vm.setFilter(SecurityIssue.REUSED) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                        IssueCountCard(
                            issue = SecurityIssue.OLD,
                            count = report.count(SecurityIssue.OLD),
                            selected = state.filter == SecurityIssue.OLD,
                            onClick = { vm.setFilter(SecurityIssue.OLD) },
                            modifier = Modifier.weight(1f)
                        )
                        IssueCountCard(
                            issue = SecurityIssue.DUPLICATE,
                            count = report.count(SecurityIssue.DUPLICATE),
                            selected = state.filter == SecurityIssue.DUPLICATE,
                            onClick = { vm.setFilter(SecurityIssue.DUPLICATE) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                        IssueCountCard(
                            issue = SecurityIssue.NO_2FA,
                            count = report.count(SecurityIssue.NO_2FA),
                            selected = state.filter == SecurityIssue.NO_2FA,
                            onClick = { vm.setFilter(SecurityIssue.NO_2FA) },
                            modifier = Modifier.weight(1f)
                        )
                        // سلول خالی برای هم‌عرض ماندن؛ «سالم» هم یک عدد است
                        IssueCountCard(
                            issue = null,
                            count = report.healthyCount,
                            selected = false,
                            onClick = { vm.setFilter(null) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // ── فیلتر فعال ──
            if (state.filter != null) {
                item(key = "active_filter") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)
                    ) {
                        PillChip(
                            text = stringResource(R.string.security_filter_all),
                            selected = true,
                            onClick = { vm.setFilter(null) }
                        )
                        Text(
                            text = stringResource(
                                R.string.security_filter_showing,
                                state.visible.size
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary
                        )
                    }
                }
            }

            // ── ۳. پیشنهادها ──
            item(key = "suggestions_header") {
                SectionHeader(
                    title = stringResource(R.string.security_suggestions),
                    actionText = if (report.healthyCount > 0) {
                        stringResource(R.string.security_healthy_count, report.healthyCount)
                    } else {
                        null
                    }
                )
            }

            when {
                report.evaluated == 0 -> item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.security_empty_title),
                        message = stringResource(R.string.security_empty_body),
                        actionText = stringResource(R.string.security_empty_action),
                        onAction = onOpenVault
                    )
                }

                state.visible.isEmpty() -> item(key = "all_clear") {
                    EmptyState(
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.security_all_clear_title),
                        message = stringResource(R.string.security_all_clear_body)
                    )
                }

                else -> items(state.visible, key = { it.itemId }) { finding ->
                    FindingRow(finding = finding, onFix = { onOpenItem(finding.itemId) })
                }
            }
        }
    }
}

/** کارت شمارشی — کلیک‌پذیر، با رنگ و آیکون همان دسته. */
@Composable
private fun IssueCountCard(
    issue: SecurityIssue?,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors
    val tint = if (issue == null) colors.mint else issueColor(issue)
    val active = count > 0
    val shape = RoundedCornerShape(VultaRadius.m)

    Row(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) tint.copy(alpha = 0.18f) else colors.surface
            )
            .clickable(onClick = onClick)
            .padding(VultaSpacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (issue == null) Icons.Rounded.Shield else issueIcon(issue),
            contentDescription = null,
            tint = if (active) tint else colors.textTertiary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(VultaSpacing.s))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = if (active) colors.textPrimary else colors.textTertiary
            )
            Text(
                text = if (issue == null) {
                    stringResource(R.string.security_healthy)
                } else {
                    issueLabel(issue)
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** یک آیتم مشکل‌دار: عنوان + دلیل‌ها + دکمهٔ اصلاح. */
@Composable
private fun FindingRow(
    finding: SecurityFinding,
    onFix: () -> Unit
) {
    val colors = VultaTheme.colors

    VultaCard {
        Column(modifier = Modifier.padding(VultaSpacing.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = finding.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.security_item_score,
                            finding.itemScore
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary
                    )
                }
                FixChip(
                    text = stringResource(R.string.security_fix),
                    tint = issueColor(orderedIssues(finding.issues).first()),
                    onClick = onFix,
                    modifier = Modifier.width(112.dp)
                )
            }

            Spacer(Modifier.height(VultaSpacing.s))

            // دلیل‌ها — هر کدام با وزن خودش، تا کاربر بداند چه چیزی چقدر ضرر زده
            for (issue in orderedIssues(finding.issues)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = issueIcon(issue),
                        contentDescription = null,
                        tint = issueColor(issue),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(VultaSpacing.xs))
                    Text(
                        text = reasonText(finding, issue),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * دکمهٔ کوچک اصلاح — چیپ پُر با رنگ شدتِ سنگین‌ترین مشکل آیتم؛
 * از یک متن ساده قابل‌تشخیص است (درخواست کاربر: خروج پیام‌ها و اکشن‌ها
 * از حالت متنی).
 */
@Composable
private fun FixChip(
    text: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(VultaRadius.pill))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.4f), RoundedCornerShape(VultaRadius.pill))
            .clickable(onClick = onClick)
            .padding(horizontal = VultaSpacing.s, vertical = VultaSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(VultaSpacing.xs))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = tint,
            maxLines = 1
        )
    }
}

// ---------------------------------------------------------------------------
// کمکی‌های نمایش
// ---------------------------------------------------------------------------

private fun orderedIssues(issues: Set<SecurityIssue>): List<SecurityIssue> =
    SecurityIssue.entries.filter { it in issues }
        .sortedByDescending { ScoreCalculator.weightOf(it) }

@Composable
private fun reasonText(finding: SecurityFinding, issue: SecurityIssue): String = when (issue) {
    SecurityIssue.WEAK -> stringResource(
        R.string.security_reason_weak,
        ScoreCalculator.WEAK_DEDUCTION,
        finding.strengthBits.toInt()
    )

    SecurityIssue.REUSED -> stringResource(
        R.string.security_reason_reused,
        finding.reusedWith,
        ScoreCalculator.REUSED_DEDUCTION
    )

    SecurityIssue.OLD -> stringResource(
        R.string.security_reason_old,
        finding.ageDays,
        ScoreCalculator.OLD_DEDUCTION
    )

    SecurityIssue.DUPLICATE -> stringResource(
        R.string.security_reason_duplicate,
        finding.duplicateOfTitle.orEmpty(),
        ScoreCalculator.DUPLICATE_DEDUCTION
    )

    SecurityIssue.NO_2FA -> stringResource(
        R.string.security_reason_no_2fa,
        ScoreCalculator.NO_2FA_DEDUCTION
    )
}

@Composable
private fun issueLabel(issue: SecurityIssue): String = when (issue) {
    SecurityIssue.WEAK -> stringResource(R.string.security_issue_weak)
    SecurityIssue.REUSED -> stringResource(R.string.security_issue_reused)
    SecurityIssue.OLD -> stringResource(R.string.security_issue_old)
    SecurityIssue.DUPLICATE -> stringResource(R.string.security_issue_duplicate)
    SecurityIssue.NO_2FA -> stringResource(R.string.security_issue_no_2fa)
}

private fun issueIcon(issue: SecurityIssue): ImageVector = when (issue) {
    SecurityIssue.WEAK -> Icons.Rounded.Key
    SecurityIssue.REUSED -> Icons.Rounded.ContentCopy
    SecurityIssue.OLD -> Icons.Rounded.History
    SecurityIssue.DUPLICATE -> Icons.Rounded.Pin
    SecurityIssue.NO_2FA -> Icons.Rounded.Bolt
}

@Composable
private fun issueColor(issue: SecurityIssue): Color {
    val colors = VultaTheme.colors
    return when (issue) {
        SecurityIssue.WEAK -> colors.coral
        SecurityIssue.REUSED -> colors.amber
        SecurityIssue.OLD -> colors.primary
        SecurityIssue.DUPLICATE -> colors.gradientEnd
        SecurityIssue.NO_2FA -> colors.mint
    }
}

@Composable
private fun bandColor(band: ScoreCalculator.Band): Color {
    val colors = VultaTheme.colors
    return when (band) {
        ScoreCalculator.Band.EXCELLENT -> colors.mintDeep
        ScoreCalculator.Band.GOOD -> colors.mint
        ScoreCalculator.Band.FAIR -> colors.amber
        ScoreCalculator.Band.POOR -> colors.coral
        ScoreCalculator.Band.EMPTY -> colors.textTertiary
    }
}

@Composable
private fun bandLabel(band: ScoreCalculator.Band): String = when (band) {
    ScoreCalculator.Band.EXCELLENT -> stringResource(R.string.security_band_excellent)
    ScoreCalculator.Band.GOOD -> stringResource(R.string.security_band_good)
    ScoreCalculator.Band.FAIR -> stringResource(R.string.security_band_fair)
    ScoreCalculator.Band.POOR -> stringResource(R.string.security_band_poor)
    ScoreCalculator.Band.EMPTY -> stringResource(R.string.security_band_empty)
}

/** «همین حالا» / «۴ دقیقه پیش» / «۲ روز پیش» — بدون کتابخانهٔ تاریخ. */
@Composable
private fun relativeTime(then: Long, now: Long): String {
    if (then <= 0L) return stringResource(R.string.security_time_now)
    val diff = (now - then).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> stringResource(R.string.security_time_now)
        diff < 3_600_000L -> stringResource(R.string.security_time_minutes, (diff / 60_000L).toInt())
        diff < 86_400_000L -> stringResource(R.string.security_time_hours, (diff / 3_600_000L).toInt())
        else -> stringResource(R.string.security_time_days, (diff / 86_400_000L).toInt())
    }
}
