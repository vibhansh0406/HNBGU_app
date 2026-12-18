package `in`.campusone.app.ui.motion

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Predictive back for in-app navigation (Android 13+ with enableOnBackInvokedCallback="true").
 *
 * While the user drags the back gesture, the whole [content] shrinks slightly, rounds its corners and
 * slides toward the swipe edge. On commit [onBack] runs (the normal shared-axis transition plays) and the
 * transform eases back to rest; on cancel it springs back. On older Android versions this is a plain
 * back handler: the progress flow is empty and [onBack] is called right away.
 */
@Composable
fun PredictiveBackNav(
    enabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(0f) }
    val edge = remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val scope = rememberCoroutineScope()

    PredictiveBackHandler(enabled = enabled) { events ->
        try {
            events.collect { event ->
                edge.intValue = event.swipeEdge
                if (!reduced) progress.snapTo(event.progress)
            }
            onBack()
            scope.launch { progress.animateTo(0f, tween(220)) }
        } catch (cancelled: CancellationException) {
            // The coroutine is cancelled here, so animate from the remembered scope instead.
            scope.launch {
                progress.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium))
            }
            throw cancelled
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = if (reduced) 0f else progress.value
            val s = 1f - 0.08f * p
            scaleX = s
            scaleY = s
            val dir = if (edge.intValue == BackEventCompat.EDGE_LEFT) 1f else -1f
            translationX = dir * p * 24.dp.toPx()
            if (p > 0f) {
                shape = RoundedCornerShape((28f * p).dp)
                clip = true
            }
        }
    ) {
        content()
    }
}
