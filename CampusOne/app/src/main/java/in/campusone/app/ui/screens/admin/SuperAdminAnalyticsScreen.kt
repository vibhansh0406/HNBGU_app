package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import `in`.campusone.app.data.remote.OwnerMetric
import `in`.campusone.app.ui.components.C1SegmentedButton
import `in`.campusone.app.ui.components.C1SegmentedButtonColors
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

private val OwnerMetric.label: Int
    get() = when (this) {
        OwnerMetric.PROFILES -> R.string.owner_new_profiles
        OwnerMetric.NOTICES -> R.string.owner_new_notices
        OwnerMetric.RESOURCES -> R.string.owner_new_resources
        OwnerMetric.EVENTS -> R.string.owner_new_events
        OwnerMetric.REPORTS -> R.string.owner_new_reports
        OwnerMetric.AUDIT -> R.string.owner_new_audits
    }

@Composable
fun SuperAdminAnalyticsScreen(uiState: AdminUiState, viewModel: AdminViewModel, onBack: () -> Unit) {
    if (!uiState.ownerAccess) {
        OwnerAccessState(uiState, onBack)
        return
    }
    LaunchedEffect(Unit) {
        if (uiState.overview == null || System.currentTimeMillis() - uiState.overview.atMillis > 60_000L) {
            viewModel.refreshOwnerOverview()
        }
    }
    var period by rememberSaveable { mutableIntStateOf(7) }
    var metric by rememberSaveable { mutableStateOf(OwnerMetric.PROFILES) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val data = uiState.overview
    val pad = C1Spacing.pagePadding(windowSize)
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM", locale) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().c1ScreenBackground(),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md),
        contentPadding = PaddingValues(horizontal = pad, vertical = C1Spacing.md)
    ) {
        item("refresh") { OverviewStatus(uiState, viewModel::refreshOwnerOverview) }
        if (data == null) {
            if (uiState.overviewFailed) item("local") {
                CountGroup(R.string.owner_local, listOf(
                    R.string.owner_new_notices to uiState.noticeCount,
                    R.string.owner_new_resources to uiState.studyResources.size,
                    R.string.owner_new_events to uiState.eventCount
                ))
            }
            return@LazyColumn
        }
        val values = data.series(metric, period)
        val today = Instant.ofEpochMilli(data.atMillis).atZone(ZoneId.of("Asia/Kolkata")).toLocalDate()
        val days = values.indices.map { today.minusDays((period - 1 - it).toLong()).format(formatter) }
        item("window") {
            val periods = listOf(7, 30)
            val scheme = MaterialTheme.colorScheme
            C1SegmentedButton(
                selected = periods.indexOf(period),
                onSelectionChange = { period = periods[it] },
                labels = periods.map { stringResource(R.string.owner_period, it) },
                colors = C1SegmentedButtonColors(scheme.primary, scheme.onPrimary, scheme.onSurfaceVariant)
            )
        }
        item("chart") {
            val scheme = MaterialTheme.colorScheme
            C1SurfaceCard {
                Text(stringResource(metric.label), style = MaterialTheme.typography.titleMedium)
                Text(values.sum().toString(), style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.SemiBold, color = scheme.primary)
                Text(stringResource(R.string.owner_trend_range, days.first(), days.last()),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(C1Spacing.lg))
                val peak = values.maxOrNull() ?: 0
                if (peak == 0) {
                    Text(stringResource(R.string.owner_no_activity), style = MaterialTheme.typography.bodyMedium)
                } else {
                    val summary = stringResource(R.string.staff_peak, peak, days[values.indexOf(peak)])
                    Canvas(Modifier.fillMaxWidth().height(104.dp).semantics { contentDescription = summary }) {
                        val step = size.width / values.size
                        val width = (step * 0.72f).coerceAtMost(40.dp.toPx())
                        values.forEachIndexed { i, value ->
                            if (value > 0) {
                                val h = (size.height * value / peak).coerceAtLeast(1.dp.toPx())
                                drawRect(if (i == values.lastIndex) scheme.primary else scheme.secondary,
                                    Offset(step * (i + 0.5f) - width / 2, size.height - h), Size(width, h))
                            }
                        }
                    }
                    HorizontalDivider(color = scheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(top = C1Spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf(0, period / 2, period - 1).forEach { i ->
                            Text(days[i], style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.att2_hide else R.string.owner_daily))
                }
                if (expanded) values.indices.reversed().forEach { i -> CountRow(days[i], values[i]) }
            }
        }
        item("metrics") {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                C1SectionHeader(stringResource(R.string.owner_trends))
                C1SurfaceCard(contentPadding = PaddingValues(0.dp)) {
                    OwnerMetric.entries.forEach { entry ->
                        val selected = metric == entry
                        Row(
                            Modifier.fillMaxWidth().background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                            ).selectable(selected = selected, role = Role.RadioButton, onClick = {
                                metric = entry
                                expanded = false
                                listState.requestScrollToItem(1)
                            })
                                .heightIn(min = 48.dp).padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                        ) {
                            val ink = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            Text(stringResource(entry.label), Modifier.weight(1f), color = ink,
                                style = MaterialTheme.typography.bodyLarge)
                            Text(data.series(entry, period).sum().toString(), color = ink,
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                Text(stringResource(R.string.owner_trend_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item("directory") {
            CountGroup(R.string.owner_people, listOf(
                R.string.owner_profiles to data.profiles,
                R.string.owner_enabled to (data.profiles - data.suspended),
                R.string.owner_suspended to data.suspended,
                R.string.owner_onboarded to data.onboarded,
                R.string.owner_moderators to data.moderators,
                R.string.owner_reps to data.representatives
            ))
            Text(stringResource(R.string.owner_data_scope), Modifier.padding(top = C1Spacing.sm),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item("monitor") {
            C1SectionHeader(stringResource(R.string.owner_monitor))
            Spacer(Modifier.height(C1Spacing.sm))
            C1SurfaceCard {
                Text(if (data.runs == 0) stringResource(R.string.owner_no_runs)
                    else stringResource(R.string.owner_monitor_detail, data.runs, data.runIssues),
                    style = MaterialTheme.typography.titleMedium)
                CountRow(stringResource(R.string.owner_push_failed), data.notificationFailures)
            }
        }
    }
}

@Composable
private fun CountGroup(title: Int, rows: List<Pair<Int, Int>>) {
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        C1SectionHeader(stringResource(title))
        C1SurfaceCard(contentPadding = PaddingValues(horizontal = C1Spacing.lg, vertical = C1Spacing.sm)) {
            rows.forEachIndexed { index, (label, value) ->
                CountRow(stringResource(label), value)
                if (index < rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun CountRow(label: String, value: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = C1Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}
