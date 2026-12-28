package `in`.campusone.app.ui.screens

import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.model.ClassStatus
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.animation.animateContentSize
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import `in`.campusone.app.domain.usecase.AttendanceInsight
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
import java.time.ZoneId

internal val HOME_CAMPUS_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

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
    lastSyncedAtMillis: Long = 0L,
    onStartClassStatusSync: () -> Unit = {},
    onStopClassStatusSync: () -> Unit = {}
) {
    // The next-class card shows the same status as the timetable, so it needs the
    // same foreground refresh; otherwise a cancellation only appears after the
    // student opens the timetable tab.
    DisposableEffect(Unit) {
        onStartClassStatusSync()
        onDispose { onStopClassStatusSync() }
    }

    val ws = windowSize
    val owner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(ZonedDateTime.now(HOME_CAMPUS_ZONE)) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = ZonedDateTime.now(HOME_CAMPUS_ZONE)
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    val plan = remember(
        uiState.profile,
        uiState.allTimetableSlots,
        uiState.todayClassStatuses,
        assignments,
        exams,
        now
    ) {
        HomePlan.build(
            uiState.profile,
            uiState.allTimetableSlots,
            assignments,
            exams,
            now,
            uiState.todayClassStatuses
        )
    }
    val periods = remember(plan.today) { plan.today.associate { it.slot.id to it.slot } }
    val agendaEntries = remember(plan.agenda, uiState.todayClassStatuses) {
        plan.agenda.filterNot { it.kind == AgendaKind.CLASS &&
            uiState.todayClassStatuses[it.id]?.kind == ClassStatusKind.CANCELLED }
    }
    val upcoming = remember(campusEvents, now) {
        val cutoff = now.toInstant().toEpochMilli()
        campusEvents.filter { it.isApproved && !it.isFlagged && it.eventEpochMillis >= cutoff }
            .sortedBy { it.eventEpochMillis }.take(2)
    }
    val priorityNotice = remember(uiState.notices) {
        uiState.notices
            .filter { !it.isHidden && (it.priority.equals("URGENT", true) || it.priority.equals("HIGH", true)) }
            .maxWithOrNull(
                compareBy<NoticeItem> { if (it.priority.equals("URGENT", true)) 2 else 1 }
                    .thenBy { if (it.isRead) 0 else 1 }
                    .thenBy { it.createdAtMillis }
            )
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
            val wide = showHomeColumns(ws, (maxWidth - margin * 2).value, LocalDensity.current.fontScale)
            val hero: @Composable () -> Unit = {
                NextClassHero(
                    uiState = uiState.copy(nextClass = plan.next, todaySchedule = plan.today),
                    onOpenTimetable = onOpenTimetable,
                    modifier = Modifier,
                    minuteOfDay = now.hour * 60f + now.minute,
                    cancelledNext = plan.cancelledNext
                )
            }
            val study: @Composable () -> Unit = {
                StudyTools(uiState.overallInsight, onOpenAttendance, onOpenMore)
            }
            val notices: @Composable () -> Unit = {
                AnnouncementsSection(
                    uiState, dataRefreshError, onOpenNotice, onOpenNotices, onRetryRefresh,
                    featuredNoticeId = priorityNotice?.id
                )
            }
            val agenda: @Composable () -> Unit = {
                SmartAgendaSection(
                    agendaEntries, periods, uiState.todayClassStatuses, now.toLocalDate(), expanded, { expanded = !expanded },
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
                val hasNotices = priorityNotice == null || dataRefreshError ||
                    uiState.notices.any { !it.isHidden && it.id != priorityNotice.id }
                if (wide) {
                    item(key = "overview") {
                        HomeColumns(left = {
                            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                                hero()
                                if (priorityNotice != null) PriorityNoticeRow(priorityNotice, onOpenNotice)
                            }
                        }, right = study)
                    }
                    when {
                        hasNotices && agendaEntries.isNotEmpty() -> item(key = "updates") { HomeColumns(agenda, notices) }
                        hasNotices -> item(key = "notices") { notices() }
                        agendaEntries.isNotEmpty() -> item(key = "agenda") { agenda() }
                    }
                } else {
                    item(key = "hero") { hero() }
                    if (priorityNotice != null) item(key = "priority_notice") { PriorityNoticeRow(priorityNotice, onOpenNotice) }
                    item(key = "study") { study() }
                    if (agendaEntries.isNotEmpty()) item(key = "agenda") { agenda() }
                    if (hasNotices) item(key = "notices") { notices() }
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
@OptIn(ExperimentalLayoutApi::class)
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
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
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
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            C1FreshnessNote(updatedAtMillis = lastSyncedAtMillis)
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun PriorityNoticeRow(notice: NoticeItem, onOpenNotice: (String) -> Unit) {
    val urgent = notice.priority.equals("URGENT", true)
    val accent = if (urgent) MaterialTheme.colorScheme.onErrorContainer else extendedColors.onWarningContainer
    Row(
        modifier = Modifier.fillMaxWidth().clip(C1Radius.control)
            .background(if (urgent) MaterialTheme.colorScheme.errorContainer else extendedColors.warningContainer)
            .clickable(role = Role.Button) { onOpenNotice(notice.id) }
            .heightIn(min = 72.dp)
            .padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Icon(Icons.Default.Campaign, null, tint = accent, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text(
                    stringResource(if (urgent) R.string.notice_priority_urgent else R.string.notice_priority_high),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
                if (!notice.isRead) Text(
                    stringResource(R.string.notifications_unread),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
            Text(
                notice.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SmartAgendaSection(
    entries: List<AgendaEntry>,
    periods: Map<String, TimetableSlot>,
    statuses: Map<String, ClassStatus>,
    today: LocalDate,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenAssignment: (String) -> Unit,
    onOpenExams: () -> Unit
) {
    val visible = if (expanded) entries else entries.take(2)
    val scheme = MaterialTheme.colorScheme
    val dateFormat = DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0])
    val reduced = LocalReducedMotion.current
    Column(if (reduced) Modifier else Modifier.animateContentSize(tween(C1Motion.normalMillis))) {
        C1SectionHeader(
            title = stringResource(R.string.home_smart_agenda),
            actionLabel = when {
                entries.size <= 2 -> stringResource(R.string.timetable_title)
                expanded -> stringResource(R.string.home_agenda_less)
                else -> stringResource(R.string.home_agenda_all, entries.size)
            },
            onAction = if (entries.size > 2) onToggle else onOpenTimetable
        )
        visible.forEach { entry ->
            HorizontalDivider(color = scheme.outlineVariant)
            val slot = if (entry.kind == AgendaKind.CLASS) periods[entry.id] else null
            val status = slot?.let { statuses[it.id] }
            val delayed = status?.kind == ClassStatusKind.DELAYED
            val whenLabel = when {
                slot != null -> if (delayed) status?.newStartTime?.takeIf(String::isNotBlank) ?: slot.startTime
                    else slot.startTime
                entry.isOverdue -> stringResource(R.string.home_agenda_overdue, entry.date.format(dateFormat))
                entry.date == today -> stringResource(R.string.due_today)
                entry.date == today.plusDays(1) -> stringResource(R.string.due_tomorrow)
                else -> entry.date.format(dateFormat)
            }
            val kind = stringResource(when (entry.kind) {
                AgendaKind.CLASS -> when {
                    delayed -> R.string.class_status_delayed_option
                    entry.isLive -> R.string.home_slot_live
                    else -> R.string.home_agenda_class
                }
                AgendaKind.ASSIGNMENT -> R.string.home_agenda_assignment
                AgendaKind.EXAM -> R.string.home_agenda_exam
            })
            val detail = when {
                slot == null -> entry.detail
                status?.kind == ClassStatusKind.ROOM_CHANGED -> stringResource(
                    R.string.class_status_room_changed, status.newRoom?.takeIf(String::isNotBlank) ?: slot.roomNumber
                )
                else -> slot.roomNumber
            }
            val stamp: @Composable () -> Unit = {
                Text(whenLabel, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = if (entry.isOverdue) scheme.error else scheme.primary)
            }
            val info: @Composable () -> Unit = {
                Text(entry.title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(listOf(kind, detail).filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                when (entry.kind) {
                    AgendaKind.CLASS -> onOpenTimetable()
                    AgendaKind.ASSIGNMENT -> onOpenAssignment(entry.id)
                    AgendaKind.EXAM -> onOpenExams()
                }
            }.heightIn(min = 60.dp).padding(vertical = C1Spacing.md)) {
                if (maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f) < 276.dp || entry.isOverdue) {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) { stamp(); info() }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                        Box(Modifier.width(84.dp)) { stamp() }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) { info() }
                    }
                }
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
    C1SurfaceCard(containerColor = palette.surface, borderColor = palette.border,
        contentPadding = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onAttendance)
            .heightIn(min = 48.dp).padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { AttendanceSummary(insight, compact = true) }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = palette.ink, modifier = Modifier.size(18.dp))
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
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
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
                            .heightIn(min = 56.dp).padding(vertical = C1Spacing.sm),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs, Alignment.CenterVertically)
                    ) {
                        Text(labels[index], style = style, color = scheme.primary, textAlign = TextAlign.Center)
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
    onRetryRefresh: () -> Unit,
    featuredNoticeId: String? = null
) {
    val hairline = extendedColors.hairline
    val palette = homeSurfaceColors()
    val visibleNotices = remember(uiState.notices, featuredNoticeId) {
        uiState.notices.filter { !it.isHidden && it.id != featuredNoticeId }
            .sortedWith(
                compareByDescending<NoticeItem> {
                    when (it.priority.uppercase()) {
                        "URGENT" -> 2
                        "HIGH" -> 1
                        else -> 0
                    }
                }
                    .thenByDescending { it.isPinned }
                    .thenByDescending { it.createdAtMillis }
            )
            .take(2)
    }

    Column {
        C1SectionHeader(
            title = stringResource(R.string.nav_notices),
            actionLabel = stringResource(R.string.home_view_all),
            onAction = onOpenNotices
        )
        when {
            uiState.isLoading && visibleNotices.isEmpty() && featuredNoticeId == null -> C1SurfaceCard(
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

            dataRefreshError && visibleNotices.isEmpty() && featuredNoticeId == null -> C1SurfaceCard(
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

            visibleNotices.isEmpty() && featuredNoticeId == null -> C1SurfaceCard(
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
                if (visibleNotices.isNotEmpty()) C1SurfaceCard(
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
