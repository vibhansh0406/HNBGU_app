package `in`.campusone.app.ui.screens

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
                        item {
                            FlagshipPageTitle(
                                title = "Academic calendar",
                                subtitle = listOf(
                                    scopeLabel.ifBlank { "Your programme calendar" },
                                    "University-wide dates included"
                                ).joinToString(" · ")
                            )
                        }
                        item { AcademicCalendarMonthGrid(events = calendarEvents) }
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
                                            Text("No classes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@Composable
private fun AcademicCalendarMonthGrid(events: List<AcademicCalendarEventEntity>) {
    val locale = Locale.getDefault()
    val today = LocalDate.now()
    var visibleMonthText by rememberSaveable { mutableStateOf(java.time.YearMonth.now().toString()) }
    var selectedDateText by rememberSaveable { mutableStateOf(today.toString()) }
    val month = remember(visibleMonthText) { java.time.YearMonth.parse(visibleMonthText) }
    val days = month.lengthOfMonth()
    val leading = month.atDay(1).dayOfWeek.value - 1
    val rows = (leading + days + 6) / 7
    val monthEvents = remember(events, visibleMonthText) {
        events.filter { it.eventDateIso.startsWith(visibleMonthText) }.sortedBy { it.eventDateIso }
    }
    val byDate = remember(monthEvents) { monthEvents.groupBy { it.eventDateIso } }
    val selectedEvents = byDate[selectedDateText].orEmpty()
    val upcoming = remember(events, today) {
        events.filter { it.eventDateIso >= today.toString() }.sortedBy { it.eventDateIso }
    }
    val agenda = if (selectedEvents.isNotEmpty()) selectedEvents else upcoming.take(4)
    val selectedDate = remember(selectedDateText) { runCatching { LocalDate.parse(selectedDateText) }.getOrNull() }
    val examCount = monthEvents.count { it.eventType.equals("EXAM", true) }
    val deadlineCount = monthEvents.count { it.eventType.equals("DEADLINE", true) }
    val holidayCount = monthEvents.count { it.eventType.equals("HOLIDAY", true) }

    fun moveMonth(delta: Long) {
        val next = month.plusMonths(delta)
        visibleMonthText = next.toString()
        selectedDateText = next.atDay((selectedDate?.dayOfMonth ?: 1).coerceAtMost(next.lengthOfMonth())).toString()
    }

    Column(
        modifier = Modifier.fillMaxWidth().animateContentSize().pointerInput(visibleMonthText) {
            var drag = 0f
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, amount -> drag += amount; change.consume() },
                onDragEnd = {
                    if (drag > 72f) moveMonth(-1) else if (drag < -72f) moveMonth(1)
                    drag = 0f
                }
            )
        },
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        C1SurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentPadding = PaddingValues(C1Spacing.lg)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text("YOUR ACADEMIC TIMELINE", style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)),
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            if (monthEvents.isEmpty()) "No dated updates this month"
                            else "${monthEvents.size} dated updates in your programme",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        )
                    }
                    IconButton(onClick = { moveMonth(-1) }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    IconButton(onClick = { moveMonth(1) }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next month",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Text("EXAMS $examCount", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("DEADLINES $deadlineCount", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text("HOLIDAYS $holidayCount", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }

        C1SurfaceCard(
            modifier = Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surface,
            contentPadding = PaddingValues(C1Spacing.sm)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                Row(Modifier.fillMaxWidth()) {
                    listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN").forEach { day ->
                        Box(Modifier.weight(1f).height(28.dp), contentAlignment = Alignment.Center) {
                            Text(day, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                repeat(rows) { week ->
                    Row(Modifier.fillMaxWidth()) {
                        repeat(7) { weekday ->
                            val number = week * 7 + weekday - leading + 1
                            if (number !in 1..days) {
                                Box(Modifier.weight(1f).height(58.dp))
                            } else {
                                val date = month.atDay(number)
                                val key = date.toString()
                                val selected = selectedDateText == key
                                val isToday = today == date
                                val dateEvents = byDate[key].orEmpty()
                                val bgTarget = when {
                                    selected -> MaterialTheme.colorScheme.primary
                                    isToday -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.surface
                                }
                                val fgTarget = when {
                                    selected -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                val bg by animateColorAsState(bgTarget, tween(180), label = "calendar-day-bg")
                                val fg by animateColorAsState(fgTarget, tween(180), label = "calendar-day-fg")
                                val types = dateEvents.map { it.eventType.uppercase() }.distinct().take(3)
                                Column(
                                    Modifier.weight(1f).padding(2.dp).height(58.dp).clip(RoundedCornerShape(11.dp))
                                        .background(bg).clickable { selectedDateText = key }
                                        .padding(vertical = 7.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(number.toString(), style = MaterialTheme.typography.titleSmall,
                                        color = fg, fontWeight = if (selected || isToday) FontWeight.ExtraBold else FontWeight.Medium)
                                    Row(Modifier.height(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        types.forEach { type ->
                                            val color = when (type) {
                                                "EXAM" -> MaterialTheme.colorScheme.error
                                                "HOLIDAY" -> Color.Yellow
                                                "DEADLINE" -> MaterialTheme.colorScheme.tertiary
                                                else -> MaterialTheme.colorScheme.primary
                                            }
                                            Box(Modifier.width(if (types.size == 1) 18.dp else 9.dp).height(3.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (selected) MaterialTheme.colorScheme.onPrimary else color))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (selectedEvents.isNotEmpty()) "ON THIS DAY" else "COMING UP",
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary)
            Text(
                if (selectedEvents.isNotEmpty())
                    selectedDate?.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)) ?: selectedDateText
                else "Your next academic dates",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
            )
        }
        if (agenda.isEmpty()) {
            C1SurfaceCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    Text("Nothing scheduled", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("New official dates for your programme will appear here when they are published.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            agenda.forEach { AcademicCalendarEventCard(it) }
        }
    }
}

@Composable
private fun AcademicCalendarEventCard(event: AcademicCalendarEventEntity) {
    val date = runCatching { LocalDate.parse(event.eventDateIso) }.getOrNull()
    val day = date?.dayOfMonth?.toString() ?: "—"
    val month = date?.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault()))?.uppercase() ?: ""
    val semester = event.semester?.let { "Semester $it" }
    val scope = listOfNotNull(event.courseName.takeIf { it.isNotBlank() }, semester)
        .joinToString(" · ").ifBlank { "University-wide" }
    val type = event.eventType.uppercase()
    val holiday = type == "HOLIDAY"
    val rail = when (type) {
        "EXAM" -> MaterialTheme.colorScheme.error
        "HOLIDAY" -> Color.Yellow
        "DEADLINE" -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val tone = when (type) {
        "HOLIDAY", "EXAM" -> C1Tone.WARNING
        "DEADLINE" -> C1Tone.DANGER
        else -> C1Tone.INFO
    }
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surface,
        contentPadding = PaddingValues(C1Spacing.md)
    ) {
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
            verticalAlignment = Alignment.Top
        ) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.width(52.dp).padding(vertical = C1Spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(day, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(month, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(type.replace('_', ' '), style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold, color = rail)
                    C1StatusChip(text = if (event.isOfficial) "OFFICIAL" else "CAMPUS", tone = tone)
                }
                if (holiday) {
                    Surface(color = Color(0xFF25291F), shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        Text(event.title, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold, color = Color.Yellow,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = C1Spacing.sm, vertical = C1Spacing.xs))
                    }
                } else {
                    Text(event.title, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Text(scope, style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (event.description.isNotBlank()) {
                    Text(event.description, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("SOURCE-VERIFIED ACADEMIC DATE", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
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
