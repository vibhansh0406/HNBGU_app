package `in`.campusone.app.ui.screens

import androidx.compose.runtime.key
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import `in`.campusone.app.ui.motion.sectionChange
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.rememberTextMeasurer
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import `in`.campusone.app.ui.motion.toggleSquash
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.AttendanceLogItem
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.SubjectAttendanceSummary
import `in`.campusone.app.domain.usecase.AttendanceCalculator
import `in`.campusone.app.domain.usecase.AttendanceCheckIn
import `in`.campusone.app.domain.usecase.AttendanceHealth
import `in`.campusone.app.domain.usecase.AttendanceInsight
import `in`.campusone.app.domain.usecase.ClassOccurrence
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1FilterChip
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.rememberTitleCollapse
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.viewmodel.CoreUiState
import `in`.campusone.app.ui.viewmodel.SubjectWithInsight
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val MIN_TARGET_PCT = 60
private const val MAX_TARGET_PCT = 90
private const val TARGET_STEP_PCT = 5

/**
 * Attendance, organised the way a student actually uses it:
 *
 *   overall standing -> today's classes (check-in) -> unmarked past classes
 *   -> subjects (tap for history and edits) -> insights and what-if planner.
 *
 * Every class is its own record, so two lectures of one subject on a day work,
 * and tapping the selected status again clears it.
 */
