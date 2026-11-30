package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.rememberSharedContentState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

/**
 * Container transform for Notice board: the tapped card grows into the detail screen and shrinks back.
 * Experimental API (compose animation 1.7). If the build rejects it, revert this one commit; the rest of
 * the upgrade does not depend on it.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
internal class NoticeShared(
    val transition: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope
)

internal val LocalNoticeShared = compositionLocalOf<NoticeShared?> { null }

/** Hosts list and detail in one SharedTransitionLayout. [content] gets the id being shown (null = list). */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun NoticeSharedHost(
    targetId: String?,
    content: @Composable (openId: String?) -> Unit
) {
    SharedTransitionLayout {
        AnimatedContent(
            targetState = targetId,
            transitionSpec = { fadeIn(tween(180, delayMillis = 40)) togetherWith fadeOut(tween(140)) },
            label = "noticeSharedHost"
        ) { openId ->
            CompositionLocalProvider(
                LocalNoticeShared provides NoticeShared(this@SharedTransitionLayout, this@AnimatedContent)
            ) {
                content(openId)
            }
        }
    }
}

/** Put on the list card AND on the detail root with the same notice id. No-op outside [NoticeSharedHost]. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.noticeSharedBounds(id: String): Modifier {
    val shared = LocalNoticeShared.current ?: return this
    return with(shared.transition) {
        this@noticeSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key = "notice-$id"),
            animatedVisibilityScope = shared.visibility,
            boundsTransform = { _, _ ->
                spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow,
                    visibilityThreshold = Rect.VisibilityThreshold
                )
            }
        )
    }
}
