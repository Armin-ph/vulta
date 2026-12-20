package com.vulta.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.delay

/**
 * نشانگرهای امنیتی — گیج امتیاز، متر قدرت رمز، حلقه TOTP.
 *
 * همه با `Canvas` کشیده می‌شوند، نه Surface/shadow (درس octagon در
 * `DEVELOPER.md`): دایره‌ی واقعی فقط از drawArc/drawCircle می‌آید.
 */

/** نیم‌دایره‌ی گنبدی ۱۸۰° — امتیاز امنیت. */
@Composable
fun ScoreGauge(
    score: Int?,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors
    val clamped = (score ?: 0).coerceIn(0, 100)
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(score) {
        appeared = false
        delay(80)
        appeared = true
    }
    val sweep by animateFloatAsState(
        targetValue = if (appeared) clamped / 100f * 180f else 0f,
        animationSpec = tween(durationMillis = 700),
        label = "gauge_sweep"
    )

    val bandColor = when {
        clamped >= 70 -> colors.mint
        clamped >= 40 -> colors.amber
        else -> colors.coral
    }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f)
                .clipToBounds()
                .padding(horizontal = VultaSpacing.xl)
        ) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2 + 2.dp.toPx()
            val diameter = size.width - inset * 2
            // مرکز دایره روی خط پایین بوم → نیم‌دایره‌ی بالا رندر می‌شود
            val topLeft = Offset(inset, size.height - diameter / 2)
            val arcSize = Size(diameter, diameter)

            // هاله برای امتیاز ۹۰+ (قوس پهن با آلفا، نه سایه)
            if (clamped >= 90 && score != null) {
                drawArc(
                    color = colors.mint.copy(alpha = 0.22f),
                    startAngle = 180f,
                    sweepAngle = -180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke * 1.8f, cap = StrokeCap.Round)
                )
            }

            // ریل
            drawArc(
                color = colors.surfaceHigh,
                startAngle = 180f,
                sweepAngle = -180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // مقدار — از پایه‌ی چپ به راست
            if (sweep > 0f) {
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(bandColor, colors.mintDeep),
                        start = Offset(topLeft.x, topLeft.y + diameter / 2),
                        end = Offset(topLeft.x + diameter, topLeft.y + diameter / 2)
                    ),
                    startAngle = 180f,
                    sweepAngle = -sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = if (score == null) colors.textTertiary else bandColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(VultaSpacing.xs))
            Text(
                text = if (score == null) "—" else clamped.toString(),
                style = MaterialTheme.typography.displaySmall,
                color = if (score == null) colors.textTertiary else colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = "/ 100",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary
            )
        }
    }
}

/** متر قدرت رمز — ۴ بخش رنگی + برچسب. */
@Composable
fun StrengthMeter(
    level: Int,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors
    val clamped = level.coerceIn(0, 4)

    val segmentColor = when (clamped) {
        1 -> colors.coral
        2 -> colors.amber
        3 -> colors.mint
        4 -> colors.mintDeep
        else -> colors.surfaceHigh
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(VultaSpacing.xs)
    ) {
        repeat(4) { index ->
            val active = index < clamped
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(5.dp)
                    .background(
                        color = if (active) segmentColor else colors.surfaceHigh,
                        shape = RoundedCornerShape(VultaRadius.pill)
                    )
            )
        }
    }

    Spacer(Modifier.height(VultaSpacing.xs))

    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = when (clamped) {
            1 -> colors.coral
            2 -> colors.amber
            3 -> colors.mint
            4 -> colors.mintDeep
            else -> colors.textTertiary
        }
    )
}

/**
 * حلقه TOTP — پیشرفت دوره + کد.
 *
 * انیمیشن ندارد تا tick هر ثانیه ارزان بماند. `remaining` بین ۰ و [total].
 * ۵ ثانیهٔ آخر amber می‌شود (معیار پذیرش فاز ۶).
 *
 * @param size قطر کلی؛ در لیست احرازگر ۵۶dp و در صفحهٔ جزئیات ۱۳۲dp.
 * @param compact در اندازه‌های کوچک متن کوچک‌تر می‌شود تا سرریز نکند.
 */
