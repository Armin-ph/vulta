package com.vulta.app.ui.screens.setup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.core.backup.BackupMode
import com.vulta.app.core.backup.BackupPreview
import com.vulta.app.ui.components.NoticeBox
import com.vulta.app.ui.components.NoticeSeverity
import com.vulta.app.ui.components.SecondaryButton
import com.vulta.app.ui.screens.backup.BackupIo
import com.vulta.app.ui.security.BiometricUnlock
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.fragment.app.FragmentActivity

/**
 * جریان کامل ساخت گاوصندوق در یک صفحه با چهار مرحله.
 *
 * چرا یک Composable و نه Navigation؟ چون مراحل حالت داخلی یک فرایندند و
 * بازگشت بین آن‌ها نباید مثل صفحه‌های مستقل انیمیشن/back-stack بسازد.
 *
 * نکته‌ی امنیتی: رمز اصلی در `remember` محلی است (نه ViewModel، نه
 * rememberSaveable) تا با چرخش صفحه یا ذخیره‌ی وضعیت روی دیسک ننشیند.
 */
@Composable
fun SetupFlowScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: SetupViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors

    LaunchedEffect(state.finished) {
        if (state.finished) onFinished()
    }

    // بازکردن فایل بکاپ از سیستم (SAF) — بایت‌ها به ViewModel می‌روند تا در Bundle ننشینند.
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { BackupIo.read(context, uri) } }
                    .onSuccess { bytes -> vm.loadRestoreFile(bytes) }
                    .onFailure { vm.showError(com.vulta.app.R.string.err_backup_corrupt) }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.bg, colors.bgElevated, colors.bg)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VultaSpacing.screenHorizontal),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(VultaSpacing.xxxl))

            when (state.step) {
                SetupStep.INTRO -> IntroStep(
                    onStart = vm::start,
                    onRestore = vm::startRestore
                )

                SetupStep.PASSWORD -> PasswordStep(
                    busy = state.busy,
                    errorRes = state.errorRes,
                    onSubmit = vm::createVault
                )

                SetupStep.RECOVERY_KEY -> RecoveryKeyStep(
                    key = state.recoveryKey,
                    onContinue = vm::acknowledgeRecoveryKey
                )

                SetupStep.BIOMETRIC -> BiometricStep(
                    busy = state.busy,
                    errorRes = state.errorRes,
                    wrapCipher = vm::biometricWrapCipher,
                    onCipher = vm::enableBiometric,
                    onSkip = vm::skipBiometric
                )

                SetupStep.RESTORE -> RestoreStep(
                    busy = state.busy,
                    errorRes = state.errorRes,
                    preview = state.restorePreview,
                    needsPassword = state.restoreNeedsPassword,
                    onPickFile = { openLauncher.launch(arrayOf("*/*")) },
                    onRestore = vm::restoreVault,
                    onBack = vm::back
                )
            }

            Spacer(Modifier.height(VultaSpacing.xxxl))
        }
    }
}

