package `in`.campusone.app.ui.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import `in`.campusone.app.ui.motion.sectionChange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.domain.model.*
import `in`.campusone.app.domain.usecase.*
import `in`.campusone.app.ui.components.*
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.navigation.MoreSubScreen
import `in`.campusone.app.ui.theme.*
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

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
    onStopClassStatusSync: () -> Unit = {},
    onOpenDay: (Long) -> Unit = { onOpenTimetable() },
    onNightChange: ((Boolean) -> Unit)? = null
) {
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
    val today = now.toLocalDate()
    val profile = uiState.profile
    var offset by rememberSaveable(profile.uid, profile.sectionKey, today) { mutableIntStateOf(0) }
    var focus by rememberSaveable(profile.uid, profile.sectionKey) { mutableIntStateOf(0) }
    val selected = today.plusDays(offset.toLong())
    val locale = LocalConfiguration.current.locales[0]
    val plan = remember(profile, uiState.allTimetableSlots, uiState.todayClassStatuses, now) {
        HomePlan.build(profile, uiState.allTimetableSlots, emptyList(), emptyList(), now, uiState.todayClassStatuses)
    }
    val tasks = remember(profile, assignments, exams, today) {
        SmartAgenda.build(profile, emptyList(), assignments, exams, now, preview = false)
    }
    val agenda = remember(tasks, selected, today) {
        tasks.filter { it.date == selected || (it.isOverdue && selected == today) }.sortedBy { it.isOverdue }
    }
    val periods = remember(plan.today, selected, profile, uiState.allTimetableSlots) {
        if (selected == today) plan.today else HomePlan.build(
            profile, uiState.allTimetableSlots, emptyList(), emptyList(),
            selected.atStartOfDay(HOME_CAMPUS_ZONE)
        ).today
    }
    val priority = remember(uiState.notices) {
        uiState.notices.asSequence().filter { !it.isHidden && !it.isRead &&
            (it.priority.equals("HIGH", true) || it.priority.equals("URGENT", true)) }
            .maxWithOrNull(compareBy<NoticeItem> { it.priority.equals("URGENT", true) }.thenBy { it.createdAtMillis })
    }
    val events = remember(campusEvents, now) {
        campusEvents.filter { it.isApproved && !it.isFlagged && it.eventEpochMillis >= now.toInstant().toEpochMilli() }
            .sortedBy { it.eventEpochMillis }.take(2)
    }
    val margin = C1Spacing.pagePadding(ws)
    val reduced = LocalReducedMotion.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val valleyTime = rememberValleyTime("homeValley", C1Motion.homeValleyMillis)
    val dateList = rememberLazyListState()
    val identity: @Composable () -> Unit = {
        DayMasthead(selected, margin, valleyTime, onNightChange) { dateList.firstVisibleItemScrollOffset }
        DateRibbon(today, selected, today, Modifier.padding(horizontal = C1Spacing.sm, vertical = C1Spacing.sm)) {
            offset = (it.toEpochDay() - today.toEpochDay()).toInt()
        }
    }
    val register: @Composable () -> Unit = {
        val insight = uiState.overallInsight
        Row(Modifier.fillMaxWidth().padding(horizontal = margin, vertical = C1Spacing.sm)
            .clip(C1Radius.md).background(colors.surfaceContainer)
            .clickable(role = Role.Button, onClick = onOpenAttendance)
            .heightIn(min = 64.dp).padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            if (insight.health == AttendanceHealth.NO_DATA) {
                Icon(Icons.Default.CheckCircleOutline, null, tint = colors.primary, modifier = Modifier.size(32.dp))
            } else {
                AnimatedAttendanceRing(
                    percentage = insight.currentPercentage.toDouble(), health = insight.health,
                    size = 36.dp, strokeWidth = 4.dp, showLabel = false,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }
            Text(stringResource(R.string.river_check_in), style = type.titleSmall,
                modifier = Modifier.weight(1f), color = colors.primary)
            if (insight.health != AttendanceHealth.NO_DATA) {
                Text(stringResource(R.string.home_attendance_percent, insight.currentPercentage),
                    color = if (insight.health == AttendanceHealth.CRITICAL) colors.error else colors.onSurface,
                    style = type.titleSmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), tint = colors.primary)
        }
    }
    val body: @Composable () -> Unit = {
        Column(Modifier.pageSwipe(focus, 2) { focus = it },
            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            PageSwitch(listOf(stringResource(R.string.river_classes) + if (periods.isEmpty()) "" else " · " + periods.size,
                stringResource(R.string.river_tasks) + if (agenda.isEmpty()) "" else " · " + agenda.size), focus) { focus = it }
            Crossfade(targetState = focus, modifier = Modifier.sectionChange(offset),
                animationSpec = tween(if (reduced) 0 else C1Motion.fastMillis), label = "dayContents") { mode ->
                val date = selected
                if (mode == 0) {
                    if (uiState.isLoading && uiState.allTimetableSlots.isEmpty()) C1SkeletonRows(rows = 3)
                    else if (periods.isEmpty()) {
                        C1EmptyState(Icons.Default.DateRange, stringResource(R.string.river_empty_day),
                            stringResource(if (uiState.allTimetableSlots.isEmpty()) R.string.day_timetable_missing else R.string.river_pick_another_day),
                            compact = true, actionLabel = stringResource(R.string.timetable_title), onAction = { onOpenDay(selected.toEpochDay()) })
                    } else {
                        DayItinerary(periods, date == today, plan.next, uiState.todayClassStatuses,
                            valleyTime) { onOpenDay(date.toEpochDay()) }
                    }
                } else {
                    Column {
                        if (agenda.isEmpty()) C1EmptyState(Icons.AutoMirrored.Filled.Assignment,
                            stringResource(R.string.river_no_tasks), date.format(DateTimeFormatter.ofPattern("EEEE, d MMM", locale)),
                            compact = true, actionLabel = stringResource(R.string.qa_assignments),
                            onAction = { onOpenMore(MoreSubScreen.ASSIGNMENTS) })
                        agenda.forEach { task ->
                            val exam = task.kind == AgendaKind.EXAM
                            val tag = when {
                                task.isOverdue -> stringResource(R.string.home_agenda_overdue, task.date.format(DateTimeFormatter.ofPattern("d MMM", locale)))
                                exam -> stringResource(R.string.home_agenda_exam)
                                else -> stringResource(R.string.home_agenda_assignment)
                            }
                            DayLink(tag, task.title, task.detail, task.isOverdue) {
                                if (exam) onOpenMore(MoreSubScreen.EXAMS_SYLLABUS) else onOpenAssignment(task.id)
                            }
                        }
                    }
                }
            }
            if (selected == today && plan.next?.isToday == false) {
                val slot = checkNotNull(plan.next).slot
                val day = java.time.DayOfWeek.of(slot.dayOfWeek).getDisplayName(java.time.format.TextStyle.FULL, locale)
                DayLink(stringResource(R.string.river_next_in, day), slot.subjectName,
                    listOf(slot.startTime, slot.roomNumber).filter { it.isNotBlank() }.joinToString(" · "), false) {
                    val offsetDays = (slot.dayOfWeek - today.dayOfWeek.value + 7) % 7
                    if (offsetDays == 0) onOpenTimetable() else onOpenDay(today.plusDays(offsetDays.toLong()).toEpochDay())
                }
            }
        }
    }
    val links: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            StudyShortcuts(onOpenMore)
            if (priority == null || uiState.notices.any { it.id != priority.id && !it.isHidden } || dataRefreshError) {
                AnnouncementsSection(uiState, dataRefreshError, onOpenNotice, onOpenNotices, onRetryRefresh, priority?.id)
            }
            if (events.isNotEmpty()) CampusBuzzSection(events) { onOpenMore(MoreSubScreen.EVENTS_CLUBS) }
            CampusLinks(onOpenMore)
            Text(listOf(profile.collegeName, profile.courseName,
                stringResource(R.string.cal_semester, profile.semester), stringResource(R.string.home_profile_section, profile.section))
                .filter { it.isNotBlank() }.joinToString(" · "), style = type.bodySmall, color = colors.onSurfaceVariant)
            C1FreshnessNote(lastSyncedAtMillis)
        }
    }
    Column(Modifier.fillMaxSize().c1ScreenBackground()) {
        FlagshipAppHeader(profile.collegeName, profile.name, uiState.avatarUrl, onOpenNotifications, onOpenProfile,
            unreadCount = unreadNotifications)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = showHomeColumns(ws, (maxWidth - margin * 2).value, LocalDensity.current.fontScale)
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.weight(.48f), state = dateList, contentPadding = PaddingValues(bottom = C1Spacing.xxl)) {
                        item { identity() }
                    item { register() }
                    if (priority != null) item { Box(Modifier.padding(horizontal = margin)) { PriorityNoticeRow(priority, onOpenNotice) } }
                        item { Box(Modifier.padding(margin)) { links() } }
                    }
                    VerticalDivider(color = colors.outlineVariant)
                    LazyColumn(Modifier.weight(.52f), contentPadding = PaddingValues(horizontal = margin, vertical = C1Spacing.lg)) {
                        item { Text(selected.format(DateTimeFormatter.ofPattern("EEEE, d MMM", locale)),
                            style = type.headlineMedium, fontWeight = FontWeight.Bold) }
                        item { body() }
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = dateList, contentPadding = PaddingValues(bottom = C1Spacing.xxl)) {
                    item("date") { identity() }
                    if (priority != null) item("urgent") {
                        Box(Modifier.padding(horizontal = margin)) { PriorityNoticeRow(priority, onOpenNotice) }
                    }
                    if (selected == today) item("checkin") { register() }
                    item("agenda") { Box(Modifier.padding(horizontal = margin)) { body() } }
                    if (selected != today) item("today_register") { register() }
                    item("resources") { Box(Modifier.padding(horizontal = margin, vertical = C1Spacing.lg)) { links() } }
                }
            }
        }
    }
}

