package `in`.campusone.app.domain.usecase

import `in`.campusone.app.domain.model.AttendanceLogItem
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.TimetableSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import `in`.campusone.app.domain.model.SubjectAttendanceSummary
import java.time.LocalDateTime
import java.time.LocalTime

class AttendanceCheckInTest {

    // 2026-12-10 is a Thursday (dayOfWeek = 4).
    private val thursday = LocalDate.of(2026, 12, 10)
    private val wednesday = thursday.minusDays(1)

    private fun slot(
        id: String,
        subject: String,
        start: String,
        end: String,
        day: Int = 4,
        elective: Boolean = false
    ) = TimetableSlot(
        id = id,
        subjectId = subject,
        subjectName = subject.uppercase(),
        subjectCode = subject,
        teacherName = "",
        roomNumber = "R1",
        dayOfWeek = day,
        startTime = start,
        endTime = end,
        isElective = elective
    )

    private fun log(
        subject: String,
        date: LocalDate,
        slotId: String,
        status: AttendanceStatus,
        millis: Long = 1L
    ) = AttendanceLogItem(
        id = AttendanceCheckIn.logId(subject, date, slotId),
        subjectId = subject,
        dateEpochDay = date.toEpochDay(),
        dateIso = date.toString(),
        slotId = slotId,
        status = status,
        timestampMillis = millis
    )

    private fun at(date: LocalDate, hour: Int, minute: Int = 0) =
        LocalDateTime.of(date, LocalTime.of(hour, minute))

    @Test
    fun `log id keeps the existing subject date slot contract`() {
        assertEquals("math_2026-12-10_t0900", AttendanceCheckIn.logId("math", thursday, "t0900"))
    }

