package `in`.campusone.app.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 0f..1f "how far has the page title scrolled away". Returned as a lambda so callers read it in the
 * graphics layer (FlagshipAppHeader does) and scrolling never recomposes anything.
 * Assumes the page title is part of item 0 of the list.
 */
@Composable
fun rememberTitleCollapse(state: LazyListState, threshold: Dp = 56.dp): () -> Float {
    val thresholdPx = with(LocalDensity.current) { threshold.toPx() }
    return remember(state, thresholdPx) {
        {
            if (state.firstVisibleItemIndex > 0) 1f
            else (state.firstVisibleItemScrollOffset / thresholdPx).coerceIn(0f, 1f)
        }
    }
}
