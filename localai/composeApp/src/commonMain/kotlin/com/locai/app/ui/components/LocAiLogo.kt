package com.locai.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun LocAiLogo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val cx = w / 2f
        val cy = this.size.height / 2f
        val outerR = w * 0.42f

        drawCircle(
            color = tint.copy(alpha = 0.9f),
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = w * 0.065f, cap = StrokeCap.Round)
        )

        val nodeR = w * 0.055f
        drawCircle(color = accent, radius = nodeR, center = Offset(cx, cy - outerR))
        drawCircle(color = accent, radius = nodeR, center = Offset(cx + outerR * 0.866f, cy + outerR * 0.5f))
        drawCircle(color = accent, radius = nodeR, center = Offset(cx - outerR * 0.866f, cy + outerR * 0.5f))

        val sparkR = w * 0.24f
        val innerR = w * 0.075f
        val spark = Path().apply {
            moveTo(cx, cy - sparkR)
            lineTo(cx + innerR, cy - innerR)
            lineTo(cx + sparkR, cy)
            lineTo(cx + innerR, cy + innerR)
            lineTo(cx, cy + sparkR)
            lineTo(cx - innerR, cy + innerR)
            lineTo(cx - sparkR, cy)
            lineTo(cx - innerR, cy - innerR)
            close()
        }
        drawPath(path = spark, color = tint)
    }
}
