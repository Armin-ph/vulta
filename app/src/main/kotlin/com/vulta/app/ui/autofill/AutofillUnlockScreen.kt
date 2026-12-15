package com.vulta.app.ui.autofill

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.VultaTextField
import com.vulta.app.ui.security.BiometricUnlock
import com.vulta.app.ui.screens.unlock.UnlockViewModel
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.launch

/**
 * صفحهٔ کوچک باز کردن قفل برای Autofill (`FR-AFL-02`).
 *
 * چرا صفحهٔ جدا و نه `UnlockScreen` کامل؟ `UnlockScreen` مسیر «کلید بازیابی» و
 * دیالوگ‌هایش را دارد که در جریان Autofill بی‌معنا و حتی خطرناک است: کاربر در
 * حال پر کردن یک فرم است و اگر کلید بازیابی بسازد، جریان Autofill قطع می‌شود.
 * این‌جا فقط دو راه هست: رمز اصلی یا بیومتریک.
 *
 * `UnlockViewModel` همان است، پس قفل موقت پس از تلاش‌های ناموفق و شمارش
 * معکوس یکسان کار می‌کند.
 */
@Composable
fun AutofillUnlockScreen(
    targetLabel: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            .background(colors.scrim.copy(alpha = 0.80f))
            .safeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(VultaSpacing.screenHorizontal)
                .fillMaxWidth()
                .clip(RoundedCornerShape(VultaRadius.l))
                .background(colors.bgElevated)
                .padding(VultaSpacing.l),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(36.dp)
            )

            Spacer(Modifier.height(VultaSpacing.m))

            Text(
                text = stringResource(R.string.autofill_unlock_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(VultaSpacing.xs))

            Text(
                text = stringResource(R.string.autofill_unlock_body, targetLabel),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(VultaSpacing.l))

            VultaTextField(
                value = password,
                onValueChange = { password = it },
                label = stringResource(R.string.unlock_password_label),
                isPassword = true,
                revealed = revealed,
                onToggleReveal = { revealed = !revealed },
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                enabled = !state.busy && !locked,
                isError = state.errorRes != null,
                supportingText = state.errorRes?.let { stringResource(it) },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(VultaSpacing.m))

            PrimaryButton(
                text = stringResource(R.string.unlock_button),
                onClick = {
                    vm.unlock(password.toCharArray())
                    password = ""
                },
                enabled = password.isNotEmpty() && !locked && !state.busy,
                loading = state.busy,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.biometricAvailable && activity != null) {
                Spacer(Modifier.height(VultaSpacing.s))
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

            biometricError?.let { message ->
                Spacer(Modifier.height(VultaSpacing.xs))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.coral
                )
            }

            Spacer(Modifier.height(VultaSpacing.s))

            TextButton(onClick = onCancel, enabled = !state.busy) {
                Text(
                    text = stringResource(R.string.common_cancel),
                    color = colors.textSecondary
                )
            }

            if (state.busy) {
                Spacer(Modifier.height(VultaSpacing.s))
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary
                )
            }
        }
    }
}