@Composable
fun AttendanceHubScreen(
    uiState: CoreUiState,
    onStudyChoice: (String, String) -> Unit,
    onSetStatus: (ClassOccurrence, AttendanceStatus?) -> Unit,
    onMarkMany: (List<ClassOccurrence>, AttendanceStatus) -> Unit,
    onAddExtraClass: (subjectId: String, date: LocalDate, status: AttendanceStatus) -> Unit,
    onUpdateLog: (AttendanceLogItem, AttendanceStatus) -> Unit,
    onDeleteLog: (AttendanceLogItem) -> Unit,
    onTargetPctChange: (Int) -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onAddExtraClassForNewSubject: (subjectName: String, date: LocalDate, status: AttendanceStatus) -> Unit = { _, _, _ -> }
) {
    val haptics = rememberC1Haptics()
    val now by produceState(initialValue = LocalDateTime.now(HOME_CAMPUS_ZONE)) {
        while (true) {
            val midnight = value.toLocalDate().plusDays(1).atStartOfDay(HOME_CAMPUS_ZONE)
            delay((midnight.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceIn(1L, 60_000L))
            value = LocalDateTime.now(HOME_CAMPUS_ZONE)
        }
    }
    val today = now.toLocalDate()
    val target = uiState.profile.targetAttendancePct
    val selectedIds = remember(uiState.profile.selectedSubjectIds) {
        uiState.profile.selectedSubjectIds.toSet()
    }
    val todayClasses = remember(uiState.subjectInsights, uiState.allTimetableSlots, selectedIds, uiState.attendanceWindowLogs, now) {
        val scheduledSubjects = uiState.allTimetableSlots.map { it.subjectId }.toSet()
        val unscheduled = uiState.subjectInsights.map { it.summary }.filter { it.subjectId !in scheduledSubjects }
        AttendanceCheckIn.occurrencesOn(
            date = today,
            slots = uiState.allTimetableSlots,
            selectedSubjectIds = selectedIds,
            logs = uiState.attendanceWindowLogs,
            now = now
        ) + AttendanceCheckIn.personalClasses(today, unscheduled, uiState.attendanceWindowLogs)
    }
    var insightsOpen by rememberSaveable { mutableStateOf(true) }
    var sheetSubjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var addDialogOpen by rememberSaveable { mutableStateOf(false) }
    var addDialogSubjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var page by rememberSaveable(uiState.profile.uid) { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val ws = windowSize
    val padding = C1Spacing.pagePadding(ws)
    val colors = MaterialTheme.colorScheme
    val tabs = listOf(stringResource(R.string.river_register), stringResource(R.string.river_subjects),
        stringResource(R.string.river_progress))
    Column(Modifier.fillMaxSize().c1ScreenBackground(), horizontalAlignment = Alignment.CenterHorizontally) {
        FlagshipAppHeader(uiState.profile.collegeName, uiState.profile.name, uiState.avatarUrl,
            onOpenNotifications, onOpenProfile, collapsedTitle = stringResource(R.string.attendance_page_title))
        PageSwitch(tabs, page, Modifier.widthIn(max = 760.dp).padding(horizontal = padding)) {
            listState.requestScrollToItem(0)
            page = it
        }
        LazyColumn(state = listState, modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()
            .pageSwipe(page, tabs.size) {
                listState.requestScrollToItem(0)
                page = it
            }.sectionChange(page),
            contentPadding = PaddingValues(start = padding, end = padding, top = C1Spacing.lg, bottom = C1Spacing.xxxl),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            if (uiState.isLoading) {
                item("loading") { C1SkeletonRows(rows = 4) }
            } else {
                if (page == 2) item("reading") { RegisterReading(uiState.overallInsight, target) }
                if (page == 0) {
                    item("today_title") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(shortDate(today), style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold)
                                if (todayClasses.isNotEmpty()) Text(stringResource(R.string.river_marked,
                                    todayClasses.count { it.status != null }, todayClasses.size),
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                            if (todayClasses.isNotEmpty()) TextButton(onClick = {
                                addDialogSubjectId = null
                                addDialogOpen = true
                            }) {
                                Icon(Icons.Default.Add, null)
                                Text(stringResource(R.string.att2_add_class))
                            }
                        }
                    }
                    if (todayClasses.isNotEmpty()) {
                        item("meter") { RegisterMeter(uiState.overallInsight, target) }
                        items(todayClasses, key = { "roll_" + it.slot.id }) { slot ->
                            ClassCheckInRow(slot, isOngoing(slot, now)) { status ->
                                haptics.confirm()
                                onSetStatus(slot, status)
                            }
                        }
                    }
                    item(key = "today") {
                        RegisterActions(
                            classes = todayClasses,
                            onMarkAllPresent = { pending ->
                                haptics.confirm()
                                onMarkMany(pending, AttendanceStatus.PRESENT)
                            },
                            onAddClass = {
                                addDialogSubjectId = null
                                addDialogOpen = true
                            }
                        )
                    }

                    item("history") {
                        AttendanceCalendar(today, uiState.attendanceHistory, uiState.subjectInsights)
                    }
                } else if (page == 1) {
                    item("course") {
                        Column {
                            Text(uiState.profile.courseName.ifBlank { stringResource(R.string.att2_subjects_title) },
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            TextButton(onClick = onOpenProfile) { Text(stringResource(R.string.settings_edit_profile)) }
                            Text(stringResource(R.string.att_year, (uiState.profile.semester + 1) / 2))
                            Text(stringResource(R.string.att2_subtitle_semester, uiState.profile.semester),
                                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        }
                    }
                    item("batch") {
                        Column {
                            Text(stringResource(R.string.att_batch), style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                items((today.year downTo today.year - 8).toList()) { year ->
                                    val chosen = uiState.studyChoices["batch"] == year.toString()
                                    C1FilterChip(label = year.toString(), selected = chosen,
                                        onClick = { onStudyChoice("batch", if (chosen) "" else year.toString()) })
                                }
                            }
                        }
                    }
                    if (uiState.subjectInsights.isEmpty()) {
                        item(key = "subjects_empty") {
                            FlagshipCard {
                                C1EmptyState(
                                    icon = Icons.Default.DateRange,
                                    title = stringResource(R.string.att2_subjects_empty_title),
                                    message = stringResource(R.string.att2_subjects_empty_message)
                                )
                            }
                        }
                    } else {
                        item(key = "subjects") {
                            Column(Modifier.fillMaxWidth()) {
                                uiState.subjectInsights.forEachIndexed { index, subject ->
                                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    SubjectRow(subject = subject, onClick = { sheetSubjectId = subject.summary.subjectId })
                                    val key = "subject:" + subject.summary.subjectId
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                        items(listOf("major" to R.string.att_major, "minor" to R.string.att_minor,
                                            "md" to R.string.att_md)) { option ->
                                            val chosen = uiState.studyChoices[key] == option.first
                                            C1FilterChip(label = stringResource(option.second), selected = chosen,
                                                onClick = { onStudyChoice(key, if (chosen) "" else option.first) })
                                        }
                                    }
                                }
                            }
                        }
                    }

                } else {
                    item("target") {
                        TargetControl(target) {
                            haptics.tick()
                            onTargetPctChange(it)
                        }
                    }
                    item(key = "insights") {
                        InsightsCard(
                            open = insightsOpen,
                            onToggle = { insightsOpen = !insightsOpen },
                            today = today,
                            logs = uiState.attendanceWindowLogs,
                            insight = uiState.overallInsight,
                            target = target
                        )
                    }
                }
            }
            item(key = "footnote") {
                Text(
                    text = stringResource(R.string.attendance_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    val sheetSubject = uiState.subjectInsights.firstOrNull { it.summary.subjectId == sheetSubjectId }
    if (sheetSubject != null) {
        SubjectHistorySheet(
            subject = sheetSubject,
            logs = uiState.attendanceWindowLogs
                .filter { it.subjectId == sheetSubject.summary.subjectId }
                .sortedWith(compareByDescending<AttendanceLogItem> { it.dateEpochDay }.thenByDescending { it.slotId }),
            today = today,
            onDismiss = { sheetSubjectId = null },
            onAddClass = {
                addDialogSubjectId = sheetSubject.summary.subjectId
                sheetSubjectId = null
                addDialogOpen = true
            },
            onUpdateLog = onUpdateLog,
            onDeleteLog = onDeleteLog
        )
    }

    if (addDialogOpen) {
        AddClassDialog(
            subjects = uiState.subjectInsights.map { it.summary },
            fixedSubjectId = addDialogSubjectId,
            today = today,
            onDismiss = { addDialogOpen = false },
            onConfirm = { subjectId, newSubjectName, date, status ->
                haptics.confirm()
                if (subjectId != null) {
                    onAddExtraClass(subjectId, date, status)
                } else {
                    onAddExtraClassForNewSubject(newSubjectName, date, status)
                }
                addDialogOpen = false
            }
        )
    }
}

// ---------------------------------------------------------------------------
// Overall standing
// ---------------------------------------------------------------------------

@Composable
internal fun attendanceAdvice(insight: AttendanceInsight): String = when {
    insight.health == AttendanceHealth.NO_DATA -> stringResource(R.string.att2_no_data)
    insight.classesCanMissSafely > 0 -> pluralStringResource(
        R.plurals.att2_can_miss, insight.classesCanMissSafely, insight.classesCanMissSafely
    )
    insight.classesMustAttendToRecover == Int.MAX_VALUE -> stringResource(R.string.att2_target_unreachable)
    insight.classesMustAttendToRecover > 0 -> pluralStringResource(
        R.plurals.att2_recover, insight.classesMustAttendToRecover, insight.classesMustAttendToRecover
    )
    else -> stringResource(R.string.day_protect_target)
}

/** The number is authoritative. Only the paint follows the animation. */
@Composable
private fun RegisterReading(insight: AttendanceInsight, target: Int) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val hasData = insight.health != AttendanceHealth.NO_DATA
    val accent = when (insight.health) {
        AttendanceHealth.CRITICAL -> colors.error
        AttendanceHealth.WARNING, AttendanceHealth.ON_EDGE -> extendedColors.warning
        else -> colors.primary
    }
    val progress by animateFloatAsState(
        if (hasData) (insight.currentPercentage / 100.0).toFloat().coerceIn(0f, 1f) else 0f,
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.normalMillis),
        label = "registerProgress"
    )
    val dial: @Composable () -> Unit = {
        val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
        Box(Modifier.size(124.dp * scale), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(9.dp)) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                drawArc(colors.surfaceContainerHigh, 135f, 270f, false, style = stroke)
                if (progress > 0f) drawArc(accent, 135f, 270f * progress, false, style = stroke)
                val angle = Math.toRadians(135.0 + 270.0 * target.coerceIn(0, 100) / 100)
                val unit = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
                val radius = size.minDimension / 2
                val a = center + unit * (radius - 7.dp.toPx())
                val b = center + unit * (radius + 7.dp.toPx())
                drawLine(colors.background, a, b, 6.dp.toPx(), StrokeCap.Round)
                drawLine(colors.onSurface, a, b, 2.dp.toPx(), StrokeCap.Round)
            }
            Text(if (hasData) stringResource(R.string.home_attendance_percent, insight.currentPercentage) else "—",
                style = type.titleLarge.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, color = colors.onSurface)
        }
    }
    val reading: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(stringResource(R.string.attendance_target, target), color = colors.primary,
                style = type.labelLarge, fontWeight = FontWeight.SemiBold)
            if (hasData) Text(stringResource(R.string.attendance_classes_attended, insight.attended, insight.totalConducted),
                style = type.titleMedium, fontWeight = FontWeight.Bold)
            Text(attendanceAdvice(insight), color = colors.onSurfaceVariant, style = type.bodyMedium)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth / LocalDensity.current.fontScale < 278.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { dial(); reading() }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
                dial()
                Box(Modifier.weight(1f)) { reading() }
            }
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

@Composable
internal fun AttendanceSummary(insight: AttendanceInsight, compact: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val hasData = insight.health != AttendanceHealth.NO_DATA
    val accent = when (insight.health) {
        AttendanceHealth.CRITICAL -> scheme.error
        AttendanceHealth.WARNING, AttendanceHealth.ON_EDGE -> extendedColors.warning
        else -> scheme.primary
    }
    val label = stringResource(if (compact) R.string.attendance_page_title else R.string.attendance_overall_label)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        if (hasData) {
            val reading = stringResource(R.string.home_attendance_percent, insight.currentPercentage)
            val count = stringResource(R.string.attendance_classes_attended, insight.attended, insight.totalConducted)
            val target = stringResource(R.string.attendance_target, insight.targetPercentage)
            val metric: @Composable () -> Unit = {
                val style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displayMedium
                Text(reading, style = style.copy(fontFeatureSettings = "tnum"), color = accent, fontWeight = FontWeight.Bold)
            }
            val captions: @Composable () -> Unit = {
                Column {
                    Text(label, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Text(if (compact) target else count, style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                if (maxWidth / scale < 240.dp) {
                    Column { captions(); metric() }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { captions() }
                        metric()
                    }
                }
            }
            AttendanceScale(insight, accent)
        } else {
            Text(label, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        }
        Text(attendanceAdvice(insight),
            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
            color = scheme.onSurface)
    }
}

@Composable
private fun AttendanceScale(insight: AttendanceInsight, accent: Color) {
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val marker = MaterialTheme.colorScheme.onSurface
    val cutout = MaterialTheme.colorScheme.surface
    val goal = (insight.targetPercentage / 100f).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = (insight.currentPercentage / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = if (LocalReducedMotion.current) snap() else tween(C1Motion.normalMillis, easing = C1Motion.decelerateEasing),
        label = "attendanceScale"
    )
    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val stroke = 7.dp.toPx()
        val left = stroke / 2f
        val length = (size.width - stroke).coerceAtLeast(0f)
        val y = size.height / 2f
        val start = Offset(left, y)
        drawLine(track, start, Offset(left + length, y), stroke, StrokeCap.Round)
        if (progress > 0f) drawLine(accent, start, Offset(left + length * progress, y), stroke, StrokeCap.Round)
        val mark = left + length * goal
        val top = Offset(mark, 2.dp.toPx())
        val bottom = Offset(mark, size.height - 2.dp.toPx())
        drawLine(cutout, top, bottom, 5.dp.toPx(), StrokeCap.Round)
        drawLine(marker, top, bottom, 2.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun TargetControl(target: Int, onTargetChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        val controls: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepIconButton(
                    icon = Icons.Default.Remove,
                    description = stringResource(R.string.att2_target_decrease),
                    enabled = target > MIN_TARGET_PCT,
                    onClick = { onTargetChange((target - TARGET_STEP_PCT).coerceAtLeast(MIN_TARGET_PCT)) }
                )
                Text(
                    text = stringResource(R.string.att2_target_value, target),
                    modifier = Modifier.padding(horizontal = C1Spacing.sm),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                StepIconButton(
                    icon = Icons.Default.Add,
                    description = stringResource(R.string.att2_target_increase),
                    enabled = target < MAX_TARGET_PCT,
                    onClick = { onTargetChange((target + TARGET_STEP_PCT).coerceAtMost(MAX_TARGET_PCT)) }
                )
            }
        }
        val label: @Composable () -> Unit = {
            Text(stringResource(R.string.att2_target_label), style = MaterialTheme.typography.titleSmall)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f) < 284.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    label()
                    controls()
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { label() }
                    controls()
                }
            }
        }
    }
}

@Composable
private fun StepIconButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(C1Height.touch)
            .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(18.dp))
    }
}

