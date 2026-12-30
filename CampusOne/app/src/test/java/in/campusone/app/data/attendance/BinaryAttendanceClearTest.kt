package `in`.campusone.app.data.attendance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BinaryAttendanceClearTest {

    @Test
    fun `parses canonical ids and trims slot ids`() {
        val entries = BinaryAttendanceSyncAdapter.parseClearEntries(
            listOf("cs101_2026-09-02_s2 ", "cs101_2026-09-02_   ", "cs101_2026-09-02_s2 ")
        )
        assertEquals(2, entries.size)
        assertEquals("cs101", entries[0]["subject_id"])
        assertEquals("2026-09-02", entries[0]["date_iso"])
        assertEquals("s2", entries[0]["slot_id"])
        assertEquals(BinaryAttendanceCodec.STATE_UNMARKED, entries[0]["state"])
        assertEquals("default", entries[1]["slot_id"])
    }

    @Test
    fun `resolves legacy att- ids from lookup and skips unknown ones`() {
        val entries = BinaryAttendanceSyncAdapter.parseClearEntries(
            logIds = listOf("att-legacy-1", "att-missing-2", "bad-id"),
            semKey = 262,
            legacyLookup = mapOf("att-legacy-1" to ("math201" to "2026-08-14"))
        )
        assertEquals(1, entries.size)
        assertEquals("math201", entries[0]["subject_id"])
        assertEquals("2026-08-14", entries[0]["date_iso"])
        assertEquals("att-legacy-1", entries[0]["slot_id"])
        assertEquals(262, entries[0]["sem_key"])
        assertEquals(BinaryAttendanceCodec.STATE_UNMARKED, entries[0]["state"])
        assertEquals("", entries[0]["note"])
    }

    @Test
    fun `returns empty when only malformed ids provided`() {
        val entries = BinaryAttendanceSyncAdapter.parseClearEntries(listOf("", "not-a-valid-id"))
        assertTrue(entries.isEmpty())
    }
}
