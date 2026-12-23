package `in`.campusone.app.ui.components

import androidx.compose.foundation.layout.widthIn
import `in`.campusone.app.ui.theme.C1GlassSurface
import `in`.campusone.app.ui.theme.C1GlassVariant
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
private val BarHeight = 68.dp
private val PillTop = 10.dp

/**
 * Floating liquid-glass navigation (Balanced Futurism). One indicator pill that travels between tabs on a spring
 * (the stock NavigationBar fades a separate pill in and out per item).
 * Selected icon pops once, labels cross-fade colour, badges pop in.
 */
@Composable
fun C1BottomBar(
    destinations: List<C1NavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberC1Haptics()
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
                    .height(BarHeight)
            ) {
                val reducedMotion = LocalReducedMotion.current
                val slot = maxWidth / destinations.size
                val pillWidth = minOf(PillWidth, slot - 4.dp).coerceAtLeast(0.dp)
                val pillX by animateDpAsState(
                    targetValue = slot * selectedIndex + (slot - pillWidth) / 2,
                    animationSpec = if (reducedMotion) androidx.compose.animation.core.snap() else C1Springs.snappy(),
                    label = "navPillX"
                )
                Box(
                    modifier = Modifier
                        .offset { IntOffset(pillX.roundToPx(), PillTop.roundToPx()) }
                        .size(pillWidth, PillHeight)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    destinations.forEachIndexed { index, destination ->
                        NavSlot(
                            destination = destination,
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
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val reduced = LocalReducedMotion.current

    // Icon pops once when it becomes selected. Skipped on first composition.
    val pop = remember { Animatable(1f) }
    var firstPass by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (selected && !firstPass && !reduced) {
            pop.snapTo(0.91f)
            pop.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium))
        }
        firstPass = false
    }

    val iconTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(160),
        label = "navIconTint"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(160),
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
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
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
                    modifier = Modifier.graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                    }
                )
            }
        }
        Text(
            text = destination.label,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
