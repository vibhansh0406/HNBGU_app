package `in`.campusone.app.ui.screens
import android.net.Uri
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.AcademicCalendarEventEntity
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import `in`.campusone.app.domain.usecase.SlotLiveState
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(
    uiState: CoreUiState,
    onUpdateReminderMinutes: (Int) -> Unit,
    onRefresh: () -> Unit,
    isRefreshing: Boolean = false,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedDayOfWeek by rememberSaveable {
        mutableIntStateOf(LocalDate.now().dayOfWeek.value)
    }

    val locale = Locale.getDefault()
    val todayLabel = remember { LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) }
    val availableDays: List<Int> = uiState.allTimetableSlots
        .map { it.dayOfWeek }
        .filter { it in 1..7 }
        .distinct()
        .sorted()
    val scopeLabel = remember(uiState.profile) {
        listOfNotNull(
            uiState.profile.courseName.takeIf { it.isNotBlank() },
            uiState.profile.semester.takeIf { it > 0 }?.let { "Semester $it" },
            uiState.profile.section.takeIf { it.isNotBlank() }?.let { "Section $it" }
        ).joinToString(" · ")
    }
    val listState = rememberLazyListState()

    LaunchedEffect(availableDays.size, availableDays.hashCode()) {
        if (availableDays.isNotEmpty() && selectedDayOfWeek !in availableDays) {
            selectedDayOfWeek = availableDays.first()
        }
    }

    Scaffold(
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .c1ScreenBackground()
                .padding(innerPadding)
        ) {
            FlagshipAppHeader(
                campusName = uiState.profile.collegeName,
                userName = uiState.profile.name,
                avatarUrl = uiState.avatarUrl,
                onNotifications = onOpenNotifications,
                onProfile = onOpenProfile
            )
            // Tab row
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 0.dp
            ) {
                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    modifier = Modifier.padding(horizontal = C1Spacing.sm),
                    edgePadding = C1Spacing.sm,
                    divider = {}
                ) {
                    listOf("Today", "Schedule", "Weekly", "Grid", "Calendar").forEachIndexed { index, label ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                        )
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = C1Spacing.lg),
                contentPadding = PaddingValues(top = C1Spacing.lg, bottom = C1Spacing.xxxl),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
            if (selectedTab != 4) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    FlagshipPageTitle(
                        title = "Academic timetable",
                        subtitle = scopeLabel.ifBlank { "Your published weekly class plan" }
                    )
                    if (selectedTab == 0) {
                    FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(stringResource(R.string.timetable_today_glance), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                Text(
                                    if (uiState.todaySchedule.isEmpty()) "No classes scheduled today" else "${uiState.todaySchedule.size} classes on your plan",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    if (uiState.allTimetableSlots.isEmpty()) "Your timetable will appear here after it is published." else "Class times and venues are shown from your saved timetable.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                )
                            }
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(30.dp))
                        }
                    }
                    }
                }
            }
            }

                if (selectedTab != 4) {
                    item {
                        ReminderLeadTimeCard(
                            reminderLeadMinutes = uiState.profile.reminderLeadMinutes,
                            onUpdateReminderMinutes = onUpdateReminderMinutes
                        )
                    }
                }

                    if (selectedTab == 4) {
                        val calendarEvents = uiState.academicCalendarEvents
                        item { AcademicCalendarMonthGrid(events = calendarEvents, scopeLabel = scopeLabel) }
                    } else if (selectedTab == 0) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = todayLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (uiState.todaySchedule.isNotEmpty()) {
                                    C1StatusChip(
                                        text = stringResource(R.string.timetable_classes_today, uiState.todaySchedule.size),
                                        tone = C1Tone.NEUTRAL
                                    )
                                }
                            }
                        }

                    if (uiState.todaySchedule.isEmpty()) {
                        item {
                            if (uiState.allTimetableSlots.isEmpty()) {
                                EmptySchedule(
                                    title = stringResource(R.string.timetable_not_published),
                                    message = stringResource(R.string.timetable_not_published_hint),
                                )
                            } else {
                                EmptySchedule(
                                    title = stringResource(R.string.timetable_no_classes_day),
                                    message = stringResource(R.string.no_more_classes_today)
                                )
                            }
                        }
                    } else {
                        items(uiState.todaySchedule, key = { it.slot.id }) { evaluated ->
                            TimetableSlotCard(slot = evaluated.slot, evaluated = evaluated)
                        }
                    }
                } else if (selectedTab == 1) {
                    val allSlots = uiState.allTimetableSlots
                        .sortedWith(compareBy<TimetableSlot> { it.dayOfWeek }.thenBy { it.startTime })
                    if (allSlots.isEmpty()) {
                        item {
                            EmptySchedule(
                                title = stringResource(R.string.timetable_not_published),
                                message = stringResource(R.string.timetable_not_published_hint)
                            )
                        }
                    } else {
                        allSlots.groupBy { it.dayOfWeek }.forEach { (day, slots) ->
                            item(key = "schedule_day_$day") {
                                Text(
                                    DayOfWeek.of(day).getDisplayName(JavaTextStyle.FULL, locale),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(slots, key = { "schedule_" + it.id }) { slot ->
                                TimetableSlotCard(slot = slot, evaluated = null)
                            }
                        }
                    }
                } else if (selectedTab == 2) {
                    if (availableDays.isNotEmpty()) {
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                availableDays.forEach { dayNum ->
                                    `in`.campusone.app.ui.components.C1FilterChip(
                                        selected = selectedDayOfWeek == dayNum,
                                        onClick = { selectedDayOfWeek = dayNum },
                                        label = DayOfWeek.of(dayNum)
                                            .getDisplayName(JavaTextStyle.SHORT, locale)
                                    )
                                }
                            }
                        }
                    }

                    val daySlots: List<TimetableSlot> = uiState.allTimetableSlots.filter { it.dayOfWeek == selectedDayOfWeek }
                    if (availableDays.isEmpty()) {
                        item {
                            EmptySchedule(
                                title = stringResource(R.string.timetable_not_published),
                                message = stringResource(R.string.timetable_not_published_hint),
                            )
                        }
                    } else if (daySlots.isEmpty()) {
                        item {
                            EmptySchedule(
                                title = stringResource(R.string.timetable_no_classes_day),
                                message = stringResource(R.string.timetable_day_empty_hint)
                            )
                        }
                    } else {
                        items(daySlots, key = { it.id }) { slot ->
                            TimetableSlotCard(slot = slot, evaluated = null)
                        }
                    }
                } else {
                    item {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            maxItemsInEachRow = 2,
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                        ) {
                            (1..7).forEach { day ->
                                val slots = uiState.allTimetableSlots.filter { it.dayOfWeek == day }.sortedBy { it.startTime }
                                C1SurfaceCard(
                                    modifier = Modifier.fillMaxWidth(0.48f),
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                        Text(
                                            DayOfWeek.of(day).getDisplayName(JavaTextStyle.SHORT, locale),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (slots.isEmpty()) {
                                            Text(stringResource(R.string.timetable_no_classes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else {
                                            slots.forEach { slot ->
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(slot.startTime + "–" + slot.endTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                                    Text(slot.subjectName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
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
        }
    }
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
    events: List<AcademicCalendarEventEntity>,
    scopeLabel: String
) {
    val locale = Locale.getDefault()
    val today by produceState(initialValue = LocalDate.now()) {
        while (true) {
            delay(60_000)
            value = LocalDate.now()
        }
    }
    val baseMonth = remember { YearMonth.from(today) }
    val currentMonth = YearMonth.from(today)
    val haptics = rememberC1Haptics()
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = CALENDAR_BASE_PAGE,
        pageCount = { CALENDAR_PAGE_COUNT }
    )
    var selectedDateText by rememberSaveable { mutableStateOf(today.toString()) }
    var activeTypesText by rememberSaveable { mutableStateOf("") }
    var selectedEventId by rememberSaveable { mutableStateOf<String?>(null) }

    val visibleMonth = baseMonth.plusMonths((pagerState.currentPage - CALENDAR_BASE_PAGE).toLong())
    val selectedDate = remember(selectedDateText) {
        runCatching { LocalDate.parse(selectedDateText) }.getOrNull()
    }

    // Swiping to another month moves the selection into that month.
    LaunchedEffect(pagerState, today) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val month = baseMonth.plusMonths((page - CALENDAR_BASE_PAGE).toLong())
            val selected = runCatching { LocalDate.parse(selectedDateText) }.getOrNull()
            if (selected == null || YearMonth.from(selected) != month) {
                selectedDateText = (if (month == currentMonth) today else month.atDay(1)).toString()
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
            .take(3)
    }

    fun goToPage(page: Int) {
        scope.launch { pagerState.animateScrollToPage(page.coerceIn(0, CALENDAR_PAGE_COUNT - 1)) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        // Title
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(
                stringResource(R.string.cal_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (scopeLabel.isNotBlank()) {
                Text(
                    scopeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        // Month navigation
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                visibleMonth.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (visibleMonth != currentMonth || selectedDateText != today.toString()) {
                TextButton(
                    onClick = {
                        selectedDateText = today.toString()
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

        // Month grid
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = C1Radius.card,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(horizontal = C1Spacing.sm, vertical = C1Spacing.sm)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (i in 0 until 7) {
                        Box(
                            modifier = Modifier.weight(1f).height(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                DayOfWeek.MONDAY.plus(i.toLong())
                                    .getDisplayName(JavaTextStyle.NARROW, locale),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth().height(CALENDAR_CELL_HEIGHT * 6)
                ) { page ->
                    CalendarMonthPage(
                        month = baseMonth.plusMonths((page - CALENDAR_BASE_PAGE).toLong()),
                        today = today,
                        selectedDateText = selectedDateText,
                        byDate = byDate,
                        onSelect = { date ->
                            haptics.tick()
                            selectedDateText = date.toString()
                        }
                    )
                }
            }
        }

        // Agenda
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(tween(C1Motion.normalMillis)),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            if (events.isEmpty()) {
                C1EmptyState(
                    icon = Icons.Default.CalendarMonth,
                    title = stringResource(R.string.cal_empty_title),
                    message = stringResource(R.string.cal_empty_message),
                    modifier = Modifier.fillMaxWidth().padding(vertical = C1Spacing.lg)
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = C1Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        selectedDate?.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)).orEmpty(),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (selectedEvents.isNotEmpty()) {
                        C1StatusChip(
                            text = pluralStringResource(
                                R.plurals.cal_item_count, selectedEvents.size, selectedEvents.size
                            ),
                            tone = C1Tone.NEUTRAL
                        )
                    }
                }

                if (selectedEvents.isEmpty()) {
                    Text(
                        stringResource(R.string.cal_nothing_scheduled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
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

                if (upcoming.isNotEmpty()) {
                    Text(
                        stringResource(R.string.cal_up_next),
                        modifier = Modifier.padding(top = C1Spacing.sm),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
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
                                            selectedDateText = date.toString()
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

    events.firstOrNull { it.id == selectedEventId }?.let { event ->
        val type = calendarTypeOf(event.eventType)
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current
        val unavailable = stringResource(R.string.cal_source_unavailable)
        val source = event.sourceUrl.ifBlank { event.sourcePageUrl }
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
    }
}

@Composable
private fun CalendarMonthPage(
    month: YearMonth,
    today: LocalDate,
    selectedDateText: String,
    byDate: Map<String, List<AcademicCalendarEventEntity>>,
    onSelect: (LocalDate) -> Unit
) {
    val leading = month.atDay(1).dayOfWeek.value - 1 // Monday-first
    val days = month.lengthOfMonth()
    // Always 6 rows so the card never changes height between months.
    Column(modifier = Modifier.fillMaxSize()) {
        repeat(6) { week ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f)) {
                repeat(7) { weekday ->
                    val number = week * 7 + weekday - leading + 1
                    if (number !in 1..days) {
                        Spacer(Modifier.weight(1f).fillMaxHeight())
                    } else {
                        val date = month.atDay(number)
                        CalendarDayCell(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            date = date,
                            isToday = date == today,
                            isSelected = date.toString() == selectedDateText,
                            dayEvents = byDate[date.toString()].orEmpty(),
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
    isToday: Boolean,
    isSelected: Boolean,
    dayEvents: List<AcademicCalendarEventEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = Locale.getDefault()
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

    val dateLabel = date.format(DateTimeFormatter.ofPattern("d MMMM", locale))
    val eventsLabel = if (dayEvents.isEmpty()) null
    else pluralStringResource(R.plurals.cal_event_count, dayEvents.size, dayEvents.size)
    val todayLabel = if (isToday) stringResource(R.string.cal_today) else null
    val description = listOfNotNull(dateLabel, eventsLabel, todayLabel).joinToString(", ")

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
            modifier = Modifier.clearAndSetSemantics { },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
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
                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun AcademicCalendarAgendaRow(event: AcademicCalendarEventEntity, onClick: () -> Unit) {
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
    event: AcademicCalendarEventEntity,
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
                fontWeight = FontWeight.Bold,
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
        Column(modifier = Modifier.padding(horizontal = C1Spacing.lg)) {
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
                listOf(5, 10, 15, 30).forEach { mins ->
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
private fun TimetableSlotCard(slot: TimetableSlot, evaluated: EvaluatedSlot?) {
    val highlighted = evaluated?.state == SlotLiveState.ONGOING || evaluated?.state == SlotLiveState.UP_NEXT

    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        borderColor = if (highlighted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(modifier = Modifier.padding(C1Spacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(C1Spacing.xs))
                Text(
                    text = "${slot.startTime} – ${slot.endTime}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = slot.subjectCode,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(C1Spacing.sm))
            Text(
                text = slot.subjectName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(C1Spacing.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(C1Spacing.xs))
                Text(
                    text = slot.roomNumber,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (evaluated != null) {
                Spacer(modifier = Modifier.height(C1Spacing.sm))
                SlotStateChip(evaluated = evaluated)
            }
        }
    }
}

@Composable
private fun SlotStateChip(evaluated: EvaluatedSlot) {
    when (evaluated.state) {
        SlotLiveState.ONGOING -> C1StatusChip(
            text = "${stringResource(R.string.ongoing_class_badge)} · " +
                    stringResource(R.string.timetable_minutes_left, evaluated.minutesRemaining?.toInt() ?: 0),
            tone = C1Tone.SUCCESS
        )
        SlotLiveState.UP_NEXT -> C1StatusChip(
            text = "${stringResource(R.string.next_class_badge)} · " +
                    stringResource(R.string.timetable_starts_in, evaluated.minutesUntilStart?.toInt() ?: 0),
            tone = C1Tone.WARNING
        )
        SlotLiveState.COMPLETED -> C1StatusChip(
            text = stringResource(R.string.timetable_completed),
            tone = C1Tone.NEUTRAL
        )
        SlotLiveState.UPCOMING_LATER -> C1StatusChip(
            text = stringResource(R.string.timetable_starts_in, evaluated.minutesUntilStart?.toInt() ?: 0),
            tone = C1Tone.INFO
        )
    }
}
