package com.vulta.app.ui.screens.item

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vulta.app.R
import com.vulta.app.data.model.ItemType
import com.vulta.app.data.model.payload.CustomField
import com.vulta.app.ui.components.PillChip
import com.vulta.app.ui.components.PrimaryButton
import com.vulta.app.ui.components.RoundIconButton
import com.vulta.app.ui.components.VultaCard
import com.vulta.app.ui.components.VultaTextField
import com.vulta.app.ui.components.VultaTopBar
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * فرم آیتم — پویا بر اساس نوع.
 *
 * ساختار: نوار بالا (ذخیره) → چیپ‌های نوع → فیلدهای مشترک → فیلدهای اختصاصی
 * نوع → فیلدهای سفارشی → دسته/تگ/علاقه‌مندی.
 *
 * خروج با تغییرات: دیالوگ «ذخیره / دور انداختن / ادامه ویرایش» طبق §۷٫۹.
 */
@Composable
fun ItemEditorScreen(
    itemId: String?,
    initialType: ItemType,
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialPassword: String? = null
) {
    val vm: ItemEditorViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val colors = VultaTheme.colors

    var revealed by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var tagInput by remember(state.itemId, state.loaded) {
        mutableStateOf(state.tagNames.joinToString(", "))
    }

    androidx.compose.runtime.LaunchedEffect(itemId, initialType, initialPassword) {
        vm.prepare(itemId, initialType, initialPassword)
    }

    val saveLabel = stringResource(R.string.common_save)
    val requestClose: () -> Unit = {
        if (state.dirty) showDiscardDialog = true else onClose()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        VultaTopBar(
            title = if (state.isNew) {
                stringResource(R.string.editor_new_title)
            } else {
                stringResource(R.string.editor_edit_title)
            },
            onBack = requestClose,
            actions = {
                PillChip(
                    text = if (state.saving) stringResource(R.string.common_saving) else saveLabel,
                    selected = state.canSave,
                    onClick = { vm.save { outcome -> if (outcome is SaveOutcome.Saved) onSaved(outcome.itemId) } }
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = VultaSpacing.screenHorizontal)
        ) {
            if (state.notFound) {
                Text(
                    text = stringResource(R.string.editor_not_found),
                    color = colors.coral,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(VultaSpacing.l))
            }

            // ── نوع آیتم ──
            LazyRow(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                items(ItemType.entries.toList()) { type ->
                    PillChip(
                        text = typeLabel(type),
                        selected = state.type == type,
                        onClick = { vm.setType(type) }
                    )
                }
            }

            if (!state.isNew && state.typeChangedHint) {
                Spacer(Modifier.height(VultaSpacing.s))
                Text(
                    text = stringResource(R.string.editor_type_change_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.amber
                )
            }

            Spacer(Modifier.height(VultaSpacing.l))

            // ── مشترک ──
            FieldGroup {
                VultaTextField(
                    value = state.payload.title,
                    onValueChange = vm::setTitle,
                    label = stringResource(R.string.field_title),
                    isError = state.payload.title.isBlank(),
                    supportingText = if (state.payload.title.isBlank()) {
                        stringResource(R.string.editor_title_required)
                    } else {
                        null
                    }
                )
            }

            Spacer(Modifier.height(VultaSpacing.m))

            FieldGroup {
                VultaTextField(
                    value = state.payload.username.orEmpty(),
                    onValueChange = vm::setUsername,
                    label = stringResource(R.string.field_username)
                )
                Spacer(Modifier.height(VultaSpacing.m))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        VultaTextField(
                            value = state.payload.password.orEmpty(),
                            onValueChange = vm::setPassword,
                            label = stringResource(R.string.field_password),
                            isPassword = true,
                            revealed = revealed,
                            onToggleReveal = { revealed = !revealed }
                        )
                    }
                    Spacer(Modifier.width(VultaSpacing.s))
                    RoundIconButton(
                        icon = Icons.Rounded.Stars,
                        contentDescription = stringResource(R.string.editor_generate),
                        onClick = vm::generatePassword,
                        tint = colors.primary
                    )
                }
                Spacer(Modifier.height(VultaSpacing.m))
                VultaTextField(
                    value = state.payload.url.orEmpty(),
                    onValueChange = vm::setUrl,
                    label = stringResource(R.string.field_url),
                    keyboardType = KeyboardType.Uri
                )
            }

            Spacer(Modifier.height(VultaSpacing.m))

            FieldGroup {
                VultaTextField(
                    value = state.payload.email.orEmpty(),
                    onValueChange = vm::setEmail,
                    label = stringResource(R.string.field_email),
                    keyboardType = KeyboardType.Email
                )
                Spacer(Modifier.height(VultaSpacing.m))
                VultaTextField(
                    value = state.payload.phone.orEmpty(),
                    onValueChange = vm::setPhone,
                    label = stringResource(R.string.field_phone),
                    keyboardType = KeyboardType.Phone
                )
                Spacer(Modifier.height(VultaSpacing.m))
                VultaTextField(
                    value = state.payload.notes.orEmpty(),
                    onValueChange = vm::setNotes,
                    label = stringResource(R.string.field_notes),
                    singleLine = false
                )
            }

            // ── اختصاصی نوع ──
            TypeSpecificFields(state = state, vm = vm)

            // ── فیلدهای سفارشی ──
            Spacer(Modifier.height(VultaSpacing.l))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.editor_custom_fields),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                RoundIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.editor_add_field),
                    onClick = vm::addCustomField
                )
            }

            state.payload.customFields.forEachIndexed { index, field ->
                Spacer(Modifier.height(VultaSpacing.s))
                CustomFieldRow(
                    field = field,
                    onLabel = { vm.updateCustomField(index, label = it) },
                    onValue = { vm.updateCustomField(index, value = it) },
                    onSensitive = { vm.updateCustomField(index, sensitive = it) },
                    onRemove = { vm.removeCustomField(index) }
                )
            }

            // ── دسته، تگ، علاقه‌مندی ──
            Spacer(Modifier.height(VultaSpacing.l))

            if (categories.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.field_category),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textTertiary
                )
                Spacer(Modifier.height(VultaSpacing.s))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(VultaSpacing.s)) {
                    item {
                        PillChip(
                            text = stringResource(R.string.field_category_none),
                            selected = state.categoryId == null,
                            onClick = { vm.setCategory(null) }
                        )
                    }
                    items(categories, key = { it.id }) { category ->
                        PillChip(
                            text = category.name,
                            selected = state.categoryId == category.id,
                            onClick = { vm.setCategory(category.id) }
                        )
                    }
                }
                Spacer(Modifier.height(VultaSpacing.m))
            }

            VultaTextField(
                value = tagInput,
                onValueChange = {
                    tagInput = it
                    vm.setTags(it)
                },
                label = stringResource(R.string.field_tags),
                placeholder = stringResource(R.string.field_tags_hint)
            )

            Spacer(Modifier.height(VultaSpacing.m))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(VultaRadius.s))
                    .background(colors.surface)
                    .padding(horizontal = VultaSpacing.m, vertical = VultaSpacing.s),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = if (state.favorite) colors.star else colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(VultaSpacing.s))
                Text(
                    text = stringResource(R.string.editor_favorite),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = state.favorite, onCheckedChange = { vm.toggleFavorite() })
            }

            if (state.errorRes != null) {
                Spacer(Modifier.height(VultaSpacing.m))
                Text(
                    text = stringResource(state.errorRes!!),
                    color = colors.coral,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(Modifier.height(VultaSpacing.xl))

            PrimaryButton(
                text = if (state.saving) {
                    stringResource(R.string.common_saving)
                } else {
                    stringResource(R.string.editor_save)
                },
                onClick = {
                    vm.save { outcome ->
                        if (outcome is SaveOutcome.Saved) onSaved(outcome.itemId)
                    }
                },
                enabled = state.canSave,
                loading = state.saving
            )

            Spacer(Modifier.height(VultaSpacing.xxl))
        }
    }

    if (showDiscardDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.editor_discard_title), color = colors.textPrimary) },
            text = {
                Text(
                    stringResource(R.string.editor_discard_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showDiscardDialog = false
                    vm.save { outcome ->
                        if (outcome is SaveOutcome.Saved) onSaved(outcome.itemId)
                    }
                }) {
                    Text(stringResource(R.string.common_save), color = colors.primary)
                }
            },
            dismissButton = {
                Row {
                    androidx.compose.material3.TextButton(onClick = {
                        showDiscardDialog = false
                        onClose()
                    }) {
                        Text(stringResource(R.string.editor_discard), color = colors.coral)
                    }
                    androidx.compose.material3.TextButton(onClick = { showDiscardDialog = false }) {
                        Text(stringResource(R.string.editor_keep_editing), color = colors.textSecondary)
                    }
                }
            }
        )
    }
}