// ---------------------------------------------------------------------------
// Today and catch-up
// ---------------------------------------------------------------------------

@Composable
private fun RegisterMeter(insight: AttendanceInsight, target: Int) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val accent = if (insight.health == AttendanceHealth.CRITICAL) colors.error else colors.primary
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        liveRegion = LiveRegionMode.Polite
    }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            val percentage = if (insight.health == AttendanceHealth.NO_DATA) "—"
                else stringResource(R.string.home_attendance_percent, insight.currentPercentage)
            Text(percentage, style = type.headlineMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold, color = accent)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.attendance_target, target), color = colors.onSurfaceVariant,
                    style = type.labelMedium)
                if (insight.totalConducted > 0) Text(stringResource(R.string.attendance_classes_attended,
                    insight.attended, insight.totalConducted), style = type.labelLarge)
            }
        }
        if (insight.totalConducted > 0) AttendanceScale(insight, accent)
    }
}

@Composable
private fun RegisterActions(
    classes: List<ClassOccurrence>,
    onMarkAllPresent: (List<ClassOccurrence>) -> Unit,
    onAddClass: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        if (classes.isEmpty()) {
            C1EmptyState(
                icon = Icons.Default.DateRange,
                title = stringResource(R.string.att2_today_none_title),
                message = stringResource(R.string.att2_today_none_message),
                actionLabel = stringResource(R.string.att2_add_class),
                onAction = onAddClass
            )
            return@Column
        }
        // The register composes individual occurrences lazily above these bulk actions.
        val unmarked = classes.filter { it.status == null }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = C1Spacing.md),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
        ) {
            if (unmarked.size >= 2) {
                C1Button(
                    text = stringResource(R.string.att2_mark_all_present, unmarked.size),
                    onClick = { onMarkAllPresent(unmarked) },
                    intent = C1ButtonIntent.TONAL,
                    fullWidth = true
                )
            }
            Text(stringResource(R.string.att2_undo_hint), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AttendanceCalendar(
    today: LocalDate,
    history: List<AttendanceLogItem>,
    subjects: List<SubjectWithInsight>
) {
    var epoch by rememberSaveable(today) { mutableStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(epoch)
    val month = java.time.YearMonth.from(selected)
    val logs = remember(epoch, history) { history.filter { it.dateEpochDay == epoch } }
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        Text(selected.format(DateTimeFormatter.ofPattern("d MMMM yyyy", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { epoch = month.minusMonths(1).atDay(1).toEpochDay() }) {
                Text(stringResource(R.string.cal_prev_month))
            }
            TextButton(onClick = { epoch = today.toEpochDay() }) { Text(stringResource(R.string.cal_today)) }
            TextButton(enabled = month < java.time.YearMonth.from(today),
                onClick = { epoch = month.plusMonths(1).atDay(1).toEpochDay() }) {
                Text(stringResource(R.string.cal_next_month))
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth < 336.dp || LocalDensity.current.fontScale > 1.3f) 4 else 7
            val rows = if (columns == 7) 6 else 8
            Box(Modifier.fillMaxWidth().height(64.dp * rows)) {
                CalendarMonthPage(month, today, columns, rows, selected.toString(), emptyMap()) {
                    if (it <= today) epoch = it.toEpochDay()
                }
            }
        }
        if (logs.isEmpty()) Text(stringResource(R.string.att_no_day_logs))
        logs.forEach { log ->
            val name = subjects.firstOrNull { it.summary.subjectId == log.subjectId }?.summary?.subjectName
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text(log.subjectName ?: name ?: log.subjectId, Modifier.weight(1f))
                Icon(statusIcon(log.status), null)
                Text(statusLabel(log.status))
            }
        }
    }
}

@Composable
private fun ClassCheckInRow(
    occurrence: ClassOccurrence,
    ongoing: Boolean,
    onSet: (AttendanceStatus?) -> Unit
) {
    val slot = occurrence.slot
    val timeRange = if (slot.startTime.isBlank() && slot.subjectId.startsWith("enrolled_")) stringResource(R.string.academic_no_verified_time)
        else if (slot.startTime.isBlank()) stringResource(R.string.att2_extra_class)
        else stringResource(R.string.att2_time_range, slot.startTime, slot.endTime)
    val meta = listOfNotNull(timeRange, slot.roomNumber.takeIf { it.isNotBlank() }).joinToString(" · ")
    val measurer = rememberTextMeasurer()
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val style = type.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val options = listOf(AttendanceStatus.PRESENT, AttendanceStatus.ABSENT, AttendanceStatus.CANCELLED)
    val labels = options.map { statusLabel(it) }
    val density = LocalDensity.current
    val largest = remember(labels, measurer, style, density) {
        val px = labels.maxOf { measurer.measure(it, style = style, softWrap = false).size.width }
        with(density) { px.toDp() } + C1Spacing.md
    }
    Column(Modifier.fillMaxWidth().padding(top = C1Spacing.xs, bottom = C1Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            Column(Modifier.weight(1f)) {
                Text(slot.subjectName, style = type.titleMedium, fontWeight = FontWeight.Bold)
                if (occurrence.status == null) Text(stringResource(R.string.att_unmarked), style = type.labelMedium)
                Text(meta, style = type.bodySmall.copy(fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
            }
            if (ongoing) C1StatusChip(text = stringResource(R.string.att2_now), tone = C1Tone.INFO)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().clip(C1Radius.control)
            .background(colors.surfaceContainer).selectableGroup().padding(C1Spacing.xs)) {
            val stack = largest > maxWidth / 3
            val symbol = stack || largest + 19.dp <= maxWidth / 3
            val option: @Composable (Int, Modifier) -> Unit = { i, mod ->
                val status = options[i]
                val selected = occurrence.status == status
                val (paint, ink) = statusColors(status, selected)
                val fill by animateColorAsState(paint, if (LocalReducedMotion.current) snap()
                    else tween(C1Motion.fastMillis), label = "registerMark")
                val description = stringResource(R.string.river_class_status,
                    slot.subjectName + " " + slot.startTime, labels[i])
                Row(mod.heightIn(min = C1Height.touch).clip(C1Radius.md).background(fill)
                    .selectable(selected, role = Role.Button) {
                        onSet(AttendanceCheckIn.toggled(occurrence.status, status))
                    }.semantics { contentDescription = description },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (symbol) Icon(statusIcon(status), null,
                        Modifier.padding(end = C1Spacing.xs).size(15.dp).toggleSquash(selected), tint = ink)
                    Text(labels[i], style = style, color = ink,
                        textDecoration = if (selected) androidx.compose.ui.text.style.TextDecoration.Underline else null)
                }
            }
            if (stack) Column { options.indices.forEach { option(it, Modifier.fillMaxWidth()) } }
            else Row(Modifier.fillMaxWidth()) { options.indices.forEach { option(it, Modifier.weight(1f)) } }
        }
    }
}

// ---------------------------------------------------------------------------
// Subjects and per-subject history
// ---------------------------------------------------------------------------

@Composable
private fun SubjectRow(subject: SubjectWithInsight, onClick: () -> Unit) {
    val summary = subject.summary
    val insight = subject.insight
    val healthy = insight.health == AttendanceHealth.SAFE ||
        insight.health == AttendanceHealth.ON_EDGE ||
        insight.health == AttendanceHealth.NO_DATA
    val accent = when (insight.health) {
        AttendanceHealth.CRITICAL -> MaterialTheme.colorScheme.error
        AttendanceHealth.ON_EDGE, AttendanceHealth.WARNING -> extendedColors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val helper = when {
        summary.totalClasses == 0 -> stringResource(R.string.att2_subject_no_data)
        insight.classesCanMissSafely > 0 -> pluralStringResource(
            R.plurals.att2_can_miss, insight.classesCanMissSafely, insight.classesCanMissSafely
        )
        insight.classesMustAttendToRecover == Int.MAX_VALUE ->
            stringResource(R.string.att2_target_unreachable)
        insight.classesMustAttendToRecover > 0 -> pluralStringResource(
            R.plurals.att2_subject_recover, insight.classesMustAttendToRecover, insight.classesMustAttendToRecover
        )
        else -> stringResource(R.string.att2_on_target)
    }
    val percentText = if (summary.totalClasses == 0) {
        "—"
    } else {
        stringResource(R.string.home_attendance_percent, insight.currentPercentage)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    summary.subjectCode,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    summary.subjectName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = percentText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
                Text(
                    text = stringResource(R.string.att2_attended_of, summary.attendedCount, summary.totalClasses),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (summary.totalClasses > 0) AttendanceScale(insight, accent)
        Text(
            text = helper,
            style = MaterialTheme.typography.bodySmall,
            color = if (healthy) MaterialTheme.colorScheme.onSurfaceVariant else extendedColors.warning,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubjectHistorySheet(
    subject: SubjectWithInsight,
    logs: List<AttendanceLogItem>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onAddClass: () -> Unit,
    onUpdateLog: (AttendanceLogItem, AttendanceStatus) -> Unit,
    onDeleteLog: (AttendanceLogItem) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val summary = subject.summary
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = C1Spacing.lg, vertical = C1Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
        ) {
            item(key = "head") {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    Text(
                        summary.subjectCode,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        summary.subjectName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.att2_attended_of, summary.attendedCount, summary.totalClasses),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(C1Spacing.sm))
                    C1Button(
                        text = stringResource(R.string.att2_add_class),
                        onClick = onAddClass,
                        intent = C1ButtonIntent.TONAL,
                        fullWidth = true
                    )
                    Spacer(Modifier.height(C1Spacing.sm))
                    Text(
                        stringResource(R.string.att2_history_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (logs.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.att2_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = C1Spacing.md)
                    )
                }
            } else {
                items(logs, key = { it.id }) { log ->
                    HistoryLogRow(log = log, today = today, onUpdate = onUpdateLog, onDelete = onDeleteLog)
                }
            }
            item(key = "end") { Spacer(Modifier.height(C1Spacing.xl).navigationBarsPadding()) }
        }
    }
}

@Composable
private fun HistoryLogRow(
    log: AttendanceLogItem,
    today: LocalDate,
    onUpdate: (AttendanceLogItem, AttendanceStatus) -> Unit,
    onDelete: (AttendanceLogItem) -> Unit
) {
    val date = remember(log.dateIso) { runCatching { LocalDate.parse(log.dateIso) }.getOrNull() }
    val timeLabel = slotTimeLabel(log.slotId) ?: stringResource(R.string.att2_extra_class)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = C1Height.listRow),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = date?.let { dayLabel(it, today) } ?: log.dateIso,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (date != today) {
            Icon(statusIcon(log.status), null)
            Text(statusLabel(log.status))
        } else AttendanceStatus.values().forEach { status ->
            val selected = log.status == status
            val (container, content) = statusColors(status, selected)
            Box(
                modifier = Modifier
                    .size(C1Height.touch)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(container)
                    .selectable(
                        selected = selected,
                        onClick = { if (selected) onDelete(log) else onUpdate(log, status) },
                        role = Role.RadioButton
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = statusIcon(status),
                    contentDescription = statusLabel(status),
                    tint = content,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun AddClassDialog(
    subjects: List<SubjectAttendanceSummary>,
    fixedSubjectId: String?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (subjectId: String?, newSubjectName: String, date: LocalDate, status: AttendanceStatus) -> Unit
) {
    var subjectId by rememberSaveable { mutableStateOf(fixedSubjectId ?: subjects.firstOrNull()?.subjectId) }
    var newSubjectName by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(subjects.isEmpty()) }
    var present by rememberSaveable { mutableStateOf(true) }
    val subjectName = subjects.firstOrNull { it.subjectId == subjectId }?.subjectName.orEmpty()

    C1Dialog(
        title = stringResource(R.string.att2_add_title),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.att2_add_confirm),
        onConfirm = {
            if (subjectId != null || newSubjectName.isNotBlank()) {
                onConfirm(
                    subjectId,
                    newSubjectName,
                    today,
                    if (present) AttendanceStatus.PRESENT else AttendanceStatus.ABSENT
                )
            }
        },
        dismissLabel = stringResource(R.string.action_cancel),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                DialogLabel(stringResource(R.string.att2_add_subject))
                if (fixedSubjectId != null) {
                    Text(subjectName, style = MaterialTheme.typography.titleSmall)
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        item {
                            C1FilterChip(
                                label = stringResource(R.string.att_new_subject),
                                selected = creating,
                                onClick = { creating = true; subjectId = null }
                            )
                        }
                        items(subjects, key = { it.subjectId }) { subject ->
                            C1FilterChip(
                                label = subject.subjectName,
                                selected = subject.subjectId == subjectId,
                                onClick = { creating = false; subjectId = subject.subjectId }
                            )
                        }
                    }
                    if (creating) C1TextField(
                        value = newSubjectName,
                        onValueChange = { newSubjectName = it },
                        label = stringResource(R.string.att2_add_subject)
                    )
                }
                Text(shortDate(today))
                DialogLabel(stringResource(R.string.att2_add_status))
                Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    C1FilterChip(
                        label = statusLabel(AttendanceStatus.PRESENT),
                        selected = present,
                        onClick = { present = true }
                    )
                    C1FilterChip(
                        label = statusLabel(AttendanceStatus.ABSENT),
                        selected = !present,
                        onClick = { present = false }
                    )
                }
                Text(
                    stringResource(R.string.att2_add_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun DialogLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold
    )
}

// ---------------------------------------------------------------------------
// Insights and planner (quiet, collapsed by default)
// ---------------------------------------------------------------------------

@Composable
private fun InsightsCard(
    open: Boolean,
    onToggle: () -> Unit,
    today: LocalDate,
    logs: List<AttendanceLogItem>,
    insight: AttendanceInsight,
    target: Int
) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.att2_insights_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    stringResource(R.string.att2_insights_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onToggle, modifier = Modifier.heightIn(min = C1Height.touch)) {
                Text(stringResource(if (open) R.string.att2_hide else R.string.att2_show), maxLines = 1)
            }
        }
        if (open) {
            Spacer(Modifier.height(C1Spacing.md))
            RhythmGrid(today = today, logs = logs)
            HorizontalDivider(
                modifier = Modifier.padding(vertical = C1Spacing.lg),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            WhatIfPlanner(insight = insight, target = target)
        }
    }
}

@Composable
private fun RhythmGrid(today: LocalDate, logs: List<AttendanceLogItem>) {
    val byDate = remember(logs) { logs.groupBy { it.dateIso } }
    val firstMonday = remember(today) { today.with(DayOfWeek.MONDAY).minusWeeks(3) }
    val weekdayNames = remember {
        DayOfWeek.values().map { it.getDisplayName(TextStyle.NARROW, Locale.getDefault()) }
    }
    Text(
        stringResource(R.string.att2_rhythm_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(C1Spacing.sm))
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        weekdayNames.forEach {
            Text(
                it,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(Modifier.height(4.dp))
    for (week in 0 until 4) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (day in 0 until 7) {
                val date = firstMonday.plusDays((week * 7 + day).toLong())
                val entries = byDate[date.toString()].orEmpty()
                val future = date.isAfter(today)
                val hasPresent = entries.any { it.status == AttendanceStatus.PRESENT }
                val hasAbsent = entries.any { it.status == AttendanceStatus.ABSENT }
                val (container, content) = when {
                    future -> Color.Transparent to MaterialTheme.colorScheme.onSurfaceVariant
                    hasAbsent -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                    hasPresent -> extendedColors.successContainer to extendedColors.onSuccessContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(C1Radius.tile)
                        .background(container),
                    contentAlignment = Alignment.Center
                ) {
                    if (entries.isNotEmpty()) {
                        Text(
                            date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = content
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
    Spacer(Modifier.height(C1Spacing.xs))
    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        LegendDot(extendedColors.successContainer, stringResource(R.string.mark_present))
        LegendDot(MaterialTheme.colorScheme.errorContainer, stringResource(R.string.mark_absent))
        LegendDot(MaterialTheme.colorScheme.surfaceVariant, stringResource(R.string.att2_legend_none))
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WhatIfPlanner(insight: AttendanceInsight, target: Int) {
    var futureMissed by rememberSaveable { mutableIntStateOf(1) }
    var futureAttended by rememberSaveable { mutableIntStateOf(0) }
    val projection = remember(insight, futureMissed, futureAttended, target) {
        AttendanceCalculator.calculate(
            attended = insight.attended + futureAttended,
            totalConducted = insight.totalConducted + futureMissed + futureAttended,
            cancelled = insight.cancelled,
            targetPercentage = target
        )
    }
    Text(
        stringResource(R.string.att2_planner_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(C1Spacing.sm))
    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        PlannerStepper(
            label = stringResource(R.string.att2_planner_missed),
            value = futureMissed,
            onChange = { futureMissed = it.coerceIn(0, 30) },
            modifier = Modifier.weight(1f)
        )
        PlannerStepper(
            label = stringResource(R.string.att2_planner_attended),
            value = futureAttended,
            onChange = { futureAttended = it.coerceIn(0, 30) },
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(Modifier.height(C1Spacing.md))
    val above = projection.currentPercentage >= target
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.att2_planner_result),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (projection.totalConducted == 0) {
                    stringResource(R.string.att2_planner_none)
                } else {
                    stringResource(R.string.att2_attended_of, projection.attended, projection.totalConducted)
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                String.format(Locale.getDefault(), "%.1f%%", projection.currentPercentage),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = if (above) extendedColors.success else extendedColors.warning
            )
            Text(
                stringResource(if (above) R.string.att2_planner_above else R.string.att2_planner_below),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlannerStepper(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberC1Haptics()
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer, C1Radius.control)
            .padding(C1Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 2,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { haptics.tick(); onChange(value - 1) },
                modifier = Modifier.size(C1Height.touch)
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = stringResource(R.string.att2_decrease, label),
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                value.toString(),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            IconButton(
                onClick = { haptics.tick(); onChange(value + 1) },
                modifier = Modifier.size(C1Height.touch)
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.att2_increase, label),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Small helpers
// ---------------------------------------------------------------------------

@Composable
private fun statusColors(status: AttendanceStatus, selected: Boolean): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    if (!selected) return scheme.surfaceContainer to scheme.onSurfaceVariant
    return when (status) {
        AttendanceStatus.PRESENT -> scheme.primary to scheme.onPrimary
        AttendanceStatus.ABSENT -> scheme.error to scheme.onError
        AttendanceStatus.CANCELLED -> scheme.inverseSurface to scheme.inverseOnSurface
    }
}

@Composable
private fun statusLabel(status: AttendanceStatus): String = stringResource(
    when (status) {
        AttendanceStatus.PRESENT -> R.string.mark_present
        AttendanceStatus.ABSENT -> R.string.mark_absent
        AttendanceStatus.CANCELLED -> R.string.mark_cancelled
    }
)

private fun statusIcon(status: AttendanceStatus): ImageVector = when (status) {
    AttendanceStatus.PRESENT -> Icons.Default.Check
    AttendanceStatus.ABSENT -> Icons.Default.Close
    AttendanceStatus.CANCELLED -> Icons.Default.Remove
}

private fun isOngoing(occurrence: ClassOccurrence, now: LocalDateTime): Boolean {
    if (occurrence.date != now.toLocalDate() || occurrence.hasEnded) return false
    val start = runCatching { LocalTime.parse(occurrence.slot.startTime.trim()) }.getOrNull() ?: return false
    return !now.toLocalTime().isBefore(start)
}

/** "t0900" -> "09:00"; null for extra and legacy logs that carry no class time. */
private fun slotTimeLabel(slotId: String): String? {
    val match = Regex("^t(\\d{2})(\\d{2})").find(slotId) ?: return null
    return match.groupValues[1] + ":" + match.groupValues[2]
}

@Composable
private fun shortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("EEE, d MMM", androidx.compose.ui.platform.LocalConfiguration.current.locales[0]))

@Composable
private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> stringResource(R.string.att2_today_title)
    today.minusDays(1) -> stringResource(R.string.att2_yesterday)
    else -> shortDate(date)
}
