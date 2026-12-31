package `in`.campusone.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import `in`.campusone.app.ui.theme.C1Radius
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Organic silhouette: a circle whose radius breathes with [lobes] soft bumps.
 * Selective use only (illustrations, one hero accent). Not for buttons or inputs.
 */
class C1BlobShape(
    private val lobes: Int = 5,
    private val amplitude: Float = 0.08f,
    private val phase: Float = 0f
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val cx = size.width / 2f
        val cy = size.height / 2f
        val steps = 72
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * 2f * PI.toFloat()
            val r = 1f - amplitude + amplitude * sin(lobes * t + phase)
            val x = cx + cos(t) * cx * r
            val y = cy + sin(t) * cy * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/** A stack of empty sheets. The foreground symbol identifies the missing content. */
@Composable
fun C1EmptyIllustration(
    icon: ImageVector,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        val colors = MaterialTheme.colorScheme
        Box(Modifier.size(size * .72f).offset(x = size * .06f, y = -size * .06f)
            .rotate(12f).background(colors.outlineVariant, C1Radius.sm))
        Box(Modifier.size(size * .76f).offset(x = -size * .04f, y = size * .04f)
            .background(colors.primaryContainer, C1Radius.sm), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(size * .44f), tint = colors.onPrimaryContainer)
        }
    }
}
