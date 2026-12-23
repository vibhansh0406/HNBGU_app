package `in`.campusone.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import `in`.campusone.app.ui.motion.C1Springs
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.pressScale
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Destructive confirmation button with a hold-to-fill gesture.
 * Holding fills the bar over [holdMillis] and confirms with a confirm haptic.
 * Releasing early cancels the hold; a normal tap still confirms (pointer parity),
 * and TalkBack / hardware keyboard activate the same onClick semantics directly so
 * sign-out is never trapped behind a long press.
 */
@Composable
fun C1HoldToConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 700,
    enabled: Boolean = true
) {
    val reduced = LocalReducedMotion.current
    val haptics = rememberC1Haptics()
    val interaction = remember { MutableInteractionSource() }
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    var firing by remember { mutableStateOf(false) }

    val confirm = {
        if (enabled && !firing) {
            firing = true
            haptics.confirm()
            currentOnConfirm()
            firing = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = C1Height.touch)
            .pressScale(interaction)
            .clip(C1Radius.pill)
            .background(MaterialTheme.colorScheme.errorContainer)
            .pointerInput(enabled, reduced, holdMillis) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interaction.tryEmit(press)
                    var done = false
                    val job = scope.launch {
                        if (reduced) {
                            progress.snapTo(1f)
                            delay(holdMillis.toLong())
                        } else {
                            progress.snapTo(0f)
                            progress.animateTo(1f, tween(holdMillis, easing = LinearEasing))
                        }
                        done = true
                        confirm()
                    }
                    val up = waitForUpOrCancellation()
                    job.cancel()
                    interaction.tryEmit(
                        if (up != null) PressInteraction.Release(press)
                        else PressInteraction.Cancel(press)
                    )
                    if (!done && up != null) {
                        // Normal click fallback: a short tap still confirms.
                        confirm()
                    }
                    scope.launch {
                        if (reduced) progress.snapTo(0f)
                        else progress.animateTo(0f, C1Springs.press())
                    }
                }
            }
            .semantics {
                role = Role.Button
                if (enabled) {
                    onClick(label = text) {
                        confirm()
                        true
                    }
                } else {
                    disabled()
                }
            }
            .onKeyEvent { event ->
                if (
                    enabled &&
                    event.type == KeyEventType.KeyDown &&
                    (event.key == Key.Enter || event.key == Key.NumPadEnter ||
                        event.key == Key.Spacebar || event.key == Key.DirectionCenter)
                ) {
                    confirm()
                    true
                } else {
                    false
                }
            }
            .focusable(enabled),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(C1Radius.pill)
                .graphicsLayer {
                    scaleX = progress.value.coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.22f))
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = C1Spacing.xl, vertical = C1Spacing.md)
        )
    }
}