@Composable
private fun FieldGroup(content: @Composable () -> Unit) {
    VultaCard {
        Column(modifier = Modifier.padding(VultaSpacing.m)) { content() }
    }
}

/**
 * فیلدهای اختصاصی هر نوع.
 *
 * فقط فیلدهای **همان نوع** نمایش داده می‌شوند؛ مقادیر انواع دیگر در payload
 * دست‌نخورده می‌مانند (قاعده‌ی payload آزاد).
 */
@Composable
private fun TypeSpecificFields(state: EditorState, vm: ItemEditorViewModel) {
    val payload = state.payload

    when (state.type) {
        ItemType.WEBSITE -> Unit // فیلدهای مشترک کافی است

        ItemType.EMAIL -> FieldGroup {
            VultaTextField(
                value = payload.provider.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(provider = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_provider)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.imapHost.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(imapHost = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_imap_host)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.smtpHost.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(smtpHost = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_smtp_host)
            )
        }

        ItemType.SOCIAL -> FieldGroup {
            VultaTextField(
                value = payload.platform.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(platform = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_platform)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.handle.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(handle = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_handle)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.recoveryEmail.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(recoveryEmail = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_recovery_email)
            )
        }

        ItemType.BANKING -> FieldGroup {
            VultaTextField(
                value = payload.bankName.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(bankName = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_bank_name)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.cardNumber.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(cardNumber = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_card_number),
                keyboardType = KeyboardType.NumberPassword
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.iban.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(iban = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_iban)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.cvv.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(cvv = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_cvv),
                isPassword = true,
                keyboardType = KeyboardType.NumberPassword
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.cardExpiry.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(cardExpiry = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_card_expiry),
                placeholder = "MM/YY"
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.holderName.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(holderName = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_holder_name)
            )
        }

        ItemType.SERVER, ItemType.SSH_FTP -> FieldGroup {
            VultaTextField(
                value = payload.host.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(host = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_host)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.port?.toString().orEmpty(),
                onValueChange = { v ->
                    vm.setField { it.copy(port = v.filter { ch -> ch.isDigit() }.toIntOrNull()) }
                },
                label = stringResource(R.string.field_port),
                keyboardType = KeyboardType.Number
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.protocol.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(protocol = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_protocol)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.privateKey.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(privateKey = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_private_key),
                singleLine = false
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.passphrase.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(passphrase = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_passphrase),
                isPassword = true
            )
        }

        ItemType.WIFI -> FieldGroup {
            VultaTextField(
                value = payload.ssid.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(ssid = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_ssid)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.security.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(security = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_security),
                placeholder = "WPA2 / WPA3 / WEP"
            )
            Spacer(Modifier.height(VultaSpacing.m))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.field_hidden_network),
                    style = MaterialTheme.typography.bodyLarge,
                    color = VultaTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = payload.hidden == true,
                    onCheckedChange = { v -> vm.setField { it.copy(hidden = v) } }
                )
            }
        }

        ItemType.LICENSE -> FieldGroup {
            VultaTextField(
                value = payload.productName.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(productName = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_product)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.licenseKey.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(licenseKey = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_license_key)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.licensedTo.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(licensedTo = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_licensed_to)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.expiryDate.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(expiryDate = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_expiry_date)
            )
        }

        ItemType.API_KEY -> FieldGroup {
            VultaTextField(
                value = payload.service.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(service = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_service)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.keyId.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(keyId = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_key_id)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.secretKey.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(secretKey = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_secret_key),
                isPassword = true
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.endpoint.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(endpoint = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_endpoint),
                keyboardType = KeyboardType.Uri
            )
        }

        ItemType.NOTE -> FieldGroup {
            VultaTextField(
                value = payload.content.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(content = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_content),
                singleLine = false
            )
        }

        ItemType.IDENTITY -> FieldGroup {
            VultaTextField(
                value = payload.firstName.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(firstName = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_first_name)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.lastName.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(lastName = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_last_name)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.nationalId.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(nationalId = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_national_id)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.birthDate.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(birthDate = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_birth_date)
            )
            Spacer(Modifier.height(VultaSpacing.m))
            VultaTextField(
                value = payload.address.orEmpty(),
                onValueChange = { v -> vm.setField { it.copy(address = v.ifEmpty { null }) } },
                label = stringResource(R.string.field_address),
                singleLine = false
            )
        }

        ItemType.CUSTOM -> Unit // فقط فیلدهای سفارشی
    }
}

