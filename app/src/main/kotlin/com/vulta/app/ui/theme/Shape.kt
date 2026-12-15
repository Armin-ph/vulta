package com.vulta.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** شعاع گوشه‌ها — مرجع: docs/08-UIUX-Design-Spec.md */
val VultaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

object VultaRadius {
    val s = 12.dp
    val m = 18.dp
    val l = 24.dp
    val xl = 28.dp
    val pill = 100.dp
}
