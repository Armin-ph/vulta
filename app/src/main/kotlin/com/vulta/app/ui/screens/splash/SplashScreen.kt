package com.vulta.app.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vulta.app.R
import com.vulta.app.ui.theme.VultaRadius
import com.vulta.app.ui.theme.VultaSize
import com.vulta.app.ui.theme.VultaSpacing
import com.vulta.app.ui.theme.VultaTheme
import kotlinx.coroutines.launch

/**
 * اسپلش برند: نشان Vulta با انیمیشن نرم، نام و شعار.
 *
 * عمداً سریع است (کوتاه‌تر از ۱ ثانیه)؛ اسپلش طولانی در یک گاوصندوق
 * یعنی تأخیر در دسترسی به رمزها.
 */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    val colors = VultaTheme.colors

    val scale = remember { Animatable(0.88f) }
    val fade = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { fade.animateTo(1f, animationSpec = tween(durationMillis = 420)) }
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(colors.bgElevated, colors.bg),
                    radius = 1200f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                alpha = fade.value
            }
        ) {
            Box(
                modifier = Modifier
                    .size(VultaSize.logo + 4.dp)
                    .clip(RoundedCornerShape(VultaRadius.xl + 2.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(colors.gradientStart, colors.gradientEnd)
                        )
                    )
                    .padding(2.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_brand),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(VultaRadius.xl))
                )
            }

            Spacer(Modifier.height(VultaSpacing.xl))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(VultaSpacing.xs))
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }
}
