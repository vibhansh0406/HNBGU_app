package `in`.campusone.app.ui.motion

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private class BackPreview {
    var progress by mutableFloatStateOf(0f)
    var edge by mutableIntStateOf(BackEventCompat.EDGE_LEFT)
    var reset: Job? = null
}

/**
 * Predictive back for in-app navigation (Android 13+ with enableOnBackInvokedCallback="true").
 *
 * While the user drags the back gesture, the whole [content] shrinks slightly, rounds its corners and
 * slides toward the swipe edge. Only a cancelled gesture springs back. A commit clears the preview
 * before [onBack] so the incoming destination never inherits the transform.
 */
@Composable
fun PredictiveBackNav(
    enabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reduced = LocalReducedMotion.current
    val latestOnBack by rememberUpdatedState(if (enabled) onBack else null)
    val scope = if (enabled && !reduced) rememberCoroutineScope() else null
    var preview by remember(enabled, reduced) { mutableStateOf<BackPreview?>(null) }

    PredictiveBackHandler(enabled = enabled) { events ->
        preview?.reset?.cancel()
        val drag = if (scope != null) BackPreview() else null
        preview = drag
        try {
            events.collect { event ->
                if (drag != null) {
                    drag.edge = event.swipeEdge
                    drag.progress = event.progress.coerceIn(0f, 1f)
                }
            }
        } catch (cancelled: CancellationException) {
            if (drag != null && preview === drag && drag.progress > 0f) {
                drag.reset = scope?.launch {
                    animate(drag.progress, 0f, animationSpec = C1Springs.effects()) { value, _ ->
                        drag.progress = value
                    }
                }
            }
            throw cancelled
        }
        if (preview === drag) {
            preview = null
            latestOnBack?.invoke()
        }
    }

    Box(
        modifier = if (scope == null) modifier else modifier.graphicsLayer {
            val drag = preview
            val p = drag?.progress ?: 0f
            val s = 1f - 0.08f * p
            scaleX = s
            scaleY = s
            val dir = if (drag?.edge == BackEventCompat.EDGE_LEFT) 1f else -1f
            translationX = dir * p * 24.dp.toPx()
            clip = p > 0f
            if (clip) {
                shape = RoundedCornerShape((28f * p).dp)
            }
        }
    ) {
        content()
    }
}
