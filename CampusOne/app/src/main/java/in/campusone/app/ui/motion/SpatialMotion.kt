package `in`.campusone.app.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch

/**
 * Micro-3D tilt. Follows the finger by at most [maxDegrees], springs back on release.
 * Never consumes touches (clicks and scrolling still work) and lets go as soon as a
 * parent starts scrolling. Use on ONE hero surface per screen.
 */
fun Modifier.c1Tilt(maxDegrees: Float = 4f): Modifier = composed {
    if (LocalReducedMotion.current) {
        Modifier
    } else {
        val rotX = remember { Animatable(0f) }
        val rotY = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        Modifier
            .pointerInput(maxDegrees) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    fun tilt(p: Offset) {
                        val nx = ((p.x / w) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
                        val ny = ((p.y / h) - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
                        scope.launch {
                            rotY.snapTo(nx * maxDegrees)
                            rotX.snapTo(-ny * maxDegrees)
                        }
                    }
                    tilt(down.position)
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed || change.isConsumed) break
                        tilt(change.position)
                    }
                    scope.launch {
                        launch { rotX.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
                        launch { rotY.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
                    }
                }
            }
            .graphicsLayer {
                rotationX = rotX.value
                rotationY = rotY.value
                cameraDistance = 16f * density
            }
    }
}

/**
 * Scroll-linked depth for a list item: while [itemIndex] is the first visible item it
 * moves at [factor] of the scroll speed and fades slightly, so it reads as a layer
 * behind the content that follows. Draw-phase only; no recomposition.
 */
fun Modifier.c1ScrollParallax(
    listState: LazyListState,
    itemIndex: Int = 0,
    factor: Float = 0.3f
): Modifier = composed {
    if (LocalReducedMotion.current) {
        Modifier
    } else {
        Modifier.graphicsLayer {
            if (listState.firstVisibleItemIndex == itemIndex) {
                val offset = listState.firstVisibleItemScrollOffset.toFloat()
                translationY = offset * factor
                alpha = 1f - (offset / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f) * 0.5f
            }
        }
    }
}

/**
 * Motion typography for key figures: each digit rolls up or down when the value changes.
 * Tabular figures keep the width steady. Reduced motion renders plain text.
 */
@Composable
fun C1RollingNumber(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.displaySmall,
    color: Color = LocalContentColor.current,
    fontWeight: FontWeight? = FontWeight.ExtraBold
) {
    val text = value.coerceAtLeast(0).toString()
    val styled = style.copy(fontFeatureSettings = "tnum")
    if (LocalReducedMotion.current) {
        Text(text, modifier = modifier, style = styled, color = color, fontWeight = fontWeight)
        return
    }
    Row(modifier = modifier.clipToBounds()) {
        text.forEachIndexed { index, digit ->
            AnimatedContent(
                targetState = digit,
                transitionSpec = {
                    if (targetState > initialState) {
                        (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                    } else {
                        (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut())
                    }
                },
                label = "digit$index"
            ) { d ->
                Text(d.toString(), style = styled, color = color, fontWeight = fontWeight)
            }
        }
    }
}
