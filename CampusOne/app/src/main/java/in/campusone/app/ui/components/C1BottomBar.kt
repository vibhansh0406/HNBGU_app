package `in`.campusone.app.ui.components

import `in`.campusone.app.ui.motion.toggleSquash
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

/** Fixed destinations stay under the same finger as the selection moves. */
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
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val caption = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val labels = destinations.map { it.shortLabel ?: it.label }
    val widest = remember(labels, density, measurer, caption) {
        val px = labels.maxOf { measurer.measure(it, style = caption, softWrap = false).size.width }
        with(density) { px.toDp() } + C1Spacing.sm
    }
    BoxWithConstraints(
        modifier.fillMaxWidth().background(scheme.surface).navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        val width = minOf(maxWidth, 540.dp).coerceAtLeast(48.dp * destinations.size)
        val slot = width / destinations.size
        val captionsFit = widest <= slot
        val scroll = rememberScrollState()
        val position by animateDpAsState(slot * selectedIndex,
            if (reduced) snap() else C1Springs.effects(), label = "tabPosition")
        LaunchedEffect(selectedIndex, scroll.maxValue) {
            if (scroll.maxValue > 0) {
                val x = with(density) { (slot * selectedIndex + (slot - maxWidth) / 2).roundToPx() }
                scroll.scrollTo(x.coerceIn(0, scroll.maxValue))
            }
        }
        HorizontalDivider(color = scheme.outlineVariant, thickness = 0.5.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.horizontalScroll(scroll)) {
                Box(Modifier.width(width)) {
                    Box(Modifier.offset { IntOffset(position.roundToPx(), 0) }
                        .width(slot).height(3.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(32.dp, 3.dp).background(scheme.primary, C1Radius.pill))
                    }
                    Row(Modifier.fillMaxWidth().selectableGroup()) {
                        destinations.forEachIndexed { i, entry ->
                            val active = selectedIndex == i
                            val ink = if (active) scheme.primary else scheme.onSurfaceVariant
                            Column(Modifier.weight(1f).heightIn(min = 52.dp)
                                .selectable(active, role = Role.Tab) {
                                    if (!active) { haptics.tick(); onSelect(i) }
                                }.navLabel(entry).padding(vertical = C1Spacing.sm),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center) {
                                DockSymbol(entry, active, ink)
                                if (captionsFit) Text(labels[i], color = ink, style = caption, maxLines = 1)
                            }
                        }
                    }
                }
            }
            if (!captionsFit) Text(destinations[selectedIndex].label, color = scheme.primary,
                modifier = Modifier.clearAndSetSemantics {}.padding(bottom = C1Spacing.sm),
                textAlign = TextAlign.Center, style = caption)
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
