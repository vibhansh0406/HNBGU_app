package `in`.campusone.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.CampusOneBrandGreen

/**
 * Confirm / cancel dialog. Rule: every destructive action (delete, sign out, discard) asks through this,
 * with `destructive = true`; the safe choice (Cancel) is leading, the action is trailing.
 */
@Composable
fun C1ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
    loading: Boolean = false,
    dismissLabel: String = "Cancel"
) {
    C1Dialog(
        title = title,
        onDismiss = onDismiss,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        confirmIntent = if (destructive) C1ButtonIntent.DANGER else C1ButtonIntent.PRIMARY,
        dismissLabel = dismissLabel,
        content = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmLoading = loading
    )
}

enum class C1ContentState { Loading, Empty, Error, Content }

/**
 * One place for the four states of any data screen, with a calm cross-fade between them
 * (no jump from spinner to list). Pass `C1SkeletonRows`-style placeholders as [loading] for lists.
 */
@Composable
fun C1StateHost(
    state: C1ContentState,
    modifier: Modifier = Modifier,
    loading: @Composable () -> Unit = { C1LoadingState() },
    empty: @Composable () -> Unit = {},
    error: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            if (reduced) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                fadeIn(tween(C1Motion.normalMillis, delayMillis = 60, easing = C1Motion.standardEasing)) togetherWith
                    fadeOut(tween(C1Motion.fastMillis))
            }
        },
        label = "c1StateHost"
    ) { target ->
        when (target) {
            C1ContentState.Loading -> loading()
            C1ContentState.Empty -> empty()
            C1ContentState.Error -> error()
            C1ContentState.Content -> content()
        }
    }
}

/**
 * Drawn-on check mark for a completed action (post published, attendance saved, import done).
 * Plays once; with system animations off it appears already complete.
 */
@Composable
fun C1SuccessCheck(
    modifier: Modifier = Modifier,
    diameter: Dp = 56.dp,
    color: Color = CampusOneBrandGreen,
    contentDescription: String = "Done"
) {
    val reduced = LocalReducedMotion.current
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) progress.animateTo(1f, tween(C1Motion.slowMillis, easing = C1Motion.emphasizedEasing))
    }
    Canvas(
        modifier = modifier
            .size(diameter)
            .semantics { this.contentDescription = contentDescription }
    ) {
        val w = this.size.width
        val h = this.size.height
        drawCircle(color = color.copy(alpha = 0.12f))
        val check = Path().apply {
            moveTo(w * 0.28f, h * 0.52f)
            lineTo(w * 0.44f, h * 0.68f)
            lineTo(w * 0.74f, h * 0.36f)
        }
        val measure = PathMeasure()
        measure.setPath(check, false)
        val visible = Path()
        measure.getSegment(0f, measure.length * progress.value, visible, true)
        drawPath(
            path = visible,
            color = color,
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * A number that counts up to its value (attendance %, notice count, GPA). Tabular digits keep the width
 * fixed while it counts, so nothing next to it jiggles. Screen readers get the final value only.
 */
@Composable
fun C1AnimatedCount(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    color: Color = Color.Unspecified,
    suffix: String = ""
) {
    val reduced = LocalReducedMotion.current
    val shown by animateIntAsState(
        targetValue = value,
        animationSpec = if (reduced) snap() else tween(C1Motion.slowerMillis, easing = C1Motion.emphasizedEasing),
        label = "c1AnimatedCount"
    )
    Text(
        text = "$shown$suffix",
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        modifier = modifier.semantics { contentDescription = "$value$suffix" }
    )
}

/**
 * Undo pattern for destructive actions that can be reverted: remove the item from the UI, call this,
 * and only commit the deletion when it returns false.
 */
suspend fun SnackbarHostState.showUndo(message: String, actionLabel: String = "Undo"): Boolean =
    showSnackbar(
        message = message,
        actionLabel = actionLabel,
        withDismissAction = true,
        duration = SnackbarDuration.Long
    ) == SnackbarResult.ActionPerformed
