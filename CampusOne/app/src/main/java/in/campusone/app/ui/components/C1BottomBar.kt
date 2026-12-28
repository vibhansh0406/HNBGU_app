package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.C1Motion
import androidx.compose.foundation.layout.widthIn
import `in`.campusone.app.ui.theme.C1Border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.motion.C1Springs
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.pressScale
import `in`.campusone.app.ui.motion.rememberC1Haptics

@Immutable
data class C1NavDestination(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val label: String,
    val badgeCount: Int = 0,
    /**
     * Visible tab caption when [label] is too long for a nav slot. [label] stays the
     * TalkBack name, so accessibility keeps the full wording.
     */
    val shortLabel: String? = null
)

// Keep the whole localized name and exact unread count even with an abbreviated caption.
@Composable
internal fun Modifier.navLabel(destination: C1NavDestination): Modifier {
    val unread = if (destination.badgeCount > 0) {
        stringResource(R.string.home_today_unread_count, destination.badgeCount)
    } else null
    return clearAndSetSemantics {
        contentDescription = destination.label
        if (unread != null) stateDescription = unread
    }
}

/** Use the actual caption widths. Long names borrow space from shorter neighbours. */
@Composable
fun C1BottomBar(
    destinations: List<C1NavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedIndex !in destinations.indices) return
    val haptics = rememberC1Haptics()
    val reduced = LocalReducedMotion.current
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val captions = destinations.map { it.shortLabel ?: it.label }
    val minimums = remember(captions, density, labelStyle, measurer) {
        captions.map { text ->
            val pixels = measurer.measure(text, style = labelStyle, softWrap = false).size.width
            maxOf(48.dp, with(density) { pixels.toDp() } + C1Spacing.sm)
        }
    }
    val required = minimums.fold(0.dp) { width, part -> width + part }
    Box(
        modifier.fillMaxWidth().background(scheme.surface)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = C1Border.thin).background(scheme.outlineVariant))
        BoxWithConstraints(Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
            val fits = required <= maxWidth
            val widths = minimums.map { minimum ->
                if (fits) minimum + (maxWidth - required) / destinations.size
                else maxWidth / destinations.size
            }
            val start = widths.take(selectedIndex).fold(0.dp) { x, w -> x + w }
            val line = minOf(36.dp, widths[selectedIndex] * 0.65f)
            val x by animateDpAsState(
                targetValue = start + (widths[selectedIndex] - line) / 2,
                animationSpec = if (reduced) androidx.compose.animation.core.snap() else C1Springs.snappy(),
                label = "tabEdge"
            )
            Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }
                .size(line, C1Spacing.xs)
                .background(scheme.primary, RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    destinations.forEachIndexed { index, destination ->
                        NavSlot(destination, widths[index], fits, selectedIndex == index) {
                            if (index != selectedIndex) {
                                haptics.tick()
                                onSelect(index)
                            }
                        }
                    }
                }
                if (!fits) {
                    Text(destinations[selectedIndex].label,
                        Modifier.clearAndSetSemantics {}.padding(bottom = C1Spacing.sm),
                        style = labelStyle, color = scheme.primary)
                }
            }
        }
    }
}

@Composable
private fun NavSlot(
    destination: C1NavDestination,
    width: Dp,
    showCaption: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val interaction = remember { MutableInteractionSource() }

    // Icon pops once when it becomes selected. Skipped on first composition.
    val pop = remember { Animatable(1f) }
    var firstPass by remember { mutableStateOf(true) }
    LaunchedEffect(selected, reducedMotion) {
        if (selected && !firstPass && !reducedMotion) {
            pop.snapTo(0.91f)
            pop.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium))
        } else {
            pop.snapTo(1f)
        }
        firstPass = false
    }

    val iconTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reducedMotion) androidx.compose.animation.core.snap() else tween(C1Motion.fastMillis),
        label = "navIconTint"
    )

    Box(
        modifier = Modifier
            .width(width)
            .heightIn(min = if (showCaption) 66.dp else 48.dp)
            .pressScale(interaction, pressedScale = 0.94f)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .navLabel(destination),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(vertical = C1Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier.heightIn(min = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                BadgedBox(
                    badge = {
                        if (destination.badgeCount > 0) {
                            Badge {
                                Text(
                                    text = if (destination.badgeCount > 9) "9+" else destination.badgeCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = pop.value
                                scaleY = pop.value
                            }
                    )
                }
            }
            if (showCaption) {
                Text(
                    text = destination.shortLabel ?: destination.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
