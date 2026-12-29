package `in`.campusone.app.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPolicyTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L

    @Test fun recentCheckMakesNoRequest() {
        assertTrue(SyncPolicy.withinCheckInterval(now, now - 5 * minute))
        assertFalse(SyncPolicy.withinCheckInterval(now, now - 21 * minute))
        assertFalse(SyncPolicy.withinCheckInterval(now, 0L))
    }

    @Test fun clockMovedBackwardsIsNotTreatedAsRecent() {
        assertFalse(SyncPolicy.withinCheckInterval(now, now + 10 * minute))
    }

    @Test fun cacheKeysIncludeAccountAndSection() {
        assertEquals("core:u1:bsc-life-1-A", SyncPolicy.coreKey("u1", "bsc-life-1-A"))
        assertFalse(SyncPolicy.coreKey("u1", "bsc-life-1-A") == SyncPolicy.coreKey("u1", "bsc-life-2-A"))
        assertFalse(SyncPolicy.timetableKey("u1", "scope") == SyncPolicy.timetableKey("u2", "scope"))
        assertFalse(SyncPolicy.coreKey("u1", "scope") == SyncPolicy.calendarKey("u1", "scope"))
    }

    @Test fun firstSyncAlwaysDownloads() {
        assertEquals(SyncPolicy.Action.DOWNLOAD, SyncPolicy.decide(now, 0L, null, "a", false))
    }

    @Test fun unchangedFingerprintSkips() {
        assertEquals(SyncPolicy.Action.SKIP, SyncPolicy.decide(now, now - 60 * minute, "a", "a", false))
    }

    @Test fun changedFingerprintDownloads() {
        assertEquals(SyncPolicy.Action.DOWNLOAD, SyncPolicy.decide(now, now - 60 * minute, "a", "b", false))
    }

    @Test fun missingServerFingerprintFallsBackToDownload() {
        assertEquals(SyncPolicy.Action.DOWNLOAD, SyncPolicy.decide(now, now - 60 * minute, "a", null, false))
    }

    @Test fun forceAlwaysDownloads() {
        assertEquals(SyncPolicy.Action.DOWNLOAD, SyncPolicy.decide(now, now - minute, "a", "a", true))
    }

    @Test fun fullRefreshSafetyNetAfter24Hours() {
        val old = now - SyncPolicy.FULL_REFRESH_MAX_AGE_MILLIS - minute
        assertEquals(SyncPolicy.Action.DOWNLOAD, SyncPolicy.decide(now, old, "a", "a", false))
    }

    @Test fun fingerprintJoinNeedsEveryKey() {
        val parts = mapOf("notices" to "x", "exams" to "y")
        assertEquals("notices=x", SyncPolicy.fingerprintOf(parts, listOf("notices")))
        assertEquals("notices=x|exams=y", SyncPolicy.fingerprintOf(parts, listOf("notices", "exams")))
        assertNull(SyncPolicy.fingerprintOf(parts, listOf("notices", "assignments")))
        assertNull(SyncPolicy.fingerprintOf(null, listOf("notices")))
    }

    @Test fun timetableAgeCheck() {
        assertTrue(SyncPolicy.isOlderThan(now, 0L, SyncPolicy.TIMETABLE_MAX_AGE_MILLIS))
        assertFalse(SyncPolicy.isOlderThan(now, now - minute, SyncPolicy.TIMETABLE_MAX_AGE_MILLIS))
    }

    @Test fun academicCalendarUsesSixHourFallbackCadence() {
        val sixHours = 6 * 60 * minute
        assertEquals(sixHours, SyncPolicy.ACADEMIC_CALENDAR_MAX_AGE_MILLIS)
        assertTrue(SyncPolicy.isOlderThan(now, now - sixHours - minute, SyncPolicy.ACADEMIC_CALENDAR_MAX_AGE_MILLIS))
        assertFalse(SyncPolicy.isOlderThan(now, now - sixHours + minute, SyncPolicy.ACADEMIC_CALENDAR_MAX_AGE_MILLIS))
    }
}