@Composable
private fun DayMasthead(
    date: LocalDate, inset: androidx.compose.ui.unit.Dp,
    time: () -> Float, onNightChange: ((Boolean) -> Unit)?, scroll: () -> Int
) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    val title = date.format(DateTimeFormatter.ofPattern("EEEE", locale))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val heroWidth = minOf(620.dp, maxWidth)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        // Keep Devanagari shaping intact and measure with the same spacing used for display.
        val tracking = if (locale.language == "hi") 0.sp else (-1).sp
        val dayStyle = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = tracking)
        val dayWidth = measurer.measure(title, style = dayStyle, softWrap = false).size.width
        val dateLine = date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale))
        val labelWidth = measurer.measure(dateLine, style = MaterialTheme.typography.bodyLarge, softWrap = false).size.width
        val compact = with(LocalDensity.current) {
            heroWidth / fontScale < 345.dp || maxOf(dayWidth, labelWidth).toDp() + inset > heroWidth * .60f
        }
        val dateText: @Composable () -> Unit = {
            Column(Modifier.padding(start = inset, top = C1Spacing.sm, end = inset)
                .sectionChange(date.toEpochDay().toInt()).semantics(mergeDescendants = true) { heading() }) {
                Text(title, modifier = if (compact) Modifier.fillMaxWidth() else Modifier,
                    style = if (compact) MaterialTheme.typography.headlineLarge else dayStyle,
                    fontWeight = FontWeight.Bold, letterSpacing = tracking, color = colors.onBackground)
                Text(dateLine,
                    style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
        }
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = heroWidth)) {
            if (compact) dateText()
            Box {
                Valley(time = time, scroll = scroll)
                if (!compact) dateText()
                // Align the accessible theme switch to the sun and moon in the landscape.
                if (onNightChange != null) {
                    val night = `in`.campusone.app.ui.theme.LocalNightMode.current
                    val description = stringResource(if (night) R.string.river_light_mode else R.string.river_dark_mode)
                    val hit = maxOf(48.dp, heroWidth * (60f / 460f))
                    Box(Modifier.offset(x = heroWidth * (317f / 460f) - hit / 2,
                        y = (heroWidth * (47f / 460f) - hit / 2).coerceAtLeast(0.dp))
                        .size(hit).clip(C1Radius.circle)
                        .semantics { contentDescription = description }
                        .clickable(role = Role.Button) { onNightChange(!night) })
                }
            }
        }
    }
}

