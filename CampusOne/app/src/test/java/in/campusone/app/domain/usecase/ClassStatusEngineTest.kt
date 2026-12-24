package `in`.campusone.app.domain.usecase

import `in`.campusone.app.data.local.entity.TimetableSlotEntity
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassStatusEngineTest {

    private fun slot(
        id: String = "slot-1",
        dayOfWeek: Int = 4, // Thursday
    ): TimetableSlotEntity = TimetableSlotEntity(
        id = id,
        sectionKey = "hnbgu_bsc_cs_sem3_secA",
        subjectId = "sub-1",
        subjectName = "Operating Systems",
        subjectCode = "CS301",
        teacherName = "Dr. Test",
        roomNumber = "101",
        dayOfWeek = dayOfWeek,
        startTime = "09:00",
        endTime = "10:00",
    )

    private fun status(
        slotId: String = "slot-1",
        dateIso: String = "2026-12-24",
        kind: ClassStatusKind = ClassStatusKind.CANCELLED,
        createdAtMillis: Long = 1_000L,
    ): ClassStatus = ClassStatus(
        id = "status-$slotId-$createdAtMillis",
        sectionKey = "hnbgu_bsc_cs_sem3_secA",
        slotId = slotId,
        dateIso = dateIso,
        kind = kind,
        createdAtMillis = createdAtMillis,
    )

    @Test
    fun latestEventWins() {
        val date = LocalDate.of(2026, 12, 24) // Thursday
        val older = status(kind = ClassStatusKind.CANCELLED, createdAtMillis = 1_000L)
        val newer = status(kind = ClassStatusKind.DELAYED, createdAtMillis = 2_000L)

        val result = ClassStatusEngine.effective(
            slots = listOf(slot(dayOfWeek = 4)),
            statuses = listOf(newer, older),
            date = date,
        )

        assertEquals(mapOf("slot-1" to newer), result)
    }

    @Test
    fun otherDateIgnored() {
        val askedDate = LocalDate.of(2026, 12, 24) // Thursday
        val otherDayStatus = status(dateIso = "2026-12-25")

        val result = ClassStatusEngine.effective(
            slots = listOf(slot(dayOfWeek = 4)),
            statuses = listOf(otherDayStatus),
            date = askedDate,
        )

        assertEquals(emptyMap<String, ClassStatus>(), result)
    }

    @Test
    fun weekdayMismatchIgnored() {
        val monday = LocalDate.of(2026, 12, 21) // Monday
        val tuesdaySlot = slot(dayOfWeek = 2)
        val mondayStatus = status(dateIso = "2026-12-21")

        val result = ClassStatusEngine.effective(
            slots = listOf(tuesdaySlot),
            statuses = listOf(mondayStatus),
            date = monday,
        )

        assertEquals(emptyMap<String, ClassStatus>(), result)
    }

    @Test
    fun unknownSlotIgnored() {
        val date = LocalDate.of(2026, 12, 24) // Thursday
        val orphanStatus = status(slotId = "slot-deleted", dateIso = "2026-12-24")

        val result = ClassStatusEngine.effective(
            slots = listOf(slot(id = "slot-1", dayOfWeek = 4)),
            statuses = listOf(orphanStatus),
            date = date,
        )

        assertEquals(emptyMap<String, ClassStatus>(), result)
    }
}