@Composable
private fun IntroStep(onStart: () -> Unit, onRestore: () -> Unit) {
    val colors = VultaTheme.colors

    StepTitle(
        title = stringResource(R.string.setup_intro_title),
        subtitle = stringResource(R.string.setup_intro_body)
    )

    Spacer(Modifier.height(VultaSpacing.xxl))

    BulletRow(R.string.setup_intro_b1)
    BulletRow(R.string.setup_intro_b2)
    BulletRow(R.string.setup_intro_b3)

    Spacer(Modifier.height(VultaSpacing.xxxl))

    PrimaryButton(text = stringResource(R.string.setup_intro_start), enabled = true, onClick = onStart)

    Spacer(Modifier.height(VultaSpacing.m))

    SecondaryButton(
        text = stringResource(R.string.setup_restore_cta),
        onClick = onRestore,
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(Modifier.height(VultaSpacing.l))
    Text(
        text = stringResource(R.string.setup_intro_footnote),
        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        color = colors.textTertiary,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun PasswordStep(
    busy: Boolean,
    errorRes: Int?,
    onSubmit: (CharArray) -> Unit
) {
    val colors = VultaTheme.colors
    // عمداً remember (نه rememberSaveable): رمز در SavedState نمی‌نشیند.
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var revealed by remember { mutableStateOf(false) }

    // ⚠️ `passwordChecks` همیشه هر سه چک را برمی‌گرداند (با پرچم passed) —
    // این همان لیستی است که چک‌لیست نشان می‌دهد. شرط ارسال «همه پاس شده» است،
    // نه «لیست خالی»؛ version قبلی با issues.isEmpty() دکمه را برای همیشه
    // غیرفعال می‌کرد (باگ گزارش‌شده روی دستگاه).
    val checks = remember(password) { passwordChecks(password) }
    val mismatch = confirm.isNotEmpty() && password != confirm
    val canSubmit = password.isNotEmpty() && password == confirm && checks.all { it.passed } && !busy

    StepTitle(
        title = stringResource(R.string.setup_password_title),
        subtitle = stringResource(R.string.setup_password_subtitle)
    )

    Spacer(Modifier.height(VultaSpacing.xxl))

    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text(stringResource(R.string.setup_password_label)) },
        singleLine = true,
        visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        trailingIcon = {
            IconButton(onClick = { revealed = !revealed }) {
                Icon(
                    imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(R.string.common_show_password)
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(Modifier.height(VultaSpacing.m))

    OutlinedTextField(
        value = confirm,
        onValueChange = { confirm = it },
        label = { Text(stringResource(R.string.setup_password_confirm)) },
        singleLine = true,
        isError = mismatch,
        visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(Modifier.height(VultaSpacing.m))

    PasswordChecklist(issues = checks)

    if (mismatch) {
        Spacer(Modifier.height(VultaSpacing.s))
        Text(
            text = stringResource(R.string.err_password_mismatch),
            color = colors.coral,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall
        )
    }

    if (errorRes != null) {
        Spacer(Modifier.height(VultaSpacing.s))
        Text(
            text = stringResource(errorRes),
            color = colors.coral,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall
        )
    }

    Spacer(Modifier.height(VultaSpacing.xxl))

    PrimaryButton(
        text = stringResource(if (busy) R.string.setup_password_creating else R.string.setup_password_create),
        enabled = canSubmit,
        busy = busy,
        onClick = { onSubmit(password.toCharArray()) }
    )

    Spacer(Modifier.height(VultaSpacing.m))
    Text(
        text = stringResource(R.string.setup_password_hint),
        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        color = colors.textTertiary,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun RecoveryKeyStep(
    key: String,
    onContinue: () -> Unit
) {
    val colors = VultaTheme.colors
    val clipboard = LocalClipboardManager.current
    var acknowledged by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    StepTitle(
        title = stringResource(R.string.setup_recovery_title),
        subtitle = stringResource(R.string.setup_recovery_subtitle)
    )

    Spacer(Modifier.height(VultaSpacing.xl))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceHigh, RoundedCornerShape(VultaRadius.m))
            .padding(VultaSpacing.xl)
    ) {
        Text(
            text = key,
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }

    Spacer(Modifier.height(VultaSpacing.m))

    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = {
            clipboard.setText(AnnotatedString(key))
            copied = true
        }) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = colors.primary)
            Spacer(Modifier.width(VultaSpacing.s))
            Text(
                text = stringResource(if (copied) R.string.setup_recovery_copied else R.string.setup_recovery_copy),
                color = colors.primary
            )
        }
    }

    Spacer(Modifier.height(VultaSpacing.l))

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        Checkbox(checked = acknowledged, onCheckedChange = { acknowledged = it })
        Spacer(Modifier.width(VultaSpacing.s))
        Text(
            text = stringResource(R.string.setup_recovery_ack),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = VultaSpacing.m)
        )
    }

    Spacer(Modifier.height(VultaSpacing.l))

    Text(
        text = stringResource(R.string.setup_recovery_warning),
        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        color = colors.coral
    )

    Spacer(Modifier.height(VultaSpacing.xxl))

    PrimaryButton(
        text = stringResource(R.string.setup_recovery_continue),
        enabled = acknowledged,
        onClick = onContinue
    )
}

@Composable
private fun BiometricStep(
    busy: Boolean,
    errorRes: Int?,
    wrapCipher: suspend () -> javax.crypto.Cipher?,
    onCipher: (javax.crypto.Cipher) -> Unit,
    onSkip: () -> Unit
) {
    val colors = VultaTheme.colors
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    val available = remember { activity != null && BiometricUnlock.isAvailable(context) }
    var promptError by remember { mutableStateOf<String?>(null) }

    StepTitle(
        title = stringResource(R.string.setup_biometric_title),
        subtitle = stringResource(R.string.setup_biometric_subtitle)
    )

    Spacer(Modifier.height(VultaSpacing.xl))

    Icon(
        imageVector = Icons.Rounded.Fingerprint,
        contentDescription = null,
        tint = if (available) colors.mint else colors.textTertiary,
        modifier = Modifier.size(56.dp)
    )

    Spacer(Modifier.height(VultaSpacing.l))

    if (!available) {
        Text(
            text = stringResource(R.string.setup_biometric_unavailable),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
    }

    if (promptError != null) {
        Text(
            text = promptError!!,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = colors.coral,
            textAlign = TextAlign.Center
        )
    }

    if (errorRes != null) {
        Text(
            text = stringResource(errorRes),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = colors.coral,
            textAlign = TextAlign.Center
        )
    }

    Spacer(Modifier.height(VultaSpacing.xxl))

    if (available && activity != null) {
        PrimaryButton(
            text = stringResource(R.string.setup_biometric_enable),
            enabled = !busy,
            busy = busy,
            onClick = {
                promptError = null
                scope.launch {
                    val cipher = wrapCipher()
                    if (cipher == null) {
                        promptError = context.getString(R.string.err_biometric_unavailable)
                        return@launch
                    }
                    BiometricUnlock.prompt(
                        activity = activity,
                        title = context.getString(R.string.biometric_prompt_title),
                        subtitle = context.getString(R.string.setup_biometric_prompt_subtitle),
                        negativeButton = context.getString(R.string.common_cancel),
                        cipher = cipher,
                        onSuccess = { authenticated -> onCipher(authenticated) },
                        onError = { code, _ ->
                            if (!BiometricUnlock.isUserCancel(code)) {
                                promptError = context.getString(R.string.err_biometric_failed)
                            }
                        }
                    )
                }
            }
        )
        Spacer(Modifier.height(VultaSpacing.m))
    }

    TextButton(onClick = onSkip, enabled = !busy) {
        Text(text = stringResource(R.string.setup_biometric_skip), color = colors.textSecondary)
    }
}

// ---------------------------------------------------------------------------
// اجزای کوچک مشترک (دیزاین‌سیستم کامل در فاز ۴ می‌آید)
// ---------------------------------------------------------------------------

@Composable
private fun StepTitle(title: String, subtitle: String) {
    val colors = VultaTheme.colors
    Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = null,
        tint = colors.primary,
        modifier = Modifier.size(40.dp)
    )
    Spacer(Modifier.height(VultaSpacing.l))
    Text(
        text = title,
        style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
        color = colors.textPrimary,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(VultaSpacing.s))
    Text(
        text = subtitle,
        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun BulletRow(textRes: Int) {
    val colors = VultaTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = colors.mint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(VultaSpacing.m))
        Text(
            text = stringResource(textRes),
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
    }
}

/**
 * مرحله‌ی «بازگردانی از فایل بکاپ» در راه‌اندازی اولیه.
 *
 * دو حالت: فایل هنوز انتخاب نشده (شرح + دکمه‌ی انتخاب)، یا پیش‌نمایش فایل
 * + رمز بکاپ + تأیید. بکاپ‌های «کلید دستگاه» (VAULT_KEY) روی نصب تازه قابل
 * بازگردانی نیستند و مسدود با توضیح نمایش داده می‌شوند.
 */
@Composable
private fun RestoreStep(
    busy: Boolean,
    errorRes: Int?,
    preview: BackupPreview?,
    needsPassword: Boolean,
    onPickFile: () -> Unit,
    onRestore: (CharArray?) -> Unit,
    onBack: () -> Unit
) {
    val colors = VultaTheme.colors
    var password by remember { mutableStateOf("") }

    StepTitle(
        title = stringResource(R.string.setup_restore_title),
        subtitle = stringResource(R.string.setup_restore_subtitle)
    )

    Spacer(Modifier.height(VultaSpacing.xl))

    if (preview == null) {
        // ── فایل هنوز انتخاب نشده ──
        Text(
            text = stringResource(R.string.setup_restore_intro_note),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(VultaSpacing.xxl))

        PrimaryButton(
            text = stringResource(R.string.setup_restore_pick),
            enabled = !busy,
            busy = busy,
            onClick = onPickFile
        )

        TextButton(onClick = onBack, enabled = !busy) {
            Text(text = stringResource(R.string.common_back), color = colors.textSecondary)
        }
    } else {
        // ── پیش‌نمایش فایل انتخاب‌شده ──
        RestorePreviewRow(
            stringResource(R.string.backup_preview_mode),
            previewModeLabel(preview.mode)
        )
        RestorePreviewRow(
            stringResource(R.string.backup_preview_items),
            preview.itemCount.toString()
        )

        Spacer(Modifier.height(VultaSpacing.s))

        if (!needsPassword) {
            NoticeBox(
                text = stringResource(R.string.setup_restore_blocked),
                severity = NoticeSeverity.WARNING
            )
        } else {
            Spacer(Modifier.height(VultaSpacing.m))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.backup_password_label)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(VultaSpacing.xxl))

            PrimaryButton(
                text = stringResource(R.string.backup_restore_confirm),
                enabled = !busy && password.isNotEmpty(),
                busy = busy,
                onClick = {
                    onRestore(password.toCharArray())
                    password = ""
                }
            )
        }

        Spacer(Modifier.height(VultaSpacing.l))
        TextButton(onClick = onPickFile, enabled = !busy) {
            Text(text = stringResource(R.string.setup_restore_pick), color = colors.primary)
        }
        TextButton(onClick = onBack, enabled = !busy) {
            Text(text = stringResource(R.string.common_back), color = colors.textSecondary)
        }
    }

    if (errorRes != null) {
        Spacer(Modifier.height(VultaSpacing.s))
        Text(
            text = stringResource(errorRes),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = colors.coral,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun RestorePreviewRow(label: String, value: String) {
    val colors = VultaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
    }
}

@Composable
private fun previewModeLabel(mode: BackupMode): String = stringResource(
    if (mode == BackupMode.PASSWORD) {
        R.string.backup_mode_password
    } else {
        R.string.backup_mode_device
    }
)

@Composable
private fun PasswordChecklist(issues: List<PasswordCheck>) {
    val colors = VultaTheme.colors
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VultaSpacing.xs)) {
        issues.forEach { check ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (check.passed) Icons.Rounded.Check else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (check.passed) colors.mint else colors.textTertiary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(VultaSpacing.s))
                Text(
                    text = stringResource(check.labelRes),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = if (check.passed) colors.mint else colors.textTertiary
                )
            }
        }
    }
}

@Composable
private fun PrimaryButton(
    text: String,
    enabled: Boolean,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    val colors = VultaTheme.colors
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = RoundedCornerShape(VultaRadius.s),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = androidx.compose.ui.graphics.Color.White,
            disabledContainerColor = colors.surfaceHigh,
            disabledContentColor = colors.textTertiary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(VultaSize.primaryButtonHeight)
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = colors.textPrimary
            )
            Spacer(Modifier.width(VultaSpacing.m))
        }
        Text(text = text, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
    }
}

// ---------------------------------------------------------------------------

private data class PasswordCheck(val labelRes: Int, val passed: Boolean)

private fun passwordChecks(password: String): List<PasswordCheck> = listOf(
    PasswordCheck(R.string.check_min_length, password.length >= 10),
    PasswordCheck(R.string.check_not_common, password.isNotEmpty() && password.lowercase() !in COMMON_HINTS),
    PasswordCheck(R.string.check_mixed, password.any { !it.isDigit() && it.isLetter() } || password.length >= 14)
)

private val COMMON_HINTS = setOf("password", "password123", "1234567890", "qwerty12345")
