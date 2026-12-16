package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.rememberTitleCollapse
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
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
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    isRefreshing: Boolean = false
) {
    // 0 Today · 1 Schedule · 2 Weekly · 3 Grid · 4 Calendar
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedDayOfWeek by rememberSaveable {
        mutableIntStateOf(LocalDate.now().dayOfWeek.value)
    }

    val locale = Locale.getDefault()
    val today = LocalDate.now()
    val todayLabel = remember(today) {
        today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    }
    val availableDays = uiState.allTimetableSlots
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
    val collapseProgress = rememberTitleCollapse(listState)

    LaunchedEffect(availableDays.size, availableDays.hashCode()) {
        if (availableDays.isNotEmpty() && selectedDayOfWeek !in availableDays) {
            selectedDayOfWeek = availableDays.first()
        }
    }

    val slotsByDay = remember(uiState.allTimetableSlots) {
        uiState.allTimetableSlots
            .filter { it.dayOfWeek in 1..7 }
            .groupBy { it.dayOfWeek }
            .toSortedMap()
            .mapValues { (_, slots) -> slots.sortedBy { it.startTime } }
    }

    Scaffold { innerPadding ->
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
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 0.dp
            ) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    modifier = Modifier.padding(horizontal = C1Spacing.md),
                    divider = { }
                ) {
                    listOf("Today", "Schedule", "Weekly", "Grid", "Calendar").forEachIndexed { index, label ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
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
                    // Calendar is an independent academic-planning surface. It must
                    // never show class-day summaries or "No class scheduled today".
                    if (selectedTab == 4) {
                        item {
                            MonthlyAcademicCalendar(
                                events = uiState.academicCalendarEvents,
                                scopeLabel = scopeLabel,
                                today = today
                            )
                        }
                    } else {
                        item {
                            FlagshipPageTitle(
                                title = "Academic timetable",
                                subtitle = scopeLabel.ifBlank { "Your published weekly class plan" }
                            )
                        }

                        if (selectedTab == 0) {
                            item {
                                FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                stringResource(R.string.timetable_today_glance),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                if (uiState.todaySchedule.isEmpty()) "No classes scheduled today"
                                                else "\${uiState.todaySchedule.size} classes on your plan",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                if (uiState.allTimetableSlots.isEmpty()) "Your timetable will appear here after it is published."
                                                else "Class times and venues are shown from your saved timetable.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                            )
                                        }
                                        Icon(
                                            Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            ReminderLeadTimeCard(
                                reminderLeadMinutes = uiState.profile.reminderLeadMinutes,
                                onUpdateReminderMinutes = onUpdateReminderMinutes
                            )
                        }

                        when (selectedTab) {
                            0 -> {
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
                                                message = stringResource(R.string.timetable_not_published_hint)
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
                            }

                            1 -> {
                                if (slotsByDay.isEmpty()) {
                                    item {
                                        EmptySchedule(
                                            title = stringResource(R.string.timetable_not_published),
                                            message = stringResource(R.string.timetable_not_published_hint)
                                        )
                                    }
                                } else {
                                    slotsByDay.forEach { (dayNumber, slots) ->
                                        item(key = "schedule_day_$dayNumber") {
                                            Text(
                                                DayOfWeek.of(dayNumber).getDisplayName(JavaTextStyle.FULL, locale),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        items(slots, key = { it.id }) { slot ->
                                            TimetableSlotCard(slot = slot, evaluated = null)
                                        }
                                    }
                                }
                            }

                            2 -> {
                                if (availableDays.isNotEmpty()) {
                                    item {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                            availableDays.forEach { dayNum ->
                                                \`in\`.campusone.app.ui.components.C1FilterChip(
                                                    selected = selectedDayOfWeek == dayNum,
                                                    onClick = { selectedDayOfWeek = dayNum },
                                                    label = DayOfWeek.of(dayNum).getDisplayName(JavaTextStyle.SHORT, locale)
                                                )
                                            }
                                        }
                                    }
                                }
                                val daySlots = slotsByDay[selectedDayOfWeek].orEmpty()
                                if (availableDays.isEmpty()) {
                                    item {
                                        EmptySchedule(
                                            title = stringResource(R.string.timetable_not_published),
                                            message = stringResource(R.string.timetable_not_published_hint)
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
                            }

                            3 -> {
                                if (slotsByDay.isEmpty()) {
                                    item {
                                        EmptySchedule(
                                            title = stringResource(R.string.timetable_not_published),
                                            message = stringResource(R.string.timetable_not_published_hint)
                                        )
                                    }
                                } else {
                                    item {
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            maxItemsInEachRow = 2,
                                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                                            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                                        ) {
                                            (1..7).forEach { dayNumber ->
                                                val slots = slotsByDay[dayNumber].orEmpty()
                                                C1SurfaceCard(
                                                    modifier = Modifier.fillMaxWidth(0.48f),
                                                    containerColor = MaterialTheme.colorScheme.surface
                                                ) {
                                                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                                        Text(
                                                            DayOfWeek.of(dayNumber).getDisplayName(JavaTextStyle.SHORT, locale),
                                                            fontWeight = FontWeight.Bold,
                                                            style = MaterialTheme.typography.titleSmall
                                                        )
                                                        if (slots.isEmpty()) {
                                                            Text(
                                                                "No classes",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        } else {
                                                            slots.forEach { slot ->
                                                                Text(
                                                                    slot.startTime,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.primary,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
                                                                Text(
                                                                    slot.subjectName,
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    maxLines = 2
                                                                )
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
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyAcademicCalendar(
    events: List<AcademicCalendarEventEntity>,
    scopeLabel: String,
    today: LocalDate
) {
    var monthKey by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var selectedDateIso by rememberSaveable { mutableStateOf(today.toString()) }
    val month = YearMonth.parse(monthKey)
    val locale = Locale.getDefault()
    val eventsByDate = remember(events) { events.groupBy { it.eventDateIso } }
    val selectedEvents = eventsByDate[selectedDateIso].orEmpty()
        .sortedWith(compareBy<AcademicCalendarEventEntity>({ it.eventType }, { it.title }))

    fun shiftMonth(delta: Long) {
        val updated = month.plusMonths(delta)
        monthKey = updated.toString()
        val selected = runCatching { LocalDate.parse(selectedDateIso) }.getOrDefault(today)
        if (YearMonth.from(selected) != updated) {
            selectedDateIso = updated.atDay(1).toString()
        }
    }

    val firstOffset = month.atDay(1).dayOfWeek.value - 1 // Monday first
    val cellCount = ((firstOffset + month.lengthOfMonth() + 6) / 7) * 7
    val days = (0 until cellCount).map { index ->
        val day = index - firstOffset + 1
        if (day in 1..month.lengthOfMonth()) month.atDay(day) else null
    }
    val formatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)

    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { shiftMonth(-1) }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(month.format(formatter), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        scopeLabel.ifBlank { "University-wide academic dates" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { shiftMonth(1) }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Next month")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(monthKey) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { _, amount -> totalDrag += amount },
                            onDragEnd = {
                                when {
                                    totalDrag < -70f -> shiftMonth(1)
                                    totalDrag > 70f -> shiftMonth(-1)
                                }
                                totalDrag = 0f
                            }
                        )
                    },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    DayOfWeek.values().forEach { day ->
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                day.getDisplayName(JavaTextStyle.NARROW, locale),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                days.chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        week.forEach { day ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(
                                        when {
                                            day == null -> MaterialTheme.colorScheme.surface
                                            day.toString() == selectedDateIso -> MaterialTheme.colorScheme.primaryContainer
                                            day == today -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                    )
                                    .clickable(enabled = day != null) {
                                        if (day != null) selectedDateIso = day.toString()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (day != null) {
                                    val dayEvents = eventsByDate[day.toString()].orEmpty()
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            day.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (day.toString() == today.toString() || day.toString() == selectedDateIso) FontWeight.Bold else FontWeight.Normal,
                                            color = if (day.toString() == selectedDateIso) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            dayEvents.take(3).forEach { event ->
                                                val color = when (event.eventType) {
                                                    "HOLIDAY" -> MaterialTheme.colorScheme.tertiary
                                                    "EXAM" -> MaterialTheme.colorScheme.primary
                                                    "DEADLINE" -> MaterialTheme.colorScheme.error
                                                    else -> MaterialTheme.colorScheme.secondary
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(color)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CalendarLegendDot(MaterialTheme.colorScheme.primary, "Exam")
                CalendarLegendDot(MaterialTheme.colorScheme.tertiary, "Holiday")
                CalendarLegendDot(MaterialTheme.colorScheme.secondary, "Academic")
                CalendarLegendDot(MaterialTheme.colorScheme.error, "Deadline")
            }

            val selectedDate = runCatching { LocalDate.parse(selectedDateIso) }.getOrDefault(today)
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text(
                    selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (selectedEvents.isEmpty()) {
                    Text(
                        "No academic events are published for this date.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    selectedEvents.forEach { event -> AcademicCalendarEventCard(event) }
                }
            }

            val upcoming = events.filter { it.eventDateIso > selectedDateIso }
                .sortedBy { it.eventDateIso }
                .take(4)
            if (upcoming.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    Text("Upcoming academic dates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    upcoming.forEach { event -> AcademicCalendarEventCard(event) }
                }
            }
        }
    }
}

@Composable
private fun CalendarLegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AcademicCalendarEventCard(event: AcademicCalendarEventEntity) {
    val parsedDate = runCatching { LocalDate.parse(event.eventDateIso) }.getOrNull()
    val dateLabel = parsedDate?.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault()))
        ?: event.eventDateIso
    val semesterLabel = event.semester?.let { "Semester " + it }
    val scope = listOfNotNull(event.courseName.takeIf { it.isNotBlank() }, semesterLabel)
        .joinToString(" · ").ifBlank { "University-wide" }
    val tone = when (event.eventType) {
        "HOLIDAY" -> C1Tone.SUCCESS
        "EXAM" -> C1Tone.WARNING
        "DEADLINE" -> C1Tone.DANGER
        else -> C1Tone.INFO
    }
    C1SurfaceCard(modifier = Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(dateLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                C1StatusChip(text = event.eventType.replace('_', ' '), tone = tone)
            }
            Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(scope, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (event.description.isNotBlank()) {
                Text(event.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (event.isOfficial) C1StatusChip(text = "Official HNBGU source", tone = C1Tone.SUCCESS)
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
    message: String,
    onRefresh: (() -> Unit)? = null
) {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        C1EmptyState(
            icon = Icons.Default.Schedule,
            title = title,
            message = message,
            actionLabel = onRefresh?.let { stringResource(R.string.action_refresh) },
            onAction = onRefresh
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
