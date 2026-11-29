package `in`.campusone.app.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

/**
 * Peer destinations (bottom tabs): fade through. Old content leaves fast, new content
 * arrives with a tiny scale-up. No sideways travel, because tabs are not ordered pages.
 */
fun <S> fadeThrough(): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    (fadeIn(tween(210, delayMillis = 90, easing = LinearOutSlowInEasing)) +
        scaleIn(
            initialScale = 0.98f,
            animationSpec = tween(210, delayMillis = 90, easing = LinearOutSlowInEasing)
        )) togetherWith fadeOut(tween(90, easing = FastOutLinearInEasing))
}

/**
 * Parent -> child navigation (More hub and its sub-screens): shared axis on X.
 * [isForward] decides direction; going deeper slides in from the right, back reverses.
 */
fun <S> sharedAxisX(
    isForward: (initial: S, target: S) -> Boolean
): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    val forward = isForward(initialState, targetState)
    val dir = if (forward) 1 else -1
    (slideInHorizontally(C1Springs.spatial<IntOffset>()) { w -> dir * w / 5 } +
        fadeIn(tween(180, delayMillis = 60)))
        .togetherWith(
            slideOutHorizontally(C1Springs.spatial<IntOffset>()) { w -> -dir * w / 8 } +
                fadeOut(tween(150))
        )
        .apply { targetContentZIndex = if (forward) 1f else -1f }
}
