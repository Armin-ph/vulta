package com.vulta.app.ui.screens.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import java.net.URLEncoder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.launch
import com.vulta.app.BuildConfig
import com.vulta.app.R
import com.vulta.app.data.prefs.AppLanguage
import com.vulta.app.data.prefs.AppSettings
import com.vulta.app.data.prefs.ThemeMode
import com.vulta.app.service.autofill.AutofillStatus
import com.vulta.app.ui.security.BiometricUnlock
import com.vulta.app.ui.components.InfoRow
import com.vulta.app.ui.components.PillChip
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.SecondaryButton
import com.vulta.app.ui.components.SectionHeader
import com.vulta.app.ui.components.ToastKind
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaSheet
import com.vulta.app.ui.components.VultaToast
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * تب تنظیمات.
 *
 * بخش «ظاهر» واقعی است (تم/زبان → DataStore). بخش امنیت فعلاً فقط قفل فوری و
 * نمایش خط‌مشی را دارد؛ تنظیم دقیق قفل خودکار در فاز ۷ (Security Center) با
 * UI کامل می‌آید — اینجا فقط مقدار فعلی نمایش داده می‌شود تا دروغ نگوییم.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onAutofillEnabledChange: (Boolean) -> Unit,
    onLockAfterAutofillChange: (Boolean) -> Unit,
    onUpdateCheckEnabledChange: (Boolean) -> Unit,
    onLockNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors
    var toast by remember { mutableStateOf<Pair<String, ToastKind>?>(null) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showCryptoWallet by remember { mutableStateOf(false) }
    val soonText = stringResource(R.string.common_soon)
    val checkingText = stringResource(R.string.update_checking)
    val context = LocalContext.current

    // — وضعیت مدیریت اثر انگشت (ثبت مجدد پس از Restore) —
    val biometricVm: BiometricSettingsViewModel = viewModel()
    val biometricUi by biometricVm.ui.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { biometricVm.refresh() }
    LaunchedEffect(biometricUi.toast) {
        biometricUi.toast?.let { message ->
            toast = context.getString(message.resId) to if (message.error) ToastKind.ERROR else ToastKind.SUCCESS
            biometricVm.consumeToast()
        }
    }

    // — وضعیت بررسی به‌روزرسانی (همان نمونه‌ای که AppRoot برای بررسی خودکار می‌سازد) —
    val updateVm: UpdateViewModel = viewModel()
    val updateUi by updateVm.ui.collectAsStateWithLifecycle()
    val outcomeToast = when (updateUi.outcome) {
        UpdateOutcome.UP_TO_DATE -> stringResource(R.string.update_uptodate) to ToastKind.SUCCESS
        UpdateOutcome.FAILED -> stringResource(R.string.update_failed) to ToastKind.ERROR
        null -> null
    }
    LaunchedEffect(updateUi.outcome) {
        if (outcomeToast != null) {
            toast = outcomeToast
            updateVm.consumeOutcome()
        }
    }

    /*
     * وضعیت سرویس Autofill فقط با پرسیدن از سیستم معلوم می‌شود، پس هنگام هر
     * بازگشت به صفحه دوباره خوانده می‌شود (کاربر ممکن است از تنظیمات اندروید
     * برگردد و Activity دوباره ساخته نشود).
     */
    var serviceEnabled by remember { mutableStateOf(AutofillStatus.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                serviceEnabled = AutofillStatus.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VultaSpacing.screenHorizontal)
    ) {
        Spacer(Modifier.height(VultaSpacing.m))

        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary
        )
        Text(
            text = stringResource(R.string.settings_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary
        )

        Spacer(Modifier.height(VultaSpacing.l))

        // ── ظاهر ──
        SectionHeader(title = stringResource(R.string.settings_group_appearance))
        Spacer(Modifier.height(VultaSpacing.s))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.padding(end = VultaSpacing.m)
                    )
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                }
                Spacer(Modifier.height(VultaSpacing.s))
                Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                    PillChip(
                        text = stringResource(R.string.settings_theme_system),
                        selected = settings.themeMode == ThemeMode.SYSTEM,
                        onClick = { onThemeChange(ThemeMode.SYSTEM) }
                    )
                    PillChip(
                        text = stringResource(R.string.settings_theme_dark),
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = { onThemeChange(ThemeMode.DARK) }
                    )
                    PillChip(
                        text = stringResource(R.string.settings_theme_light),
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = { onThemeChange(ThemeMode.LIGHT) }
                    )
                }
            }
        }

        Spacer(Modifier.height(VultaSpacing.m))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.padding(end = VultaSpacing.m)
                    )
                    Text(
                        text = stringResource(R.string.settings_language),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                }
                Spacer(Modifier.height(VultaSpacing.s))
                Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                    PillChip(
                        text = stringResource(R.string.settings_language_system),
                        selected = settings.language == AppLanguage.SYSTEM,
                        onClick = { onLanguageChange(AppLanguage.SYSTEM) }
                    )
                    PillChip(
                        text = stringResource(R.string.settings_language_fa),
                        selected = settings.language == AppLanguage.FA,
                        onClick = { onLanguageChange(AppLanguage.FA) }
                    )
                    PillChip(
                        text = stringResource(R.string.settings_language_en),
                        selected = settings.language == AppLanguage.EN,
                        onClick = { onLanguageChange(AppLanguage.EN) }
                    )
                }
            }
        }

        Spacer(Modifier.height(VultaSpacing.l))

        // ── امنیت ──
        SectionHeader(title = stringResource(R.string.settings_group_security))
        Spacer(Modifier.height(VultaSpacing.s))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.s)) {
                InfoRow(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.settings_lock_now),
                    subtitle = stringResource(R.string.settings_lock_now_sub),
                    onClick = onLockNow
                )
                InfoRow(
                    icon = Icons.Rounded.Timer,
                    title = stringResource(R.string.settings_auto_lock),
                    titleTag = stringResource(R.string.common_soon_tag),
                    subtitle = autoLockLabel(settings.autoLockMinutes),
                    onClick = { toast = soonText to ToastKind.INFO }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = VultaSpacing.s, vertical = VultaSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.padding(end = VultaSpacing.m)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.settings_lock_screen_off),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.width(VultaSpacing.xs))
                            Text(
                                text = stringResource(R.string.common_soon_tag),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textTertiary
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_lock_screen_off_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    // خواندنی است، نه قابل‌تغییر: تنظیم در فاز ۷ قابل ویرایش می‌شود
                    Switch(
                        checked = settings.lockOnScreenOff,
                        onCheckedChange = null,
                        enabled = false
                    )
                }

                // ── ورود با اثر انگشت — ثبت مجدد پس از Restore (deviceWrap در بکاپ نیست) ──
                BiometricSettingsRow(
                    wrapExists = biometricUi.wrapExists,
                    hardwareAvailable = biometricUi.hardwareAvailable,
                    busy = biometricUi.busy,
                    onEnable = {
                        if (biometricUi.wrapExists) return@BiometricSettingsRow
                        val activity = context as? FragmentActivity
                        if (activity == null || !biometricUi.hardwareAvailable) {
                            toast = context.getString(R.string.err_biometric_unavailable) to ToastKind.ERROR
                            return@BiometricSettingsRow
                        }
                        scope.launch {
                            val cipher = biometricVm.enrollmentCipher()
                            if (cipher == null) {
                                toast = context.getString(R.string.err_biometric_unavailable) to ToastKind.ERROR
                                return@launch
                            }
                            // همان جریان امنِ Setup: BiometricPrompt + پیچیدن DEK با کلید Keystore
                            BiometricUnlock.prompt(
                                activity = activity,
                                title = context.getString(R.string.biometric_prompt_title),
                                subtitle = context.getString(R.string.setup_biometric_prompt_subtitle),
                                negativeButton = context.getString(R.string.common_cancel),
                                cipher = cipher,
                                onSuccess = { authenticated -> biometricVm.enable(authenticated) },
                                onError = { code, _ ->
                                    if (!BiometricUnlock.isUserCancel(code)) {
                                        toast = context.getString(R.string.err_biometric_failed) to ToastKind.ERROR
                                    }
                                }
                            )
                        }
                    },
                    onDisable = biometricVm::disable
                )
            }
        }

        Spacer(Modifier.height(VultaSpacing.l))

        // ── پر کردن خودکار (Autofill) ──
        SectionHeader(title = stringResource(R.string.settings_group_autofill))
        Spacer(Modifier.height(VultaSpacing.s))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.s)) {
                InfoRow(
                    icon = Icons.Rounded.Key,
                    title = stringResource(R.string.settings_autofill_service),
                    subtitle = if (serviceEnabled) {
                        stringResource(R.string.settings_autofill_service_on)
                    } else {
                        stringResource(R.string.settings_autofill_service_off)
                    },
                    onClick = {
                        val intent = AutofillStatus.requestIntent(context)
                        val opened = runCatching { context.startActivity(intent) }.isSuccess
                        if (!opened) {
                            val message = context.getString(R.string.settings_autofill_no_settings)
                            toast = message to ToastKind.ERROR
                        }
                    }
                )

                SwitchRow(
                    icon = Icons.Rounded.Key,
                    title = stringResource(R.string.settings_autofill_enabled),
                    subtitle = stringResource(R.string.settings_autofill_enabled_sub),
                    checked = settings.autofillEnabled,
                    onCheckedChange = onAutofillEnabledChange
                )

                SwitchRow(
                    icon = Icons.Rounded.Lock,
                    title = stringResource(R.string.settings_lock_after_autofill),
                    subtitle = stringResource(R.string.settings_lock_after_autofill_sub),
                    checked = settings.lockAfterAutofill,
                    onCheckedChange = onLockAfterAutofillChange
                )
            }
        }

        Spacer(Modifier.height(VultaSpacing.l))

        // ── به‌روزرسانی ──
        SectionHeader(title = stringResource(R.string.settings_group_update))
        Spacer(Modifier.height(VultaSpacing.s))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.m)) {
                SwitchRow(
                    icon = Icons.Rounded.Update,
                    title = stringResource(R.string.settings_update_auto),
                    subtitle = stringResource(R.string.settings_update_auto_sub),
                    checked = settings.updateCheckEnabled,
                    onCheckedChange = onUpdateCheckEnabledChange
                )
                InfoRow(
                    icon = Icons.Rounded.Refresh,
                    title = stringResource(R.string.settings_update_check),
                    subtitle = stringResource(R.string.settings_update_check_sub),
                    onClick = {
                        updateVm.checkManually()
                        toast = checkingText to ToastKind.INFO
                    }
                )
            }
        }

        Spacer(Modifier.height(VultaSpacing.l))

        // ── درباره ──
        SectionHeader(title = stringResource(R.string.settings_group_about))
        Spacer(Modifier.height(VultaSpacing.s))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.s)) {
                InfoRow(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.app_name),
                    subtitle = stringResource(
                        R.string.settings_version,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE
                    )
                )
                InfoRow(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.settings_privacy),
                    subtitle = stringResource(R.string.settings_privacy_sub),
                    onClick = { showPrivacy = true }
                )
                InfoRow(
                    icon = Icons.Rounded.Language,
                    title = stringResource(R.string.about_website),
                    titleTag = stringResource(R.string.common_soon_tag),
                    onClick = { toast = soonText to ToastKind.INFO }
                )
                InfoRow(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.about_github),
                    onClick = { openExternal(context, GITHUB_URL) }
                )
                InfoRow(
                    icon = Icons.Rounded.Send,
                    title = stringResource(R.string.about_telegram),
                    onClick = { openExternal(context, TELEGRAM_URL) }
                )
                InfoRow(
                    icon = Icons.Rounded.BugReport,
                    title = stringResource(R.string.about_bug_report),
                    onClick = { openExternal(context, bugReportUrl()) }
                )
            }
        }

        Spacer(Modifier.height(VultaSpacing.l))

        // ── حمایت ──
        SectionHeader(title = stringResource(R.string.support_group))
        Spacer(Modifier.height(VultaSpacing.s))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.m)) {
                Text(
                    text = stringResource(R.string.support_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(VultaSpacing.m))
                Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                    SecondaryButton(
                        text = stringResource(R.string.support_rial),
                        icon = Icons.Rounded.Payments,
                        onClick = { openExternal(context, DONITO_URL) },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        text = stringResource(R.string.support_crypto),
                        icon = Icons.Rounded.AccountBalanceWallet,
                        onClick = { showCryptoWallet = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(Modifier.height(VultaSpacing.l))

        Text(
            text = stringResource(R.string.settings_offline_note),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = VultaSpacing.s)
        )

        Spacer(Modifier.height(VultaSpacing.xxl))
    }

    VultaToast(
        message = toast?.first,
        kind = toast?.second ?: ToastKind.INFO,
        onDismissed = { toast = null }
    )

    if (showPrivacy) {
        PrivacyPolicySheet(onDismiss = { showPrivacy = false })
    }

    if (showCryptoWallet) {
        val copiedText = stringResource(R.string.support_wallet_copied)
        CryptoWalletSheet(
            onDismiss = { showCryptoWallet = false },
            onCopied = {
                showCryptoWallet = false
                toast = copiedText to ToastKind.SUCCESS
            }
        )
    }
}

/** بازکردن لینک بیرونی — اگر مرورگری نبود بی‌صدا رد می‌شود. */
private fun openExternal(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

/** لینک حمایت ریالی (Donito). */
private const val DONITO_URL = "https://donito.me/armidev"


private const val GITHUB_URL = "https://github.com/Armin-ph/vulta"
private const val TELEGRAM_URL = "https://t.me/armidev"

/** لینک فرم گزارش باگ گیت‌هاب — اطلاعات دستگاه/اندروید/نسخه به‌صورت خودکار در title و body. */
private const val BUG_REPORT_TEMPLATE_URL =
    "https://github.com/Armin-ph/vulta/issues/new?template=bug_report.yml"

private fun bugReportUrl(): String {
    val device = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    val android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    val app = "Vulta ${BuildConfig.VERSION_NAME}"
    return BUG_REPORT_TEMPLATE_URL +
        "&title=" + URLEncoder.encode("[$device] [$android] $app — bug report", "UTF-8") +
        "&body=" + URLEncoder.encode("Device: $device\nAndroid: $android\nApp version: $app", "UTF-8")
}

/** آدرس کیف کریپتو برای حمایت — شبکهٔ Gram (tonchain). */
private const val SUPPORT_WALLET_GRAM =
    "UQD2MR9CGSTUcq4jv6RIpUtKg1x20pzuFEg-gO1f5-XGPf3i"

/**
 * شیت کیف کریپتو — آدرس عمومی با فونت monospace و دکمهٔ کپی.
 * کپی با LocalClipboardManager انجام می‌شود (ClipboardGuard برای رازها است؛
 * این آدرس عمومی است و نیازی به پاک‌سازی ۳۰ ثانیه‌ای ندارد).
 */
@Composable
private fun CryptoWalletSheet(
    onDismiss: () -> Unit,
    onCopied: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    VultaSheet(title = stringResource(R.string.support_wallet_title), onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.support_wallet_gram),
            style = MaterialTheme.typography.labelMedium,
            color = VultaTheme.colors.textTertiary
        )
        Spacer(Modifier.height(VultaSpacing.xs))
        Text(
            text = SUPPORT_WALLET_GRAM,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = VultaTheme.colors.textPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(VultaRadius.s))
                .background(VultaTheme.colors.surfaceSunken)
                .border(1.dp, VultaTheme.colors.border, RoundedCornerShape(VultaRadius.s))
                .padding(VultaSpacing.m)
        )
        Spacer(Modifier.height(VultaSpacing.m))
        PrimaryButton(
            text = stringResource(R.string.support_wallet_copy),
            icon = Icons.Rounded.ContentCopy,
            onClick = {
                clipboard.setText(AnnotatedString(SUPPORT_WALLET_GRAM))
                onCopied()
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * سیاست حریم خصوصی — متن واقعی رفتار اپ، نه ادعا.
 * در فایل‌های strings.xml نگه داشته می‌شود تا با زبان UI عوض شود.
 */
@Composable
private fun PrivacyPolicySheet(onDismiss: () -> Unit) {
    val scroll = rememberScrollState()

    VultaSheet(title = stringResource(R.string.privacy_title), onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(VultaSpacing.m)
        ) {
            PrivacySection(stringResource(R.string.privacy_s1_head), stringResource(R.string.privacy_s1_body))
            PrivacySection(stringResource(R.string.privacy_s2_head), stringResource(R.string.privacy_s2_body))
            PrivacySection(stringResource(R.string.privacy_s3_head), stringResource(R.string.privacy_s3_body))
            PrivacySection(stringResource(R.string.privacy_s4_head), stringResource(R.string.privacy_s4_body))
            PrivacySection(stringResource(R.string.privacy_s5_head), stringResource(R.string.privacy_s5_body))
            PrivacySection(stringResource(R.string.privacy_s6_head), stringResource(R.string.privacy_s6_body))
            Text(
                text = stringResource(R.string.privacy_footer),
                style = MaterialTheme.typography.bodySmall,
                color = VultaTheme.colors.textTertiary
            )
        }

        Spacer(Modifier.height(VultaSpacing.m))

        PrimaryButton(
            text = stringResource(R.string.common_close),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PrivacySection(head: String, body: String) {
    Column {
        Text(
            text = head,
            style = MaterialTheme.typography.titleSmall,
            color = VultaTheme.colors.textPrimary
        )
        Spacer(Modifier.height(VultaSpacing.xs))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = VultaTheme.colors.textSecondary
        )
    }
}

@Composable
private fun autoLockLabel(minutes: Int): String = when {
    minutes <= 0 -> stringResource(R.string.settings_auto_lock_instant)
    else -> stringResource(R.string.settings_auto_lock_minutes, minutes)
}

/**
 * ردیف مدیریت اثر انگشت: فعال = سوئیچ روشن؛ خاموش = تغییر به فعال‌سازی
 * (ثبت مجدد) یا اگر سخت‌افزار نیست، سوئیچ غیرفعال با توضیح.
 * حالت «فعال» هرگز مسیر ثبت مجدد را باز نمی‌کند مگر اینکه deviceWrap پاک شود.
 */
@Composable
private fun BiometricSettingsRow(
    wrapExists: Boolean,
    hardwareAvailable: Boolean,
    busy: Boolean,
    onEnable: () -> Unit,
    onDisable: () -> Unit
) {
    val colors = VultaTheme.colors
    val subtitle = when {
        wrapExists -> stringResource(R.string.settings_biometric_on_sub)
        hardwareAvailable -> stringResource(R.string.settings_biometric_off_sub)
        else -> stringResource(R.string.settings_biometric_unavailable)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = VultaSpacing.s, vertical = VultaSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Icon(
            imageVector = Icons.Rounded.Fingerprint,
            contentDescription = null,
            tint = if (wrapExists) colors.mint else colors.textSecondary,
            modifier = Modifier.padding(end = VultaSpacing.m)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_biometric_title),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Switch(
            checked = wrapExists,
            onCheckedChange = { turnOn ->
                if (!busy) {
                    if (turnOn) onEnable() else onDisable()
                }
            },
            // وقتی خاموش است و سخت‌افزار نیست، سوئیچ غیرقابل لمس است
            enabled = !busy && (wrapExists || hardwareAvailable)
        )
    }
}

@Composable
private fun SwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = VultaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = VultaSpacing.s, vertical = VultaSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.padding(end = VultaSpacing.m)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

