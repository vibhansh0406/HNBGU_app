package `in`.campusone.app.ui.screens.admin

import org.junit.Assert.assertEquals
import org.junit.Test

class MonitorFreshnessTest {
    private val now = 10_000_000L

    @Test fun oldSuccessfulRunIsLate() {
        assertEquals(MonitorFreshness.LATE, monitorFreshness("SUCCESS", true, now - 50 * 60_000L, now - 40 * 60_000L, now - 40 * 60_000L, now))
    }

    @Test fun recentlyFinishedRunIsRecent() {
        assertEquals(MonitorFreshness.RECENT, monitorFreshness("SUCCESS", true, now - 20 * 60_000L, now - 10 * 60_000L, now - 10 * 60_000L, now))
    }

    @Test fun runningJobWithoutRecentHeartbeatIsStale() {
        assertEquals(MonitorFreshness.STALE_HEARTBEAT, monitorFreshness("RUNNING", true, now - 20 * 60_000L, 0, now - 16 * 60_000L, now))
        assertEquals(MonitorFreshness.STALE_HEARTBEAT, monitorFreshness("RUNNING", true, now, 0, 0, now))
    }

    @Test fun recentHeartbeatKeepsRunningJobActive() {
        assertEquals(MonitorFreshness.RUNNING, monitorFreshness("RUNNING", true, now - 30 * 60_000L, 0, now - 60_000L, now))
    }

    @Test fun oldSelectedHistoryIsNotReportedAsCurrentOutage() {
        assertEquals(MonitorFreshness.HISTORICAL, monitorFreshness("SUCCESS", false, now - 90 * 60_000L, 0, 0, now))
        assertEquals(MonitorFreshness.UNKNOWN, monitorFreshness("SUCCESS", true, 0, 0, 0, now))
        assertEquals(MonitorFreshness.UNKNOWN, monitorFreshness("SUCCESS", true, now + 10 * 60_000L, 0, 0, now))
    }
}
