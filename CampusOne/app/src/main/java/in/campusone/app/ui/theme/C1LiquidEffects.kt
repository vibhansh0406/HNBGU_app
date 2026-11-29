package `in`.campusone.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush

/** Static liquid-style light washes; no blur layers or always-running animation. */
@Composable
fun C1LiquidBackdrop(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val glowA = scheme.primary.copy(alpha = if (scheme.background.red < 0.2f) 0.13f else 0.075f)
    val glowB = scheme.secondary.copy(alpha = if (scheme.background.red < 0.2f) 0.10f else 0.055f)
    Canvas(modifier = modifier.fillMaxSize()) {
        val firstCenter = Offset(size.width * 0.94f, size.height * 0.08f)
        val firstRadius = size.minDimension * 0.72f
        drawCircle(
            brush = Brush.radialGradient(listOf(glowA, glowA.copy(alpha = 0f)), firstCenter, firstRadius),
            radius = firstRadius,
            center = firstCenter
        )
        val secondCenter = Offset(size.width * 0.04f, size.height * 0.78f)
        val secondRadius = size.minDimension * 0.58f
        drawCircle(
            brush = Brush.radialGradient(listOf(glowB, glowB.copy(alpha = 0f)), secondCenter, secondRadius),
            radius = secondRadius,
            center = secondCenter
        )
    }
}
