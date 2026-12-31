package `in`.campusone.app.domain.usecase

import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class SmartAgendaTest {
    private val now = ZonedDateTime.parse("2026-12-21T10:00:00+05:30[Asia/Kolkata]")
    private val profile = UserProfile(uid = "student", courseId = "bsc_geology", semester = 1)
    private fun deadline(id: String, days: Long, section: String = profile.sectionKey) =
        AssignmentEntity(id = id, sectionKey = section, subjectId = "geo", subjectTag = "Geology",
            title = id, description = "", dueDateEpochMillis = now.plusDays(days).toInstant().toEpochMilli(),
            dueDateFormatted = "Date")
    private fun exam(id: String, date: String) = ExamEntity(id = id, sectionKey = profile.sectionKey,
        subjectId = "geo", subjectName = "Geology", subjectCode = "GEO", examTitle = id,
        examDateEpochMillis = 1L, examDateIso = date, examDateFormatted = date, examTimeFormatted = "", roomOrCenter = "")
    private fun slot(id: String, start: String, end: String) = TimetableSlot(id, "geo", id, "GEO",
        "", "Room 1", now.dayOfWeek.value, start, end)

    @Test fun calendarKeepsDatesOutsideTheHomeWeekAndRespectsScope() {
        val deadlines = listOf(deadline("later", 40), deadline("foreign", 40, "other"),
            deadline("done", 40).copy(isCompleted = true))
        val exams = listOf(exam("old", "2026-10-01"), exam("invalid", "bad"))
        val dates = SmartAgenda.calendarTasks(profile, deadlines, exams, now.zone, now.toLocalDate())
        assertEquals(setOf("later", "old"), dates.map { it.id }.toSet())
        assertEquals(now.plusDays(40).toLocalDate(), dates.first { it.id == "later" }.date)
        assertTrue(SmartAgenda.build(profile, emptyList(), deadlines, exams, now).isEmpty())
    }

    @Test fun mergesAndFiltersRealScopedDates() {
        val rows = SmartAgenda.build(profile,
            listOf(slot("done", "08:00", "09:00"), slot("live", "09:30", "10:30"), slot("invalid", "12:00", "11:00")),
            listOf(deadline("tomorrow", 1), deadline("other", 0, "other"), deadline("past", -2),
                deadline("unknown", 0).copy(dueDateEpochMillis = 0), deadline("completed", 0).copy(isCompleted = true)),
            listOf(exam("exam", "2026-12-21"), exam("old", "2026-12-20"), exam("far", "2026-12-28"),
                exam("invalid-date", "unknown")), now)
        assertEquals(listOf("live", "exam", "tomorrow", "past"), rows.map { it.id })
        assertTrue(rows.first().isLive)
        assertTrue(rows.last().isOverdue)
    }

    @Test fun legacySectionRowsAndValidAudienceAreHandledSeparately() {
        val other = AudienceTarget.forProfile(profile.copy(courseId = "other")).toJson()
        val rows = SmartAgenda.build(profile, emptyList(),
            listOf(deadline("legacy", 0).copy(audienceJson = AudienceTarget().toJson()),
                deadline("wrong-audience", 0).copy(audienceJson = other)),
            emptyList(), now)
        assertEquals(listOf("legacy"), rows.map { it.id })
    }

    @Test fun backlogCannotHideUpcomingAgenda() {
        val rows = SmartAgenda.build(profile, emptyList(),
            (1..20).map { deadline("old-$it", -it.toLong()) } + deadline("today", 0),
            emptyList(), now)
        assertEquals("today", rows.first().id)
        assertEquals(2, rows.count { it.isOverdue })
    }

    @Test fun homeTracksTimeAndElectivesWithoutRepeatingTheFeaturedClass() {
        val slots = listOf(
            slot("other", "09:00", "12:00").copy(isElective = true, subjectId = "other"),
            slot("bad", "10:15", "10:00"),
            slot("geo", "10:00", "11:00"),
            slot("lab", "11:00", "12:00")
        )
        fun plan(hours: Long) = HomePlan.build(profile.copy(selectedSubjectIds = listOf("geo")),
            slots, listOf(deadline("geo", 0)), listOf(exam("exam", "2026-12-21")), now.plusHours(hours))
        val active = plan(0)
        assertEquals("geo", active.next?.slot?.id)
        assertEquals(listOf("geo", "lab"), active.today.map { it.slot.id })
        assertEquals(listOf(AgendaKind.EXAM, AgendaKind.ASSIGNMENT, AgendaKind.CLASS),
            active.agenda.map { it.kind })
        assertEquals("lab", plan(1).next?.slot?.id)
        assertTrue(plan(1).agenda.none { it.kind == AgendaKind.CLASS })
        assertEquals(false, plan(2).next?.isToday)
        assertTrue(plan(24).today.isEmpty())
    }

    @Test fun homeWithNoTimetableStillShowsDueWork() {
        val plan = HomePlan.build(profile, emptyList(), listOf(deadline("report", 0)), emptyList(), now)
        assertTrue(plan.next == null && plan.today.isEmpty())
        assertEquals("report", plan.agenda.single().id)
    }

    @Test fun todaysDeadlineAndExamSurviveThePreviewLimit() {
        val slots = (10..19).map { slot("class-$it", "$it:00", "$it:45") }
        val plan = HomePlan.build(profile, slots, listOf(deadline("report", 0)),
            listOf(exam("exam", "2026-12-21")), now)
        assertEquals(listOf("exam", "report"), plan.agenda.take(2).map { it.id })
        assertEquals(8, plan.agenda.size)
    }

    @Test fun dayPickerKeepsLaterDatesWithoutChangingPreviewOrScope() {
        val busy = (0..11).map { deadline("reading-$it", 0) } +
            listOf(deadline("fieldbook", 6), deadline("other-section", 6, "other"), deadline("outside", 7))
        val exam = exam("field-practical", "2026-12-27")
        val preview = SmartAgenda.build(profile, emptyList(), busy, listOf(exam), now)
        val week = SmartAgenda.build(profile, emptyList(), busy, listOf(exam), now, preview = false)
        assertEquals(8, preview.size)
        assertEquals(14, week.size)
        assertEquals(setOf("fieldbook", "field-practical"),
            week.filter { it.date == now.toLocalDate().plusDays(6) }.map { it.id }.toSet())
        assertTrue(week.none { it.id in setOf("other-section", "outside") })
    }

    @Test fun dayPickerDeduplicatesAndRetainsPersonalOverdueTasks() {
        val backlog = (1..5).map { deadline("pending-$it", -it.toLong()).copy(isAddedToPersonalList = true) }
        val items = backlog + backlog.first() + deadline("shared", -1).copy(isAddedToPersonalList = false)
        val week = SmartAgenda.build(profile, emptyList(), items, emptyList(), now, preview = false)
        assertEquals(5, week.size)
        assertTrue(week.all { it.isOverdue })
        assertTrue(week.none { it.id == "shared" })
    }
}
