package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.Composable
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.sharedAxisX

/** Reading a notice is a child destination. Back reverses the entrance without losing list state. */
@Composable
internal fun NoticeDetailHost(
    targetId: String?,
    content: @Composable (openId: String?) -> Unit
) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = targetId,
        transitionSpec = sharedAxisX(reduced) { _, to -> to != null },
        label = "noticeDetail"
    ) { openId ->
        content(openId)
    }
}
