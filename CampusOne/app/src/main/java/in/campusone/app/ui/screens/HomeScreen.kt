package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.motion.c1Tilt
import `in`.campusone.app.ui.motion.c1ScrollParallax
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
import `in`.campusone.app.ui.components.AnimatedAttendanceRing
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.HubGroupCard
import `in`.campusone.app.ui.components.HubRowItem
import `in`.campusone.app.ui.theme.HomeSection
import `in`.campusone.app.ui.theme.homeSectionColors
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
import `in`.campusone.app.domain.usecase.SmartAgenda
import java.util.Date
import java.util.Locale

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
    unreadNotifications: Int = 0
) {
    val ws = windowSize
    val homeListState = androidx.compose.foundation.lazy.rememberLazyListState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .c1ScreenBackground()
    ) {
        FlagshipAppHeader(
            campusName = uiState.profile.collegeName,
            userName = uiState.profile.name,
            avatarUrl = uiState.avatarUrl,
            onNotifications = onOpenNotifications,
            onProfile = onOpenProfile,
            unreadCount = unreadNotifications
        )
        LazyColumn(
            state = homeListState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                horizontal = C1Spacing.pagePadding(ws),
                vertical = C1Spacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.sectionGap(ws))
        ) {
            item(key = "header") {
                Box(Modifier.sessionEntrance("home.header", 0)) {
                    HomeHeader(
                        uiState = uiState
                    )
                }
            }
            item(key = "hero") {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val wide = ws != C1WindowSize.COMPACT && maxWidth >= 640.dp && LocalDensity.current.fontScale <= 1.3f
                    val hero = Modifier.sessionEntrance("home.hero", 1)
                        .c1ScrollParallax(homeListState, itemIndex = 1).c1Tilt()
                    val attendance = Modifier.sessionEntrance("home.att", 2)
                    if (wide) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
                            Box(Modifier.weight(1.1f).then(hero)) { NextClassHero(uiState, onOpenTimetable) }
                            Box(Modifier.weight(1f).then(attendance)) {
                                AttendanceSummaryCard(uiState.overallInsight, onOpenAttendance)
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
                            Box(hero) { NextClassHero(uiState, onOpenTimetable) }
                            Box(attendance) { AttendanceSummaryCard(uiState.overallInsight, onOpenAttendance) }
                        }
                    }
                }
            }
            item(key = "notices") {
                AnnouncementsSection(
                    uiState = uiState,
                    dataRefreshError = dataRefreshError,
                    onOpenNotice = onOpenNotice,
                    onOpenNotices = onOpenNotices,
                    onRetryRefresh = onRetryRefresh
                )
            }
            item(key = "agenda") {
                SmartAgendaSection(uiState, assignments, exams, onOpenTimetable,
                    onOpenAssignment, { onOpenMore(MoreSubScreen.EXAMS_SYLLABUS) })
            }
            if (campusEvents.any { it.isApproved && it.eventEpochMillis >= System.currentTimeMillis() }) {
                item {
                    CampusBuzzSection(
                        events = campusEvents,
                        onOpenEvents = { onOpenMore(MoreSubScreen.EVENTS_CLUBS) }
                    )
                }
            }
            item {
                QuickActionsSection(onOpenMore = onOpenMore)
            }
        }
    }
}

