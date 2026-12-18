package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.widthIn
import `in`.campusone.app.ui.theme.C1GlassSurface
import `in`.campusone.app.ui.theme.C1GlassVariant
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.motion.C1Springs
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.pressScale
import `in`.campusone.app.ui.motion.rememberC1Haptics

@Immutable
data class C1NavDestination(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val label: String,
    val badgeCount: Int = 0
)

private val PillWidth = 64.dp
private val PillHeight = 32.dp
private val BarHeight = 76.dp
private val PillTop = 10.dp

/**
 * Floating liquid-glass navigation (Balanced Futurism). One indicator pill that travels between tabs on a spring
 * (the stock NavigationBar fades a separate pill in and out per item).
 * The indicator alone moves; icons and labels change tone rather than bouncing.
 */
@Composable
fun C1BottomBar(
    destinations: List<C1NavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberC1Haptics()
    val reduced = LocalReducedMotion.current
    val extraLabelHeight = (40 * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)).dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        C1GlassSurface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            shape = CircleShape,
            variant = C1GlassVariant.NAVIGATION
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(BarHeight + extraLabelHeight)
            ) {
                val slot = maxWidth / destinations.size
                val pillWidth = minOf(PillWidth, (slot - 4.dp).coerceAtLeast(1.dp))
                val pillX by animateDpAsState(
                    targetValue = slot * selectedIndex + (slot - pillWidth) / 2,
                    animationSpec = if (reduced) snap() else C1Springs.snappy(),
                    label = "navPillX"
                )
                Box(
                    modifier = Modifier
                        .offset { IntOffset(pillX.roundToPx(), PillTop.roundToPx()) }
                        .size(pillWidth, PillHeight)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                )
                Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
                    destinations.forEachIndexed { index, destination ->
                        NavSlot(
                            destination = destination,
                            selected = index == selectedIndex,
                            onClick = {
                                if (index != selectedIndex) {
                                    haptics.tick()
                                }
                                onSelect(index)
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
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val reduced = LocalReducedMotion.current

    val iconTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(if (reduced) 0 else 160),
        label = "navIconTint"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(if (reduced) 0 else 160),
        label = "navLabelColor"
    )

    Column(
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
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(top = PillTop)
                .height(PillHeight),
            contentAlignment = Alignment.Center
        ) {
            BadgedBox(
                badge = {
                    if (destination.badgeCount > 0) {
                        Badge {
                            Text(
                                text = if (destination.badgeCount > 9) "9+" else destination.badgeCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onError,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                    contentDescription = null,
                    tint = iconTint
                )
            }
        }
        Text(
            text = destination.label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp)
        )
    }
}
