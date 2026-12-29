package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import `in`.campusone.app.ui.motion.LocalReducedMotion
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import `in`.campusone.app.ui.theme.C1Motion
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** Source bounds are only available while a compact feed row is composed. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.noticeBounds(id: String): Modifier {
    val shared = LocalNoticeShared.current ?: return this
    if (LocalReducedMotion.current) return this
    return with(shared.transition) {
        this@noticeBounds.sharedBounds(
            rememberSharedContentState(key = "notice-$id"),
            shared.visibility,
            boundsTransform = { _, _ -> tween(C1Motion.slowMillis, easing = C1Motion.emphasizedEasing) }
        )
    }
}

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
    val reducedMotion = LocalReducedMotion.current
    SharedTransitionLayout {
        AnimatedContent(
            targetState = targetId,
            transitionSpec = {
                if (reducedMotion) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                else fadeIn(tween(180, delayMillis = 40)) togetherWith fadeOut(tween(140))
            },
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
