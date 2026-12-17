package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.motion.c1Tilt
import `in`.campusone.app.ui.motion.c1ScrollParallax
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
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
import `in`.campusone.app.domain.usecase.SlotLiveState
import `in`.campusone.app.ui.components.AnimatedAttendanceRing
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.C1WindowSize
import `in`.campusone.app.ui.motion.sessionEntrance
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.text.SimpleDateFormat
import `in`.campusone.app.domain.usecase.calendarDaysUntil
import java.util.Date
import java.util.Locale

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: CoreUiState,
    nextThreeDeadlines: List<AssignmentEntity> = emptyList(),
    nextUpcomingExam: ExamEntity? = null,
    dataRefreshError: Boolean = false,
    studyRefreshError: Boolean = false,
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onOpenCalendar: () -> Unit,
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
    val wide = ws == C1WindowSize.LARGE || ws == C1WindowSize.EXPANDED
    val nowMillis = uiState.currentMinute.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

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
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
        LazyColumn(
            state = homeListState,
            modifier = Modifier.fillMaxSize(),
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
            item(key = "overview") {
                val hero: @Composable () -> Unit = {
                    Box(Modifier.sessionEntrance("home.hero", 1).c1ScrollParallax(homeListState, itemIndex = 1).c1Tilt()) {
                        NextClassHero(uiState = uiState, onOpenTimetable = onOpenTimetable)
                    }
                }
                val standing: @Composable () -> Unit = {
                    Box(Modifier.sessionEntrance("home.att", 2)) {
                        AttendanceSummaryCard(uiState.overallInsight, onOpenAttendance)
                    }
                }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.lg)) {
                        Box(Modifier.weight(1.2f)) { hero() }
                        Box(Modifier.weight(1f)) { standing() }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                        hero()
                        standing()
                    }
                }
            }
            item(key = "quick_actions") {
                QuickActionsSection(onOpenMore, onOpenCalendar)
            }
            if (studyRefreshError) {
                item(key = "study_refresh") { SavedContentBanner(onRefresh) }
            }
            if (nextThreeDeadlines.isNotEmpty() || nextUpcomingExam != null) {
                item(key = "at_a_glance") {
                    AtAGlanceSection(
                        deadlines = nextThreeDeadlines,
                        exam = nextUpcomingExam,
                        nowMillis = nowMillis,
                        onOpenMore = onOpenMore
                    )
                }
            }
            if (uiState.todaySchedule.any { it.state != SlotLiveState.COMPLETED }) {
                item(key = "today_schedule") { TodaySchedulePreview(uiState, onOpenTimetable) }
            }
            item(key = "announcements") {
                AnnouncementsSection(
                    uiState = uiState,
                    dataRefreshError = dataRefreshError,
                    onOpenNotice = onOpenNotice,
                    onOpenNotices = onOpenNotices,
                    onRetryRefresh = onRetryRefresh
                )
            }
            if (campusEvents.any { it.isApproved && it.eventEpochMillis >= nowMillis }) {
                item(key = "campus_buzz") {
                    CampusBuzzSection(
                        events = campusEvents,
                        nowMillis = nowMillis,
                        onOpenEvents = { onOpenMore(MoreSubScreen.EVENTS_CLUBS) }
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun HomeHeader(uiState: CoreUiState) {
    val date = uiState.currentMinute.toLocalDate()
    val locale = Locale.getDefault()
    val firstName = uiState.profile.name.trim().substringBefore(" ").ifBlank {
        stringResource(R.string.profile_default_name)
    }
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        Text(
            text = remember(date, locale) { date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)) },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stringResource(R.string.home_greeting, firstName),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(R.string.home_academic_summary, uiState.profile.courseName, uiState.profile.semester, uiState.profile.section),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TodaySchedulePreview(uiState: CoreUiState, onOpenTimetable: () -> Unit) {
    val remaining = uiState.todaySchedule.filter { it.state != SlotLiveState.COMPLETED }
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        C1SectionHeader(
            title = stringResource(R.string.timetable_today),
            actionLabel = stringResource(R.string.home_view_all),
            onAction = onOpenTimetable
        )
        C1SurfaceCard(onClick = onOpenTimetable) {
            remaining.take(3).forEachIndexed { index, entry ->
                val slot = entry.slot
                if (index > 0) HorizontalDivider(
                    modifier = Modifier.padding(vertical = C1Spacing.md),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    Column(modifier = Modifier.weight(0.32f)) {
                        Text(slot.startTime, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(slot.endTime, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(slot.subjectName, style = MaterialTheme.typography.titleMedium)
                        val detail = listOf(slot.subjectCode, slot.roomNumber).filter { it.isNotBlank() }.joinToString(" · ")
                        if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (entry.state == SlotLiveState.ONGOING || entry.state == SlotLiveState.UP_NEXT) {
                            Text(
                                text = if (entry.state == SlotLiveState.ONGOING)
                                    stringResource(R.string.timetable_minutes_left, entry.minutesRemaining ?: 0L)
                                else stringResource(R.string.next_class_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CampusBuzzSection(
    events: List<CampusEventEntity>,
    nowMillis: Long,
    onOpenEvents: () -> Unit
) {
    val upcoming = remember(events, nowMillis) {
        events.filter { it.isApproved && it.eventEpochMillis >= nowMillis }
            .sortedBy { it.eventEpochMillis }
            .take(2)
    }
    if (upcoming.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        FlagshipSectionTitle(
            title = stringResource(R.string.home_campus_buzz_title),
            subtitle = stringResource(R.string.home_campus_buzz_subtitle),
            action = stringResource(R.string.home_campus_buzz_action),
            onAction = onOpenEvents
        )
        upcoming.forEach { event ->
            C1SurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surface,
                contentPadding = PaddingValues(C1Spacing.lg),
                onClick = onOpenEvents
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(C1Radius.md).background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer) }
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
    C1SurfaceCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(C1Spacing.lg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.attendance_overall_label),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                SmartCalculatorBanner(insight = insight)
            }
            Spacer(modifier = Modifier.width(C1Spacing.lg))
            AnimatedAttendanceRing(
                percentage = insight.currentPercentage,
                health = insight.health,
                size = 90.dp,
                strokeWidth = C1Spacing.sm,
                targetPercentage = insight.targetPercentage
            )
        }
    }
}

@Composable
private fun QuickActionsSection(onOpenMore: (MoreSubScreen) -> Unit, onOpenCalendar: () -> Unit) {
    val compact = windowSize == C1WindowSize.COMPACT
    val actions = listOf(
        Triple(Icons.Default.CalendarMonth, R.string.timetable_tab_calendar, onOpenCalendar),
        Triple(Icons.AutoMirrored.Filled.Assignment, R.string.qa_assignments, { onOpenMore(MoreSubScreen.ASSIGNMENTS) }),
        Triple(Icons.Filled.MenuBook, R.string.qa_notes, { onOpenMore(MoreSubScreen.NOTES_PYQ) }),
        Triple(Icons.AutoMirrored.Filled.EventNote, R.string.qa_exams, { onOpenMore(MoreSubScreen.EXAMS_SYLLABUS) })
    )
    C1SurfaceCard(contentPadding = PaddingValues(C1Spacing.sm)) {
        actions.chunked(if (compact) 2 else 4).forEachIndexed { index, pair ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { (icon, label, action) ->
                    Row(
                        modifier = Modifier.weight(1f).heightIn(min = C1Spacing.xxxxxl)
                            .clip(C1Radius.sm).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = action)
                            .padding(C1Spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(C1Spacing.xl))
                        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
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
    val ws = windowSize
    val hairline = extendedColors.hairline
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
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                C1SkeletonRows(
                    modifier = Modifier.padding(C1Spacing.lg),
                    rows = 3
                )
            }

            dataRefreshError && visibleNotices.isEmpty() -> C1SurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
                containerColor = MaterialTheme.colorScheme.surface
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
                containerColor = MaterialTheme.colorScheme.surface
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
                        C1Button(
                            text = stringResource(R.string.home_retry),
                            onClick = onRetryRefresh,
                            intent = C1ButtonIntent.TONAL
                        )
                    }
                }
                C1SurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surface,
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
    val dateFormat = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenNotice(notice.id) }
            .padding(C1Spacing.lg)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
        ) {
            if (notice.isPinned) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.home_pinned),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (!notice.isRead) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.secondary, CircleShape)
                )
            }
            Text(
                text = dateFormat.format(Date(notice.createdAtMillis)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = notice.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (notice.isRead) FontWeight.Medium else FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (notice.body.isNotBlank()) Text(
            text = notice.body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AtAGlanceSection(
    deadlines: List<AssignmentEntity>,
    exam: ExamEntity?,
    nowMillis: Long,
    onOpenMore: (MoreSubScreen) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        C1SectionHeader(title = stringResource(R.string.home_at_a_glance))

        if (deadlines.isNotEmpty()) {
            C1SurfaceCard(
                onClick = { onOpenMore(MoreSubScreen.ASSIGNMENTS) },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(C1Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Assignment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.home_upcoming_deadlines),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    deadlines.forEach { task ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${task.subjectTag} • ${task.dueDateFormatted}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(C1Spacing.sm))
                            C1StatusChip(
                                text = task.priority.lowercase().replaceFirstChar { it.uppercase() },
                                tone = priorityTone(task.priority)
                            )
                        }
                    }
                }
            }
        }

        if (exam != null) {
            val daysLeft = calendarDaysUntil(exam.examDateEpochMillis, nowMillis)
                .coerceAtLeast(0L)
            val countdown = when {
                daysLeft == 0L -> stringResource(R.string.due_today)
                daysLeft == 1L -> stringResource(R.string.due_tomorrow)
                else -> stringResource(R.string.in_days, daysLeft.toInt())
            }
            C1SurfaceCard(
                onClick = { onOpenMore(MoreSubScreen.EXAMS_SYLLABUS) },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(C1Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.home_exam_countdown),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(C1Spacing.xs))
                        Text(
                            text = "${exam.subjectCode}: ${exam.subjectName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${exam.examDateFormatted} • ${exam.roomOrCenter}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(C1Spacing.md))
                    C1StatusChip(
                        text = countdown,
                        tone = if (daysLeft <= 3L) C1Tone.WARNING else C1Tone.INFO
                    )
                }
            }
        }
    }
}

private fun priorityTone(priority: String): C1Tone = when (priority.uppercase(Locale.getDefault())) {
    "HIGH" -> C1Tone.DANGER
    "MEDIUM" -> C1Tone.WARNING
    else -> C1Tone.NEUTRAL
}

@Composable
fun SmartCalculatorBanner(insight: AttendanceInsight) {
    val extended = extendedColors
    val (text, color) = when (insight.health) {
        AttendanceHealth.NO_DATA ->
            stringResource(R.string.no_classes_recorded) to MaterialTheme.colorScheme.onSurfaceVariant
        AttendanceHealth.SAFE ->
            stringResource(
                R.string.bunk_safe,
                insight.classesCanMissSafely,
                insight.targetPercentage
            ) to extended.success
        AttendanceHealth.ON_EDGE ->
            stringResource(
                R.string.bunk_on_edge,
                insight.targetPercentage
            ) to extended.warning
        AttendanceHealth.WARNING, AttendanceHealth.CRITICAL ->
            if (insight.classesMustAttendToRecover == Int.MAX_VALUE) {
                stringResource(R.string.att2_target_unreachable) to MaterialTheme.colorScheme.error
            } else {
                stringResource(
                    R.string.bunk_recover,
                    insight.classesMustAttendToRecover,
                    insight.targetPercentage
                ) to MaterialTheme.colorScheme.error
            }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = color
    )
}