@Composable
private fun CustomFieldRow(
    field: CustomField,
    onLabel: (String) -> Unit,
    onValue: (String) -> Unit,
    onSensitive: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    val colors = VultaTheme.colors

    VultaCard {
        Column(modifier = Modifier.padding(VultaSpacing.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VultaTextField(
                    value = field.label,
                    onValueChange = onLabel,
                    label = stringResource(R.string.editor_field_label),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRemove, modifier = Modifier.size(VultaSize.touchTarget)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = colors.coral,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.height(VultaSpacing.s))
            VultaTextField(
                value = field.value,
                onValueChange = onValue,
                label = stringResource(R.string.editor_field_value),
                isPassword = field.sensitive
            )
            Spacer(Modifier.height(VultaSpacing.s))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.editor_field_sensitive),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = field.sensitive, onCheckedChange = onSensitive)
            }
        }
    }
}

@Composable
internal fun typeLabel(type: ItemType): String = stringResource(
    when (type) {
        ItemType.WEBSITE -> R.string.type_website
        ItemType.EMAIL -> R.string.type_email
        ItemType.SOCIAL -> R.string.type_social
        ItemType.BANKING -> R.string.type_banking
        ItemType.SERVER -> R.string.type_server
        ItemType.SSH_FTP -> R.string.type_ssh
        ItemType.WIFI -> R.string.type_wifi
        ItemType.LICENSE -> R.string.type_license
        ItemType.API_KEY -> R.string.type_api_key
        ItemType.NOTE -> R.string.type_note
        ItemType.IDENTITY -> R.string.type_identity
        ItemType.CUSTOM -> R.string.type_custom
    }
)
