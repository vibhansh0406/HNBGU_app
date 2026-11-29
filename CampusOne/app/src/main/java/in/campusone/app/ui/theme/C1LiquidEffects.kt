package `in`.campusone.app.ui.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush

/**
 * Lightweight ambient liquid artwork.
 *
 * A single Canvas animates two oversized radial forms very slowly. It avoids
 * per-card blur, image shaders, and continuously invalidating individual UI
 * components. The effect is decorative and remains behind interactive content.
 */
@Composable
fun C1LiquidBackdrop(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "c1LiquidAmbient")
    val driftX by transition.animateFloat(
        initialValue = -0.045f,
        targetValue = 0.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liquidDriftX"
    )
    val driftY by transition.animateFloat(
        initialValue = 0.035f,
        targetValue = -0.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liquidDriftY"
    )
    val dark = scheme.background.red < 0.2f
    val glowA = scheme.primary.copy(alpha = if (dark) 0.18f else 0.105f)
    val glowB = scheme.secondary.copy(alpha = if (dark) 0.13f else 0.075f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val radiusA = size.minDimension * 0.76f
        val centerA = Offset(size.width * (0.90f + driftX), size.height * (0.10f + driftY))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowA, glowA.copy(alpha = 0.035f), glowA.copy(alpha = 0f)),
                center = centerA,
                radius = radiusA
            ),
            radius = radiusA,
            center = centerA
        )

        val radiusB = size.minDimension * 0.62f
        val centerB = Offset(size.width * (0.08f - driftX * 0.7f), size.height * (0.82f - driftY))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowB, glowB.copy(alpha = 0.025f), glowB.copy(alpha = 0f)),
                center = centerB,
                radius = radiusB
            ),
            radius = radiusB,
            center = centerB
        )
    }
}
