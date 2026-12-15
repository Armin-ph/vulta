package com.vulta.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme

/**
 * فیلد متنی پایه.
 *
 * چرا `BasicTextField` و نه `OutlinedTextField`؟ چون دیزاین برند به‌جای حاشیه‌ی
 * Material از سطح پر + حلقه‌ی فوکوس گرادیانی استفاده می‌کند و پیاده‌سازی آن با
 * OutlinedTextField (از طریق colors/shape) دقیق درنمی‌آید. رفتار IME/دسترس‌پذیری
 * همان است.
 */
@Composable
fun VultaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    isPassword: Boolean = false,
    revealed: Boolean = false,
    onToggleReveal: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val colors = VultaTheme.colors
    var focused by remember { mutableStateOf(false) }

    val ringColor = when {
        isError -> colors.coral
        focused -> colors.primary
        else -> colors.border
    }

    androidx.compose.foundation.layout.Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(VultaSize.listRow + 8.dp)
                .clip(RoundedCornerShape(VultaRadius.s))
                .background(if (enabled) colors.surfaceSunken else colors.surface)
                .border(1.dp, ringColor, RoundedCornerShape(VultaRadius.s))
                .padding(horizontal = VultaSpacing.m),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leadingIcon?.let {
                it()
                Spacer(Modifier.width(VultaSpacing.s))
            }

            androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) colors.textTertiary else colors.textTertiary.copy(alpha = 0.6f)
                )
                Spacer(Modifier.height(2.dp))
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = singleLine,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = if (enabled) colors.textPrimary else colors.textSecondary
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    visualTransformation = when {
                        isPassword && !revealed -> PasswordVisualTransformation()
                        else -> VisualTransformation.None
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isPassword) KeyboardType.Password else keyboardType,
                        imeAction = imeAction
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty() && placeholder != null) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.textTertiary
                                )
                            }
                            inner()
                        }
                    }
                )
            }

            if (isPassword && onToggleReveal != null) {
                IconButton(onClick = onToggleReveal, modifier = Modifier.size(VultaSize.touchTarget)) {
                    Icon(
                        imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (supportingText != null) {
            Spacer(Modifier.height(VultaSpacing.xs))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) colors.coral else colors.textTertiary,
                modifier = Modifier.padding(horizontal = VultaSpacing.s)
            )
        }
    }
}

/** فیلد جستجو — همیشه با آیکون ذره‌بین و دکمه‌ی پاک‌کردن. */
@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(VultaSize.listRow)
            .clip(RoundedCornerShape(VultaRadius.pill))
            .background(colors.surfaceSunken)
            .padding(horizontal = VultaSpacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(VultaSpacing.s))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textTertiary
                        )
                    }
                    inner()
                }
            }
        )
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(VultaSpacing.s))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(VultaRadius.pill))
                    .background(colors.surfaceHigh)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/** چیپ فیلتر افقی — انتخاب‌شده = گرادیان. */
@Composable
fun PillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val colors = VultaTheme.colors

    val bg = if (selected) {
        Brush.horizontalGradient(listOf(colors.gradientStart, colors.gradientEnd))
    } else {
        Brush.horizontalGradient(listOf(colors.surface, colors.surface))
    }

    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(VultaRadius.pill))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (selected) Color.Transparent else colors.border,
                shape = RoundedCornerShape(VultaRadius.pill)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = VultaSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (selected) Color.White else colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(VultaSpacing.xs))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color.White else colors.textSecondary
        )
    }
}

/** تگ با نقطه‌ی رنگی و حذف اختیاری. */
@Composable
fun TagPill(
    text: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null
) {
    val colors = VultaTheme.colors

    Row(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(VultaRadius.pill))
            .background(colors.surfaceHigh)
            .padding(horizontal = VultaSpacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(VultaRadius.pill))
                .background(dotColor)
        )
        Spacer(Modifier.width(VultaSpacing.xs))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
        if (onRemove != null) {
            Spacer(Modifier.width(VultaSpacing.xs))
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(VultaRadius.pill))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}
