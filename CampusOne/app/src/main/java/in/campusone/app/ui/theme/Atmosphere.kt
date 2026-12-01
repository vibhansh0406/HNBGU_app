package `in`.campusone.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate

/** What the screen is telling the user. Drives the colour of the ambient light. */
enum class C1Mood { Calm, Focus, Alert, Success }

/**
 * Screen background for Balanced Futurism: the solid theme background plus three
 * low-opacity radial washes (from the glass tokens), so glass surfaces have light to sit on.
 *  - Reactive: the primary wash eases to amber (Alert), teal (Focus) or green (Success).
 *  - Spatial: washes drift at ~8% of [scroll] so the background separates from content.
 * Each screen draws its own atmosphere on an opaque base, so screen transitions never
 * show two screens through each other. Cost: three brushes per frame, no blur, no layers.
 *
 * @param scroll read in the draw phase only; pass `{ listState.firstVisibleItemScrollOffset.toFloat() }`.
 */
fun Modifier.c1Atmosphere(
    mood: C1Mood = C1Mood.Calm,
    scroll: () -> Float = { 0f }
): Modifier = composed {
    val glass = glassColors
    val base = MaterialTheme.colorScheme.background
    val success = extendedColors.success
    val target: Color = when (mood) {
        C1Mood.Calm -> glass.auraPrimary
        C1Mood.Focus -> glass.auraSecondary
        C1Mood.Alert -> glass.auraWarm.copy(alpha = (glass.auraWarm.alpha * 1.7f).coerceAtMost(0.30f))
        C1Mood.Success -> success.copy(alpha = glass.auraPrimary.alpha)
    }
    val primaryWash by animateColorAsState(target, tween(700), label = "atmosphereMood")
    this.drawWithCache {
        val top = Brush.radialGradient(
            colors = listOf(primaryWash, Color.Transparent),
            center = Offset(size.width * 0.94f, size.height * 0.02f),
            radius = size.maxDimension * 0.82f
        )
        val mid = Brush.radialGradient(
            colors = listOf(glass.auraSecondary, Color.Transparent),
            center = Offset(size.width * 0.04f, size.height * 0.58f),
            radius = size.maxDimension * 0.78f
        )
        val low = Brush.radialGradient(
            colors = listOf(glass.auraWarm, Color.Transparent),
            center = Offset(size.width * 0.72f, size.height * 0.98f),
            radius = size.maxDimension * 0.72f
        )
        onDrawBehind {
            drawRect(base)
            val drift = (scroll() * 0.08f).coerceIn(0f, size.height * 0.25f)
            translate(top = -drift) {
                drawRect(top)
                drawRect(mid)
                drawRect(low)
            }
        }
    }
}
