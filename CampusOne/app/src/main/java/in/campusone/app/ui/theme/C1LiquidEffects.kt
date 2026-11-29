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
import androidx.compose.ui.graphics.Path

/**
 * One low-cost ambient Canvas for the whole app. Organic shapes drift slowly;
 * no blur effects, image shaders, or per-card animation loops are created.
 */
@Composable
fun C1LiquidBackdrop(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "c1LiquidAmbient")
    val driftX by transition.animateFloat(
        initialValue = -0.055f,
        targetValue = 0.055f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 19000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liquidDriftX"
    )
    val driftY by transition.animateFloat(
        initialValue = 0.04f,
        targetValue = -0.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 23000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liquidDriftY"
    )
    val dark = scheme.background.red < 0.2f
    val green = scheme.primary.copy(alpha = if (dark) 0.22f else 0.12f)
    val blueGreen = scheme.secondary.copy(alpha = if (dark) 0.15f else 0.085f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val unit = size.minDimension

        // Organic liquid mass near the upper edge.
        val blob = Path().apply {
            moveTo(w * -0.18f, h * (0.10f + driftY))
            cubicTo(w * 0.02f, h * (-0.08f + driftY), w * 0.34f, h * (-0.02f + driftY), w * 0.48f, h * (0.16f + driftY))
            cubicTo(w * 0.66f, h * (0.39f + driftY), w * 0.35f, h * (0.49f + driftY), w * 0.12f, h * (0.39f + driftY))
            cubicTo(w * -0.10f, h * (0.31f + driftY), w * -0.28f, h * (0.24f + driftY), w * -0.18f, h * (0.10f + driftY))
            close()
        }
        drawPath(
            path = blob,
            brush = Brush.radialGradient(
                colors = listOf(green, green.copy(alpha = 0.045f), green.copy(alpha = 0f)),
                center = Offset(w * (0.16f + driftX), h * (0.20f + driftY)),
                radius = unit * 0.84f
            )
        )

        // A second soft current gives the lower half depth without visual noise.
        val radius = unit * 0.68f
        val center = Offset(w * (0.90f - driftX), h * (0.80f - driftY))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blueGreen, blueGreen.copy(alpha = 0.025f), blueGreen.copy(alpha = 0f)),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
    }
}