@Composable
private fun DayLink(kicker: String, title: String, detail: String, warning: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp)
        .padding(vertical = C1Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(kicker, style = MaterialTheme.typography.labelLarge, color = if (warning) colors.error else colors.primary)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp), tint = colors.primary)
    }
    HorizontalDivider(color = colors.outlineVariant)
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
            .heightIn(min = 48.dp)
            .padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Icon(Icons.Default.Campaign, null, tint = accent, modifier = Modifier.size(22.dp))
        val priority = stringResource(if (urgent) R.string.notice_priority_urgent else R.string.notice_priority_high)
        Text(notice.title, modifier = Modifier.weight(1f).semantics { stateDescription = priority },
            style = MaterialTheme.typography.titleSmall, color = accent,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp)
        )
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
                    val date = java.time.Instant.ofEpochMilli(event.eventEpochMillis).atZone(HOME_CAMPUS_ZONE)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(date.format(DateTimeFormatter.ofPattern("d", locale)),
                            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text(date.format(DateTimeFormatter.ofPattern("MMM", locale)),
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
                        Icon(action.icon, null, tint = scheme.primary, modifier = Modifier.size(22.dp))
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
        java.time.Instant.ofEpochMilli(notice.createdAtMillis).atZone(HOME_CAMPUS_ZONE)
            .format(DateTimeFormatter.ofPattern("d MMM", locale))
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
