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
import androidx.compose.material3.TextButton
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
private fun AcademicCalendarMonthGrid(
    events: List<AcademicCalendarEventEntity>,
    scopeLabel: String
) {
    val locale = Locale.getDefault()
    val today = LocalDate.now()
    val currentMonth = java.time.YearMonth.from(today)
    var visibleMonthText by rememberSaveable { mutableStateOf(currentMonth.toString()) }
    var selectedDateText by rememberSaveable { mutableStateOf(today.toString()) }
    val month = remember(visibleMonthText) { java.time.YearMonth.parse(visibleMonthText) }
    val days = month.lengthOfMonth()
    val leading = month.atDay(1).dayOfWeek.value - 1
    val rows = (leading + days + 6) / 7

    val monthEvents = remember(events, visibleMonthText) {
        events.filter { it.eventDateIso.startsWith(visibleMonthText) }.sortedBy { it.eventDateIso }
    }
    val byDate = remember(monthEvents) { monthEvents.groupBy { it.eventDateIso.take(10) } }
    val selectedDate = remember(selectedDateText) {
        runCatching { LocalDate.parse(selectedDateText) }.getOrNull()
    }
    val selectedEvents = byDate[selectedDateText].orEmpty()
    val upcoming = remember(events, selectedDateText) {
        events.filter { it.eventDateIso.take(10) > selectedDateText }
            .sortedBy { it.eventDateIso }
            .take(3)
    }
    val examCount = monthEvents.count { it.eventType.equals("EXAM", true) }
    val deadlineCount = monthEvents.count { it.eventType.equals("DEADLINE", true) }
    val holidayCount = monthEvents.count { it.eventType.equals("HOLIDAY", true) }

    fun moveMonth(delta: Long) {
        val next = month.plusMonths(delta)
        visibleMonthText = next.toString()
        selectedDateText = if (next == currentMonth) today.toString() else next.atDay(1).toString()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .pointerInput(visibleMonthText) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, amount ->
                        drag += amount
                        change.consume()
                    },
                    onDragEnd = {
                        when {
                            drag > 64f -> moveMonth(-1)
                            drag < -64f -> moveMonth(1)
                        }
                        drag = 0f
                    }
                )
            },
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 19.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "ACADEMIC CALENDAR",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.25.sp
            )
            Text(
                "Academic dates",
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

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    month.format(DateTimeFormatter.ofPattern("MMMM", locale)),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    month.year.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selectedDateText != today.toString()) {
                TextButton(
                    onClick = {
                        visibleMonthText = currentMonth.toString()
                        selectedDateText = today.toString()
                    },
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 4.dp)
                ) { Text("Today", fontWeight = FontWeight.SemiBold) }
            }
            Surface(
                modifier = Modifier.size(36.dp).clickable { moveMonth(-1) },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.ChevronLeft,
                        contentDescription = "Previous month",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Spacer(Modifier.width(7.dp))
            Surface(
                modifier = Modifier.size(36.dp).clickable { moveMonth(1) },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "Next month",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(17.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarCountLabel("EXAMS", examCount, MaterialTheme.colorScheme.error)
            CalendarCountLabel("DEADLINES", deadlineCount, MaterialTheme.colorScheme.tertiary)
            CalendarCountLabel("HOLIDAYS", holidayCount, Color(0xFFE6B93F))
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 5.dp)
        ) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { index, day ->
                Box(
                    modifier = Modifier.weight(1f).height(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        day,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (index >= 5) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        repeat(rows) { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                repeat(7) { weekday ->
                    val number = week * 7 + weekday - leading + 1
                    if (number !in 1..days) {
                        Box(modifier = Modifier.weight(1f).height(48.dp))
                    } else {
                        val date = month.atDay(number)
                        val key = date.toString()
                        val isSelected = selectedDateText == key
                        val isToday = today == date
                        val eventTypes = byDate[key].orEmpty()
                            .map { it.eventType.uppercase() }.distinct().take(3)
                        val circleColor by animateColorAsState(
                            targetValue = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isToday -> MaterialTheme.colorScheme.secondaryContainer
                                else -> Color.Transparent
                            },
                            animationSpec = tween(150),
                            label = "calendar-selected-date"
                        )
                        val numberColor by animateColorAsState(
                            targetValue = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                isToday -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            animationSpec = tween(150),
                            label = "calendar-date-number"
                        )
                        Column(
                            modifier = Modifier.weight(1f).height(48.dp)
                                .clickable { selectedDateText = key },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Top
                        ) {
                            Box(
                                modifier = Modifier.padding(top = 1.dp).size(34.dp)
                                    .clip(RoundedCornerShape(50)).background(circleColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    number.toString(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = numberColor,
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                            Row(
                                modifier = Modifier.padding(top = 4.dp).height(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                eventTypes.forEach { type ->
                                    Box(
                                        modifier = Modifier
                                            .width(if (eventTypes.size == 1) 15.dp else 5.dp)
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(calendarEventColor(type))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 17.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarLegendItem("Exam", MaterialTheme.colorScheme.error)
            CalendarLegendItem("Deadline", MaterialTheme.colorScheme.tertiary)
            CalendarLegendItem("Holiday", Color(0xFFE6B93F))
        }

        Box(
            modifier = Modifier.fillMaxWidth().height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 17.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Column(
                modifier = Modifier.width(54.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                Text(
                    selectedDate?.dayOfMonth?.toString() ?: "—",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    selectedDate?.format(DateTimeFormatter.ofPattern("MMM", locale))?.uppercase(locale).orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    selectedDate?.format(DateTimeFormatter.ofPattern("EEEE", locale))?.uppercase(locale)
                        ?: "SELECT A DATE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    selectedDate?.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)).orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            if (selectedEvents.isNotEmpty()) {
                Text(
                    selectedEvents.size.toString() + if (selectedEvents.size == 1) " ITEM" else " ITEMS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (selectedEvents.isEmpty()) {
            Text(
                "Nothing scheduled for this date.",
                modifier = Modifier.padding(bottom = 17.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            selectedEvents.forEachIndexed { index, event ->
                AcademicCalendarAgendaRow(event = event)
                if (index != selectedEvents.lastIndex) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(start = 13.dp).height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
                    )
                }
            }
        }

        if (upcoming.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "UP NEXT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    "Upcoming dates",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            upcoming.forEachIndexed { index, event ->
                AcademicCalendarUpcomingRow(
                    event = event,
                    onClick = {
                        val dateKey = event.eventDateIso.take(10)
                        runCatching { LocalDate.parse(dateKey) }.getOrNull()?.let { date ->
                            selectedDateText = date.toString()
                            visibleMonthText = java.time.YearMonth.from(date).toString()
                        }
                    }
                )
                if (index != upcoming.lastIndex) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    )
                }
            }
        }

        if (events.isEmpty()) {
            C1EmptyState(
                icon = Icons.Default.CalendarMonth,
                title = "No academic dates yet",
                message = "Official exam dates, deadlines and holidays will appear here once verified.",
                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp)
            )
        }
    }
}

@Composable
private fun CalendarCountLabel(label: String, count: Int, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier.width(3.dp).height(15.dp)
                .clip(RoundedCornerShape(2.dp)).background(color)
        )
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 9.sp,
                letterSpacing = 0.35.sp
            )
        }
    }
}

@Composable
private fun CalendarLegendItem(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier.width(13.dp).height(3.dp)
                .clip(RoundedCornerShape(3.dp)).background(color)
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun calendarEventColor(type: String): Color = when (type.uppercase()) {
    "EXAM" -> Color(0xFFB42318)
    "DEADLINE" -> Color(0xFFB97937)
    "HOLIDAY" -> Color(0xFFE6B93F)
    else -> Color(0xFF476C78)
}

@Composable
private fun AcademicCalendarAgendaRow(event: AcademicCalendarEventEntity) {
    val type = event.eventType.uppercase()
    val holiday = type == "HOLIDAY"
    val accent = calendarEventColor(type)
    val scope = listOfNotNull(
        event.courseName.takeIf { it.isNotBlank() },
        event.semester?.let { "Semester " + it }
    ).joinToString(" · ").ifBlank { "University-wide" }

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier.padding(top = 3.dp).width(3.dp).height(43.dp)
                .clip(RoundedCornerShape(3.dp)).background(accent)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    type.replace('_', ' '),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.45.sp
                )
                Text(
                    if (event.isOfficial) "HNBGU OFFICIAL" else "CAMPUS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (holiday) {
                Surface(color = Color(0xFF25291F), shape = RoundedCornerShape(5.dp)) {
                    Text(
                        event.title,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.Yellow
                    )
                }
            } else {
                Text(
                    event.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                scope,
                style = MaterialTheme.typography.labelSmall,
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
    onClick: () -> Unit
) {
    val date = runCatching { LocalDate.parse(event.eventDateIso) }.getOrNull()
    val type = event.eventType.uppercase()
    val accent = calendarEventColor(type)
    val scope = listOfNotNull(
        event.courseName.takeIf { it.isNotBlank() },
        event.semester?.let { "Sem " + it }
    ).joinToString(" · ").ifBlank { "University-wide" }

    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.width(43.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Text(
                date?.dayOfMonth?.toString() ?: "—",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            Text(
                date?.format(DateTimeFormatter.ofPattern("MMM", Locale.getDefault()))?.uppercase(Locale.getDefault()).orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (type == "HOLIDAY") {
                Surface(color = Color(0xFF25291F), shape = RoundedCornerShape(5.dp)) {
                    Text(
                        event.title,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Yellow,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                }
            } else {
                Text(
                    event.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2
                )
            }
            Text(
                scope,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            type.replace('_', ' '),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold
        )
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