@Composable
fun TotpRing(
    code: String,
    remaining: Int,
    modifier: Modifier = Modifier,
    total: Int = 30,
    size: Dp = 132.dp,
    compact: Boolean = false
) {
    val colors = VultaTheme.colors
    val fraction = (remaining.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    val urgent = remaining <= 5
    val strokeWidth = if (compact) 4.dp else 7.dp

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = colors.surfaceHigh,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (fraction > 0f) {
                drawArc(
                    color = if (urgent) colors.amber else colors.mint,
                    // جهت ساعتگرد از ساعت ۱۲؛ زمان می‌گذرد، حلقه کم می‌شود
                    startAngle = -90f,
                    sweepAngle = -360f * fraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (code.isNotEmpty()) {
                Text(
                    text = code,
                    style = if (compact) {
                        MaterialTheme.typography.labelSmall
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                    color = colors.textPrimary
                )
            }
            Text(
                text = remaining.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = if (urgent) colors.amber else colors.textTertiary
            )
        }
    }
}

/**
 * نسخهٔ Hero گیج امتیاز — مخصوص کارت گرادیانی صفحهٔ اصلی.
 * ریل و عدد سفید-نیمه‌شفاف تا روی گرادیان آبی/بنفش بخوابد؛ قوس با رنگ باندِ
 * امنیت (سبز/کهربایی/قرمز) که کمی به سفید متمایل شده تا روی پس‌زمینهٔ تیره
 * برجسته بماند. انیمیشن و منطق امتیاز همان [ScoreGauge] است — هیچ داده‌ی
 * جدیدی اینجا محاسبه نمی‌شود.
 */
@Composable
fun ScoreGaugeHero(
    score: Int?,
    modifier: Modifier = Modifier
) {
    val colors = VultaTheme.colors
    val clamped = (score ?: 0).coerceIn(0, 100)
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(score) {
        appeared = false
        delay(80)
        appeared = true
    }
    val sweep by animateFloatAsState(
        targetValue = if (appeared) clamped / 100f * 180f else 0f,
        animationSpec = tween(durationMillis = 800),
        label = "gauge_hero_sweep"
    )

    val bandColor = when {
        clamped >= 70 -> colors.mint
        clamped >= 40 -> colors.amber
        else -> colors.coral
    }
    val arcColor = lerp(bandColor, Color.White, 0.2f)

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2.15f)
                .clipToBounds()
        ) {
            val stroke = 16.dp.toPx()
            val inset = stroke / 2 + 2.dp.toPx()
            val diameter = size.width - inset * 2
            // مرکز دایره روی خط پایین بوم → نیم‌دایره‌ی بالا رندر می‌شود
            val topLeft = Offset(inset, size.height - diameter / 2)
            val arcSize = Size(diameter, diameter)

            // هالهٔ سفید برای امتیاز ۹۰+
            if (clamped >= 90 && score != null) {
                drawArc(
                    color = Color.White.copy(alpha = 0.20f),
                    startAngle = 180f,
                    sweepAngle = -180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke * 1.7f, cap = StrokeCap.Round)
                )
            }

            // ریل
            drawArc(
                color = Color.White.copy(alpha = 0.28f),
                startAngle = 180f,
                sweepAngle = -180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            // مقدار — از پایه‌ی چپ به راست
            if (sweep > 0f) {
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(arcColor, lerp(arcColor, Color.White, 0.45f)),
                        start = Offset(topLeft.x, topLeft.y + diameter / 2),
                        end = Offset(topLeft.x + diameter, topLeft.y + diameter / 2)
                    ),
                    startAngle = 180f,
                    sweepAngle = -sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (score != null) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(bandColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Spacer(Modifier.height(VultaSpacing.xs))
            }
            Text(
                text = if (score == null) "—" else clamped.toString(),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = "/ 100",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}
