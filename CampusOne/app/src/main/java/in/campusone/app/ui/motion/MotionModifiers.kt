package `in`.campusone.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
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
    val pressed by interactionSource.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) pressedScale else 1f,
        animationSpec = C1Springs.press(),
        label = "pressScale"
    )
    Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Shared-clock shimmer. Phase comes from the frame clock, so every skeleton on screen
 * sweeps in sync, and the gradient scales with the element instead of a fixed 400px.
 * State is read in the draw phase only: no recomposition per frame.
 */
fun Modifier.shimmer(shape: Shape = RectangleShape): Modifier = composed {
    val base = componentColors.skeletonBase
    val highlight = componentColors.skeletonHighlight
    val reduced = LocalReducedMotion.current
    val clock = produceState(0L, reduced) {
        // Reduced motion draws a static skeleton, so do not wake the frame clock at all.
        if (reduced) return@produceState
        while (true) {
            withFrameNanos { value = it }
        }
    }
    Modifier.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = when (outline) {
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
            is Outline.Generic -> outline.path
            else -> Path().apply { addRect(Rect(0f, 0f, size.width, size.height)) }
        }
        val band = size.width * 0.6f
        onDrawBehind {
            if (reduced || size.width <= 0f) {
                drawPath(path, color = base)
            } else {
                val phase = ((clock.value / 1_000_000L) % 1500L) / 1500f
                val x = -band + phase * (size.width + band)
                drawPath(
                    path,
                    Brush.horizontalGradient(
                        colors = listOf(base, highlight, base),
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
    val skip = remember { reduced || EntranceGate.hasPlayed(key) }
    val progress = remember { Animatable(if (skip) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!skip) {
            delay(index * 60L)
            progress.animateTo(1f, C1Springs.spatial())
        }
        EntranceGate.markPlayed(key)
    }
    Modifier.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * offset.toPx()
    }
}
