package `in`.campusone.app.domain.usecase

import `in`.campusone.app.domain.model.TimetableSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TimetableEngineTest {

    private val mondaySlots = listOf(
        TimetableSlot(
            id = "mon_1",
            subjectId = "CS301",
            subjectName = "Data Structures",
            subjectCode = "CS301",
            teacherName = "",
            roomNumber = "104",
            dayOfWeek = 1, // Monday
            startTime = "09:00",
            endTime = "10:00"
        ),
        TimetableSlot(
            id = "mon_2",
            subjectId = "CS302",
            subjectName = "Operating Systems",
            subjectCode = "CS302",
            teacherName = "",
            roomNumber = "104",
            dayOfWeek = 1, // Monday
            startTime = "10:05",
            endTime = "11:05"
        ),
        TimetableSlot(
            id = "mon_3",
            subjectId = "CS303",
            subjectName = "DBMS",
            subjectCode = "CS303",
            teacherName = "",
            roomNumber = "Lab 2",
            dayOfWeek = 1, // Monday
            startTime = "11:15",
            endTime = "12:15"
        )
    )

    @Test
    fun `evaluateTodaySchedule marks completed, ongoing, and single up_next accurately`() {
        // Monday 2026-10-26 at 09:30 AM (during first class)
        val now = LocalDateTime.of(2026, 10, 26, 9, 30)
        val evaluated = TimetableEngine.evaluateTodaySchedule(mondaySlots, now)

        assertEquals(3, evaluated.size)
        assertEquals(SlotLiveState.ONGOING, evaluated[0].state)
        assertEquals(30L, evaluated[0].minutesRemaining)

        assertEquals(SlotLiveState.UP_NEXT, evaluated[1].state)
        assertEquals(35L, evaluated[1].minutesUntilStart)

        assertEquals(SlotLiveState.UPCOMING_LATER, evaluated[2].state)
    }

    @Test
    fun `findNextOrOngoingClass rolls over to next available day after today classes finish`() {
        // Monday 2026-10-26 at 16:00 PM (all Monday classes over; next is next Monday in this list)
        val now = LocalDateTime.of(2026, 10, 26, 16, 0)
        val next = TimetableEngine.findNextOrOngoingClass(mondaySlots, now)

        assertNotNull(next)
        assertFalse(next!!.isToday)
        assertFalse(next.isOngoing)
        assertEquals("CS301", next.slot.subjectId)
    }

    @Test
    fun `findNextOrOngoingClass identifies ongoing class immediately`() {
        val now = LocalDateTime.of(2026, 10, 26, 10, 20)
        val next = TimetableEngine.findNextOrOngoingClass(mondaySlots, now)

        assertNotNull(next)
        assertTrue(next!!.isOngoing)
        assertTrue(next.isToday)
        assertEquals("CS302", next.slot.subjectId)
    }

    @Test
    fun `a published slot with an unreadable time cannot crash the schedule`() {
        val now = LocalDateTime.of(2026, 10, 26, 9, 30)
        val broken = mondaySlots + TimetableSlot(
            id = "mon_bad",
            subjectId = "CS999",
            subjectName = "Broken row",
            subjectCode = "CS999",
            teacherName = "",
            roomNumber = "",
            dayOfWeek = 1,
            startTime = "9 AM",
            endTime = ""
        )

        val evaluated = TimetableEngine.evaluateTodaySchedule(broken, now)
        assertEquals(3, evaluated.size)
        assertFalse(evaluated.any { it.slot.subjectId == "CS999" })

        val next = TimetableEngine.findNextOrOngoingClass(broken, now)
        assertNotNull(next)
        assertEquals("CS301", next!!.slot.subjectId)
        assertTrue(next.isOngoing)
    }

    @Test
    fun `a single digit hour is read instead of dropped`() {
        val now = LocalDateTime.of(2026, 10, 26, 8, 50)
        val unpadded = listOf(
            mondaySlots.first().copy(startTime = "9:00", endTime = "10:00")
        )

        val evaluated = TimetableEngine.evaluateTodaySchedule(unpadded, now)
        assertEquals(1, evaluated.size)
        assertEquals(SlotLiveState.UP_NEXT, evaluated[0].state)
        assertEquals(10L, evaluated[0].minutesUntilStart)
    }
    @Test
    fun `boundary changes from upcoming to live to completed without zero minute labels`() {
        val start = LocalDateTime.of(2026, 10, 26, 9, 0)
        val before = start.minusSeconds(1)
        assertEquals(1L, TimetableEngine.findNextOrOngoingClass(mondaySlots, before)?.minutesUntilStart)
        assertEquals(1L, TimetableEngine.evaluateTodaySchedule(mondaySlots, before).first().minutesUntilStart)
        assertEquals(SlotLiveState.ONGOING, TimetableEngine.evaluateTodaySchedule(mondaySlots, start).first().state)
        val end = start.plusHours(1)
        assertEquals(1L, TimetableEngine.evaluateTodaySchedule(mondaySlots, end.minusSeconds(1)).first().minutesRemaining)
        assertEquals(SlotLiveState.COMPLETED, TimetableEngine.evaluateTodaySchedule(mondaySlots, end).first().state)
    }

    @Test
    fun `ignore inverted ranges and other electives in both summaries`() {
        val now = LocalDateTime.of(2026, 10, 26, 8, 30)
        val slots = listOf(mondaySlots[0].copy(endTime = "08:40"), mondaySlots[1].copy(isElective = true), mondaySlots[2])
        val selected = setOf("CS303")
        assertEquals("CS303", TimetableEngine.findNextOrOngoingClass(slots, now, selected)?.slot?.subjectId)
        assertEquals("CS303", TimetableEngine.evaluateTodaySchedule(slots, now, selected).single().slot.subjectId)
    }

    @Test
    fun `exam badges use local dates even minutes apart at midnight`() {
        val zone = java.time.ZoneId.of("Asia/Kolkata")
        val midnight = LocalDateTime.of(2026, 12, 18, 0, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(1L, calendarDaysUntil(midnight, midnight - 1, zone))
        assertEquals(-1L, calendarDaysUntil(midnight - 1, midnight, zone))
        assertEquals(0L, calendarDaysUntil(midnight, midnight + 55_000_000L, zone))
    }
    @Test
    fun `exam time uses the actual entered date and campus time`() {
        val expected = java.time.Instant.parse("2026-12-25T04:00:00Z").toEpochMilli()
        assertEquals(expected, examStartMillis("2026-12-25", "09:30"))
        assertEquals(null, examStartMillis("2026-02-30", "09:30"))
        assertEquals(null, examStartMillis("2026-12-25", "25:00"))
    }
}
