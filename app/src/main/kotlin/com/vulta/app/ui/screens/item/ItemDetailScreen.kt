package com.vulta.app.ui.screens.item

import android.content.Intent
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.data.model.payload.ItemPayload
import com.vulta.app.ui.components.ConfirmDialog
import com.vulta.app.ui.components.LetterAvatar
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.RoundIconButton
import com.vulta.app.ui.components.SecondaryButton
import com.vulta.app.ui.components.TagPill
import com.vulta.app.ui.components.ToastKind
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaToast
import com.vulta.app.ui.components.VultaTopBar
import com.vulta.app.ui.components.avatarBrush
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * جزئیات آیتم (`docs/08` §۷٫۸).
 *
 * قواعد پیاده‌شده:
 *  • هر فیلد جدا آشکار/مخفی می‌شود؛ فیلدهای حساس پیش‌فرض مخفی‌اند.
 *  • کپی → توست «کپی شد — ۳۰ ثانیه دیگر پاک می‌شود» (پاک‌سازی در ClipboardGuard).
 *  • باز کردن سایت → اگر دامنه مشکوک باشد، دیالوگ تأیید با هاست نمایشی.
 *  • حذف → تأیید صریح + توضیح «۳۰ روز در سطل».
 */
@Composable
fun ItemDetailScreen(
    itemId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val vm: ItemDetailViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val linkCheck by vm.linkCheck.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors
    val context = LocalContext.current

    var toast by remember { mutableStateOf<Pair<String, ToastKind>?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val copiedText = stringResource(R.string.detail_copied)
    val copyFailedText = stringResource(R.string.detail_copy_failed)

    LaunchedEffect(itemId) { vm.bind(itemId) }

    val doCopy: (String, String) -> Unit = { value, label ->
        val ok = vm.copy(value, label)
        toast = (if (ok) copiedText else copyFailedText) to
            (if (ok) ToastKind.SUCCESS else ToastKind.ERROR)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        val item = state.item

        VultaTopBar(
            title = item?.payload?.title?.ifBlank { null } ?: stringResource(R.string.vault_untitled),
            subtitle = item?.payload?.url,
            onBack = onBack,
            actions = {
                if (item != null) {
                    RoundIconButton(
                        icon = Icons.Rounded.Star,
                        contentDescription = null,
                        onClick = vm::toggleFavorite,
                        tint = if (item.favorite) colors.star else colors.textTertiary
                    )
                    RoundIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.detail_edit),
                        onClick = onEdit
                    )
                }
            }
        )

        if (state.loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(color = colors.primary)
            }
            return@Column
        }

        if (item == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.editor_not_found),
                    color = colors.textSecondary
                )
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VultaSpacing.screenHorizontal)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LetterAvatar(
                    letter = item.payload.title.ifBlank { "?" },
                    brush = avatarBrush(item.type),
                    size = 52
                )
                Spacer(Modifier.width(VultaSpacing.m))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.payload.title.ifBlank { stringResource(R.string.vault_untitled) },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = typeLabel(item.type),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textTertiary
                    )
                }
            }

            Spacer(Modifier.height(VultaSpacing.l))

            // ── فیلدهای اصلی ──
            DetailCard {
                val payload = item.payload

                if (!payload.username.isNullOrBlank()) {
                    DetailField(
                        icon = Icons.Rounded.Person,
                        label = stringResource(R.string.field_username),
                        value = payload.username.orEmpty(),
                        onCopy = { doCopy(payload.username.orEmpty(), "username") }
                    )
                }

                if (!payload.password.isNullOrBlank()) {
                    DetailField(
                        icon = Icons.Rounded.Visibility,
                        label = stringResource(R.string.field_password),
                        value = payload.password.orEmpty(),
                        secret = true,
                        revealed = PW_KEY in state.revealed,
                        onToggleReveal = { vm.toggleReveal(PW_KEY) },
                        onCopy = { doCopy(payload.password.orEmpty(), "password") },
                        monospace = true
                    )
                }

                if (!payload.url.isNullOrBlank()) {
                    DetailField(
                        icon = Icons.Rounded.Link,
                        label = stringResource(R.string.field_url),
                        value = payload.url.orEmpty(),
                        onCopy = { doCopy(payload.url.orEmpty(), "url") },
                        trailing = {
                            RoundIconButton(
                                icon = Icons.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.detail_open_site),
                                onClick = {
                                    vm.checkLink(payload.url)
                                },
                                tint = colors.primary
                            )
                        }
                    )
                }

                if (!payload.email.isNullOrBlank()) {
                    DetailField(
                        icon = Icons.Rounded.Email,
                        label = stringResource(R.string.field_email),
                        value = payload.email.orEmpty(),
                        onCopy = { doCopy(payload.email.orEmpty(), "email") }
                    )
                }

                if (!payload.phone.isNullOrBlank()) {
                    DetailField(
                        icon = Icons.Rounded.Phone,
                        label = stringResource(R.string.field_phone),
                        value = payload.phone.orEmpty(),
                        onCopy = { doCopy(payload.phone.orEmpty(), "phone") }
                    )
                }
            }

            // ── فیلدهای اختصاصی نوع ──
            val typeFields = typeSpecificPairs(item.payload, item.type)
            if (typeFields.isNotEmpty()) {
                Spacer(Modifier.height(VultaSpacing.m))
                DetailCard {
                    typeFields.forEach { (label, value) ->
                        DetailField(
                            icon = Icons.Rounded.Pin,
                            label = label,
                            value = value,
                            onCopy = { doCopy(value, label) }
                        )
                    }
                }
            }

            // ── فیلدهای سفارشی ──
            if (item.payload.customFields.isNotEmpty()) {
                Spacer(Modifier.height(VultaSpacing.m))
                DetailCard {
                    item.payload.customFields.forEachIndexed { index, field ->
                        val key = "custom_$index"
                        DetailField(
                            icon = Icons.Rounded.Pin,
                            label = field.label.ifBlank { stringResource(R.string.editor_field_label) },
                            value = field.value,
                            secret = field.sensitive,
                            revealed = key in state.revealed,
                            onToggleReveal = { vm.toggleReveal(key) },
                            onCopy = { doCopy(field.value, field.label) },
                            monospace = field.sensitive
                        )
                    }
                }
            }

            // ── یادداشت ──
            if (!item.payload.notes.isNullOrBlank()) {
                Spacer(Modifier.height(VultaSpacing.m))
                VultaCard {
                    Column(modifier = Modifier.padding(VultaSpacing.m)) {
                        Text(
                            text = stringResource(R.string.field_notes),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary
                        )
                        Spacer(Modifier.height(VultaSpacing.xs))
                        Text(
                            text = item.payload.notes.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // ── تگ‌ها ──
            if (item.tags.isNotEmpty()) {
                Spacer(Modifier.height(VultaSpacing.m))
                Row(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                    item.tags.forEach { tag ->
                        TagPill(
                            text = tag.name,
                            dotColor = runCatching {
                                android.graphics.Color.parseColor(tag.color_hex)
                            }.map { androidx.compose.ui.graphics.Color(it) }
                                .getOrDefault(colors.primary)
                        )
                    }
                }
            }

            Spacer(Modifier.height(VultaSpacing.l))

            // ── اکشن‌ها ──
            if (!item.payload.url.isNullOrBlank()) {
                PrimaryButton(
                    text = stringResource(R.string.detail_open_site),
                    icon = Icons.Rounded.OpenInNew,
                    onClick = {
                        vm.checkLink(item.payload.url)
                    }
                )
                Spacer(Modifier.height(VultaSpacing.s))
            }

            SecondaryButton(
                text = stringResource(R.string.vault_action_trash),
                icon = Icons.Rounded.DeleteOutline,
                onClick = { confirmDelete = true }
            )

            Spacer(Modifier.height(VultaSpacing.m))

            Text(
                text = stringResource(R.string.detail_updated_at, formatRelative(item.updatedAt)),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )

            Spacer(Modifier.height(VultaSpacing.xxl))
        }
    }

    // ── نتیجه‌ی بررسی لینک ──
    when (val check = linkCheck) {
        is LinkCheck.Blocked -> {
            val scheme = check.scheme
            ConfirmDialog(
                title = stringResource(R.string.link_blocked_title),
                message = stringResource(R.string.link_blocked_body, scheme),
                confirmText = stringResource(R.string.common_close),
                dismissText = stringResource(R.string.common_cancel),
                destructive = true,
                onConfirm = vm::clearLinkCheck,
                onDismiss = vm::clearLinkCheck
            )
        }

        is LinkCheck.Suspicious -> {
            val url = check.url
            val host = check.hostDisplay
            ConfirmDialog(
                title = stringResource(R.string.link_suspicious_title),
                message = stringResource(R.string.link_suspicious_body, host),
                confirmText = stringResource(R.string.link_open_anyway),
                dismissText = stringResource(R.string.common_cancel),
                destructive = true,
                onConfirm = {
                    vm.clearLinkCheck()
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                        )
                    }
                },
                onDismiss = { vm.clearLinkCheck() }
            )
        }

        is LinkCheck.Open -> {
            val url = check.url
            LaunchedEffect(url) {
                vm.clearLinkCheck()
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                }.onFailure {
                    toast = copyFailedText to ToastKind.ERROR
                }
            }
        }

        LinkCheck.None -> Unit
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.vault_trash_confirm_title),
            message = stringResource(R.string.vault_trash_confirm_body),
            confirmText = stringResource(R.string.vault_action_trash),
            dismissText = stringResource(R.string.common_cancel),
            destructive = true,
            onConfirm = {
                confirmDelete = false
                vm.trash(onDone = onDeleted)
            },
            onDismiss = { confirmDelete = false }
        )
    }

    VultaToast(
        message = toast?.first,
        kind = toast?.second ?: ToastKind.INFO,
        onDismissed = { toast = null }
    )
}

