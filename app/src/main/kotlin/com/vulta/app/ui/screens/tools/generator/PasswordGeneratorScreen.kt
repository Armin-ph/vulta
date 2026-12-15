package com.vulta.app.ui.screens.tools.generator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.core.security.PasswordGenerator
import com.vulta.app.core.security.PasswordStrength
import com.vulta.app.ui.components.PillChip
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.RoundIconButton
import com.vulta.app.ui.components.SecondaryButton
import com.vulta.app.ui.components.StrengthMeter
import com.vulta.app.ui.components.ToastKind
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaToast
import com.vulta.app.ui.components.VultaTopBar
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlin.math.roundToInt

/**
 * سازندهٔ رمز (`docs/08` §۷٫۱۱).
 *
 * چیدمان: حالت (رمز/عبارت) → کارت خروجی با کپی و تولید دوباره → متر قدرت →
 * گزینه‌ها → دکمه‌های «استفاده در آیتم» و «ذخیره در Vault».
 *
 * هر تغییر گزینه فوراً خروجی را عوض می‌کند (بدون دکمهٔ تأیید) — انتظار کاربر
 * از یک سازندهٔ رمز همین است.
 */
@Composable
fun PasswordGeneratorScreen(
    onBack: () -> Unit,
    onUseInItem: (String) -> Unit,
    onSaveInVault: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: PasswordGeneratorViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors

    var toast by remember { mutableStateOf<Pair<String, ToastKind>?>(null) }
    val copiedText = stringResource(R.string.detail_copied)
    val copyFailedText = stringResource(R.string.detail_copy_failed)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        VultaTopBar(
            title = stringResource(R.string.tools_generator),
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VultaSpacing.screenHorizontal)
        ) {
            // ── حالت ──
            Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                PillChip(
                    text = stringResource(R.string.generator_mode_random),
                    selected = state.mode == GeneratorMode.RANDOM,
                    onClick = { vm.setMode(GeneratorMode.RANDOM) }
                )
                PillChip(
                    text = stringResource(R.string.generator_mode_passphrase),
                    selected = state.mode == GeneratorMode.PASSPHRASE,
                    onClick = { vm.setMode(GeneratorMode.PASSPHRASE) }
                )
            }

            Spacer(Modifier.height(VultaSpacing.m))

            // ── خروجی ──
            VultaCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(VultaSpacing.m)
                ) {
                    Text(
                        text = state.value.ifEmpty { "—" },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Start
                    )
                    Spacer(Modifier.height(VultaSpacing.s))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundIconButton(
                            icon = Icons.Rounded.Autorenew,
                            contentDescription = stringResource(R.string.generator_regenerate),
                            onClick = vm::regenerate,
                            tint = colors.primary
                        )
                        RoundIconButton(
                            icon = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.detail_copy),
                            onClick = {
                                val ok = vm.copy("password")
                                toast = (if (ok) copiedText else copyFailedText) to
                                    (if (ok) ToastKind.SUCCESS else ToastKind.ERROR)
                            },
                            tint = colors.textSecondary
                        )
                        Spacer(Modifier.width(VultaSpacing.s))
                        Text(
                            text = stringResource(R.string.generator_length_value, state.value.length),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            Spacer(Modifier.height(VultaSpacing.m))

            // ── قدرت ──
            Column(modifier = Modifier.padding(horizontal = VultaSpacing.xs)) {
                StrengthMeter(
                    level = state.strength.level,
                    label = strengthLabel(state.strength.label)
                )
                Spacer(Modifier.height(VultaSpacing.xs))
                Text(
                    text = stringResource(
                        R.string.generator_strength_detail,
                        state.strength.bits.roundToInt(),
                        crackTime(state.strength)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary
                )
            }

            Spacer(Modifier.height(VultaSpacing.l))

            if (state.mode == GeneratorMode.RANDOM) {
                VultaCard {
                    Column(modifier = Modifier.padding(VultaSpacing.m)) {
                        SliderRow(
                            label = stringResource(R.string.generator_length),
                            value = state.options.length,
                            range = PasswordGenerator.MIN_LENGTH..PasswordGenerator.MAX_LENGTH,
                            steps = 0
                        ) { vm.setLength(it) }

                        SwitchRow(
                            label = stringResource(R.string.generator_uppercase),
                            checked = state.options.uppercase,
                            onCheckedChange = { vm.toggleUppercase() }
                        )
                        SwitchRow(
                            label = stringResource(R.string.generator_lowercase),
                            checked = state.options.lowercase,
                            onCheckedChange = { vm.toggleLowercase() }
                        )
                        SwitchRow(
                            label = stringResource(R.string.generator_digits),
                            checked = state.options.digits,
                            onCheckedChange = { vm.toggleDigits() }
                        )
                        SwitchRow(
                            label = stringResource(R.string.generator_symbols),
                            checked = state.options.symbols,
                            onCheckedChange = { vm.toggleSymbols() }
                        )
                        SwitchRow(
                            label = stringResource(R.string.generator_avoid_ambiguous),
                            checked = state.options.avoidAmbiguous,
                            onCheckedChange = { vm.toggleAvoidAmbiguous() }
                        )
                    }
                }
            } else {
                VultaCard {
                    Column(modifier = Modifier.padding(VultaSpacing.m)) {
                        SliderRow(
                            label = stringResource(R.string.generator_words),
                            value = state.passphrase.words,
                            range = PasswordGenerator.MIN_WORDS..PasswordGenerator.MAX_WORDS,
                            steps = PasswordGenerator.MAX_WORDS - PasswordGenerator.MIN_WORDS - 1
                        ) { vm.setWordCount(it) }

                        Text(
                            text = stringResource(R.string.generator_separator),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textTertiary
                        )
                        Spacer(Modifier.height(VultaSpacing.s))
                        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                            SEPARATORS.forEach { (label, value) ->
                                PillChip(
                                    text = label,
                                    selected = state.passphrase.separator == value,
                                    onClick = { vm.setSeparator(value) }
                                )
                            }
                        }

                        Spacer(Modifier.height(VultaSpacing.m))

                        SwitchRow(
                            label = stringResource(R.string.generator_capitalize),
                            checked = state.passphrase.capitalize,
                            onCheckedChange = { vm.toggleCapitalize() }
                        )
                        SwitchRow(
                            label = stringResource(R.string.generator_append_digits),
                            checked = state.passphrase.appendDigits,
                            onCheckedChange = { vm.toggleAppendDigits() }
                        )
                        SwitchRow(
                            label = stringResource(R.string.generator_append_symbol),
                            checked = state.passphrase.appendSymbol,
                            onCheckedChange = { vm.toggleAppendSymbol() }
                        )

                        if (state.wordlistFallback) {
                            Spacer(Modifier.height(VultaSpacing.s))
                            Text(
                                text = stringResource(
                                    R.string.generator_wordlist_fallback,
                                    state.wordlistSize
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.amber
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(VultaSpacing.l))

            PrimaryButton(
                text = stringResource(R.string.generator_use_in_item),
                icon = Icons.Rounded.VpnKey,
                onClick = { onUseInItem(state.value) },
                enabled = state.value.isNotEmpty()
            )
            Spacer(Modifier.height(VultaSpacing.s))
            SecondaryButton(
                text = stringResource(R.string.generator_save_in_vault),
                icon = Icons.Rounded.Save,
                onClick = { onSaveInVault(state.value) },
                enabled = state.value.isNotEmpty()
            )

            Spacer(Modifier.height(VultaSpacing.xxl))
        }
    }

    VultaToast(
        message = toast?.first,
        kind = toast?.second ?: ToastKind.INFO,
        onDismissed = { toast = null }
    )
}

@Composable
private fun SliderRow(
    label: String,
    value: Int,
    range: IntRange,
    steps: Int,
    onChange: (Int) -> Unit
) {
    val colors = VultaTheme.colors

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textTertiary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary
        )
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = colors.primary,
            activeTrackColor = colors.primary,
            inactiveTrackColor = colors.surfaceHigh
        )
    )
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = VultaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun strengthLabel(label: PasswordStrength.Label): String = stringResource(
    when (label) {
        PasswordStrength.Label.VERY_WEAK -> R.string.strength_very_weak
        PasswordStrength.Label.WEAK -> R.string.strength_weak
        PasswordStrength.Label.FAIR -> R.string.strength_fair
        PasswordStrength.Label.STRONG -> R.string.strength_strong
        PasswordStrength.Label.VERY_STRONG -> R.string.strength_very_strong
    }
)

/**
 * «۴ قرن» — بدون عدد اعشاری بی‌معنا.
 * توجه: `bucketValue` برای UNREACHABLE صفر است و رشتهٔ ثابت می‌گیرد.
 */
@Composable
private fun crackTime(result: PasswordStrength.Result): String {
    val bucket = PasswordStrength.crackTimeBucket(result.crackSeconds)
    if (bucket == PasswordStrength.Bucket.UNREACHABLE) {
        return stringResource(R.string.crack_unreachable)
    }
    val value = PasswordStrength.bucketValue(result.crackSeconds, bucket)
    val rounded = when {
        value < 10 -> ((value * 10).roundToInt() / 10.0).toString()
        else -> value.roundToInt().toString()
    }
    val unit = when (bucket) {
        PasswordStrength.Bucket.SECONDS -> stringResource(R.string.crack_seconds)
        PasswordStrength.Bucket.MINUTES -> stringResource(R.string.crack_minutes)
        PasswordStrength.Bucket.HOURS -> stringResource(R.string.crack_hours)
        PasswordStrength.Bucket.DAYS -> stringResource(R.string.crack_days)
        PasswordStrength.Bucket.MONTHS -> stringResource(R.string.crack_months)
        PasswordStrength.Bucket.YEARS -> stringResource(R.string.crack_years)
        PasswordStrength.Bucket.CENTURIES -> stringResource(R.string.crack_centuries)
        PasswordStrength.Bucket.UNREACHABLE -> ""
    }
    return "$rounded $unit"
}

private val SEPARATORS = listOf(
    "-" to "-",
    "." to ".",
    "_" to "_",
    " " to " "
)
