package `in`.campusone.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.motion.C1Springs
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Border
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.CampusOneBrandGreen

/**
 * A button described as data, so layouts (not call sites) decide order and width.
 * `intent == null` means "the default for my slot": PRIMARY for the primary action, OUTLINED for the secondary.
 */
@Immutable
data class C1Action(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val intent: C1ButtonIntent? = null
)

/**
 * Two-button row used in forms, cards and dialogs' bodies.
 *
 * Placement rule (the whole app follows it):
 *  - the PRIMARY action is trailing (right in LTR), the SECONDARY one leading;
 *  - on very narrow widths they stack, PRIMARY first (top), so the main action is never below the fold;
 *  - one primary per screen region, never two filled buttons side by side.
 */
@Composable
fun C1ButtonRow(
    primary: C1Action,
    modifier: Modifier = Modifier,
    secondary: C1Action? = null,
    stackBelow: androidx.compose.ui.unit.Dp = 320.dp
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stacked = secondary != null && maxWidth < stackBelow
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                C1Button(
                    text = primary.label,
                    onClick = primary.onClick,
                    intent = primary.intent ?: C1ButtonIntent.PRIMARY,
                    enabled = primary.enabled,
                    loading = primary.loading,
                    fullWidth = true
                )
                C1Button(
                    text = secondary!!.label,
                    onClick = secondary.onClick,
                    intent = secondary.intent ?: C1ButtonIntent.OUTLINED,
                    enabled = secondary.enabled,
                    loading = secondary.loading,
                    fullWidth = true
                )
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (secondary != null) {
                    C1Button(
                        text = secondary.label,
                        onClick = secondary.onClick,
                        intent = secondary.intent ?: C1ButtonIntent.OUTLINED,
                        enabled = secondary.enabled,
                        loading = secondary.loading,
                        modifier = Modifier.weight(1f)
                    )
                }
                C1Button(
                    text = primary.label,
                    onClick = primary.onClick,
                    intent = primary.intent ?: C1ButtonIntent.PRIMARY,
                    enabled = primary.enabled,
                    loading = primary.loading,
                    modifier = Modifier.weight(if (secondary != null) 1.4f else 1f)
                )
            }
        }
    }
}

/**
 * Sticky bottom bar for the one decision a screen exists for (Save, Post, Submit).
 * Rides above the keyboard and the gesture bar by itself, so screens do not add insets.
 * Pass it as `bottomBar` of a Scaffold, or place it at the bottom of a Column.
 */
@Composable
fun C1ActionBar(
    primary: C1Action,
    modifier: Modifier = Modifier,
    secondary: C1Action? = null,
    supportingText: String? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            )
        ) {
            HorizontalDivider(
                thickness = C1Border.hairline,
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Column(
                modifier = Modifier.padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
            ) {
                if (!supportingText.isNullOrBlank()) {
                    Text(
                        text = supportingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                C1ButtonRow(primary = primary, secondary = secondary)
            }
        }
    }
}

/**
 * True while the user is scrolling toward the top (or standing still). Drives FAB visibility:
 * the FAB hides while reading downward and returns the moment the user scrolls back.
 */
@Composable
fun LazyListState.rememberIsScrollingUp(): Boolean {
    var isScrollingUp by remember(this) { mutableStateOf(true) }
    var previousIndex by remember(this) { mutableIntStateOf(firstVisibleItemIndex) }
    var previousOffset by remember(this) { mutableIntStateOf(firstVisibleItemScrollOffset) }
    LaunchedEffect(this) {
        snapshotFlow { firstVisibleItemIndex to firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                isScrollingUp = if (index != previousIndex) {
                    previousIndex > index
                } else {
                    previousOffset >= offset
                }
                previousIndex = index
                previousOffset = offset
            }
    }
    return isScrollingUp
}

/**
 * The only FAB in the app.
 *
 * Rules: a FAB means "create something in THIS list" (new notice, new post, new item). It lives bottom-end,
 * never competes with a bottom action bar (use one or the other), and shrinks/hides on scroll.
 * `contentDescription` is mandatory so an icon-only FAB is never silent in TalkBack.
 */
@Composable
fun C1Fab(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    expanded: Boolean = true,
    visible: Boolean = true
) {
    val reduced = LocalReducedMotion.current
    val safeClick = rememberDebouncedClick(onClick)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) EnterTransition.None else
            scaleIn(animationSpec = C1Springs.snappy(), initialScale = 0.6f) +
                fadeIn(animationSpec = tween(C1Motion.fastMillis)),
        exit = if (reduced) ExitTransition.None else
            scaleOut(animationSpec = tween(C1Motion.fastMillis), targetScale = 0.6f) +
                fadeOut(animationSpec = tween(C1Motion.fastMillis))
    ) {
        if (label != null) {
            ExtendedFloatingActionButton(
                onClick = safeClick,
                expanded = expanded,
                icon = { Icon(imageVector = icon, contentDescription = null) },
                text = { Text(text = label) },
                containerColor = CampusOneBrandGreen,
                contentColor = Color.White,
                modifier = Modifier.semantics { this.contentDescription = contentDescription }
            )
        } else {
            FloatingActionButton(
                onClick = safeClick,
                containerColor = CampusOneBrandGreen,
                contentColor = Color.White,
                modifier = Modifier.semantics { this.contentDescription = contentDescription }
            ) {
                Icon(imageVector = icon, contentDescription = null)
            }
        }
    }
}
