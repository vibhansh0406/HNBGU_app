package `in`.campusone.app.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import `in`.campusone.app.ui.theme.C1Motion

/** A switch of peers has no spatial direction. Never gate input on its animation. */
fun <S> fadeThrough(reduced: Boolean = false): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    if (reduced) {
        // AnimatedContent otherwise still springs between different measured sizes.
        (EnterTransition.None togetherWith ExitTransition.None).using(null)
    } else {
        fadeIn(tween(C1Motion.normalMillis, delayMillis = 40, easing = LinearOutSlowInEasing)) togetherWith
            fadeOut(tween(100, easing = FastOutLinearInEasing))
    }
}

/**
 * Parent -> child navigation (More hub and its sub-screens): shared axis on X.
 * [isForward] decides direction; going deeper slides in from the right, back reverses.
 */
fun <S> sharedAxisX(
    reduced: Boolean = false,
    isForward: (initial: S, target: S) -> Boolean
): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
    if (reduced) {
        (EnterTransition.None togetherWith ExitTransition.None).using(null)
    } else {
        // Equal z-indices let AnimatedContent put the latest target on top, even on reversal.
        val dir = if (isForward(initialState, targetState)) 1 else -1
        (slideInHorizontally(tween(C1Motion.normalMillis, easing = C1Motion.emphasizedEasing)) { dir * it / 18 } +
            fadeIn(tween(C1Motion.normalMillis)))
            .togetherWith(
                slideOutHorizontally(tween(C1Motion.fastMillis)) { -dir * it / 26 } +
                    fadeOut(tween(C1Motion.fastMillis))
            ).using(null)
    }
}
