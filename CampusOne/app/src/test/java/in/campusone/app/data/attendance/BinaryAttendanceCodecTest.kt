package `in`.campusone.app.data.attendance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BinaryAttendanceCodecTest {

    @Test
    fun `round-trips all 4 two-bit states across 128 slots losslessly`() {
        var bitmap = BinaryAttendanceCodec.emptyBitmap()
        for (slot in 0 until 128) {
            val state = slot % 4
            bitmap = BinaryAttendanceCodec.setState(bitmap, slot, state)
        }
        val encoded = BinaryAttendanceCodec.toBase64(bitmap)
        val decoded = BinaryAttendanceCodec.fromBase64(encoded)

        for (slot in 0 until 128) {
            assertEquals(slot % 4, BinaryAttendanceCodec.getState(decoded, slot))
        }
        val counts = BinaryAttendanceCodec.countStates(decoded)
        assertEquals(32, counts.present)
        assertEquals(32, counts.absent)
        assertEquals(32, counts.cancelled)
        assertEquals(64, counts.total)
        assertEquals(50.0, counts.percentage, 0.001)
    }

    @Test
    fun `dynamically grows beyond 128 sessions and decodes multi-class days with notes`() {
        var bitmap = BinaryAttendanceCodec.emptyBitmap()
        val offsets = mutableListOf<Int>()
        val keys = mutableListOf<String>()
        val baseDay = BinaryAttendanceCodec.DEFAULT_BASE_EPOCH_DAY

        for (slot in 0 until 160) {
            val state = when {
                slot % 7 == 0 -> BinaryAttendanceCodec.STATE_ABSENT
                slot % 13 == 0 -> BinaryAttendanceCodec.STATE_CANCELLED
                else -> BinaryAttendanceCodec.STATE_PRESENT
            }
            bitmap = BinaryAttendanceCodec.setState(bitmap, slot, state)
            offsets.add(slot / 2) // 2 classes per day
            keys.add("slot_${(slot % 2) + 1}")
        }

        assertTrue("Expected dynamic growth past 32 bytes", bitmap.size >= 64)
        val sessions = BinaryAttendanceCodec.decodeSessions(
            bitmap = bitmap,
            baseEpochDay = baseDay,
            slotDayOffsets = offsets,
            slotKeys = keys,
            notesBySlot = mapOf(159 to "Extra lab session")
        )
        assertEquals(160, sessions.size)
        assertEquals(LocalDate.ofEpochDay(baseDay).toString(), sessions[0].dateIso)
        assertEquals(sessions[0].dateIso, sessions[1].dateIso)
        assertEquals("slot_1", sessions[0].slotId)
        assertEquals("slot_2", sessions[1].slotId)
        assertEquals("Extra lab session", sessions[159].note)
    }

    @Test
    fun `status encoding matches SQL contract`() {
        assertEquals(BinaryAttendanceCodec.STATE_PRESENT, BinaryAttendanceCodec.encodeStatus("PRESENT"))
        assertEquals(BinaryAttendanceCodec.STATE_ABSENT, BinaryAttendanceCodec.encodeStatus("ABSENT"))
        assertEquals(BinaryAttendanceCodec.STATE_CANCELLED, BinaryAttendanceCodec.encodeStatus("CANCELLED"))
        assertEquals(BinaryAttendanceCodec.STATE_UNMARKED, BinaryAttendanceCodec.encodeStatus("UNKNOWN"))
        assertNull(BinaryAttendanceCodec.decodeStatus(BinaryAttendanceCodec.STATE_UNMARKED))
    }
}
