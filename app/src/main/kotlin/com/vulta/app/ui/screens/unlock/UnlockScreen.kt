package com.vulta.app.ui.screens.unlock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.ui.security.BiometricUnlock
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.launch

/**
 * صفحه‌ی باز کردن گاوصندوق.
 *
 * مسیرها:
 *  • رمز اصلی (Enter هم کار می‌کند)
 *  • اثر انگشت — فقط اگر deviceWrap وجود داشته باشد
 *  • «کلید بازیابی» → دیالوگ کلید + رمز جدید (اجباری)
 *
 * قفل موقت: تا پایان شمارش معکوس هیچ ورودی‌ای پذیرفته نمی‌شود (دکمه غیرفعال).
 */
@Composable
fun UnlockScreen(modifier: Modifier = Modifier) {
    val vm: UnlockViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()

    var password by remember { mutableStateOf("") }
    var revealed by remember { mutableStateOf(false) }
    var biometricError by remember { mutableStateOf<String?>(null) }

    val locked = state.retryAfterMillis > 0L

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.bg, colors.bgElevated, colors.bg)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = VultaSpacing.screenHorizontal),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(44.dp)
            )

            Spacer(Modifier.height(VultaSpacing.l))

            Text(
                text = stringResource(R.string.unlock_title),
                style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )

            Spacer(Modifier.height(VultaSpacing.s))

            Text(
                text = stringResource(R.string.unlock_subtitle),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(VultaSpacing.xxl))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.unlock_password_label)) },
                singleLine = true,
                enabled = !locked && !state.busy,
                isError = state.errorRes != null,
                visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (password.isNotEmpty() && !locked && !state.busy) {
                            vm.unlock(password.toCharArray())
                            password = ""
                        }
                    }
                ),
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

            if (locked) {
                Text(
                    text = stringResource(R.string.unlock_locked_for, secondsOf(state.retryAfterMillis)),
                    color = colors.amber,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                )
            } else if (state.errorRes != null) {
                Text(
                    text = stringResource(state.errorRes!!),
                    color = colors.coral,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                )
            }

            if (biometricError != null) {
                Text(
                    text = biometricError!!,
                    color = colors.coral,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                )
            }

            Spacer(Modifier.height(VultaSpacing.xl))

            androidx.compose.material3.Button(
                onClick = {
                    vm.unlock(password.toCharArray())
                    password = ""
                },
                enabled = password.isNotEmpty() && !locked && !state.busy,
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
                if (state.busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.width(VultaSpacing.m))
                }
                Text(
                    text = stringResource(R.string.unlock_button),
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium
                )
            }

            if (state.biometricAvailable && activity != null) {
                Spacer(Modifier.height(VultaSpacing.m))
                TextButton(
                    enabled = !locked && !state.busy,
                    onClick = {
                        biometricError = null
                        scope.launch {
                            val cipher = vm.biometricUnwrapCipher()
                            if (cipher == null) {
                                biometricError = context.getString(R.string.err_biometric_unavailable)
                                return@launch
                            }
                            BiometricUnlock.prompt(
                                activity = activity,
                                title = context.getString(R.string.biometric_prompt_title),
                                subtitle = context.getString(R.string.unlock_biometric_subtitle),
                                negativeButton = context.getString(R.string.common_cancel),
                                cipher = cipher,
                                onSuccess = { authenticated -> vm.unlockWithCipher(authenticated) },
                                onError = { code, _ ->
                                    if (!BiometricUnlock.isUserCancel(code)) {
                                        biometricError = context.getString(R.string.err_biometric_failed)
                                    }
                                }
                            )
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        tint = colors.mint
                    )
                    Spacer(Modifier.width(VultaSpacing.s))
                    Text(text = stringResource(R.string.unlock_biometric), color = colors.mint)
                }
            }

            Spacer(Modifier.height(VultaSpacing.l))

            TextButton(onClick = vm::openRecovery, enabled = !state.busy) {
                Text(
                    text = stringResource(R.string.unlock_forgot),
                    color = colors.textSecondary
                )
            }
        }
    }

    if (state.recoveryVisible) {
        RecoveryDialog(
            busy = state.busy,
            errorRes = state.errorRes,
            onDismiss = vm::closeRecovery,
            onConfirm = { key, newPassword -> vm.recover(key, newPassword) }
        )
    }
}

@Composable
private fun RecoveryDialog(
    busy: Boolean,
    errorRes: Int?,
    onDismiss: () -> Unit,
    onConfirm: (String, CharArray) -> Unit
) {
    val colors = VultaTheme.colors
    var key by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    val canConfirm = key.isNotBlank() && newPassword.length >= 10 && !busy

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = colors.surface,
        title = {
            Text(
                text = stringResource(R.string.recovery_dialog_title),
                color = colors.textPrimary
            )
        },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.recovery_dialog_body),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(Modifier.height(VultaSpacing.m))
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text(stringResource(R.string.recovery_dialog_key_label)) },
                    singleLine = false,
                    maxLines = 3,
                    textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(VultaSpacing.m))
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text(stringResource(R.string.recovery_dialog_new_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorRes != null) {
                    Spacer(Modifier.height(VultaSpacing.s))
                    Text(
                        text = stringResource(errorRes),
                        color = colors.coral,
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = { onConfirm(key.trim(), newPassword.toCharArray()) }
            ) {
                Text(stringResource(R.string.recovery_dialog_action), color = colors.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.common_cancel), color = colors.textSecondary)
            }
        }
    )
}

private fun secondsOf(millis: Long): Long = (millis + 999L) / 1000L
