package `in`.campusone.app.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * Peer destinations: fade, never direction. Separate from going deeper or returning.
 * The nav indicator handles location; a second moving layer would compete with it.
 */
fun <S> fadeThrough(reducedMotion: Boolean = false): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    if (reducedMotion) {
        EnterTransition.None togetherWith ExitTransition.None
    } else {
        fadeIn(tween(150, delayMillis = 55)) togetherWith fadeOut(tween(110))
    }
}

/** Parent -> child. A short, reversible spatial cue, without spring overshoot. */
fun <S> sharedAxisX(
    reducedMotion: Boolean = false,
    isForward: (initial: S, target: S) -> Boolean
): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    if (reducedMotion) {
        EnterTransition.None togetherWith ExitTransition.None
    } else {
        val forward = isForward(initialState, targetState)
        val dir = if (forward) 1 else -1
        (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { w -> dir * w / 8 } +
            fadeIn(tween(175)))
            .togetherWith(
                slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { w -> -dir * w / 12 } +
                    fadeOut(tween(120))
            )
            .apply { targetContentZIndex = if (forward) 1f else -1f }
    }
}
