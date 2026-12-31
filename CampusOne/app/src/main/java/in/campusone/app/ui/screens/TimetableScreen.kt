package `in`.campusone.app.ui.screens
import androidx.compose.animation.core.snap
import `in`.campusone.app.ui.motion.sectionChange
import `in`.campusone.app.ui.motion.toggleSquash
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import `in`.campusone.app.ui.theme.c1FocusRing
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.heading
import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.widthIn
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.domain.usecase.TimetableEngine
import java.time.LocalTime
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import `in`.campusone.app.ui.components.C1FilterChip
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.extendedColors
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

import `in`.campusone.app.ui.theme.c1ScreenBackground
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.AttendanceLogItem
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.usecase.AttendanceCheckIn
import `in`.campusone.app.domain.usecase.ClassOccurrence
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.model.ClassStatusPublishOutcome
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import `in`.campusone.app.domain.usecase.SlotLiveState
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1FreshnessNote
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.ClassStatusChips
import `in`.campusone.app.ui.components.ClassStatusSheet
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

private val TIMETABLE_CAMPUS_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(
    uiState: CoreUiState,
    onUpdateReminderMinutes: (Int) -> Unit,
    onRefresh: () -> Unit,
    isRefreshing: Boolean = false,
    lastSyncedAtMillis: Long = 0L,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onPublishClassStatus: suspend (String, ClassStatusKind, String?, String?, String?) -> ClassStatusPublishOutcome =
        { _, _, _, _, _ -> ClassStatusPublishOutcome.FAILED },
    onStartClassStatusSync: () -> Unit = {},
    onStopClassStatusSync: () -> Unit = {},
    calendar: CampusCalendar,
    onSetStatus: ((ClassOccurrence, AttendanceStatus?) -> Unit)?,
    requestedMonth: Long?,
    consumeMonth: () -> Unit,
    requestedDay: Long? = null,
    consumeDay: () -> Unit = {},
    onDownloadNoticeAttachment: suspend (String) -> Result<ByteArray> = { Result.failure(IllegalStateException("PDF unavailable")) }
) {
    // Foreground-only: the section status is refreshed while this screen is composed,
    // and the loop stops as soon as it leaves.
    DisposableEffect(Unit) {
        onStartClassStatusSync()
        onDispose { onStopClassStatusSync() }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val locale = LocalConfiguration.current.locales[0]
    val today by produceState(initialValue = LocalDate.now(TIMETABLE_CAMPUS_ZONE)) {
        while (true) {
            value = LocalDate.now(TIMETABLE_CAMPUS_ZONE)
            delay(60_000L)
        }
    }
    // Same role gate as notices publishing: CR, MODERATOR and ADMIN only.
    val canPublishStatus = uiState.profile.role == UserRole.CR ||
        (uiState.profile.role == UserRole.MODERATOR && uiState.profile.isModeratorApproved) ||
        uiState.profile.role == UserRole.ADMIN
    var statusSheetSlot by remember { mutableStateOf<TimetableSlot?>(null) }
    var dayOffset by rememberSaveable(today) { mutableIntStateOf(0) }
    var grid by rememberSaveable { mutableStateOf(false) }
    val selectedDate = today.plusDays(dayOffset.toLong())
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val byDay = remember(uiState.allTimetableSlots) {
        uiState.allTimetableSlots.filter { it.dayOfWeek in 1..7 }
            .sortedWith(compareBy<TimetableSlot> { it.dayOfWeek }
                .thenBy { TimetableEngine.parseTimeOrNull(it.startTime) ?: LocalTime.MAX })
            .groupBy { it.dayOfWeek }
    }
    val scheduledToday = dayStripSchedule(uiState.todaySchedule, uiState.todayClassStatuses)
    val scopeLabel = listOfNotNull(
        uiState.profile.courseName.takeIf { it.isNotBlank() },
        uiState.profile.semester.takeIf { it > 0 }?.let { stringResource(R.string.cal_semester, it) },
        uiState.profile.section.takeIf { it.isNotBlank() }?.let { stringResource(R.string.home_profile_section, it) }
    ).joinToString(" · ")
    val listState = rememberLazyListState()
    val pagePadding = C1Spacing.pagePadding(windowSize)
    // External links must not restore a previously filtered month over the requested date.
    var calendarSession by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(requestedMonth) {
        if (requestedMonth != null) {
            calendarSession++
            dayOffset = (requestedMonth - today.toEpochDay()).toInt()
            selectedTab = 2
            listState.requestScrollToItem(0)
            consumeMonth()
        }
    }
    LaunchedEffect(requestedDay) {
        if (requestedDay != null) {
            dayOffset = (requestedDay - today.toEpochDay()).coerceIn(0L, 6L).toInt()
            selectedTab = 0
            listState.scrollToItem(0)
            consumeDay()
        }
    }

    Column(Modifier.fillMaxSize().c1ScreenBackground(), horizontalAlignment = Alignment.CenterHorizontally) {
        FlagshipAppHeader(uiState.profile.collegeName, uiState.profile.name, uiState.avatarUrl,
            onOpenNotifications, onOpenProfile, collapsedTitle = stringResource(R.string.timetable_title))
        PageSwitch(listOf(stringResource(R.string.river_day), stringResource(R.string.river_week_view),
            stringResource(R.string.day_calendar)), selectedTab, Modifier.widthIn(max = 920.dp).padding(horizontal = pagePadding)) {
            listState.requestScrollToItem(0)
            selectedTab = it
        }
        PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh,
            modifier = Modifier.widthIn(max = 920.dp).fillMaxSize()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()
                .then(if (selectedTab == 2) Modifier else
                    Modifier.pageSwipe(selectedTab, 3) {
                        listState.requestScrollToItem(0)
                        selectedTab = it
                    })
                .sectionChange(selectedTab)
                .padding(horizontal = if (selectedTab == 2) minOf(pagePadding, C1Spacing.md) else pagePadding),
                contentPadding = PaddingValues(top = C1Spacing.lg, bottom = C1Spacing.xxxl),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                if (selectedTab == 2) {
                    if (requestedMonth == null && requestedDay == null) item("month_$calendarSession") {
                        AcademicCalendarMonthGrid(events = calendar.items,
                            attendance = calendar.attendance, uiState = uiState, onSetStatus = onSetStatus,
                            scopeLabel = scopeLabel, selectedDay = selectedDate,
                            onDownloadNoticeAttachment = onDownloadNoticeAttachment,
                            onChooseDate = { dayOffset = (it.toEpochDay() - today.toEpochDay()).toInt() },
                            onOpenDay = {
                                dayOffset = (it.toEpochDay() - today.toEpochDay()).toInt()
                                listState.requestScrollToItem(0)
                                selectedTab = 0
                            })
                    }
                } else {
                    item("schedule_title") {
                        val pattern = "EEEE, d MMM"
                        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                            Text(if (selectedTab == 0) selectedDate.format(DateTimeFormatter.ofPattern(pattern, locale))
                                else stringResource(R.string.day_weekly),
                                style = type.headlineMedium, fontWeight = FontWeight.Bold,
                                modifier = Modifier.semantics { heading() })
                            if (scopeLabel.isNotBlank()) Text(scopeLabel, style = type.bodyMedium, color = colors.onSurfaceVariant)
                            if (selectedTab == 0) {
                                val start = if (dayOffset in 0..6) today else
                                    selectedDate.minusDays(selectedDate.dayOfWeek.value - 1L)
                                if (dayOffset !in 0..6) TextButton(onClick = { dayOffset = 0 }) {
                                    Text(stringResource(R.string.cal_today))
                                }
                                DateRibbon(start, selectedDate, today, Modifier.padding(top = C1Spacing.sm)) {
                                    dayOffset = (it.toEpochDay() - today.toEpochDay()).toInt()
                                }
                            } else {
                                Row(Modifier.fillMaxWidth().selectableGroup(),
                                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                    listOf(R.string.day_schedule, R.string.day_grid).forEachIndexed { idx, label ->
                                        C1FilterChip(label = stringResource(label), selected = grid == (idx == 1),
                                            onClick = { grid = idx == 1 })
                                    }
                                }
                            }
                        }
                    }
                    if (selectedTab == 0) item("calendar_link") {
                        CalendarLink(calendar, selectedDate) {
                            calendarSession++
                            listState.requestScrollToItem(0)
                            selectedTab = 2
                        }
                    }
                    if (uiState.isLoading && byDay.isEmpty()) {
                        item { C1SkeletonRows(rows = 3) }
                    } else if (byDay.isEmpty()) {
                        item { EmptySchedule(stringResource(R.string.day_timetable_missing),
                            stringResource(R.string.day_retry_schedule)) }
                    } else if (selectedTab == 0) {
                        val isToday = dayOffset == 0
                        val entries = if (isToday) uiState.todaySchedule.map { it.slot }
                            else byDay[selectedDate.dayOfWeek.value].orEmpty().filter {
                                !it.isElective || uiState.profile.selectedSubjectIds.isEmpty() || it.subjectId in uiState.profile.selectedSubjectIds
                            }
                        if (isToday && scheduledToday.isNotEmpty()) item("progress") {
                            DayStrip(scheduledToday, Modifier.fillMaxWidth(), compact = true)
                        }
                        if (entries.isEmpty()) item {
                            EmptySchedule(stringResource(R.string.timetable_no_classes_day),
                                stringResource(R.string.timetable_day_empty_hint))
                        }
                        items(entries, key = { "day_" + it.id }) { slot ->
                            TimetableSlotCard(slot = slot,
                                evaluated = if (isToday) uiState.todaySchedule.firstOrNull { it.slot.id == slot.id } else null,
                                status = if (isToday) uiState.todayClassStatuses[slot.id] else null,
                                onEditStatus = if (isToday && canPublishStatus && slot.dayOfWeek == today.dayOfWeek.value)
                                    { { statusSheetSlot = slot } } else null)
                        }
                    } else if (!grid) {
                        byDay.forEach { (day, slots) ->
                            item("heading_" + day) {
                                Row(Modifier.fillMaxWidth().padding(top = C1Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(DayOfWeek.of(day).getDisplayName(JavaTextStyle.FULL, locale),
                                        modifier = Modifier.weight(1f).semantics { heading() },
                                        style = type.titleLarge, fontWeight = FontWeight.Bold)
                                    Text(stringResource(R.string.river_day_count, slots.size),
                                        style = type.labelLarge, color = colors.primary)
                                }
                            }
                            items(slots, key = { "week_" + it.id }) { slot ->
                                val local = day == today.dayOfWeek.value
                                TimetableSlotCard(slot = slot,
                                    evaluated = if (local) uiState.todaySchedule.firstOrNull { it.slot.id == slot.id } else null,
                                    status = if (local) uiState.todayClassStatuses[slot.id] else null,
                                    onEditStatus = if (canPublishStatus && local) { { statusSheetSlot = slot } } else null)
                            }
                        }
                    } else {
                        item {
                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                val columns = scheduleColumns(maxWidth.value, LocalDensity.current.fontScale)
                                val cellWidth = (maxWidth - C1Spacing.sm * (columns - 1)) / columns
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    maxItemsInEachRow = columns,
                                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                                ) {
                                    (1..7).forEach { day ->
                                        val slots = byDay[day].orEmpty()
                                        C1SurfaceCard(
                                            modifier = Modifier.width(cellWidth),
                                            containerColor = MaterialTheme.colorScheme.surface
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                                Text(
                                                    DayOfWeek.of(day).getDisplayName(JavaTextStyle.SHORT, locale),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (slots.isEmpty()) {
                                                    Text(stringResource(R.string.timetable_no_classes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                } else {
                                                    slots.forEach { slot ->
                                                        val change = uiState.todayClassStatuses[slot.id]?.takeIf { day == today.dayOfWeek.value }
                                                        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                            Text(stringResource(R.string.att2_time_range, slot.startTime, slot.endTime),
                                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                                textDecoration = if (change?.kind == ClassStatusKind.CANCELLED ||
                                                                    change?.kind == ClassStatusKind.DELAYED) TextDecoration.LineThrough else null,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                            Text(slot.subjectName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                                            if (change != null) ClassStatusChips(change, fallbackRoom = slot.roomNumber,
                                                                fallbackTime = slot.startTime)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item("reminders") { ReminderLeadTimeCard(uiState.profile.reminderLeadMinutes, onUpdateReminderMinutes) }
                }
                item("sync") { C1FreshnessNote(updatedAtMillis = lastSyncedAtMillis) }
            }
        }
    }
    val sheetSlot = statusSheetSlot
    if (sheetSlot != null && canPublishStatus && sheetSlot.dayOfWeek == today.dayOfWeek.value) {
        ClassStatusSheet(
            status = uiState.todayClassStatuses[sheetSlot.id],
            onSelect = { kind, newRoom, newStartTime, note ->
                onPublishClassStatus(sheetSlot.id, kind, newRoom, newStartTime, note)
            },
            onDismiss = { statusSheetSlot = null }
        )
    }
}

private const val CALENDAR_PAGE_COUNT = 1200
private const val CALENDAR_BASE_PAGE = 600
private val CALENDAR_CELL_HEIGHT = 48.dp

private fun calendarTypeOf(raw: String): String = raw.uppercase().let {
    if (it == "EXAM" || it == "DEADLINE" || it == "HOLIDAY") it else "OTHER"
}

@Composable
private fun calendarTypeColor(type: String): Color = when (type) {
    "EXAM" -> MaterialTheme.colorScheme.error
    "DEADLINE" -> MaterialTheme.colorScheme.tertiary
    "HOLIDAY" -> MaterialTheme.colorScheme.tertiary
    else -> extendedColors.info
}

@Composable
private fun calendarTypeLabel(type: String): String = stringResource(
    when (type) {
        "EXAM" -> R.string.cal_type_exam
        "DEADLINE" -> R.string.cal_type_deadline
        "HOLIDAY" -> R.string.cal_type_holiday
        else -> R.string.cal_type_other
    }
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AcademicCalendarMonthGrid(
    events: List<CalendarItem>,
    attendance: Map<String, List<AttendanceLogItem>>,
    uiState: CoreUiState,
    onSetStatus: ((ClassOccurrence, AttendanceStatus?) -> Unit)?,
    scopeLabel: String,
    selectedDay: LocalDate,
    onChooseDate: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onDownloadNoticeAttachment: suspend (String) -> Result<ByteArray>
) {
    val locale = LocalConfiguration.current.locales[0]
    val reducedMotion = LocalReducedMotion.current
    val today by produceState(initialValue = LocalDate.now(TIMETABLE_CAMPUS_ZONE)) {
        while (true) {
            delay(60_000)
            value = LocalDate.now(TIMETABLE_CAMPUS_ZONE)
        }
    }
    val baseMonth = remember { YearMonth.from(today) }
    val currentMonth = YearMonth.from(today)
    val haptics = rememberC1Haptics()
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = CALENDAR_BASE_PAGE + ChronoUnit.MONTHS.between(baseMonth, YearMonth.from(selectedDay)).toInt(),
        pageCount = { CALENDAR_PAGE_COUNT }
    )
    val selectedDateText = selectedDay.toString()
    var activeTypesText by rememberSaveable { mutableStateOf("") }
    var selectedEventId by rememberSaveable { mutableStateOf<String?>(null) }

    val visibleMonth = baseMonth.plusMonths((pagerState.currentPage - CALENDAR_BASE_PAGE).toLong())
    val selectedDate = selectedDay
    LaunchedEffect(selectedDay) {
        val target = CALENDAR_BASE_PAGE + ChronoUnit.MONTHS.between(baseMonth, YearMonth.from(selectedDay)).toInt()
        if (!pagerState.isScrollInProgress && target != pagerState.currentPage && target in 0 until CALENDAR_PAGE_COUNT) {
            pagerState.scrollToPage(target)
        }
    }
    val latestDay by androidx.compose.runtime.rememberUpdatedState(selectedDay)
    LaunchedEffect(pagerState, today, baseMonth) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (pagerState.isScrollInProgress) return@collect
            val month = baseMonth.plusMonths((page - CALENDAR_BASE_PAGE).toLong())
            if (YearMonth.from(latestDay) != month) {
                onChooseDate(if (month == currentMonth) today else month.atDay(1))
            }
        }
    }

    val filtered = remember(events, activeTypesText) {
        val active = activeTypesText.split(',').filter { it.isNotBlank() }.toSet()
        if (active.isEmpty()) events else events.filter { calendarTypeOf(it.eventType) in active }
    }
    val byDate = remember(filtered) { filtered.groupBy { it.eventDateIso.take(10) } }
    val monthKey = visibleMonth.toString()
    val typeCounts = remember(events, monthKey) {
        events.filter { it.eventDateIso.startsWith(monthKey) }
            .groupingBy { calendarTypeOf(it.eventType) }
            .eachCount()
    }
    val activeTypes = remember(activeTypesText) {
        activeTypesText.split(',').filter { it.isNotBlank() }.toSet()
    }
    val selectedEvents = byDate[selectedDateText].orEmpty()
    val upcoming = remember(filtered, selectedDateText) {
        filtered.filter { it.eventDateIso.take(10) > selectedDateText }
            .sortedBy { it.eventDateIso }
            .take(2)
    }

    fun goToPage(page: Int) {
        val target = page.coerceIn(0, CALENDAR_PAGE_COUNT - 1)
        scope.launch {
            if (reducedMotion) pagerState.scrollToPage(target) else pagerState.animateScrollToPage(target)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        if (scopeLabel.isNotBlank()) {
            Text(scopeLabel, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        // Month navigation
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                visibleMonth.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (visibleMonth != currentMonth || selectedDateText != today.toString()) {
                TextButton(
                    onClick = {
                        onChooseDate(today)
                        goToPage(CALENDAR_BASE_PAGE + ChronoUnit.MONTHS.between(baseMonth, currentMonth).toInt())
                    }
                ) { Text(stringResource(R.string.cal_today), fontWeight = FontWeight.SemiBold) }
            }
            IconButton(onClick = { goToPage(pagerState.currentPage - 1) }) {
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = stringResource(R.string.cal_prev_month),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(onClick = { goToPage(pagerState.currentPage + 1) }) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = stringResource(R.string.cal_next_month),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Filters double as legend + monthly counts
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            C1FilterChip(
                label = stringResource(R.string.cal_filter_all),
                selected = activeTypes.isEmpty(),
                onClick = { activeTypesText = "" }
            )
            val chipTypes = buildList {
                add("EXAM"); add("DEADLINE"); add("HOLIDAY")
                if ((typeCounts["OTHER"] ?: 0) > 0 || "OTHER" in activeTypes) add("OTHER")
            }
            chipTypes.forEach { type ->
                val count = typeCounts[type] ?: 0
                val label = calendarTypeLabel(type)
                C1FilterChip(
                    label = if (count > 0) "$label $count" else label,
                    selected = type in activeTypes,
                    onClick = {
                        val next = if (type in activeTypes) activeTypes - type else activeTypes + type
                        activeTypesText = next.joinToString(",")
                    }
                )
            }
        }

        val calendar: @Composable () -> Unit = {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Keep the 48dp floor without a horizontal scroller fighting the month pager.
                val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                val cell = maxOf(CALENDAR_CELL_HEIGHT, 30.dp * scale)
                val seven = maxWidth >= cell * 7
                val columns = if (seven) 7 else (maxWidth / cell).toInt().coerceIn(1, 4)
                val rows = if (seven) 6 else (31 + columns - 1) / columns
                val height = if (seven) maxOf(cell, 34.dp * scale) else maxOf(68.dp, 54.dp * scale)
                Column {
                    if (seven) Row(Modifier.fillMaxWidth()) {
                        repeat(7) { day ->
                            Box(Modifier.weight(1f).heightIn(min = 28.dp),
                                contentAlignment = Alignment.Center) {
                                Text(DayOfWeek.MONDAY.plus(day.toLong()).getDisplayName(JavaTextStyle.NARROW, locale),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth().height(height * rows)) { page ->
                        CalendarMonthPage(
                            month = baseMonth.plusMonths((page - CALENDAR_BASE_PAGE).toLong()),
                            today = today, columns = columns, rows = rows,
                            selectedDateText = selectedDateText, byDate = byDate, attendance = attendance,
                            onSelect = { date ->
                                haptics.tick()
                                onChooseDate(date)
                            }
                        )
                    }
                }
            }
        }
        val agenda: @Composable () -> Unit = {
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .clip(C1Radius.md).background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(role = Role.Button) { onOpenDay(selectedDate) }
                    .padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    Text(selectedDate.format(DateTimeFormatter.ofPattern("EEE, d MMM", locale)),
                        Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(stringResource(R.string.river_day_schedule), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Icon(Icons.Default.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (reducedMotion) Modifier else Modifier.animateContentSize(tween(C1Motion.normalMillis))),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                if (uiState.isLoading) {
                    C1SkeletonRows(rows = 3)
                } else if (events.isEmpty() && attendance[selectedDateText].isNullOrEmpty() && uiState.allTimetableSlots.isEmpty()) {
                    C1EmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = stringResource(R.string.cal_empty_title),
                        message = stringResource(R.string.cal_empty_message),
                        modifier = Modifier.fillMaxWidth().padding(vertical = C1Spacing.lg)
                    )
                } else {
                    if (selectedEvents.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = C1Radius.card,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column {
                                selectedEvents.forEachIndexed { index, event ->
                                    if (index > 0) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                    AcademicCalendarAgendaRow(event = event, onClick = { selectedEventId = event.id })
                                }
                            }
                        }
                    }

                    CalendarClasses(uiState, selectedDate, today, attendance[selectedDateText].orEmpty(), onSetStatus)
                    if (selectedEvents.isEmpty()) {
                        Text(stringResource(R.string.cal_nothing_scheduled),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (upcoming.isNotEmpty()) {
                        Text(
                            stringResource(R.string.cal_up_next),
                            modifier = Modifier.padding(top = C1Spacing.sm),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = C1Radius.card,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column {
                                upcoming.forEachIndexed { index, event ->
                                    if (index > 0) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                    AcademicCalendarUpcomingRow(
                                        event = event,
                                        today = today,
                                        onClick = {
                                            val date = runCatching {
                                                LocalDate.parse(event.eventDateIso.take(10))
                                            }.getOrNull()
                                            if (date != null) {
                                                haptics.tick()
                                                onChooseDate(date)
                                                selectedEventId = event.id
                                                goToPage(
                                                    CALENDAR_BASE_PAGE + ChronoUnit.MONTHS
                                                        .between(baseMonth, YearMonth.from(date)).toInt()
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 700.dp && LocalDensity.current.fontScale <= 1.3f) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.xl)) {
                    Column(Modifier.weight(1.1f)) { calendar() }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) { agenda() }
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    calendar()
                    agenda()
                }
            }
        }
    }

    events.firstOrNull { it.id == selectedEventId }?.let { event ->
        val type = calendarTypeOf(event.eventType)
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current
        val unavailable = stringResource(R.string.cal_source_unavailable)
        val source = event.sourceUrl.ifBlank { event.sourcePageUrl }
        val pdfSource = officialPdfUrl(event.sourceUrl) ?: officialPdfUrl(event.sourcePageUrl)
        var pdfBytes by remember(event.id) { mutableStateOf<ByteArray?>(null) }
        var pdfLoading by remember(event.id) { mutableStateOf(false) }
        var pdfFailed by remember(event.id) { mutableStateOf(false) }
        val uri = remember(source) { runCatching { Uri.parse(source) }.getOrNull() }
        val canOpenSource = uri?.scheme.equals("https", ignoreCase = true) && !uri?.host.isNullOrBlank()
        AlertDialog(
            onDismissRequest = { selectedEventId = null },
            title = { Text(calendarTypeLabel(type)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    Text(event.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        event.eventDateIso.take(10),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (event.description.isNotBlank()) {
                        Text(event.description, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (pdfSource != null) {
                        TextButton(enabled = !pdfLoading, onClick = {
                            pdfLoading = true
                            pdfFailed = false
                            scope.launch {
                                try {
                                    pdfBytes = onDownloadNoticeAttachment(pdfSource).getOrThrow()
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    pdfFailed = true
                                } finally {
                                    pdfLoading = false
                                }
                            }
                        }) { Text(stringResource(if (pdfLoading) R.string.notice_loading_pdf else R.string.notice_view_pdf)) }
                        if (pdfFailed) Text(stringResource(R.string.notice_pdf_download_failed), color = MaterialTheme.colorScheme.error)
                    }
                    val scope = listOfNotNull(
                        event.courseName.takeIf { it.isNotBlank() },
                        event.semester?.let { stringResource(R.string.cal_semester, it) }
                    ).joinToString(" · ")
                    Text(
                        scope.ifBlank { stringResource(R.string.cal_university_wide) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedEventId = null }) { Text(stringResource(R.string.cal_close)) }
            },
            dismissButton = {
                if (canOpenSource) TextButton(onClick = {
                    runCatching { uriHandler.openUri(source) }
                        .onFailure { Toast.makeText(context, unavailable, Toast.LENGTH_SHORT).show() }
                }) { Text(stringResource(R.string.cal_open_source)) }
            }
        )
        pdfBytes?.let { NoticePdfViewerDialog(it, event.title) { pdfBytes = null } }
    }
}

@Composable
private fun CalendarClasses(
    state: CoreUiState, date: LocalDate, today: LocalDate, logs: List<AttendanceLogItem>,
    onSetStatus: ((ClassOccurrence, AttendanceStatus?) -> Unit)?
) {
    val now by produceState(java.time.LocalDateTime.now(TIMETABLE_CAMPUS_ZONE), date) {
        while (date == today) {
            value = java.time.LocalDateTime.now(TIMETABLE_CAMPUS_ZONE)
            delay(60_000)
        }
    }
    // A recurring timetable is not evidence of classes in a previous term.
    val editable = onSetStatus != null && date <= today &&
        date >= today.minusDays(AttendanceCheckIn.WINDOW_DAYS.toLong())
    val classes = remember(state.allTimetableSlots, state.profile.selectedSubjectIds, date, logs, now, editable) {
        if (date < today && !editable) emptyList() else AttendanceCheckIn.occurrencesOn(
            date, state.allTimetableSlots, state.profile.selectedSubjectIds.toSet(), logs, now)
    }
    val unmatched = logs.filter { log -> classes.none { it.backingLogId == log.id } }
    if (classes.isEmpty() && unmatched.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        Text(stringResource(if (editable || logs.isNotEmpty()) R.string.nav_attendance else R.string.day_schedule),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (logs.isNotEmpty()) Text(attendanceSummaryText(logs), style = MaterialTheme.typography.bodyMedium)
        classes.forEach { occurrence ->
            if (editable && onSetStatus != null) {
                ClassCheckInRow(occurrence, isOngoing(occurrence, now)) { onSetStatus(occurrence, it) }
            } else {
                Text("${occurrence.slot.startTime} · ${occurrence.slot.subjectName}")
            }
        }
        unmatched.forEach { log ->
            val name = state.subjectInsights.firstOrNull { it.summary.subjectId == log.subjectId }
                ?.summary?.subjectName ?: state.allTimetableSlots.firstOrNull { it.subjectId == log.subjectId }
                ?.subjectName ?: stringResource(R.string.att2_extra_class)
            Text(listOfNotNull(name, slotTimeLabel(log.slotId), statusLabel(log.status)).joinToString(" · "))
        }
    }
}

@Composable
private fun CalendarMonthPage(
    month: YearMonth,
    today: LocalDate,
    columns: Int,
    rows: Int,
    selectedDateText: String,
    byDate: Map<String, List<CalendarItem>>,
    attendance: Map<String, List<AttendanceLogItem>>,
    onSelect: (LocalDate) -> Unit
) {
    val leading = if (columns == 7) month.atDay(1).dayOfWeek.value - 1 else 0 // Monday-first
    val days = month.lengthOfMonth()
    // Always 6 rows so the card never changes height between months.
    Column(modifier = Modifier.fillMaxSize()) {
        repeat(rows) { week ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                repeat(columns) { weekday ->
                    val number = week * columns + weekday - leading + 1
                    if (number !in 1..days) {
                        Spacer(Modifier.weight(1f).fillMaxHeight())
                    } else {
                        val date = month.atDay(number)
                        CalendarDayCell(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            date = date, showWeekday = columns < 7,
                            isToday = date == today,
                            isSelected = date.toString() == selectedDateText,
                            dayEvents = byDate[date.toString()].orEmpty(),
                            logs = attendance[date.toString()].orEmpty(),
                            onClick = { onSelect(date) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    showWeekday: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    dayEvents: List<CalendarItem>,
    logs: List<AttendanceLogItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    val types = remember(dayEvents) { dayEvents.map { calendarTypeOf(it.eventType) }.distinct() }
    val isHoliday = "HOLIDAY" in types
    val isWeekend = date.dayOfWeek.value >= 6

    val circleColor = when {
        isToday -> MaterialTheme.colorScheme.primary
        isHoliday -> MaterialTheme.colorScheme.tertiaryContainer
        "EXAM" in types -> MaterialTheme.colorScheme.errorContainer
        "DEADLINE" in types -> MaterialTheme.colorScheme.primaryContainer
        types.isNotEmpty() -> MaterialTheme.colorScheme.secondaryContainer
        else -> Color.Transparent
    }
    val numberColor = when {
        isToday -> MaterialTheme.colorScheme.onPrimary
        isHoliday -> MaterialTheme.colorScheme.onTertiaryContainer
        "EXAM" in types -> MaterialTheme.colorScheme.onErrorContainer
        "DEADLINE" in types -> MaterialTheme.colorScheme.onPrimaryContainer
        types.isNotEmpty() -> MaterialTheme.colorScheme.onSecondaryContainer
        isWeekend -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }

    val dateLabel = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale))
    val eventsLabel = if (dayEvents.isEmpty()) null
    else pluralStringResource(R.plurals.cal_event_count, dayEvents.size, dayEvents.size)
    val todayLabel = if (isToday) stringResource(R.string.cal_today) else null
    val labels = types.map { calendarTypeLabel(it) }.joinToString(", ").ifBlank { null }
    val logLabel = if (logs.isEmpty()) null else attendanceSummaryText(logs)
    val description = listOfNotNull(dateLabel, eventsLabel, labels, todayLabel, logLabel).joinToString(", ")

    Box(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                selected = isSelected
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.clearAndSetSemantics { }.toggleSquash(isSelected),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showWeekday) Text(date.dayOfWeek.getDisplayName(JavaTextStyle.NARROW, locale),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(
                modifier = Modifier
                    .size(maxOf(36.dp, 26.dp * LocalDensity.current.fontScale))
                    .clip(CircleShape)
                    .background(circleColor)
                    .then(
                        if (isSelected && !isToday) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = numberColor,
                    fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Medium
                )
            }
            Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (types.any { it != "HOLIDAY" }) {
                    Box(Modifier.size(5.dp).background(calendarTypeColor(types.first { it != "HOLIDAY" }), CircleShape))
                }
                logs.map { it.status }.distinct().forEach { status ->
                    val ink = when (status) {
                        AttendanceStatus.PRESENT -> extendedColors.success
                        AttendanceStatus.ABSENT -> MaterialTheme.colorScheme.error
                        AttendanceStatus.CANCELLED -> MaterialTheme.colorScheme.outline
                    }
                    Box(Modifier.width(7.dp).height(4.dp).background(ink, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun AcademicCalendarAgendaRow(event: CalendarItem, onClick: () -> Unit) {
    val type = calendarTypeOf(event.eventType)
    val accent = calendarTypeColor(type)
    val semesterText = event.semester?.let { stringResource(R.string.cal_semester, it) }
    val scope = listOfNotNull(event.courseName.takeIf { it.isNotBlank() }, semesterText)
        .joinToString(" · ")
        .ifBlank { stringResource(R.string.cal_university_wide) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = C1Spacing.md, vertical = C1Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Box(
            modifier = Modifier.width(4.dp).fillMaxHeight()
                .clip(CircleShape).background(accent)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    calendarTypeLabel(type),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                C1StatusChip(
                    text = stringResource(
                        if (event.isOfficial) R.string.cal_official else R.string.cal_campus
                    ),
                    tone = if (event.isOfficial) C1Tone.SUCCESS else C1Tone.NEUTRAL
                )
            }
            Text(
                event.title,
                modifier = if (type == "HOLIDAY") Modifier
                    .fillMaxWidth()
                    .clip(C1Radius.sm)
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(C1Spacing.sm) else Modifier,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (type == "HOLIDAY") MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onSurface
            )
            Text(
                scope,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (event.description.isNotBlank()) {
                Text(
                    event.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AcademicCalendarUpcomingRow(
    event: CalendarItem,
    today: LocalDate,
    onClick: () -> Unit
) {
    val locale = Locale.getDefault()
    val date = runCatching { LocalDate.parse(event.eventDateIso.take(10)) }.getOrNull()
    val type = calendarTypeOf(event.eventType)
    val daysAway = date?.let { ChronoUnit.DAYS.between(today, it) }
    val relative = when {
        daysAway == null -> null
        daysAway == 0L -> stringResource(R.string.cal_rel_today)
        daysAway == 1L -> stringResource(R.string.cal_rel_tomorrow)
        daysAway in 2L..60L -> stringResource(R.string.cal_rel_in_days, daysAway.toInt())
        else -> null
    }
    val typeLabel = calendarTypeLabel(type)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = C1Spacing.md, vertical = C1Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.width(44.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                date?.dayOfMonth?.toString() ?: "—",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                date?.format(DateTimeFormatter.ofPattern("MMM", locale)).orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
        ) {
            Text(
                event.title,
                modifier = if (type == "HOLIDAY") Modifier
                    .fillMaxWidth()
                    .clip(C1Radius.sm)
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(C1Spacing.sm) else Modifier,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (type == "HOLIDAY") MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                maxLines = 2
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs + 2.dp)
            ) {
                Text(
                    listOfNotNull(typeLabel, relative).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderLeadTimeCard(
    reminderLeadMinutes: Int,
    onUpdateReminderMinutes: (Int) -> Unit
) {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(C1Spacing.lg),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(C1Spacing.sm))
                Text(
                    text = stringResource(R.string.reminder_lead_time, reminderLeadMinutes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(C1Spacing.sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                listOf(15, 30, 60).forEach { mins ->
                    `in`.campusone.app.ui.components.C1FilterChip(
                        selected = reminderLeadMinutes == mins,
                        onClick = { onUpdateReminderMinutes(mins) },
                        label = stringResource(R.string.timetable_reminder_before, mins)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptySchedule(
    title: String,
    message: String
) {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        C1EmptyState(
            icon = Icons.Default.Schedule,
            title = title,
            message = message,
            actionLabel = null,
            onAction = null
        )
    }
}

@Composable
internal fun TimetableSlotCard(
    slot: TimetableSlot,
    evaluated: EvaluatedSlot?,
    status: ClassStatus? = null,
    onEditStatus: (() -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val cancelled = status?.kind == ClassStatusKind.CANCELLED
    val delayed = status?.kind == ClassStatusKind.DELAYED
    val live = !cancelled && !delayed && evaluated?.state == SlotLiveState.ONGOING
    val next = !cancelled && !delayed && evaluated?.state == SlotLiveState.UP_NEXT
    val accent = when {
        cancelled -> scheme.error
        next || live || delayed -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    val time = stringResource(R.string.att2_time_range, slot.startTime, slot.endTime)
    val meta = listOfNotNull(slot.subjectCode, slot.roomNumber.takeUnless {
        status?.kind == ClassStatusKind.ROOM_CHANGED
    }).filter { it.isNotBlank() }.joinToString(" · ")
    val background by animateColorAsState(
        if (live) scheme.primaryContainer else Color.Transparent,
        if (LocalReducedMotion.current) snap() else tween(C1Motion.normalMillis),
        label = "classInSession"
    )
    Row(Modifier.fillMaxWidth().clip(C1Radius.md).background(background),
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        Column(Modifier.weight(1f).padding(start = if (live) C1Spacing.md else 0.dp, top = C1Spacing.sm,
            bottom = C1Spacing.md), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(time, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = if (live) scheme.onPrimaryContainer else accent, fontWeight = FontWeight.SemiBold,
                textDecoration = if (cancelled || delayed) TextDecoration.LineThrough else null)
            Text(slot.subjectName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                color = if (live) scheme.onPrimaryContainer else scheme.onSurface,
                textDecoration = if (cancelled) TextDecoration.LineThrough else null)
            if (meta.isNotBlank()) Text(meta, color = if (live) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
            if (status != null) ClassStatusChips(status, fallbackRoom = slot.roomNumber, fallbackTime = slot.startTime)
            if (evaluated != null && !cancelled && !delayed) {
                SlotStateLabel(evaluated, if (live) scheme.onPrimaryContainer else accent)
            }
        }
        if (onEditStatus != null) {
            val description = stringResource(R.string.river_update_class, slot.subjectName)
            TextButton(onClick = onEditStatus, modifier = Modifier.heightIn(min = 48.dp)
                .semantics { contentDescription = description }) {
                Text(stringResource(R.string.river_change), style = MaterialTheme.typography.labelLarge,
                    color = if (live) scheme.onPrimaryContainer else scheme.primary)
            }
        }
    }
    if (!live) HorizontalDivider(color = scheme.outlineVariant)
}

@Composable
private fun SlotStateLabel(evaluated: EvaluatedSlot, ink: Color) {
    val state = when (evaluated.state) {
        SlotLiveState.ONGOING -> stringResource(R.string.ongoing_class_badge) + " · " +
            stringResource(R.string.timetable_minutes_left, evaluated.minutesRemaining?.toInt() ?: 0)
        SlotLiveState.UP_NEXT -> stringResource(R.string.next_class_badge) + " · " +
            stringResource(R.string.timetable_starts_in, evaluated.minutesUntilStart?.toInt() ?: 0)
        SlotLiveState.COMPLETED -> stringResource(R.string.timetable_completed)
        SlotLiveState.UPCOMING_LATER -> stringResource(R.string.timetable_starts_in, evaluated.minutesUntilStart?.toInt() ?: 0)
    }
    Text(state, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = ink)
}
