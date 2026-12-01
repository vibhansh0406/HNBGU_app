package `in`.campusone.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Depth
import `in`.campusone.app.ui.theme.c1Depth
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

/**
 * Empty-state illustration: two slowly counter-rotating blobs behind a glass disc with
 * the icon. The only idle motion in the app: 9s loop, empty states only, off when
 * reduced motion is on.
 */
@Composable
fun C1EmptyIllustration(
    icon: ImageVector,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "emptyIllustration")
    val animated = if (reduced) null else transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "emptyAngle"
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = (animated?.value ?: 0f) * 0.25f }
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), C1BlobShape(5, 0.10f, 0f))
        )
        Box(
            modifier = Modifier
                .fillMaxSize(0.78f)
                .graphicsLayer { rotationZ = -(animated?.value ?: 0f) * 0.4f }
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f), C1BlobShape(4, 0.12f, 1.2f))
        )
        Surface(
            modifier = Modifier
                .size(size * 0.46f)
                .c1Depth(CircleShape, C1Depth.Raised),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(size * 0.2f)
                )
            }
        }
    }
}
