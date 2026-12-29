package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1NavDestination
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.sharedAxisX
import `in`.campusone.app.ui.navigation.BottomNavTab
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing

/** Uses the actual tab state. Reserve space above navigation instead of covering the screen. */
@Composable
internal fun CampusTour(
    tab: BottomNavTab,
    stops: List<BottomNavTab>,
    destinations: List<C1NavDestination>,
    onSelect: (BottomNavTab) -> Unit,
    onFinish: () -> Unit
) {
    val index = stops.indexOf(tab)
    if (index < 0) return
    val last = index == stops.lastIndex
    val colors = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val progress = animateFloatAsState((index + 1f) / stops.size,
        tween(if (reduced) 0 else C1Motion.normalMillis), label = "guideProgress")
    val maxPanel = (LocalConfiguration.current.screenHeightDp.dp * .46f).coerceAtMost(252.dp)
    Surface(color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
        Column(Modifier.fillMaxWidth().heightIn(max = maxPanel), horizontalAlignment = Alignment.CenterHorizontally) {
            LinearProgressIndicator(progress = { progress.value }, modifier = Modifier.fillMaxWidth().height(3.dp),
                color = colors.primary, trackColor = colors.outlineVariant)
            Column(Modifier.widthIn(max = 660.dp).fillMaxWidth().padding(horizontal = C1Spacing.lg)) {
                AnimatedContent(tab, transitionSpec = sharedAxisX<BottomNavTab>(reduced) { a, b -> b.ordinal > a.ordinal },
                    modifier = Modifier.weight(1f, fill = false).fillMaxWidth(), label = "tourHint") { page ->
                    val info = destinations[page.ordinal]
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(top = C1Spacing.md, bottom = C1Spacing.xs)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            Icon(info.selectedIcon, null, modifier = Modifier.size(18.dp))
                            Text(info.shortLabel ?: info.label, Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.tour_position, stops.indexOf(page) + 1, stops.size),
                                style = MaterialTheme.typography.labelMedium)
                        }
                        Text(stringResource(when (page) {
                            BottomNavTab.HOME -> R.string.tour_home
                            BottomNavTab.ATTENDANCE -> R.string.tour_attendance
                            BottomNavTab.TIMETABLE -> R.string.tour_plan
                            BottomNavTab.NOTICES -> R.string.tour_notices
                            BottomNavTab.MORE -> R.string.tour_more
                        }), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = C1Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    if (index > 0) IconButton(onClick = { onSelect(stops[index - 1]) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                    if (!last) TextButton(onClick = onFinish, modifier = Modifier.heightIn(min = 48.dp).weight(1f, false)) {
                        Text(stringResource(R.string.tour_skip), color = colors.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(C1Spacing.sm))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        Button(onClick = { if (last) onFinish() else onSelect(stops[index + 1]) },
                            shape = C1Radius.card, modifier = Modifier.heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = C1Spacing.md, vertical = C1Spacing.sm)) {
                            Text(stringResource(if (last) R.string.tour_done else R.string.action_next),
                                modifier = Modifier.weight(1f, false))
                            Spacer(Modifier.width(C1Spacing.xs))
                            Icon(if (last) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward, null,
                                modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
