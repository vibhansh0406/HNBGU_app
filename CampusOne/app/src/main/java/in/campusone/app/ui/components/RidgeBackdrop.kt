package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.layout.fillMaxSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

/**
 * CampusOne's signature motif: layered Himalayan ridgelines (HNBGU sits in the Garhwal
 * foothills). Purely decorative, drawn once per size, no idle animation.
 *
 * @param reveal 0..1, read in the draw phase. Layers rise in sequence (used by splash/sign-in).
 * @param layers 2..4. Back layer is highest and faintest.
 */
fun Modifier.ridgeBackdrop(
    color: Color,
    layers: Int = 3,
    reveal: () -> Float = { 1f }
): Modifier = drawWithCache {
    val paths = List(layers) { buildRidge(size, it, layers) }
    onDrawBehind {
        val r = reveal()
        paths.forEachIndexed { i, path ->
            val local = ((r * 1.6f) - i * 0.3f).coerceIn(0f, 1f)
            if (local > 0f) {
                translate(top = (1f - local) * size.height * 0.30f) {
                    drawPath(path, color.copy(alpha = color.alpha * (0.45f + 0.55f * (i + 1f) / layers) * local))
                }
            }
        }
    }
}

@Composable
fun RidgeBackdrop(
    color: Color,
    modifier: Modifier = Modifier,
    layers: Int = 3,
    reveal: () -> Float = { 1f }
) {
    Box(modifier = modifier.fillMaxSize().ridgeBackdrop(color, layers, reveal))
}

/** Sharp peaks, soft valleys: 1 - |sin| gives pointed crests, two octaves add rhythm. */
private fun buildRidge(size: Size, layer: Int, layers: Int): Path {
    val w = size.width
    val h = size.height
    val depth = layer / max(1, layers - 1).toFloat()          // 0 = farthest, 1 = nearest
    val base = h * (0.60f + 0.30f * depth)
    val amp = h * (0.30f - 0.10f * depth)
    val f1 = 2.2f + layer * 0.9f
    val f2 = 5.1f + layer * 1.3f
    val p1 = layer * 1.7f
    val p2 = layer * 0.9f + 0.6f
    val step = max(4f, w / 120f)
    val path = Path().apply { moveTo(0f, h) }
    var x = 0f
    while (x <= w + step) {
        val t = x / max(w, 1f)
        val peak1 = 1f - abs(sin(t * f1 * PI.toFloat() + p1))
        val peak2 = 1f - abs(sin(t * f2 * PI.toFloat() + p2))
        path.lineTo(x, base - amp * (0.7f * peak1 + 0.3f * peak2))
        x += step
    }
    path.lineTo(w, h)
    path.close()
    return path
}
