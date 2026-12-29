package `in`.campusone.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.theme.componentColors
import kotlinx.coroutines.delay

/**
 * Spring press feedback for anything tappable. The read happens in the graphics layer,
 * so it never triggers recomposition. Put it BEFORE .clickable so the ripple scales too.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    if (LocalReducedMotion.current) return@composed Modifier
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = C1Springs.press(),
        label = "pressScale"
    )
    Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * One light pass when the placeholder appears. A slow connection should never
 * keep the frame clock running. The animated value is only read during draw.
 */
fun Modifier.shimmer(shape: Shape = RectangleShape): Modifier = composed {
    val base = componentColors.skeletonBase
    val highlight = componentColors.skeletonHighlight
    val reduced = LocalReducedMotion.current
    val sweep = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (sweep.value < 1f) {
            if (reduced) sweep.snapTo(1f) else sweep.animateTo(1f, tween(850))
        }
    }
    Modifier.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = when (outline) {
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
            is Outline.Generic -> outline.path
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        }
        val band = size.width * 0.6f
        val colors = listOf(base, highlight, base)
        onDrawBehind {
            val phase = if (reduced) 1f else sweep.value
            if (phase >= 1f || size.width <= 0f) {
                drawPath(path, color = base)
            } else {
                val x = -band + phase * (size.width + band)
                drawPath(
                    path,
                    Brush.horizontalGradient(
                        colors = colors,
                        startX = x,
                        endX = x + band
                    )
                )
            }
        }
    }
}

/**
 * The one orchestrated entrance. Use on at most 3 items of a screen (Home: header, hero,
 * attendance). Plays once per app session per [key]; returning to the tab shows content instantly.
 */
fun Modifier.sessionEntrance(
    key: String,
    index: Int = 0,
    offset: Dp = 20.dp
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val progress = remember(key, reduced) {
        if (reduced || EntranceGate.hasPlayed(key)) null else Animatable(0f)
    }
    LaunchedEffect(key, reduced) {
        // Claim the entrance before the delay so leaving mid-animation cannot replay it.
        EntranceGate.markPlayed(key)
        if (progress == null) return@LaunchedEffect
        delay(index * 60L)
        progress.animateTo(1f, C1Springs.spatial())
    }
    if (progress == null) return@composed Modifier
    Modifier.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * offset.toPx()
    }
}