@Composable
private fun HomeHeader(
    uiState: CoreUiState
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

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.home_greeting, firstName),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (context.isNotBlank()) Text(
                text = context,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SmartAgendaSection(
    uiState: CoreUiState,
    assignments: List<AssignmentEntity>,
    exams: List<ExamEntity>,
    onOpenTimetable: () -> Unit,
    onOpenAssignment: (String) -> Unit,
    onOpenExams: () -> Unit
) {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(30_000L)
        }
    }
    val entries = remember(uiState.profile, uiState.allTimetableSlots, assignments, exams, now) {
        SmartAgenda.build(uiState.profile, uiState.allTimetableSlots, assignments, exams, now)
    }
    val palette = homeSectionColors(HomeSection.AGENDA)
    val timetablePalette = homeSectionColors(HomeSection.TIMETABLE)
    val noticePalette = homeSectionColors(HomeSection.NOTICES)
    val today = now.toLocalDate()
    val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        FlagshipSectionTitle(
            title = stringResource(R.string.home_smart_agenda),
            action = stringResource(R.string.timetable_title),
            onAction = onOpenTimetable
        )
        C1SurfaceCard(contentPadding = PaddingValues(0.dp), containerColor = palette.surface,
            borderColor = palette.border) {
            if (entries.isEmpty()) {
                Text(stringResource(R.string.home_agenda_empty),
                    modifier = Modifier.padding(C1Spacing.lg),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            entries.forEachIndexed { index, entry ->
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
                    modifier = Modifier.fillMaxWidth().clickable {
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
                        AgendaKind.CLASS -> timetablePalette
                        AgendaKind.ASSIGNMENT -> palette
                        AgendaKind.EXAM -> noticePalette
                    }
                    Box(Modifier.size(40.dp).clip(C1Radius.md).background(accent.well),
                        contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accent.ink)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("$kind · $date", style = MaterialTheme.typography.labelSmall,
                            color = if (entry.isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (entry.detail.isNotBlank()) Text(entry.detail, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (entry.isLive) Text(stringResource(R.string.home_slot_live),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (index != entries.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun CampusBuzzSection(
    events: List<CampusEventEntity>,
    onOpenEvents: () -> Unit
) {
    val upcoming = remember(events) {
        events.filter { it.isApproved && it.eventEpochMillis >= System.currentTimeMillis() }
            .sortedBy { it.eventEpochMillis }
            .take(2)
    }
    if (upcoming.isEmpty()) return
    val palette = homeSectionColors(HomeSection.EVENTS)
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        FlagshipSectionTitle(
            title = stringResource(R.string.home_upcoming_events),
            action = stringResource(R.string.home_view_all),
            onAction = onOpenEvents
        )
        upcoming.forEach { event ->
            C1SurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = palette.surface,
                borderColor = palette.border,
                contentPadding = PaddingValues(C1Spacing.lg),
                onClick = onOpenEvents
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(C1Radius.md).background(palette.well),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = palette.ink) }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(event.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${event.clubName} · ${event.eventDateFormatted}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(event.venue, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FlagshipPill(event.category)
                }
            }
        }
    }
}

@Composable
private fun AttendanceSummaryCard(
    insight: AttendanceInsight,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val hasData = insight.health != AttendanceHealth.NO_DATA
    val palette = homeSectionColors(HomeSection.ATTENDANCE)
    C1SurfaceCard(onClick = onClick, containerColor = palette.surface, borderColor = palette.border,
        contentPadding = PaddingValues(C1Spacing.lg)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            if (hasData) {
                AnimatedAttendanceRing(
                    percentage = insight.currentPercentage, health = insight.health,
                    size = if (LocalDensity.current.fontScale > 1.15f) 104.dp else 84.dp,
                    strokeWidth = 7.dp, targetPercentage = insight.targetPercentage
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                Text(stringResource(R.string.attendance_page_title),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (hasData) Text(stringResource(R.string.attendance_target, insight.targetPercentage),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                if (!hasData || LocalDensity.current.fontScale <= 1.15f) SmartCalculatorBanner(insight)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = palette.ink, modifier = Modifier.size(20.dp))
        }
        if (hasData && LocalDensity.current.fontScale > 1.15f) {
            Spacer(Modifier.height(C1Spacing.sm))
            SmartCalculatorBanner(insight)
        }
    }
}

private data class HomeQuickAction(
    val icon: ImageVector,
    val labelRes: Int,
    val screen: MoreSubScreen
)

@Composable
private fun QuickActionsSection(onOpenMore: (MoreSubScreen) -> Unit) {
    val actions = listOf(
        HomeQuickAction(Icons.AutoMirrored.Filled.Assignment, R.string.qa_assignments, MoreSubScreen.ASSIGNMENTS),
        HomeQuickAction(Icons.AutoMirrored.Filled.EventNote, R.string.qa_exams, MoreSubScreen.EXAMS_SYLLABUS),
        HomeQuickAction(Icons.Filled.MenuBook, R.string.qa_notes, MoreSubScreen.NOTES_PYQ),
        HomeQuickAction(Icons.Default.Search, R.string.qa_lost_found, MoreSubScreen.LOST_FOUND),
        HomeQuickAction(Icons.Default.ContactPhone, R.string.qa_directory, MoreSubScreen.DIRECTORY)
    )

    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        C1SectionHeader(
            title = stringResource(R.string.home_quick_actions)
        )
        HubGroupCard(rows = actions.map { action ->
            val section = when (action.screen) {
                MoreSubScreen.ASSIGNMENTS, MoreSubScreen.NOTES_PYQ -> HomeSection.AGENDA
                MoreSubScreen.EXAMS_SYLLABUS -> HomeSection.NOTICES
                MoreSubScreen.LOST_FOUND -> HomeSection.EVENTS
                else -> HomeSection.ATTENDANCE
            }
            HubRowItem(
                title = stringResource(action.labelRes),
                icon = action.icon,
                tint = homeSectionColors(section).ink,
                onClick = { onOpenMore(action.screen) }
            )
        })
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
    val palette = homeSectionColors(HomeSection.NOTICES)
    val visibleNotices = remember(uiState.notices) {
        uiState.notices
            .sortedWith(
                compareByDescending<NoticeItem> { it.isPinned }
                    .thenByDescending { it.createdAtMillis }
            )
            .take(3)
    }

    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        C1SectionHeader(
            title = stringResource(R.string.home_announcements),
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
        modifier = Modifier.fillMaxWidth().clickable { onOpenNotice(notice.id) }
            .heightIn(min = 48.dp).padding(C1Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            NoticeLabels(notice, Modifier.weight(1f))
            Text(date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(notice.title, style = MaterialTheme.typography.titleMedium,
            fontWeight = if (notice.isRead) FontWeight.Medium else FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (notice.authorName.isNotBlank()) Text(notice.authorName, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SmartCalculatorBanner(insight: AttendanceInsight) {
    Text(attendanceAdvice(insight), style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
}
