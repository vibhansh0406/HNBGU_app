package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.ui.motion.rememberC1Haptics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.usecase.AttendanceHealth
import `in`.campusone.app.domain.usecase.AttendanceInsight
import `in`.campusone.app.ui.components.AnimatedAttendanceRing
import `in`.campusone.app.ui.components.C1AnimatedCount
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1Column
import `in`.campusone.app.ui.components.C1ColumnAlign
import `in`.campusone.app.ui.components.C1CompactStatCard
import `in`.campusone.app.ui.components.C1DataTable
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1SuccessCheck
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import kotlinx.coroutines.delay
import `in`.campusone.app.ui.viewmodel.CoreUiState
import `in`.campusone.app.ui.viewmodel.SubjectWithInsight
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun AttendanceScreen(
    uiState: CoreUiState,
    onMarkAttendance: (subjectId: String, status: AttendanceStatus) -> Unit,
    onTargetPctChange: (Int) -> Unit
) {
    val haptics = rememberC1Haptics()
    var savedTick by remember { mutableIntStateOf(0) }
    var showSaved by remember { mutableStateOf(false) }
    LaunchedEffect(savedTick) {
        if (savedTick > 0) {
            showSaved = true
            delay(2200)
            showSaved = false
        }
    }
    var historyWindowDays by rememberSaveable { mutableIntStateOf(7) }
    val subjectNames = uiState.subjectInsights.associate { it.summary.subjectId to it.summary.subjectName }
    val cutoffEpochDay = LocalDate.now().minusDays(historyWindowDays.toLong()).toEpochDay()
    val filteredLogs = uiState.recentAttendanceLogs.filter { it.dateEpochDay >= cutoffEpochDay }
    val presentCount = filteredLogs.count { it.status == AttendanceStatus.PRESENT }
    val absentCount = filteredLogs.count { it.status == AttendanceStatus.ABSENT }
    val cancelledCount = filteredLogs.count { it.status == AttendanceStatus.CANCELLED }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .c1ScreenBackground(),
        contentPadding = PaddingValues(
            start = C1Spacing.lg,
            end = C1Spacing.lg,
            top = C1Spacing.lg,
            bottom = C1Spacing.xxxl
        ),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xl)
    ) {
        item {
            C1Banner(
                text = stringResource(R.string.attendance_disclaimer),
                tone = C1Tone.INFO,
                icon = Icons.Default.Info
            )
        }

        item {
            AnimatedVisibility(visible = showSaved) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    C1SuccessCheck(
                        diameter = 28.dp,
                        contentDescription = stringResource(R.string.success_done)
                    )
                    Text(
                        text = stringResource(R.string.attendance_saved),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item {
            OverallAttendanceCard(
                insight = uiState.overallInsight,
                targetPct = uiState.profile.targetAttendancePct,
                onTargetPctChange = onTargetPctChange
            )
        }

        item {
            C1SectionHeader(title = stringResource(R.string.attendance_subjects))
        }

        if (uiState.subjectInsights.isEmpty()) {
            item {
                C1SurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    C1EmptyState(
                        icon = Icons.Default.Info,
                        title = stringResource(R.string.no_classes_recorded),
                        message = stringResource(R.string.attendance_disclaimer)
                    )
                }
            }
        } else {
            items(uiState.subjectInsights, key = { it.summary.subjectId }) { item ->
                SubjectAttendanceCard(
                    item = item,
                    onMark = { status ->
                        haptics.confirm()
                        onMarkAttendance(item.summary.subjectId, status)
                        savedTick++
                    }
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                C1SectionHeader(title = stringResource(R.string.attendance_history))
                Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    `in`.campusone.app.ui.components.C1FilterChip(
                        selected = historyWindowDays == 7,
                        onClick = { historyWindowDays = 7 },
                        label = stringResource(R.string.history_weekly)
                    )
                    `in`.campusone.app.ui.components.C1FilterChip(
                        selected = historyWindowDays == 30,
                        onClick = { historyWindowDays = 30 },
                        label = stringResource(R.string.history_monthly)
                    )
                }
                Text(
                    text = stringResource(
                        R.string.attendance_window_summary,
                        presentCount,
                        absentCount,
                        cancelledCount
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (filteredLogs.isEmpty()) {
            item {
                C1SurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    C1EmptyState(
                        icon = Icons.Default.History,
                        title = stringResource(R.string.no_classes_recorded),
                        message = stringResource(R.string.attendance_history_hint)
                    )
                }
            }
        } else {
            item {
                val logs = remember(filteredLogs) { filteredLogs.take(30) }
                val formatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
                val displayDates = remember(logs, formatter) {
                    logs.map { log ->
                        runCatching { LocalDate.parse(log.dateIso).format(formatter) }
                            .getOrDefault(log.dateIso)
                    }
                }
                C1DataTable(
                    columns = listOf(
                        C1Column(
                            title = stringResource(R.string.attendance_col_subject),
                            weight = 1.5f,
                            minWidth = 120.dp
                        ),
                        C1Column(
                            title = stringResource(R.string.attendance_col_date),
                            minWidth = 96.dp
                        ),
                        C1Column(
                            title = stringResource(R.string.attendance_col_status),
                            align = C1ColumnAlign.End,
                            minWidth = 96.dp
                        )
                    ),
                    rows = logs.mapIndexed { index, log ->
                        listOf(
                            subjectNames[log.subjectId] ?: log.subjectId,
                            displayDates[index],
                            ""
                        )
                    },
                    cell = { rowIndex, columnIndex, text ->
                        val log = logs[rowIndex]
                        when (columnIndex) {
                            1 -> Column {
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (!log.isSynced) {
                                    Text(
                                        text = stringResource(R.string.saved_on_device),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            2 -> C1StatusChip(
                                text = stringResource(statusLabelRes(log.status)),
                                tone = statusTone(log.status)
                            )
                            else -> Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun OverallAttendanceCard(
    insight: AttendanceInsight,
    targetPct: Int,
    onTargetPctChange: (Int) -> Unit
) {
    val extended = extendedColors
    val absentCount = (insight.totalConducted - insight.attended).coerceAtLeast(0)
    val belowTarget = insight.health == AttendanceHealth.WARNING || insight.health == AttendanceHealth.CRITICAL

    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(C1Spacing.lg),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(C1Spacing.xl)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.attendance_overall),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(C1Spacing.xs))
                    Text(
                        text = stringResource(
                            R.string.attendance_attended_of,
                            insight.attended,
                            insight.totalConducted
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                    C1AnimatedCount(
                        value = insight.currentPercentage.toInt(),
                        suffix = "%",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        C1StatusChip(
                            text = stringResource(R.string.attendance_target, targetPct),
                            tone = C1Tone.NEUTRAL
                        )
                        if (belowTarget) {
                            C1StatusChip(
                                text = stringResource(R.string.attendance_below_target, targetPct),
                                tone = if (insight.health == AttendanceHealth.CRITICAL) C1Tone.DANGER else C1Tone.WARNING
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(C1Spacing.lg))
                AnimatedAttendanceRing(
                    percentage = insight.currentPercentage,
                    health = insight.health,
                    size = 100.dp,
                    strokeWidth = 10.dp,
                    label = "Overall"
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = C1Spacing.lg),
                color = extended.hairline
            )

            BoxWithConstraints {
                if (maxWidth < 480.dp) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            C1CompactStatCard(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.mark_present),
                                value = insight.attended.toString(),
                                valueColor = extended.success
                            )
                            C1CompactStatCard(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.mark_absent),
                                value = absentCount.toString(),
                                valueColor = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            C1CompactStatCard(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.mark_cancelled),
                                value = insight.cancelled.toString(),
                                valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            C1CompactStatCard(
                                modifier = Modifier.weight(1f),
                                label = stringResource(R.string.attendance_total_lectures),
                                value = insight.totalConducted.toString(),
                                valueColor = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        C1CompactStatCard(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.mark_present),
                            value = insight.attended.toString(),
                            valueColor = extended.success
                        )
                        C1CompactStatCard(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.mark_absent),
                            value = absentCount.toString(),
                            valueColor = MaterialTheme.colorScheme.error
                        )
                        C1CompactStatCard(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.mark_cancelled),
                            value = insight.cancelled.toString(),
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        C1CompactStatCard(
                            modifier = Modifier.weight(1f),
                            label = stringResource(R.string.attendance_total_lectures),
                            value = insight.totalConducted.toString(),
                            valueColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(C1Spacing.md))
            SmartCalculatorBanner(insight = insight)

            Spacer(modifier = Modifier.height(C1Spacing.md))
            Slider(
                value = targetPct.toFloat(),
                onValueChange = { onTargetPctChange(it.toInt()) },
                valueRange = 60f..90f,
                steps = 5
            )
        }
    }
}

@Composable
private fun SubjectAttendanceCard(
    item: SubjectWithInsight,
    onMark: (AttendanceStatus) -> Unit
) {
    val summary = item.summary
    val insight = item.insight
    val extended = extendedColors
    val belowTarget = insight.health == AttendanceHealth.WARNING || insight.health == AttendanceHealth.CRITICAL

    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.padding(C1Spacing.lg)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.subjectName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = summary.subjectCode,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(C1Spacing.xs))
                    Text(
                        text = stringResource(
                            R.string.attendance_attended_of,
                            summary.attendedCount,
                            summary.totalClasses
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(C1Spacing.md))
                AnimatedAttendanceRing(
                    percentage = insight.currentPercentage,
                    health = insight.health,
                    size = 68.dp,
                    strokeWidth = 7.dp
                )
            }

            Spacer(modifier = Modifier.height(C1Spacing.sm))
            Row(
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (belowTarget) {
                    C1StatusChip(
                        text = stringResource(R.string.attendance_below_target, insight.targetPercentage),
                        tone = if (insight.health == AttendanceHealth.CRITICAL) C1Tone.DANGER else C1Tone.WARNING
                    )
                }
                if (summary.cancelledCount > 0) {
                    C1StatusChip(
                        text = stringResource(R.string.attendance_cancelled_short, summary.cancelledCount),
                        tone = C1Tone.NEUTRAL
                    )
                }
            }

            Spacer(modifier = Modifier.height(C1Spacing.xs))
            SmartCalculatorBanner(insight = insight)

            Spacer(modifier = Modifier.height(C1Spacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
            ) {
                C1Button(
                    text = stringResource(R.string.mark_present),
                    onClick = { onMark(AttendanceStatus.PRESENT) },
                    intent = C1ButtonIntent.PRIMARY,
                    modifier = Modifier.weight(1f)
                )
                C1Button(
                    text = stringResource(R.string.mark_absent),
                    onClick = { onMark(AttendanceStatus.ABSENT) },
                    intent = C1ButtonIntent.OUTLINED,
                    modifier = Modifier.weight(1f)
                )
                C1Button(
                    text = stringResource(R.string.mark_cancelled),
                    onClick = { onMark(AttendanceStatus.CANCELLED) },
                    intent = C1ButtonIntent.GHOST,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun statusLabelRes(status: AttendanceStatus): Int = when (status) {
    AttendanceStatus.PRESENT -> R.string.mark_present
    AttendanceStatus.ABSENT -> R.string.mark_absent
    AttendanceStatus.CANCELLED -> R.string.mark_cancelled
}

private fun statusTone(status: AttendanceStatus): C1Tone = when (status) {
    AttendanceStatus.PRESENT -> C1Tone.SUCCESS
    AttendanceStatus.ABSENT -> C1Tone.DANGER
    AttendanceStatus.CANCELLED -> C1Tone.NEUTRAL
}