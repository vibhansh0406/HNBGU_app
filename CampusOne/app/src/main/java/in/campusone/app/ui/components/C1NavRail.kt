package `in`.campusone.app.ui.components

import androidx.compose.foundation.border
import `in`.campusone.app.ui.theme.LocalNightMode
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.CampusOneBrandGreen

@Composable
fun C1NavRail(
    destinations: List<C1NavDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    searchLabel: String? = null,
    onSearch: (() -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val night = LocalNightMode.current
    val background = if (night) scheme.surfaceVariant else scheme.inverseSurface
    val inactive = if (night) scheme.onSurfaceVariant else scheme.inverseOnSurface
    val active = if (night) scheme.primary else scheme.onPrimaryContainer
    val haptics = rememberC1Haptics()
    val inset = C1Spacing.sm
    Column(
        modifier.width(96.dp).fillMaxHeight().background(background)
            .statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = inset, vertical = C1Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Image(painterResource(R.drawable.ic_campusone_c_mark), stringResource(R.string.campus_brand_title),
            Modifier.size(44.dp).background(CampusOneBrandGreen, C1Radius.card).padding(9.dp),
            colorFilter = ColorFilter.tint(Color.White))
        if (onSearch != null && searchLabel != null) {
            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, searchLabel, tint = inactive) }
        }
        HorizontalDivider(Modifier.padding(horizontal = C1Spacing.lg), color = inactive.copy(alpha = .3f))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(inset)) {
            destinations.forEachIndexed { index, entry ->
                val selected = selectedIndex == index
                val ink = if (selected) active else inactive
                Column(Modifier.fillMaxWidth().clip(C1Radius.lg)
                    .background(if (selected) scheme.primaryContainer else Color.Transparent)
                    .then(if (night && selected) Modifier.border(1.dp, active, C1Radius.lg) else Modifier)
                    .selectable(selected, role = Role.Tab) {
                        if (!selected) { haptics.tick(); onSelect(index) }
                    }.navLabel(entry).padding(horizontal = C1Spacing.xs, vertical = C1Spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                ) {
                    DockSymbol(entry, selected, ink)
                    Text(entry.shortLabel ?: entry.label, color = ink, style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}
