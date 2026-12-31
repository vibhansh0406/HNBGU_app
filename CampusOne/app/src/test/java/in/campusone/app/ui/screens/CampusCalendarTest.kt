package `in`.campusone.app.ui.screens

import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.domain.model.AttendanceLogItem
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class CampusCalendarTest {
    @Test fun holidayAndSeparateMarksSurviveOnOneHistoricalDate() {
        val date = LocalDate.parse("2025-01-26")
        val holiday = CalendarItem("h", date.toString(), "HOLIDAY", "Republic Day", "", "")
        val logs = listOf(AttendanceStatus.PRESENT, AttendanceStatus.CANCELLED).mapIndexed { i, status ->
            AttendanceLogItem("log$i", "geo", date.toEpochDay(), date.toString(), "slot$i", status)
        }
        val calendar = CampusCalendar(listOf(holiday), logs.groupBy { it.dateIso })
        assertEquals(listOf(holiday), calendar.byDate[date.toString()])
        assertEquals(logs, calendar.attendance[date.toString()])
    }

    @Test fun eventsUseCampusMidnightAndVisibilityRules() {
        val profile = UserProfile(uid = "student")
        val event = CampusEventEntity(id = "ok", collegeId = profile.collegeId, clubName = "Science",
            title = "Talk", description = "", venue = "Hall", eventDateFormatted = "",
            eventEpochMillis = Instant.parse("2026-12-31T18:30:00Z").toEpochMilli())
        val items = calendarItems(profile, emptyList(), emptyList(), emptyList(), listOf(
            event, event.copy(id = "pending", isApproved = false), event.copy(id = "hidden", isFlagged = true),
            event.copy(id = "other", collegeId = "other"), event.copy(id = "invalid", audienceJson = "{")
        ))
        assertEquals("2027-01-01", items.single().eventDateIso)
        assertEquals("club:ok", items.single().id)
    }
}
