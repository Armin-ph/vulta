package com.vulta.app.ui.screens.backup

import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.core.backup.BackupMode
import com.vulta.app.core.backup.BackupPreview
import com.vulta.app.core.backup.BackupVerification
import com.vulta.app.data.backup.BackupRecord
import com.vulta.app.data.backup.RestorePolicy
import com.vulta.app.data.backup.RestoreReport
import com.vulta.app.ui.components.ConfirmDialog
import com.vulta.app.ui.components.InfoRow
import com.vulta.app.ui.components.NoticeBox
import com.vulta.app.ui.components.NoticeSeverity
import com.vulta.app.ui.components.PillChip
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.SecondaryButton
import com.vulta.app.ui.components.SectionHeader
import com.vulta.app.ui.components.ToastKind
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaSheet
import com.vulta.app.ui.components.VultaTextField
import com.vulta.app.ui.components.VultaToast
import com.vulta.app.ui.components.VultaTopBar
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** هدف بازکردن فایل از سیستم. */
private enum class OpenPurpose { RESTORE, VERIFY }

/**
 * صفحه‌ی «بکاپ محلی» (`docs/07` §۱۲).
 *
 * سه کار انجام می‌دهد و هیچ کار دیگری:
 *  ۱. ساخت بکاپ (کلید دستگاه یا رمز دلخواه) و ذخیره در محل دلخواه/فضای اپ
 *  ۲. فهرست بکاپ‌های داخلی + حذف/بررسی/بازگردانی
 *  ۳. بازگردانی هر فایل `.vulta` با پیش‌نمایش قبل از نوشتن
 */
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: BackupViewModel = viewModel()
    val state by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = VultaTheme.colors

    var showCreate by remember { mutableStateOf(false) }
    var createMode by remember { mutableStateOf(BackupMode.VAULT_KEY) }
    var createPassword by remember { mutableStateOf("") }
    var createConfirm by remember { mutableStateOf("") }
    var exportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var openPurpose by remember { mutableStateOf(OpenPurpose.RESTORE) }
    var actionRecord by remember { mutableStateOf<BackupRecord?>(null) }
    var deleteTarget by remember { mutableStateOf<BackupRecord?>(null) }
    var localToast by remember { mutableStateOf<BackupToast?>(null) }

    // --- SAF: نوشتن ---
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(MIME_BACKUP)
    ) { uri: Uri? ->
        val bytes = exportBytes
        exportBytes = null
        if (uri != null && bytes != null) {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { BackupIo.write(context, uri, bytes) } }
                    .onSuccess {
                        localToast = BackupToast(
                            context.getString(R.string.backup_exported_toast),
                            error = false
                        )
                    }
                    .onFailure {
                        localToast = BackupToast(
                            context.getString(R.string.err_storage),
                            error = true
                        )
                    }
            }
        }
    }

    // --- SAF: خواندن ---
    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val purpose = openPurpose
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { BackupIo.read(context, uri) } }
                    .onSuccess { bytes ->
                        if (purpose == OpenPurpose.RESTORE) {
                            vm.openFile(bytes)
                        } else {
                            vm.verifyFile(bytes, null)
                        }
                    }
                    .onFailure {
                        localToast = BackupToast(
                            context.getString(R.string.err_backup_corrupt),
                            error = true
                        )
                    }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize().background(colors.bg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            VultaTopBar(
                title = stringResource(R.string.backup_title),
                subtitle = stringResource(R.string.backup_subtitle),
                onBack = onBack
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = VultaSpacing.screenHorizontal)
            ) {
                Spacer(Modifier.height(VultaSpacing.m))

                LastBackupCard(
                    latest = state.latest,
                    onBackupNow = { showCreate = true },
                    busy = state.busy
                )

                Spacer(Modifier.height(VultaSpacing.l))

                SectionHeader(title = stringResource(R.string.backup_section_schedule))

                Spacer(Modifier.height(VultaSpacing.s))

                VultaCard {
                    Column(modifier = Modifier.padding(VultaSpacing.m)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = colors.mint,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(VultaSpacing.s))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.backup_auto_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = stringResource(R.string.backup_auto_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Switch(
                                checked = state.autoBackupEnabled,
                                onCheckedChange = vm::setAutoBackup
                            )
                        }

                        Spacer(Modifier.height(VultaSpacing.m))

                        Text(
                            text = stringResource(R.string.backup_retention_title),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary
                        )
                        Spacer(Modifier.height(VultaSpacing.s))
                        Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                            RETENTION_CHOICES.forEach { value ->
                                PillChip(
                                    text = stringResource(R.string.backup_retention_value, value),
                                    selected = state.retention == value,
                                    onClick = { vm.setRetention(value) }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(VultaSpacing.l))

                SectionHeader(title = stringResource(R.string.backup_section_files))

                Spacer(Modifier.height(VultaSpacing.s))

                if (state.records.isEmpty()) {
                    VultaCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(VultaSpacing.l),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = colors.textTertiary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(VultaSpacing.s))
                            Text(
                                text = stringResource(R.string.backup_empty_files),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            Text(
                                text = stringResource(R.string.backup_empty_files_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textTertiary
                            )
                        }
                    }
                } else {
                    VultaCard {
                        Column(modifier = Modifier.padding(VultaSpacing.s)) {
                            state.records.forEach { record ->
                                InfoRow(
                                    icon = if (record.encMode == BackupMode.PASSWORD.name) {
                                        Icons.Rounded.Password
                                    } else {
                                        Icons.Rounded.Lock
                                    },
                                    title = record.fileName,
                                    subtitle = recordSubtitle(record),
                                    onClick = { actionRecord = record }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(VultaSpacing.l))

                SecondaryButton(
                    text = stringResource(R.string.backup_action_restore_file),
                    onClick = {
                        openPurpose = OpenPurpose.RESTORE
                        openLauncher.launch(arrayOf(MIME_ANY))
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(VultaSpacing.s))

                SecondaryButton(
                    text = stringResource(R.string.backup_action_verify_file),
                    onClick = {
                        openPurpose = OpenPurpose.VERIFY
                        openLauncher.launch(arrayOf(MIME_ANY))
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(VultaSpacing.m))

                Text(
                    text = stringResource(R.string.backup_internal_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary
                )

                Spacer(Modifier.height(VultaSpacing.xxl))
            }
        }

        if (state.busy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.scrim.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.primary)
            }
        }

        // --- توست‌ها ---
        val toast = state.toast ?: localToast
        VultaToast(
            message = toast?.text,
            kind = if (toast?.error == true) ToastKind.ERROR else ToastKind.SUCCESS,
            onDismissed = {
                vm.clearToast()
                localToast = null
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(VultaSpacing.l)
        )

        // --- شیت ساخت بکاپ ---
        if (showCreate) {
            CreateBackupSheet(
                mode = createMode,
                onModeChange = { createMode = it },
                password = createPassword,
                onPasswordChange = { createPassword = it },
                confirm = createConfirm,
                onConfirmChange = { createConfirm = it },
                onDismiss = {
                    showCreate = false
                    createPassword = ""
                    createConfirm = ""
                },
                onSaveExternal = {
                    val secret = validatedPassword(createPassword, createConfirm)
                    if (createMode == BackupMode.PASSWORD && secret == null) {
                        localToast = BackupToast(
                            context.getString(R.string.backup_password_mismatch),
                            error = true
                        )
                    } else {
                        showCreate = false
                        vm.createBackup(createMode, secret) { bytes, name ->
                            exportBytes = bytes
                            createLauncher.launch(name)
                        }
                        createPassword = ""
                        createConfirm = ""
                    }
                },
                onSaveInternal = {
                    val secret = validatedPassword(createPassword, createConfirm)
                    if (createMode == BackupMode.PASSWORD && secret == null) {
                        localToast = BackupToast(
                            context.getString(R.string.backup_password_mismatch),
                            error = true
                        )
                    } else {
                        showCreate = false
                        vm.saveInternal(createMode, secret)
                        createPassword = ""
                        createConfirm = ""
                    }
                }
            )
        }

        // --- شیت پیش‌نمایش/بازگردانی ---
        val preview = state.pendingPreview
        if (preview != null) {
            RestoreSheet(
                preview = preview,
                needsPassword = state.pendingNeedsPassword,
                busy = state.busy,
                onDismiss = { vm.dismissPending() },
                onRestore = { policy, password -> vm.restore(policy, password) }
            )
        }

        // --- شیت نتیجه بررسی ---
        val verification = state.verification
        if (verification != null) {
            VerificationSheet(
                verification = verification,
                onDismiss = { vm.verifyDismiss() }
            )
        }

        // --- شیت گزارش بازگردانی ---
        val report = state.restoreReport
        if (report != null) {
            ReportSheet(report = report, onDismiss = { vm.clearReport() })
        }

        // --- اکشن روی یک بکاپ داخلی ---
        val record = actionRecord
        if (record != null) {
            RecordActionsSheet(
                record = record,
                onDismiss = { actionRecord = null },
                onVerify = {
                    actionRecord = null
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) { BackupIo.read(vm.fileOf(record)) }
                        }.onSuccess { bytes -> vm.verifyFile(bytes, null) }
                            .onFailure {
                                localToast = BackupToast(
                                    context.getString(R.string.backup_record_missing),
                                    error = true
                                )
                            }
                    }
                },
                onRestore = {
                    actionRecord = null
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) { BackupIo.read(vm.fileOf(record)) }
                        }.onSuccess { bytes -> vm.openFile(bytes) }
                            .onFailure {
                                localToast = BackupToast(
                                    context.getString(R.string.backup_record_missing),
                                    error = true
                                )
                            }
                    }
                },
                onDelete = {
                    actionRecord = null
                    deleteTarget = record
                }
            )
        }

        val target = deleteTarget
        if (target != null) {
            ConfirmDialog(
                title = stringResource(R.string.backup_delete_title),
                message = stringResource(R.string.backup_delete_body, target.fileName),
                confirmText = stringResource(R.string.backup_delete_confirm),
                dismissText = stringResource(R.string.common_cancel),
                destructive = true,
                onConfirm = {
                    deleteTarget = null
                    vm.delete(target) { message ->
                        localToast = BackupToast(message, error = false)
                    }
                },
                onDismiss = { deleteTarget = null }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// بخش‌های صفحه
// ---------------------------------------------------------------------------

@Composable
private fun LastBackupCard(
    latest: BackupRecord?,
    busy: Boolean,
    onBackupNow: () -> Unit
) {
    val colors = VultaTheme.colors
    val last = latest?.takeIf { it.fileExists }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VultaRadius.l))
            .background(
                Brush.linearGradient(
                    listOf(
                        colors.gradientStart.copy(alpha = 0.16f),
                        colors.gradientEnd.copy(alpha = 0.12f)
                    )
                )
            )
            .padding(VultaSpacing.l)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Backup,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(VultaSpacing.m))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.backup_last_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (last == null) {
                        stringResource(R.string.backup_last_none)
                    } else {
                        relativeTime(last.createdAt)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                if (last != null) {
                    Text(
                        text = stringResource(
                            R.string.backup_last_meta,
                            formatBytes(last.sizeBytes),
                            last.itemCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary
                    )
                } else {
                    Text(
                        text = stringResource(R.string.backup_last_never_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary
                    )
                }
            }
        }

        Spacer(Modifier.height(VultaSpacing.m))

        PrimaryButton(
            text = stringResource(R.string.backup_cta_create),
            onClick = onBackupNow,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CreateBackupSheet(
    mode: BackupMode,
    onModeChange: (BackupMode) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    confirm: String,
    onConfirmChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSaveExternal: () -> Unit,
    onSaveInternal: () -> Unit
) {
    val colors = VultaTheme.colors

    // نمایش/مخفی‌سازی مستقل برای هر کادر — با تغییر یکی، دیگری دست نمی‌خورد.
    var passwordRevealed by remember { mutableStateOf(false) }
    var confirmRevealed by remember { mutableStateOf(false) }

    VultaSheet(title = stringResource(R.string.backup_create_title), onDismiss = onDismiss) {
        ModeOption(
            icon = Icons.Rounded.Lock,
            title = stringResource(R.string.backup_mode_device),
            body = stringResource(R.string.backup_mode_device_desc),
            selected = mode == BackupMode.VAULT_KEY,
            onClick = { onModeChange(BackupMode.VAULT_KEY) }
        )
        ModeOption(
            icon = Icons.Rounded.Password,
            title = stringResource(R.string.backup_mode_password),
            body = stringResource(R.string.backup_mode_password_desc),
            selected = mode == BackupMode.PASSWORD,
            onClick = { onModeChange(BackupMode.PASSWORD) }
        )

        if (mode == BackupMode.PASSWORD) {
            Spacer(Modifier.height(VultaSpacing.s))
            VultaTextField(
                value = password,
                onValueChange = onPasswordChange,
                label = stringResource(R.string.backup_password_label),
                isPassword = true,
                revealed = passwordRevealed,
                onToggleReveal = { passwordRevealed = !passwordRevealed },
                keyboardType = KeyboardType.Password
            )
            Spacer(Modifier.height(VultaSpacing.s))
            VultaTextField(
                value = confirm,
                onValueChange = onConfirmChange,
                label = stringResource(R.string.backup_password_confirm),
                isPassword = true,
                revealed = confirmRevealed,
                onToggleReveal = { confirmRevealed = !confirmRevealed },
                keyboardType = KeyboardType.Password,
                isError = confirm.isNotEmpty() && confirm != password,
                supportingText = if (confirm.isNotEmpty() && confirm != password) {
                    stringResource(R.string.backup_password_mismatch)
                } else {
                    stringResource(R.string.backup_password_hint)
                }
            )
        } else {
            Spacer(Modifier.height(VultaSpacing.s))
            NoticeBox(
                text = stringResource(R.string.backup_mode_device_warning),
                severity = NoticeSeverity.WARNING
            )
        }

        Spacer(Modifier.height(VultaSpacing.m))

        PrimaryButton(
            text = stringResource(R.string.backup_save_external),
            onClick = onSaveExternal,
            icon = Icons.Rounded.FileDownload,
            modifier = Modifier.fillMaxWidth()
        )
        SecondaryButton(
            text = stringResource(R.string.backup_save_internal),
            onClick = onSaveInternal,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = stringResource(R.string.backup_password_never_stored),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary
        )
    }
}

@Composable
private fun ModeOption(
    icon: ImageVector,
    title: String,
    body: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = VultaTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(VultaRadius.m))
            .background(
                when {
                    !enabled -> colors.surfaceSunken
                    selected -> colors.primary.copy(alpha = 0.12f)
                    else -> colors.surfaceHigh
                }
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(VultaSpacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled && selected) colors.primary else colors.textTertiary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(VultaSpacing.m))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.textPrimary else colors.textTertiary
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) colors.textSecondary else colors.textTertiary
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RestoreSheet(
    preview: BackupPreview,
    needsPassword: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onRestore: (RestorePolicy, CharArray?) -> Unit
) {
    val colors = VultaTheme.colors
    var policy by remember { mutableStateOf(RestorePolicy.REPLACE) }
    var password by remember { mutableStateOf("") }

    VultaSheet(title = stringResource(R.string.backup_preview_title), onDismiss = onDismiss) {
        PreviewRow(stringResource(R.string.backup_preview_created), relativeTime(preview.createdAt))
        PreviewRow(
            stringResource(R.string.backup_preview_items),
            preview.itemCount.toString()
        )
        PreviewRow(
            stringResource(R.string.backup_preview_totp),
            preview.totpCount.toString()
        )
        PreviewRow(stringResource(R.string.backup_preview_app), preview.appVersion)
        PreviewRow(
            stringResource(R.string.backup_preview_mode),
            if (preview.mode == BackupMode.PASSWORD) {
                stringResource(R.string.backup_mode_password)
            } else {
                stringResource(R.string.backup_mode_device)
            }
        )

        Spacer(Modifier.height(VultaSpacing.s))

        Text(
            text = if (preview.containsKeys) {
                stringResource(R.string.backup_preview_contains_keys)
            } else {
                stringResource(R.string.backup_preview_no_keys)
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (!preview.sameVault) {
            Text(
                text = stringResource(R.string.backup_preview_other_vault),
                style = MaterialTheme.typography.bodySmall,
                color = colors.amber
            )
        }

        Spacer(Modifier.height(VultaSpacing.m))

        SectionHeader(title = stringResource(R.string.backup_policy_title))

        ModeOption(
            icon = Icons.Rounded.Restore,
            title = stringResource(R.string.backup_policy_replace),
            body = stringResource(R.string.backup_policy_replace_desc),
            selected = policy == RestorePolicy.REPLACE,
            onClick = { policy = RestorePolicy.REPLACE }
        )
        ModeOption(
            icon = Icons.Rounded.PlayArrow,
            title = stringResource(R.string.backup_policy_merge),
            body = if (preview.sameVault) {
                stringResource(R.string.backup_policy_merge_desc)
            } else {
                stringResource(R.string.backup_preview_other_vault)
            },
            enabled = preview.sameVault,
            selected = policy == RestorePolicy.MERGE && preview.sameVault,
            onClick = { if (preview.sameVault) policy = RestorePolicy.MERGE }
        )

        if (needsPassword) {
            Spacer(Modifier.height(VultaSpacing.s))
            VultaTextField(
                value = password,
                onValueChange = { password = it },
                label = stringResource(R.string.backup_password_label),
                isPassword = true,
                keyboardType = KeyboardType.Password
            )
        }

        Spacer(Modifier.height(VultaSpacing.m))

        PrimaryButton(
            text = stringResource(R.string.backup_restore_confirm),
            onClick = {
                val secret = if (needsPassword && password.isNotEmpty()) {
                    password.toCharArray()
                } else {
                    null
                }
                onRestore(policy, secret)
                password = ""
            },
            enabled = !busy && (!needsPassword || password.isNotEmpty()),
            loading = busy,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = stringResource(R.string.backup_restore_warning),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary
        )
    }
}

@Composable
private fun VerificationSheet(verification: BackupVerification, onDismiss: () -> Unit) {
    VultaSheet(title = stringResource(R.string.backup_verify_title), onDismiss = onDismiss) {
        CheckRow(stringResource(R.string.backup_verify_header), verification.headerHashOk)
        CheckRow(stringResource(R.string.backup_verify_decrypt), verification.decryptOk)
        CheckRow(stringResource(R.string.backup_verify_payload), verification.payloadHashOk)
        CheckRow(stringResource(R.string.backup_verify_shape), verification.payloadShapeOk)
        when (verification.sampleOk) {
            true -> CheckRow(stringResource(R.string.backup_verify_sample), true)
            false -> CheckRow(stringResource(R.string.backup_verify_sample), false)
            null -> PreviewRow(
                stringResource(R.string.backup_verify_sample),
                stringResource(R.string.backup_verify_skipped)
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
private fun ReportSheet(report: RestoreReport, onDismiss: () -> Unit) {
    val colors = VultaTheme.colors

    VultaSheet(title = stringResource(R.string.backup_restore_done), onDismiss = onDismiss) {
        PreviewRow(stringResource(R.string.backup_report_added_label), report.itemsAdded.toString())
        PreviewRow(stringResource(R.string.backup_report_updated_label), report.itemsUpdated.toString())
        PreviewRow(stringResource(R.string.backup_report_kept_label), report.itemsKept.toString())
        PreviewRow(stringResource(R.string.backup_report_totp_label), report.totpSaved.toString())

        if (report.keysReplaced) {
            Text(
                text = stringResource(R.string.backup_report_keys_changed),
                style = MaterialTheme.typography.bodySmall,
                color = colors.amber
            )
        }
        report.emergencyBackup?.let { name ->
            Text(
                text = stringResource(R.string.backup_report_emergency, name),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )
        }

        if (report.sessionLocked) {
            Text(
                text = stringResource(R.string.backup_restore_locked_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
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
private fun RecordActionsSheet(
    record: BackupRecord,
    onDismiss: () -> Unit,
    onVerify: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = VultaTheme.colors

    VultaSheet(title = record.fileName, onDismiss = onDismiss) {
        InfoRow(
            icon = Icons.Rounded.VerifiedUser,
            title = stringResource(R.string.backup_action_verify_file),
            subtitle = null,
            onClick = onVerify
        )
        InfoRow(
            icon = Icons.Rounded.Restore,
            title = stringResource(R.string.backup_action_restore_file),
            subtitle = null,
            onClick = onRestore
        )
        InfoRow(
            icon = Icons.Rounded.DeleteOutline,
            title = stringResource(R.string.backup_delete_confirm),
            subtitle = null,
            onClick = onDelete
        )
        if (!record.fileExists) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = colors.coral,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(VultaSpacing.s))
                Text(
                    text = stringResource(R.string.backup_record_missing),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.coral
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// ریزکامپوننت‌ها
// ---------------------------------------------------------------------------

@Composable
private fun PreviewRow(label: String, value: String) {
    val colors = VultaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )
    }
}

@Composable
private fun CheckRow(label: String, ok: Boolean) {
    val colors = VultaTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(if (ok) R.string.backup_ok else R.string.backup_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = if (ok) colors.mint else colors.coral
        )
    }
}

@Composable
private fun recordSubtitle(record: BackupRecord): String {
    val parts = ArrayList<String>(3)
    parts += formatBytes(record.sizeBytes)
    parts += relativeTime(record.createdAt)
    parts += stringResource(
        if (record.mode == com.vulta.app.data.backup.BackupManager.SOURCE_AUTO) {
            R.string.backup_record_auto
        } else {
            R.string.backup_record_manual
        }
    )
    if (!record.fileExists) parts += stringResource(R.string.backup_record_missing)
    return parts.joinToString(" · ")
}

@Composable
private fun relativeTime(timestamp: Long): String = DateUtils.getRelativeTimeSpanString(
    timestamp,
    System.currentTimeMillis(),
    DateUtils.MINUTE_IN_MILLIS,
    DateUtils.FORMAT_ABBREV_RELATIVE
).toString()

/** رمز معتبر برای حالت PASSWORD؛ `null` یعنی نامعتبر. */
private fun validatedPassword(password: String, confirm: String): CharArray? =
    if (password.isNotEmpty() && password == confirm) password.toCharArray() else null

private const val MIME_BACKUP = "application/octet-stream"
private const val MIME_ANY = "*/*"
private val RETENTION_CHOICES = listOf(3, 5, 10)
