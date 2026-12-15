package com.vulta.app.ui.screens.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vulta.app.R
import com.vulta.app.data.model.ItemType
import com.vulta.app.ui.components.EmptyState
import com.vulta.app.ui.components.FieldRow
import com.vulta.app.ui.components.GhostButton
import com.vulta.app.ui.components.LetterAvatar
import com.vulta.app.ui.components.PillChip
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.QuickTile
import com.vulta.app.ui.components.ScoreGauge
import com.vulta.app.ui.components.SearchField
import com.vulta.app.ui.components.SecondaryButton
import com.vulta.app.ui.components.SectionHeader
import com.vulta.app.ui.components.StrengthMeter
import com.vulta.app.ui.components.TagPill
import com.vulta.app.ui.components.TotpRing
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaTextField
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * صفحه‌ی پیش‌نمایش دیزاین‌سیستم — فقط debug.
 *
 * از `AppRoot` قابل دسترسی نیست (عمداً): نشانه‌ی پذیرش فاز ۴ «هر کامپوننت در
 * دو تم و دو زبان» است، و سریع‌ترین راه بازبینی همین صفحه است. برای دیدنش
 * `BuildConfig.DEBUG` را با یک ریشه‌ی موقت صدا بزنید یا از پیش‌نمایش Compose
 * استفاده کنید.
 */
@Composable
fun DesignSystemPreview(
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors
    var chipIndex by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var revealed by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .verticalScroll(rememberScrollState())
            .padding(VultaSpacing.screenHorizontal),
        verticalArrangement = Arrangement.spacedBy(VultaSpacing.l)
    ) {
        Text(
            text = stringResource(R.string.design_preview_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary
        )

        SectionHeader(title = stringResource(R.string.design_buttons))

        PrimaryButton(text = stringResource(R.string.design_sample), onClick = {})
        PrimaryButton(
            text = stringResource(R.string.design_sample),
            onClick = {},
            icon = Icons.Rounded.Shield
        )
        PrimaryButton(text = stringResource(R.string.design_sample), onClick = {}, enabled = false)
        PrimaryButton(text = stringResource(R.string.design_sample), onClick = {}, loading = true)
        SecondaryButton(text = stringResource(R.string.design_sample), onClick = {})
        GhostButton(text = stringResource(R.string.design_sample), onClick = {})

        SectionHeader(title = stringResource(R.string.design_inputs))

        SearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = stringResource(R.string.vault_search)
        )

        VultaTextField(
            value = text,
            onValueChange = { text = it },
            label = stringResource(R.string.design_label),
            placeholder = stringResource(R.string.design_placeholder)
        )

        VultaTextField(
            value = text,
            onValueChange = { text = it },
            label = stringResource(R.string.design_password),
            isPassword = true,
            revealed = revealed,
            onToggleReveal = { revealed = !revealed },
            supportingText = stringResource(R.string.design_support)
        )

        VultaTextField(
            value = "",
            onValueChange = {},
            label = stringResource(R.string.design_error),
            isError = true,
            supportingText = stringResource(R.string.design_error_text)
        )

        SectionHeader(title = stringResource(R.string.design_chips))

        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
            repeat(3) { index ->
                PillChip(
                    text = stringResource(R.string.design_sample) + " $index",
                    selected = chipIndex == index,
                    onClick = { chipIndex = index }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
            TagPill(text = stringResource(R.string.design_sample), dotColor = colors.primary)
            TagPill(
                text = stringResource(R.string.design_sample),
                dotColor = colors.mint,
                onRemove = {}
            )
        }

        SectionHeader(title = stringResource(R.string.design_cards))

        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.m)) {
            QuickTile(
                icon = Icons.Rounded.Password,
                title = stringResource(R.string.design_sample),
                subtitle = stringResource(R.string.design_sample),
                tint = colors.primary,
                onClick = {},
                modifier = Modifier.weight(1f)
            )
            QuickTile(
                icon = Icons.Rounded.Shield,
                title = stringResource(R.string.design_sample),
                subtitle = stringResource(R.string.design_sample),
                tint = colors.mint,
                onClick = {},
                enabled = false,
                modifier = Modifier.weight(1f)
            )
        }

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.s)) {
                FieldRow(
                    icon = Icons.Rounded.Password,
                    label = stringResource(R.string.design_sample),
                    value = "s3cr3t-value",
                    masked = !revealed,
                    onToggleReveal = { revealed = !revealed },
                    onCopy = {}
                )
            }
        }

        SectionHeader(title = stringResource(R.string.design_indicators))

        ScoreGauge(score = 92)
        ScoreGauge(score = 55)
        ScoreGauge(score = 20)
        ScoreGauge(score = null)

        StrengthMeter(level = 3, label = stringResource(R.string.design_sample))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TotpRing(code = "482 913", remaining = 21)
            TotpRing(code = "482 913", remaining = 3)
        }

        SectionHeader(title = stringResource(R.string.design_empty))

        EmptyState(
            icon = Icons.Rounded.Shield,
            title = stringResource(R.string.vault_empty_title),
            message = stringResource(R.string.vault_empty_body)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(VultaSpacing.m)
        ) {
            LetterAvatar(letter = "V", brush = com.vulta.app.ui.components.avatarBrush(ItemType.WEBSITE))
            LetterAvatar(letter = "B", brush = com.vulta.app.ui.components.avatarBrush(ItemType.BANKING))
            LetterAvatar(letter = "N", brush = com.vulta.app.ui.components.avatarBrush(ItemType.NOTE))
        }

        Spacer(Modifier.height(VultaSpacing.xxxl))
    }
}
