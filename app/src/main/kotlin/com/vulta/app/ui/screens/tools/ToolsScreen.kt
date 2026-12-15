package com.vulta.app.ui.screens.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vulta.app.R
import com.vulta.app.ui.components.InfoRow
import com.vulta.app.ui.components.ToastKind
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaToast
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * تب ابزارها — فهرست ماژول‌ها.
 *
 * هر ردیف همان مقصدی را نشان می‌دهد که در نقشه‌ی `docs/08` §۶٫۲ از Tools
 * می‌آید. تا وقتی فاز مربوطه نوشته نشده، ردیف صادقانه «به‌زودی» می‌دهد و
 * خودش را غیرفعال نشان می‌دهد — نه اینکه بی‌صدا هیچ نکند.
 */
@Composable
fun ToolsScreen(
    onOpenCategories: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenGenerator: () -> Unit,
    onOpenAuthenticator: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors
    var toast by remember { mutableStateOf<Pair<String, ToastKind>?>(null) }
    val soonText = stringResource(R.string.common_soon)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = VultaSpacing.screenHorizontal)
    ) {
        Spacer(Modifier.height(VultaSpacing.m))

        Text(
            text = stringResource(R.string.tools_title),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary
        )
        Text(
            text = stringResource(R.string.tools_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary
        )

        Spacer(Modifier.height(VultaSpacing.l))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.s)) {
                InfoRow(
                    icon = Icons.Rounded.Password,
                    title = stringResource(R.string.tools_generator),
                    subtitle = stringResource(R.string.tools_generator_desc),
                    onClick = onOpenGenerator
                )
                InfoRow(
                    icon = Icons.Rounded.Pin,
                    title = stringResource(R.string.tools_totp),
                    subtitle = stringResource(R.string.tools_totp_desc),
                    onClick = onOpenAuthenticator
                )
                InfoRow(
                    icon = Icons.Rounded.Category,
                    title = stringResource(R.string.tools_categories),
                    subtitle = null,
                    onClick = onOpenCategories
                )
                InfoRow(
                    icon = Icons.Rounded.Security,
                    title = stringResource(R.string.tools_security),
                    subtitle = stringResource(R.string.tools_security_desc),
                    onClick = onOpenSecurity
                )
                InfoRow(
                    icon = Icons.Rounded.Backup,
                    title = stringResource(R.string.backup_title),
                    subtitle = stringResource(R.string.backup_tile_sub),
                    onClick = onOpenBackup
                )
            }
        }

        Spacer(Modifier.height(VultaSpacing.l))

        VultaCard {
            Column(modifier = Modifier.padding(VultaSpacing.s)) {
                InfoRow(
                    icon = Icons.Rounded.Sync,
                    title = stringResource(R.string.tools_sync),
                    titleTag = stringResource(R.string.common_soon_tag),
                    subtitle = soonText,
                    onClick = { toast = soonText to ToastKind.INFO }
                )
                InfoRow(
                    icon = Icons.Rounded.Restore,
                    title = stringResource(R.string.tools_trash),
                    subtitle = null,
                    onClick = onOpenTrash
                )
                InfoRow(
                    icon = Icons.Rounded.QrCodeScanner,
                    title = stringResource(R.string.tools_qr),
                    subtitle = stringResource(R.string.tools_qr_desc),
                    onClick = onOpenAuthenticator
                )
            }
        }

        Spacer(Modifier.height(VultaSpacing.xxl))

        VultaToast(
            message = toast?.first,
            kind = toast?.second ?: ToastKind.INFO,
            onDismissed = { toast = null },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = VultaSpacing.m)
        )
    }
}

