package `in`.campusone.app.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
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
import `in`.campusone.app.ui.theme.CampusOneBrandGreen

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
        val interior = (minOf(maxWidth - outer * 2, 484.dp) - C1Spacing.sm * 2).coerceAtLeast(0.dp)
        val spare = (interior - 48.dp * destinations.size).coerceAtLeast(0.dp)
        val showTitle = labelWidth + 12.dp <= spare
        val extra = if (showTitle) labelWidth + 12.dp else 0.dp
        val slot = (interior - extra) / destinations.size
        val left by animateDpAsState(slot * selectedIndex,
            if (reduced) snap() else C1Springs.snappy(), label = "dockPosition")
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.clip(C1Radius.pill).background(scheme.inverseSurface).padding(C1Spacing.sm)
            ) {
                Box(Modifier.offset { IntOffset(left.roundToPx(), 0) }.size(slot + extra, 48.dp)
                    .background(scheme.primaryContainer, C1Radius.pill))
                Row(Modifier.selectableGroup()) {
                    destinations.forEachIndexed { index, entry ->
                        val selected = selectedIndex == index
                        val ink = if (selected) scheme.onPrimaryContainer else scheme.inverseOnSurface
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
            if (!showTitle) Text(destinations[selectedIndex].label,
                modifier = Modifier.clearAndSetSemantics {}.padding(top = C1Spacing.xs),
                textAlign = TextAlign.Center, color = scheme.onSurface, style = typography)
        }
    }
}

@Composable
internal fun DockSymbol(entry: C1NavDestination, selected: Boolean, ink: Color) {
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Icon(if (selected) entry.selectedIcon else entry.unselectedIcon, null, Modifier.size(23.dp), tint = ink)
        if (entry.badgeCount > 0) Box(
            Modifier.align(Alignment.TopEnd).size(8.dp).background(MaterialTheme.colorScheme.error, C1Radius.circle)
        )
    }
}
