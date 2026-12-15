package com.vulta.app.ui.screens.tools.totp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.core.totp.TotpEngine
import com.vulta.app.ui.components.ConfirmDialog
import com.vulta.app.ui.components.EmptyState
import com.vulta.app.ui.components.GhostButton
import com.vulta.app.ui.components.PillChip
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.RoundIconButton
import com.vulta.app.ui.components.ToastKind
import com.vulta.app.ui.components.TotpRing
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaTextField
import com.vulta.app.ui.components.VultaToast
import com.vulta.app.ui.components.VultaTopBar
import com.vulta.app.ui.screens.tools.qr.QrScannerScreen
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * احرازگر TOTP (`docs/08` §۷٫۱۲).
 *
 * دو ورودی دارد: اسکن QR (دوربین) و ورود دستی — چون همیشه دوربین در دسترس نیست
 * و بعضی سرویس‌ها فقط secret متنی می‌دهند.
 *
 * در ۵ ثانیهٔ آخر، حلقه و کد amber می‌شوند (معیار پذیرش فاز ۶) تا کاربر کدی که
 * در حال منقضی شدن است کپی نکند. تپ روی خود کد = کپی فوری.
 */
@Composable
fun AuthenticatorScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: AuthenticatorViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors

    var scanning by remember { mutableStateOf(false) }
    var manualEntry by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<AuthenticatorRow?>(null) }
    var toast by remember { mutableStateOf<Pair<String, ToastKind>?>(null) }

    // در lambdaهای غیرکامپوزبل باید از قبل برداشته شوند
    val copiedText = stringResource(R.string.totp_copied)
    val copyFailedText = stringResource(R.string.detail_copy_failed)
    val addedText = stringResource(R.string.totp_added)

    if (scanning) {
        QrScannerScreen(
            onBack = { scanning = false },
            onDecoded = { text ->
                scanning = false
                vm.addFromUri(text) { ok ->
                    if (ok) toast = addedText to ToastKind.SUCCESS
                }
            }
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        VultaTopBar(
            title = stringResource(R.string.tools_totp),
            subtitle = if (state.rows.isEmpty()) {
                null
            } else {
                stringResource(R.string.totp_accounts_count, state.rows.size)
            },
            onBack = onBack,
            actions = {
                GhostButton(
                    text = stringResource(R.string.totp_add),
                    onClick = { scanning = true },
                    enabled = !state.busy
                )
            }
        )

        val errorRes = state.errorRes
        if (errorRes != null) {
            Text(
                text = stringResource(errorRes),
                color = colors.coral,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = VultaSpacing.screenHorizontal)
            )
            Spacer(Modifier.height(VultaSpacing.s))
        }

        when {
            state.loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.primary)
            }

            state.rows.isEmpty() -> Column(modifier = Modifier.fillMaxSize()) {
                EmptyState(
                    icon = Icons.Rounded.Pin,
                    title = stringResource(R.string.totp_empty_title),
                    message = stringResource(R.string.totp_empty_body)
                )
                Spacer(Modifier.weight(1f))
                Column(modifier = Modifier.padding(horizontal = VultaSpacing.screenHorizontal)) {
                    PrimaryButton(
                        text = stringResource(R.string.totp_scan),
                        icon = Icons.Rounded.QrCodeScanner,
                        onClick = { scanning = true }
                    )
                    Spacer(Modifier.height(VultaSpacing.s))
                    GhostButton(
                        text = stringResource(R.string.totp_enter_manually),
                        onClick = { manualEntry = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(VultaSpacing.xxl))
                }
            }

            else -> LazyColumn(
                contentPadding = PaddingValues(
                    start = VultaSpacing.screenHorizontal,
                    end = VultaSpacing.screenHorizontal,
                    bottom = 120.dp
                ),
                verticalArrangement = Arrangement.spacedBy(VultaSpacing.m),
                modifier = Modifier.fillMaxSize()
            ) {
                items(state.rows, key = { it.id }) { row ->
                    AuthenticatorCard(
                        row = row,
                        onCopy = {
                            val ok = vm.copyCode(row)
                            toast = (if (ok) copiedText else copyFailedText) to
                                (if (ok) ToastKind.SUCCESS else ToastKind.ERROR)
                        },
                        onDelete = { deleting = row }
                    )
                }

                item {
                    Spacer(Modifier.height(VultaSpacing.s))
                    PrimaryButton(
                        text = stringResource(R.string.totp_scan),
                        icon = Icons.Rounded.QrCodeScanner,
                        onClick = { scanning = true }
                    )
                    Spacer(Modifier.height(VultaSpacing.s))
                    GhostButton(
                        text = stringResource(R.string.totp_enter_manually),
                        onClick = { manualEntry = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (manualEntry) {
        ManualTotpDialog(
            onDismiss = { manualEntry = false },
            onConfirm = { issuer, account, secret, digits, period, algorithm ->
                vm.addManual(
                    issuer = issuer,
                    accountName = account,
                    secretInput = secret,
                    digits = digits,
                    period = period,
                    algorithm = algorithm
                ) { ok ->
                    if (ok) {
                        manualEntry = false
                        toast = addedText to ToastKind.SUCCESS
                    }
                }
            }
        )
    }

    val removing = deleting
    if (removing != null) {
        ConfirmDialog(
            title = stringResource(R.string.totp_delete_title),
            message = stringResource(R.string.totp_delete_body, removing.issuer),
            confirmText = stringResource(R.string.totp_delete),
            dismissText = stringResource(R.string.common_cancel),
            destructive = true,
            onConfirm = {
                vm.delete(removing.id)
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }

    VultaToast(
        message = toast?.first,
        kind = toast?.second ?: ToastKind.INFO,
        onDismissed = { toast = null }
    )
}

@Composable
private fun AuthenticatorCard(
    row: AuthenticatorRow,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = VultaTheme.colors
    val urgent = row.remaining <= 5
    val interaction = remember { MutableInteractionSource() }

    VultaCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(VultaSpacing.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.issuer.ifBlank { row.accountName },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (row.accountName.isNotBlank() && row.accountName != row.issuer) {
                    Text(
                        text = row.accountName,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(VultaSpacing.xs))
                Text(
                    text = row.displayCode,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = if (urgent) colors.amber else colors.textPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onCopy
                        )
                )
            }

            Spacer(Modifier.width(VultaSpacing.s))
            TotpRing(
                code = "",
                remaining = row.remaining,
                total = row.period,
                size = 56.dp,
                compact = true
            )
            Spacer(Modifier.width(VultaSpacing.xs))
            RoundIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.totp_delete),
                onClick = onDelete,
                tint = colors.textTertiary
            )
        }
    }
}

@Composable
private fun ManualTotpDialog(
    onDismiss: () -> Unit,
    onConfirm: (
        issuer: String,
        account: String,
        secret: String,
        digits: Int,
        period: Int,
        algorithm: TotpEngine.Algorithm
    ) -> Unit
) {
    val colors = VultaTheme.colors

    var issuer by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var digits by remember { mutableStateOf(TotpEngine.DEFAULT_DIGITS) }
    var period by remember { mutableStateOf(TotpEngine.DEFAULT_PERIOD) }
    var algorithm by remember { mutableStateOf(TotpEngine.Algorithm.SHA1) }
    var advanced by remember { mutableStateOf(false) }
    var showSecret by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(stringResource(R.string.totp_manual_title), color = colors.textPrimary) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                VultaTextField(
                    value = issuer,
                    onValueChange = { issuer = it },
                    label = stringResource(R.string.totp_field_issuer)
                )
                Spacer(Modifier.height(VultaSpacing.s))
                VultaTextField(
                    value = account,
                    onValueChange = { account = it },
                    label = stringResource(R.string.totp_field_account)
                )
                Spacer(Modifier.height(VultaSpacing.s))
                VultaTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = stringResource(R.string.totp_field_secret),
                    placeholder = stringResource(R.string.totp_field_secret_hint),
                    isPassword = !showSecret,
                    onToggleReveal = { showSecret = !showSecret }
                )

                Spacer(Modifier.height(VultaSpacing.s))
                GhostButton(
                    text = if (advanced) {
                        stringResource(R.string.totp_hide_advanced)
                    } else {
                        stringResource(R.string.totp_advanced)
                    },
                    onClick = { advanced = !advanced }
                )

                if (advanced) {
                    Spacer(Modifier.height(VultaSpacing.s))
                    Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                        DIGIT_OPTIONS.forEach { option ->
                            PillChip(
                                text = option.toString(),
                                selected = digits == option,
                                onClick = { digits = option }
                            )
                        }
                    }
                    Spacer(Modifier.height(VultaSpacing.s))
                    Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                        PERIOD_OPTIONS.forEach { option ->
                            PillChip(
                                text = stringResource(R.string.totp_seconds_short, option),
                                selected = period == option,
                                onClick = { period = option }
                            )
                        }
                    }
                    Spacer(Modifier.height(VultaSpacing.s))
                    Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                        TotpEngine.Algorithm.entries.forEach { option ->
                            PillChip(
                                text = option.name,
                                selected = algorithm == option,
                                onClick = { algorithm = option }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(issuer, account, secret, digits, period, algorithm) },
                enabled = secret.isNotBlank()
            ) {
                Text(stringResource(R.string.common_save), color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

private val DIGIT_OPTIONS = listOf(6, 8)
private val PERIOD_OPTIONS = listOf(30, 60)
