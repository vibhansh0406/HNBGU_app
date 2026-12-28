package `in`.campusone.app.ui.components

import `in`.campusone.app.ui.motion.toggleSquash
import androidx.compose.foundation.border
import `in`.campusone.app.ui.theme.LocalNightMode
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.motion.C1Springs
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.C1Radius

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

/** The selected stop gets the spare width. Never shrink a neighbour below a full touch target. */
@Composable
fun C1BottomBar(
    destinations: List<C1NavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedIndex !in destinations.indices) return
    val scheme = MaterialTheme.colorScheme
    val night = LocalNightMode.current
    val background = if (night) scheme.surfaceVariant else scheme.inverseSurface
    val inactive = if (night) scheme.onSurfaceVariant else scheme.inverseOnSurface
    val active = if (night) scheme.primary else scheme.onPrimaryContainer
    val haptics = rememberC1Haptics()
    val reduced = LocalReducedMotion.current
    val typography = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
    val measure = rememberTextMeasurer()
    val density = LocalDensity.current
    val title = destinations[selectedIndex].let { it.shortLabel ?: it.label }
    val labelWidth = with(density) { measure.measure(title, style = typography, softWrap = false).size.width.toDp() }
    BoxWithConstraints(
        modifier.fillMaxWidth().background(scheme.background).navigationBarsPadding()
            .padding(vertical = C1Spacing.sm), contentAlignment = Alignment.Center
    ) {
        val outer = if (maxWidth >= 340.dp) C1Spacing.lg else C1Spacing.xs
        val minTabs = 48.dp * destinations.size
        val interior = (minOf(maxWidth - outer * 2, 484.dp) - C1Spacing.sm * 2).coerceAtLeast(minTabs)
        val spare = interior - minTabs
        val showTitle = labelWidth + 12.dp <= spare
        val extra = if (showTitle) labelWidth + 12.dp else 0.dp
        val slot = (interior - extra) / destinations.size
        val left by animateDpAsState(slot * selectedIndex,
            if (reduced) snap() else C1Springs.effects(), label = "dockPosition")
        val selectionWidth by animateDpAsState(slot + extra,
            if (reduced) snap() else C1Springs.effects(), label = "dockWidth")
        val scroll = rememberScrollState()
        val dockWidth = minOf(interior + C1Spacing.sm * 2, maxWidth)
        val activeLeft = with(density) { (slot * selectedIndex).roundToPx() }
        val activeWidth = with(density) { (slot + extra).roundToPx() }
        LaunchedEffect(activeLeft, activeWidth, scroll.viewportSize, scroll.maxValue, reduced) {
            if (scroll.maxValue > 0 && scroll.viewportSize > 0) {
                val target = (activeLeft - (scroll.viewportSize - activeWidth) / 2).coerceIn(0, scroll.maxValue)
                if (reduced) scroll.scrollTo(target) else scroll.animateScrollTo(target)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(dockWidth).clip(C1Radius.pill).background(background)
                .padding(C1Spacing.sm).horizontalScroll(scroll)) {
                Box(Modifier.width(interior)) {
                    Box(Modifier.offset { IntOffset(left.roundToPx(), 0) }.size(selectionWidth, 48.dp)
                        .background(scheme.primaryContainer, C1Radius.pill)
                        .then(if (night) Modifier.border(1.dp, active, C1Radius.pill) else Modifier))
                    Row(Modifier.selectableGroup()) {
                        destinations.forEachIndexed { index, entry ->
                            val selected = selectedIndex == index
                            val ink = if (selected) active else inactive
                            Row(
                                Modifier.width(slot + if (selected) extra else 0.dp).height(48.dp)
                                    .clip(C1Radius.pill)
                                    .selectable(selected, role = Role.Tab) {
                                        if (!selected) { haptics.tick(); onSelect(index) }
                                    }.navLabel(entry),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                DockSymbol(entry, selected, ink)
                                if (selected && showTitle) {
                                    Spacer(Modifier.width(C1Spacing.sm))
                                    Text(title, color = ink, style = typography, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            if (!showTitle) Text(destinations[selectedIndex].label,
                modifier = Modifier.clearAndSetSemantics {}.padding(top = C1Spacing.xs),
                textAlign = TextAlign.Center, color = scheme.onSurface, style = typography)
        }
    }
}

@Composable
internal fun DockSymbol(entry: C1NavDestination, selected: Boolean, ink: Color) {
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Icon(if (selected) entry.selectedIcon else entry.unselectedIcon, null, Modifier.size(23.dp).toggleSquash(selected), tint = ink)
        if (entry.badgeCount > 0) Box(
            Modifier.align(Alignment.TopEnd).size(8.dp).background(MaterialTheme.colorScheme.error, C1Radius.circle)
        )
    }
}