private const val PW_KEY = "password"

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    VultaCard { Column(modifier = Modifier.padding(vertical = VultaSpacing.s)) { content() } }
}

@Composable
private fun DetailField(
    icon: ImageVector,
    label: String,
    value: String,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    revealed: Boolean = false,
    onToggleReveal: (() -> Unit)? = null,
    monospace: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(VultaSpacing.m))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (secret && !revealed) "••••••••••" else value,
                style = if (monospace) {
                    MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                color = colors.textPrimary,
                maxLines = if (secret || monospace) 1 else 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (onToggleReveal != null) {
            RoundIconButton(
                icon = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = null,
                onClick = onToggleReveal,
                tint = colors.textSecondary
            )
        }
        trailing?.invoke()
        RoundIconButton(
            icon = Icons.Rounded.ContentCopy,
            contentDescription = stringResource(R.string.detail_copy),
            onClick = onCopy,
            tint = colors.textSecondary
        )
    }
}

/** جفت‌های (برچسب، مقدار) اختصاصی هر نوع — فقط مقادیر موجود. */
@Composable
private fun typeSpecificPairs(payload: ItemPayload, type: com.vulta.app.data.model.ItemType): List<Pair<String, String>> {
    val result = mutableListOf<Pair<String, String>>()
    @Composable
    fun add(labelRes: Int, value: String?) {
        if (!value.isNullOrBlank()) result += stringResource(labelRes) to value
    }

    when (type) {
        com.vulta.app.data.model.ItemType.EMAIL -> {
            add(R.string.field_provider, payload.provider)
            add(R.string.field_imap_host, payload.imapHost)
            add(R.string.field_smtp_host, payload.smtpHost)
        }

        com.vulta.app.data.model.ItemType.SOCIAL -> {
            add(R.string.field_platform, payload.platform)
            add(R.string.field_handle, payload.handle)
            add(R.string.field_recovery_email, payload.recoveryEmail)
        }

        com.vulta.app.data.model.ItemType.BANKING -> {
            add(R.string.field_bank_name, payload.bankName)
            add(R.string.field_card_number, payload.cardNumber)
            add(R.string.field_iban, payload.iban)
            add(R.string.field_card_expiry, payload.cardExpiry)
            add(R.string.field_holder_name, payload.holderName)
        }

        com.vulta.app.data.model.ItemType.SERVER,
        com.vulta.app.data.model.ItemType.SSH_FTP -> {
            add(R.string.field_host, payload.host)
            add(R.string.field_port, payload.port?.toString())
            add(R.string.field_protocol, payload.protocol)
            add(R.string.field_passphrase, payload.passphrase)
        }

        com.vulta.app.data.model.ItemType.WIFI -> {
            add(R.string.field_ssid, payload.ssid)
            add(R.string.field_security, payload.security)
        }

        com.vulta.app.data.model.ItemType.LICENSE -> {
            add(R.string.field_product, payload.productName)
            add(R.string.field_license_key, payload.licenseKey)
            add(R.string.field_licensed_to, payload.licensedTo)
            add(R.string.field_expiry_date, payload.expiryDate)
        }

        com.vulta.app.data.model.ItemType.API_KEY -> {
            add(R.string.field_service, payload.service)
            add(R.string.field_key_id, payload.keyId)
            add(R.string.field_endpoint, payload.endpoint)
        }

        com.vulta.app.data.model.ItemType.NOTE -> {
            add(R.string.field_content, payload.content)
        }

        com.vulta.app.data.model.ItemType.IDENTITY -> {
            add(R.string.field_first_name, payload.firstName)
            add(R.string.field_last_name, payload.lastName)
            add(R.string.field_national_id, payload.nationalId)
            add(R.string.field_birth_date, payload.birthDate)
            add(R.string.field_address, payload.address)
        }

        com.vulta.app.data.model.ItemType.WEBSITE,
        com.vulta.app.data.model.ItemType.CUSTOM -> Unit
    }

    return result
}

/** فاصله‌ی زمانی خوانا — ساده و بدون وابستگی. */
private fun formatRelative(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "…"
        minutes < 60L -> "$minutes m"
        hours < 24L -> "$hours h"
        else -> "$days d"
    }
}