    @Test
    fun `two lectures of one subject on one day are separate occurrences`() {
        val slots = listOf(
            slot("a", "math", "09:00", "10:00"),
            slot("b", "math", "11:00", "12:00")
        )
        val result = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), emptyList(), at(thursday, 8))
        assertEquals(listOf("t0900", "t1100"), result.map { it.slotKey })
        assertEquals(2, result.map { it.logId }.toSet().size)
    }

    @Test
    fun `identical subject and start time get distinct keys`() {
        val slots = listOf(
            slot("a", "lab", "14:00", "16:00"),
            slot("b", "lab", "14:00", "16:00")
        )
        val result = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), emptyList(), at(thursday, 8))
        assertEquals(listOf("t1400", "t1400_2"), result.map { it.slotKey })
    }

    @Test
    fun `status comes from the exact slot log`() {
        val slots = listOf(
            slot("a", "math", "09:00", "10:00"),
            slot("b", "math", "11:00", "12:00")
        )
        val logs = listOf(log("math", thursday, "t0900", AttendanceStatus.PRESENT))
        val result = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), logs, at(thursday, 8))
        assertEquals(AttendanceStatus.PRESENT, result[0].status)
        assertEquals(result[0].logId, result[0].backingLogId)
        assertNull(result[1].status)
        assertNull(result[1].backingLogId)
    }

    @Test
    fun `legacy manual log fills the earliest unmarked class of that subject`() {
        val slots = listOf(
            slot("a", "math", "09:00", "10:00"),
            slot("b", "math", "11:00", "12:00")
        )
        val legacy = log("math", thursday, "manual", AttendanceStatus.ABSENT)
        val result = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), listOf(legacy), at(thursday, 8))
        assertEquals(AttendanceStatus.ABSENT, result[0].status)
        assertEquals(legacy.id, result[0].backingLogId)
        assertTrue(result[0].backingLogId != result[0].logId)
        assertNull(result[1].status)
    }

    @Test
    fun `legacy log does not steal a class that already has an exact log`() {
        val slots = listOf(
            slot("a", "math", "09:00", "10:00"),
            slot("b", "math", "11:00", "12:00")
        )
        val logs = listOf(
            log("math", thursday, "t0900", AttendanceStatus.PRESENT),
            log("math", thursday, "manual", AttendanceStatus.ABSENT)
        )
        val result = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), logs, at(thursday, 8))
        assertEquals(AttendanceStatus.PRESENT, result[0].status)
        assertEquals(AttendanceStatus.ABSENT, result[1].status)
    }

    @Test
    fun `editing a legacy-backed occurrence keeps the legacy key and distinct class slots`() {
        val slots = listOf(
            slot("a", "math", "09:00", "10:00"),
            slot("b", "math", "11:00", "12:00")
        )
        val legacy = log("math", thursday, "manual_123", AttendanceStatus.ABSENT)
        val occurrences = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), listOf(legacy), at(thursday, 12))

        val marks = occurrences.map { it.mark(AttendanceStatus.PRESENT) }

        assertEquals(listOf("manual_123", "t1100"), marks.map { it.slotId })
        assertEquals(legacy.id, AttendanceCheckIn.logId(marks.first().subjectId, marks.first().date, marks.first().slotId))
        val editedLogs = marks.map { log(it.subjectId, it.date, it.slotId, it.status) }
        val edited = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), editedLogs, at(thursday, 12))
        assertEquals(listOf(AttendanceStatus.PRESENT, AttendanceStatus.PRESENT), edited.map { it.status })
    }

    @Test
    fun `occurrences only include slots for that weekday`() {
        val slots = listOf(
            slot("a", "math", "09:00", "10:00", day = 4),
            slot("b", "phy", "09:00", "10:00", day = 5)
        )
        val result = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), emptyList(), at(thursday, 8))
        assertEquals(listOf("math"), result.map { it.subjectId })
    }

    @Test
    fun `unselected electives are hidden once the student has picked some`() {
        val slots = listOf(
            slot("a", "core", "09:00", "10:00"),
            slot("b", "elec1", "10:00", "11:00", elective = true),
            slot("c", "elec2", "11:00", "12:00", elective = true)
        )
        val picked = AttendanceCheckIn.occurrencesOn(thursday, slots, setOf("elec1"), emptyList(), at(thursday, 8))
        assertEquals(listOf("core", "elec1"), picked.map { it.subjectId })
        val noneYet = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), emptyList(), at(thursday, 8))
        assertEquals(3, noneYet.size)
    }

    @Test
    fun `hasEnded follows the clock today and is true for past days`() {
        val slots = listOf(slot("a", "math", "09:00", "10:00"))
        val during = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), emptyList(), at(thursday, 9, 30))
        assertFalse(during[0].hasEnded)
        val after = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), emptyList(), at(thursday, 10, 0))
        assertTrue(after[0].hasEnded)
        val nextDay = AttendanceCheckIn.occurrencesOn(thursday, slots, emptySet(), emptyList(), at(thursday.plusDays(1), 7))
        assertTrue(nextDay[0].hasEnded)
    }

    @Test
    fun `tapping the selected status clears it and tapping another switches`() {
        assertNull(AttendanceCheckIn.toggled(AttendanceStatus.PRESENT, AttendanceStatus.PRESENT))
        assertEquals(AttendanceStatus.ABSENT, AttendanceCheckIn.toggled(AttendanceStatus.PRESENT, AttendanceStatus.ABSENT))
        assertEquals(AttendanceStatus.PRESENT, AttendanceCheckIn.toggled(null, AttendanceStatus.PRESENT))
    }

    @Test
    fun `catch up lists only unmarked classes from past days`() {
        val slots = listOf(
            slot("a", "math", "09:00", "10:00", day = 3),
            slot("b", "phy", "11:00", "12:00", day = 3)
        )
        val logs = listOf(log("math", wednesday, "t0900", AttendanceStatus.PRESENT))
        val result = AttendanceCheckIn.catchUp(
            now = at(thursday, 8),
            slots = slots,
            selectedSubjectIds = emptySet(),
            logs = logs,
            trackingSince = wednesday
        )
        assertEquals(listOf("phy"), result.map { it.subjectId })
        assertEquals(wednesday, result[0].date)
    }

    @Test
    fun `catch up ignores days before tracking started and reports nothing for new users`() {
        val slots = listOf(slot("a", "math", "09:00", "10:00", day = 3))
        val none = AttendanceCheckIn.catchUp(at(thursday, 8), slots, emptySet(), emptyList(), trackingSince = null)
        assertTrue(none.isEmpty())
        val tooLate = AttendanceCheckIn.catchUp(at(thursday, 8), slots, emptySet(), emptyList(), trackingSince = thursday)
        assertTrue(tooLate.isEmpty())
    }

    @Test
    fun `catch up never includes today`() {
        val slots = listOf(slot("a", "math", "09:00", "10:00", day = 4))
        val result = AttendanceCheckIn.catchUp(at(thursday, 18), slots, emptySet(), emptyList(), trackingSince = thursday.minusDays(3))
        assertTrue(result.none { it.date == thursday })
    }

    @Test fun midnightAndDelayedSync() {
        val before = java.time.Instant.parse("2026-12-10T18:29:59Z").toEpochMilli()
        val after = before + 1000
        assertEquals(thursday, AttendanceCheckIn.campusDate(before))
        assertEquals(thursday.plusDays(1), AttendanceCheckIn.campusDate(after))
        assertTrue(AttendanceCheckIn.validEdit(thursday, before, after))
        assertFalse(AttendanceCheckIn.validEdit(thursday, after, after))
        assertFalse(AttendanceCheckIn.validEdit(thursday.plusDays(1), after, before))
    }

    @Test fun personalSubjectsRemainIndependent() {
        val subjects = listOf("Botany", "Zoology").map { SubjectAttendanceSummary("extra_$it", it, "EXTRA") }
        val botany = AttendanceLogItem("extra_Botany_${thursday}_x1", "extra_Botany",
            thursday.toEpochDay(), thursday.toString(), "x1", AttendanceStatus.PRESENT)
        val classes = AttendanceCheckIn.personalClasses(thursday, subjects, listOf(botany))
        assertEquals(2, classes.size)
        assertEquals(botany.id, classes.first().logId)
        assertEquals(AttendanceStatus.PRESENT, classes.first().status)
        assertNull(classes.last().status)
        assertTrue(AttendanceCheckIn.personalClasses(thursday.plusDays(1), subjects, listOf(botany)).all { it.status == null })
    }
}
