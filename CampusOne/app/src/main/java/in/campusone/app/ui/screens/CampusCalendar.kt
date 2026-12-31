package `in`.campusone.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.*
import `in`.campusone.app.domain.model.AttendanceLogItem
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.usecase.AgendaKind
import `in`.campusone.app.domain.usecase.SmartAgenda
import `in`.campusone.app.ui.theme.C1Spacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class CalendarItem(
    val id: String, val eventDateIso: String, val eventType: String,
    val title: String, val description: String, val courseName: String,
    val semester: Int? = null, val isOfficial: Boolean = false,
    val sourceUrl: String = "", val sourcePageUrl: String = ""
)

internal fun calendarItems(
    profile: UserProfile, academic: List<AcademicCalendarEventEntity>,
    assignments: List<AssignmentEntity>, exams: List<ExamEntity>, events: List<CampusEventEntity>
): List<CalendarItem> {
    val zone = ZoneId.of("Asia/Kolkata")
    val published = academic.filter { it.sectionKey == profile.sectionKey }.map {
        CalendarItem(it.id, it.eventDateIso.take(10), it.eventType.uppercase(), it.title,
            it.description, it.courseName, it.semester, it.isOfficial, it.sourceUrl, it.sourcePageUrl)
    }
    val tasks = SmartAgenda.calendarTasks(profile, assignments, exams, zone).map {
        CalendarItem("task:${it.kind}:${it.id}", it.date.toString(),
            if (it.kind == AgendaKind.EXAM) "EXAM" else "DEADLINE",
            it.title, it.detail, profile.courseName, profile.semester.takeIf { n -> n > 0 })
    }
    val activities = events.filter {
        it.collegeId == profile.collegeId && it.isApproved && !it.isFlagged && it.eventEpochMillis > 0 &&
            (it.audienceJson.isNullOrBlank() || AudienceTarget.fromJson(it.audienceJson)?.matches(profile) == true)
    }.map {
        CalendarItem("club:${it.id}", Instant.ofEpochMilli(it.eventEpochMillis).atZone(zone).toLocalDate().toString(),
            "OTHER", it.title, listOf(it.eventDateFormatted, it.venue, it.description)
                .filter(String::isNotBlank).joinToString(" · "), it.clubName)
    }
    val keys = published.map { Triple(it.eventDateIso, it.eventType, it.title.trim().lowercase()) }.toSet()
    return (published + tasks.filterNot { Triple(it.eventDateIso, it.eventType, it.title.trim().lowercase()) in keys } +
        activities).distinctBy { it.id }.sortedBy { it.eventDateIso }
}

data class CampusCalendar(
    val items: List<CalendarItem>,
    val attendance: Map<String, List<AttendanceLogItem>>
) {
    val byDate = items.groupBy { it.eventDateIso }
}

@Composable
internal fun attendanceSummaryText(logs: List<AttendanceLogItem>): String =
    logs.groupingBy { it.status }.eachCount().map { (status, count) ->
        "${statusLabel(status)} $count"
    }.joinToString(" · ")

@Composable
internal fun CalendarLink(calendar: CampusCalendar, date: LocalDate, onOpen: (Long) -> Unit) {
    val events = calendar.byDate[date.toString()].orEmpty()
    val logs = calendar.attendance[date.toString()].orEmpty()
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clickable(role = Role.Button) { onOpen(date.toEpochDay()) }
        .padding(vertical = C1Spacing.sm), verticalArrangement = Arrangement.Center) {
        Text(stringResource(R.string.day_calendar), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall)
        if (events.isNotEmpty()) Text(events.sortedByDescending { it.eventType == "HOLIDAY" }
            .joinToString(" · ") { it.title }, style = MaterialTheme.typography.bodyMedium)
        if (logs.isNotEmpty()) Text(attendanceSummaryText(logs), style = MaterialTheme.typography.bodySmall)
    }
}
