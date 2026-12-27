package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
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

private val BarHeight = 68.dp

// The selected capsule sits behind the icon only, never behind the label, and it is a
// fixed size so every tab shows the same curve instead of one that stretches per slot.
private val IndicatorWidth = 56.dp
private val IndicatorHeight = 32.dp
private val IndicatorTop = 8.dp

/**
 * Floating navigation (Balanced Futurism). The bar itself is transparent so the curved
 * silhouette reads over whatever scrolls behind it; only the travelling indicator pill is
 * filled. Each tab shows an icon plus its label, and the whole slot is one TalkBack target.
 * Selected icon pops once, badges pop in.
 */
@Composable
fun C1BottomBar(
    destinations: List<C1NavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (destinations.isEmpty()) return
    val haptics = rememberC1Haptics()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(CircleShape)
                .border(
                    width = C1Border.thin,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                    shape = CircleShape
                )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BarHeight)
            ) {
                val reducedMotion = LocalReducedMotion.current
                val slot = maxWidth / destinations.size
                val iconTop = if (LocalDensity.current.fontScale > 1.3f) {
                    (BarHeight - IndicatorHeight) / 2
                } else IndicatorTop
                val indicatorWidth = minOf(IndicatorWidth, (slot - 4.dp).coerceAtLeast(0.dp))
                val indicatorX by animateDpAsState(
                    targetValue = slot * selectedIndex + (slot - indicatorWidth) / 2,
                    animationSpec = if (reducedMotion) androidx.compose.animation.core.snap() else C1Springs.snappy(),
                    label = "navIndicatorX"
                )
                Box(
                    modifier = Modifier
                        .offset { IntOffset(indicatorX.roundToPx(), iconTop.roundToPx()) }
                        .size(indicatorWidth, IndicatorHeight)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    destinations.forEachIndexed { index, destination ->
                        NavSlot(
                            destination = destination,
                            iconTop = iconTop,
                            selected = index == selectedIndex,
                            onClick = {
                                if (index != selectedIndex) {
                                    haptics.tick()
                                    onSelect(index)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.NavSlot(
    destination: C1NavDestination,
    iconTop: androidx.compose.ui.unit.Dp,
    selected: Boolean,
    onClick: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val largeText = LocalDensity.current.fontScale > 1.3f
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
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reducedMotion) androidx.compose.animation.core.snap() else tween(160),
        label = "navIconTint"
    )

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxSize()
            .pressScale(interaction, pressedScale = 0.94f)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .navLabel(destination),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier.padding(top = iconTop),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Fixed 32dp band so the capsule behind the icon stays perfectly centred.
            Box(
                modifier = Modifier.height(IndicatorHeight),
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
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = pop.value
                                scaleY = pop.value
                            }
                    )
                }
            }
            if (!largeText) {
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
