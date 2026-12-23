package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.navigation.MoreSubScreen
import `in`.campusone.app.ui.theme.c1ScreenBackground
import androidx.compose.foundation.background
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import `in`.campusone.app.ui.theme.C1WindowSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.domain.model.NoticeItem
import `in`.campusone.app.domain.usecase.AttendanceHealth
import `in`.campusone.app.domain.usecase.AttendanceInsight
import `in`.campusone.app.domain.usecase.NextClassResult
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1FreshnessNote
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.HubGroupCard
import `in`.campusone.app.ui.components.HubRowItem
import `in`.campusone.app.ui.theme.homeSurfaceColors
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.motion.sessionEntrance
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.text.SimpleDateFormat
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import `in`.campusone.app.domain.usecase.AgendaKind
import `in`.campusone.app.domain.usecase.HomePlan
import `in`.campusone.app.domain.usecase.AgendaEntry
import java.util.Date
import java.time.LocalDate

@Composable
fun HomeScreen(
    uiState: CoreUiState,
    assignments: List<AssignmentEntity> = emptyList(),
    exams: List<ExamEntity> = emptyList(),
    onOpenAssignment: (String) -> Unit,
    dataRefreshError: Boolean = false,
    onOpenProfile: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenNotice: (String) -> Unit,
    onOpenMore: (MoreSubScreen) -> Unit,
    onRetryRefresh: () -> Unit,
    campusEvents: List<CampusEventEntity> = emptyList(),
    onOpenNotifications: () -> Unit = onOpenNotices,
    unreadNotifications: Int = 0,
    lastSyncedAtMillis: Long = 0L
) {
    val ws = windowSize
    val owner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = ZonedDateTime.now()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    val plan = remember(uiState.profile, uiState.allTimetableSlots, assignments, exams, now) {
        HomePlan.build(uiState.profile, uiState.allTimetableSlots, assignments, exams, now)
    }
    val upcoming = remember(campusEvents, now) {
        val cutoff = now.toInstant().toEpochMilli()
        campusEvents.filter { it.isApproved && it.eventEpochMillis >= cutoff }
            .sortedBy { it.eventEpochMillis }.take(2)
    }
    var expanded by rememberSaveable(uiState.profile.uid, uiState.profile.sectionKey, now.toLocalDate()) {
        mutableStateOf(false)
    }
    Column(
        modifier = Modifier.fillMaxSize().c1ScreenBackground(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FlagshipAppHeader(
            campusName = uiState.profile.collegeName,
            userName = uiState.profile.name,
            avatarUrl = uiState.avatarUrl,
            onNotifications = onOpenNotifications,
            onProfile = onOpenProfile,
            unreadCount = unreadNotifications
        )
        val margin = C1Spacing.pagePadding(ws)
        BoxWithConstraints(Modifier.weight(1f).widthIn(max = 1120.dp).fillMaxWidth()) {
            val wide = ws != C1WindowSize.COMPACT && maxWidth - margin * 2 >= 624.dp &&
                LocalDensity.current.fontScale <= 1.3f
            val hero: @Composable () -> Unit = {
                NextClassHero(
                    uiState = uiState.copy(nextClass = plan.next, todaySchedule = plan.today),
                    onOpenTimetable = onOpenTimetable,
                    modifier = Modifier,
                    minuteOfDay = now.hour * 60f + now.minute
                )
            }
            val study: @Composable () -> Unit = {
                StudyTools(uiState.overallInsight, onOpenAttendance, onOpenMore)
            }
            val notices: @Composable () -> Unit = {
                AnnouncementsSection(uiState, dataRefreshError, onOpenNotice, onOpenNotices, onRetryRefresh)
            }
            val agenda: @Composable () -> Unit = {
                SmartAgendaSection(
                    plan.agenda, now.toLocalDate(), expanded, { expanded = !expanded },
                    onOpenTimetable, onOpenAssignment, { onOpenMore(MoreSubScreen.EXAMS_SYLLABUS) }
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = margin, end = margin, top = C1Spacing.sm, bottom = C1Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                item(key = "header") {
                    Box(Modifier.sessionEntrance("home.header", 0)) {
                        HomeHeader(uiState, now.toLocalDate(), lastSyncedAtMillis)
                    }
                }
                item(key = "today_glance") {
                    HomeTodayGlance(
                        nextClass = plan.next,
                        insight = uiState.overallInsight,
                        unreadNotices = uiState.unreadNoticeCount,
                        onOpenTimetable = onOpenTimetable,
                        onOpenAttendance = onOpenAttendance,
                        onOpenNotices = onOpenNotices
                    )
                }
                if (wide) {
                    item(key = "overview") { HomeColumns(hero, study) }
                    item(key = "updates") { HomeColumns(agenda, notices) }
                } else {
                    item(key = "hero") { hero() }
                    item(key = "study") { study() }
                    if (plan.agenda.isNotEmpty()) {
                        item(key = "agenda") { agenda() }
                    }
                    item(key = "notices") { notices() }
                }
                val campus: @Composable () -> Unit = { CampusLinks(onOpenMore) }
                if (upcoming.isNotEmpty()) {
                    val events: @Composable () -> Unit = {
                        CampusBuzzSection(upcoming) { onOpenMore(MoreSubScreen.EVENTS_CLUBS) }
                    }
                    if (wide) item(key = "campus") { HomeColumns(events, campus) }
                    else {
                        item(key = "events") { events() }
                        item(key = "links") { campus() }
                    }
                } else {
                    item(key = "links") { campus() }
                }
            }
        }
    }
}

@Composable
private fun HomeColumns(left: @Composable () -> Unit, right: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
        Box(Modifier.weight(1f)) { left() }
        Box(Modifier.weight(1f)) { right() }
    }
}

@Composable
private fun HomeHeader(
    uiState: CoreUiState,
    today: LocalDate,
    lastSyncedAtMillis: Long
) {
    val firstName = uiState.profile.name.trim().substringBefore(" ")
        .ifBlank { stringResource(R.string.home_student) }
    val context = listOfNotNull(
        uiState.profile.courseName.takeIf { it.isNotBlank() },
        uiState.profile.semester.takeIf { it > 0 }?.let { stringResource(R.string.cal_semester, it) },
        uiState.profile.section.takeIf { it.isNotBlank() }?.let {
            stringResource(R.string.home_profile_section, it)
        }
    ).joinToString(" · ")

    val date = today.format(DateTimeFormatter.ofPattern("EEE, d MMM", LocalConfiguration.current.locales[0]))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            Text(
                text = stringResource(R.string.home_greeting, firstName),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (LocalDensity.current.fontScale <= 1.05f) {
                Text(date, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val subtitle = if (LocalDensity.current.fontScale > 1.05f) {
            listOf(date, context).filter(String::isNotBlank).joinToString(" · ")
        } else context
        if (subtitle.isNotBlank()) Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        C1FreshnessNote(updatedAtMillis = lastSyncedAtMillis)
    }
}

/**
 * Compact "Today" glance strip: next class, attendance standing and unread notices.
 * Each cell jumps to its full screen.
 */
@Composable
private fun HomeTodayGlance(
    nextClass: NextClassResult?,
    insight: AttendanceInsight,
    unreadNotices: Int,
    onOpenTimetable: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenNotices: () -> Unit
) {
    val palette = homeSurfaceColors()
    val nextValue = when {
        nextClass == null -> stringResource(R.string.home_today_no_class)
        nextClass.isOngoing -> "${nextClass.slot.subjectName} · ${stringResource(R.string.home_slot_live)}"
        else -> stringResource(R.string.home_today_class_value, nextClass.slot.subjectName, nextClass.slot.startTime)
    }
    val attendanceValue = when (insight.health) {
        AttendanceHealth.NO_DATA -> stringResource(R.string.home_today_no_data)
        AttendanceHealth.SAFE -> stringResource(
            R.string.home_today_attendance_value,
            insight.currentPercentage.roundToInt(),
            stringResource(R.string.attendance_safe)
        )
        AttendanceHealth.ON_EDGE -> stringResource(
            R.string.home_today_attendance_value,
            insight.currentPercentage.roundToInt(),
            stringResource(R.string.attendance_on_edge)
        )
        AttendanceHealth.WARNING, AttendanceHealth.CRITICAL -> stringResource(
            R.string.home_today_attendance_value,
            insight.currentPercentage.roundToInt(),
            stringResource(R.string.attendance_recover)
        )
    }
    val noticesValue = if (unreadNotices > 0) {
        stringResource(R.string.home_today_unread_count, unreadNotices)
    } else {
        stringResource(R.string.home_today_all_read)
    }
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        C1SectionHeader(title = stringResource(R.string.home_today_title))
        C1SurfaceCard(
            contentPadding = PaddingValues(0.dp),
            containerColor = palette.surface,
            borderColor = palette.border
        ) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                HomeGlanceCell(
                    label = stringResource(R.string.home_today_next_class),
                    value = nextValue,
                    onClick = onOpenTimetable,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(
                    modifier = Modifier.fillMaxHeight().padding(vertical = C1Spacing.sm),
                    color = extendedColors.hairline
                )
                HomeGlanceCell(
                    label = stringResource(R.string.home_today_attendance),
                    value = attendanceValue,
                    onClick = onOpenAttendance,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(
                    modifier = Modifier.fillMaxHeight().padding(vertical = C1Spacing.sm),
                    color = extendedColors.hairline
                )
                HomeGlanceCell(
                    label = stringResource(R.string.home_today_notices),
                    value = noticesValue,
                    onClick = onOpenNotices,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HomeGlanceCell(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = 64.dp)
            .padding(horizontal = C1Spacing.sm, vertical = C1Spacing.md),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SmartAgendaSection(
    entries: List<AgendaEntry>,
    today: LocalDate,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenAssignment: (String) -> Unit,
    onOpenExams: () -> Unit
) {
    val visible = if (expanded) entries else entries.take(2)
    val palette = homeSurfaceColors()
    val timetablePalette = homeSurfaceColors(active = true)
    val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMM", LocalConfiguration.current.locales[0])
    Column {
        C1SectionHeader(
            title = stringResource(R.string.home_smart_agenda),
            actionLabel = when {
                entries.size <= 2 -> stringResource(R.string.timetable_title)
                expanded -> stringResource(R.string.home_agenda_less)
                else -> stringResource(R.string.home_agenda_all, entries.size)
            },
            onAction = if (entries.size > 2) onToggle else onOpenTimetable
        )
        C1SurfaceCard(contentPadding = PaddingValues(0.dp), containerColor = palette.surface,
            borderColor = palette.border) {
            if (entries.isEmpty()) {
                Text(stringResource(R.string.home_agenda_clear),
                    modifier = Modifier.padding(C1Spacing.lg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            visible.forEachIndexed { index, entry ->
                val date = when {
                    entry.isOverdue -> stringResource(R.string.home_agenda_overdue, entry.date.format(dateFormat))
                    entry.date == today -> stringResource(R.string.due_today)
                    entry.date == today.plusDays(1) -> stringResource(R.string.due_tomorrow)
                    else -> entry.date.format(dateFormat)
                }
                val (icon, kind) = when (entry.kind) {
                    AgendaKind.CLASS -> Icons.Default.Schedule to stringResource(R.string.home_agenda_class)
                    AgendaKind.ASSIGNMENT -> Icons.AutoMirrored.Filled.Assignment to stringResource(R.string.home_agenda_assignment)
                    AgendaKind.EXAM -> Icons.Default.CalendarMonth to stringResource(R.string.home_agenda_exam)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        when (entry.kind) {
                            AgendaKind.CLASS -> onOpenTimetable()
                            AgendaKind.ASSIGNMENT -> onOpenAssignment(entry.id)
                            AgendaKind.EXAM -> onOpenExams()
                        }
                    }.heightIn(min = 64.dp).padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    val accent = when (entry.kind) {
                        AgendaKind.CLASS -> if (entry.isLive) timetablePalette else palette
                        AgendaKind.ASSIGNMENT, AgendaKind.EXAM -> palette
                    }
                    Box(Modifier.size(32.dp).clip(C1Radius.md).background(accent.well),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accent.ink, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Text("$kind · $date", style = MaterialTheme.typography.labelSmall,
                            color = if (entry.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (entry.detail.isNotBlank()) Text(entry.detail, style = MaterialTheme.typography.bodySmall,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (entry.isLive) Text(stringResource(R.string.home_slot_live),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (index != visible.lastIndex) HomeDivider()
            }
        }
    }
}

@Composable
private fun HomeDivider() {
    HorizontalDivider(Modifier.padding(horizontal = C1Spacing.lg), color = extendedColors.hairline)
}

@Composable
private fun CampusBuzzSection(
    upcoming: List<CampusEventEntity>,
    onOpenEvents: () -> Unit
) {
    val palette = homeSurfaceColors()
    val locale = LocalConfiguration.current.locales[0]
    Column {
        C1SectionHeader(
            title = stringResource(R.string.home_upcoming_events),
            actionLabel = stringResource(R.string.home_view_all),
            onAction = onOpenEvents
        )
        C1SurfaceCard(containerColor = palette.surface, borderColor = palette.border,
            contentPadding = PaddingValues(0.dp)) {
            upcoming.forEachIndexed { index, event ->
                if (index > 0) HomeDivider()
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpenEvents)
                        .heightIn(min = 64.dp).padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    val date = Date(event.eventEpochMillis)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(SimpleDateFormat("d", locale).format(date),
                            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text(SimpleDateFormat("MMM", locale).format(date),
                            style = MaterialTheme.typography.labelMedium, color = palette.ink)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Text(event.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOf(event.clubName, event.eventDateFormatted, event.venue)
                            .filter(String::isNotBlank).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = palette.ink,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyTools(
    insight: AttendanceInsight,
    onAttendance: () -> Unit,
    onOpenMore: (MoreSubScreen) -> Unit
) {
    val palette = homeSurfaceColors()
    val scheme = MaterialTheme.colorScheme
    val hasData = insight.health != AttendanceHealth.NO_DATA
    val progressColor = when (insight.health) {
        AttendanceHealth.CRITICAL -> scheme.error
        AttendanceHealth.WARNING, AttendanceHealth.ON_EDGE -> extendedColors.warning
        else -> scheme.primary
    }
    C1SurfaceCard(containerColor = palette.surface, borderColor = palette.border,
        contentPadding = PaddingValues(0.dp)) {
        Column(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onAttendance)
                .heightIn(min = 48.dp).padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text(stringResource(R.string.attendance_page_title), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (hasData) {
                    Text(stringResource(R.string.home_attendance_percent, insight.currentPercentage),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = palette.ink, modifier = Modifier.size(20.dp))
            }
            if (hasData) {
                val fraction = (insight.currentPercentage / 100.0).toFloat().coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(C1Spacing.xs).clip(C1Radius.pill).background(scheme.surfaceVariant)) {
                    Spacer(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(progressColor))
                }
            }
            val advice = attendanceAdvice(insight)
            val summary = if (hasData) {
                stringResource(R.string.attendance_target, insight.targetPercentage) + " · " + advice
            } else advice
            Text(summary, style = MaterialTheme.typography.bodySmall, color = palette.ink)
        }
        HomeDivider()
        StudyShortcuts(onOpenMore)
    }
}

private data class HomeQuickAction(
    val icon: ImageVector,
    val labelRes: Int,
    val screen: MoreSubScreen
)

private val studyActions = listOf(
    HomeQuickAction(Icons.AutoMirrored.Filled.Assignment, R.string.qa_assignments, MoreSubScreen.ASSIGNMENTS),
    HomeQuickAction(Icons.AutoMirrored.Filled.EventNote, R.string.qa_exams, MoreSubScreen.EXAMS_SYLLABUS),
    HomeQuickAction(Icons.Filled.MenuBook, R.string.qa_notes, MoreSubScreen.NOTES_PYQ)
)

@Composable
private fun StudyShortcuts(onOpenMore: (MoreSubScreen) -> Unit) {
    val labels = studyActions.map { stringResource(it.labelRes) }
    val style = MaterialTheme.typography.labelLarge
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellWidth = with(LocalDensity.current) { ((maxWidth - 2.dp) / studyActions.size).roundToPx() }
        val inset = with(LocalDensity.current) { C1Spacing.sm.roundToPx() }
        val fits = labels.all { measurer.measure(it, style = style, softWrap = false).size.width + inset <= cellWidth }
        if (fits) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                studyActions.forEachIndexed { index, action ->
                    if (index > 0) VerticalDivider(Modifier.height(32.dp), color = extendedColors.hairline)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) { onOpenMore(action.screen) }
                            .heightIn(min = 64.dp).padding(vertical = C1Spacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs, Alignment.CenterVertically)
                    ) {
                        Icon(action.icon, null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                        Text(labels[index], style = style, textAlign = TextAlign.Center)
                    }
                }
            }
        } else {
            Column {
                studyActions.forEachIndexed { index, action ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenMore(action.screen) }
                        .heightIn(min = 48.dp).padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                        Icon(action.icon, null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                        Text(labels[index], style = style, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CampusLinks(onOpenMore: (MoreSubScreen) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        C1SectionHeader(title = stringResource(R.string.cmd_group_campus))
        HubGroupCard(rows = listOf(
            HubRowItem(title = stringResource(R.string.qa_lost_found), icon = Icons.Default.Search,
                onClick = { onOpenMore(MoreSubScreen.LOST_FOUND) }),
            HubRowItem(title = stringResource(R.string.qa_directory), icon = Icons.Default.ContactPhone,
                onClick = { onOpenMore(MoreSubScreen.DIRECTORY) })
        ))
    }
}

@Composable
private fun AnnouncementsSection(
    uiState: CoreUiState,
    dataRefreshError: Boolean,
    onOpenNotice: (String) -> Unit,
    onOpenNotices: () -> Unit,
    onRetryRefresh: () -> Unit
) {
    val hairline = extendedColors.hairline
    val palette = homeSurfaceColors()
    val visibleNotices = remember(uiState.notices) {
        uiState.notices
            .sortedWith(
                compareByDescending<NoticeItem> { it.isPinned }
                    .thenByDescending { it.createdAtMillis }
            )
            .take(3)
    }

    Column {
        C1SectionHeader(
            title = stringResource(R.string.nav_notices),
            actionLabel = stringResource(R.string.home_view_all),
            onAction = onOpenNotices
        )
        when {
            uiState.isLoading && visibleNotices.isEmpty() -> C1SurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
                containerColor = palette.surface,
                borderColor = palette.border
            ) {
                C1SkeletonRows(
                    modifier = Modifier.padding(C1Spacing.lg),
                    rows = 3
                )
            }

            dataRefreshError && visibleNotices.isEmpty() -> C1SurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
                containerColor = palette.surface,
                borderColor = palette.border
            ) {
                C1ErrorState(
                    title = stringResource(R.string.home_announcements_error),
                    message = stringResource(R.string.home_announcements_error_hint),
                    retryLabel = stringResource(R.string.home_retry),
                    onRetry = onRetryRefresh
                )
            }

            visibleNotices.isEmpty() -> C1SurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
                containerColor = palette.surface,
                borderColor = palette.border
            ) {
                C1EmptyState(
                    icon = Icons.Default.Campaign,
                    title = stringResource(R.string.empty_notices),
                    message = stringResource(R.string.empty_notices_hint)
                )
            }

            else -> Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                if (dataRefreshError) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        C1Banner(
                            text = stringResource(R.string.home_showing_saved),
                            tone = C1Tone.WARNING,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRetryRefresh) {
                            Text(
                                text = stringResource(R.string.home_retry),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                C1SurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = palette.surface,
                    borderColor = palette.border,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Column {
                        visibleNotices.forEachIndexed { index, notice ->
                            NoticePreview(notice = notice, onOpenNotice = onOpenNotice)
                            if (index != visibleNotices.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = C1Spacing.lg),
                                    color = hairline
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticePreview(
    notice: NoticeItem,
    onOpenNotice: (String) -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val date = remember(locale, notice.createdAtMillis) {
        SimpleDateFormat("d MMM", locale).format(Date(notice.createdAtMillis))
    }
    Column(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpenNotice(notice.id) }
            .heightIn(min = 48.dp).padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            NoticeLabels(notice, Modifier.weight(1f))
            Text(date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(notice.title, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (notice.authorName.isNotBlank()) Text(notice.authorName, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SmartCalculatorBanner(insight: AttendanceInsight) {
    Text(attendanceAdvice(insight), style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
}
