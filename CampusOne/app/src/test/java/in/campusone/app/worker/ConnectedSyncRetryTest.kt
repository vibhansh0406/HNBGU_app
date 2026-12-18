package `in`.campusone.app.worker

import `in`.campusone.app.data.remote.SyncHttpException
import `in`.campusone.app.data.remote.isRetryableSyncError
import `in`.campusone.app.data.remote.runIndependentSyncSteps
import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail

class ConnectedSyncRetryTest {
    @Test fun transientFailuresAreRetried() {
        assertTrue(isRetryableSyncError(IOException()))
        listOf(0, 500, 503).forEach { assertTrue(isRetryableSyncError(SyncHttpException(it))) }
    }

    @Test fun authAndPermanentFailuresAreNotRetried() {
        listOf(400, 401, 403, 404, 408, 429).forEach { assertFalse(isRetryableSyncError(SyncHttpException(it))) }
        assertFalse(isRetryableSyncError(IllegalStateException()))
    }

    @Test fun syncOutcomesAndRetryLimit() = runTest {
        var calls = 0
        assertEquals(SyncDecision.SUCCESS, runConnectedSync(0) { calls++ })
        assertEquals(1, calls)
        assertEquals(SyncDecision.RETRY, runConnectedSync(2) { throw IOException() })
        assertEquals(SyncDecision.FAILURE, runConnectedSync(3) { throw IOException() })
        assertEquals(SyncDecision.FAILURE, runConnectedSync(0) { throw SyncHttpException(403) })
    }

    @Test fun cancellationIsPropagated() = runTest {
        try {
            runConnectedSync(0) { throw CancellationException() }
            fail("Cancellation must be propagated")
        } catch (_: CancellationException) { }
    }

    @Test fun failedTimetableDoesNotBlockOtherDomainsAndPermanentErrorWins() = runTest {
        val called = mutableListOf<String>()
        try {
            runIndependentSyncSteps(listOf(
                { called.add("timetable"); throw IOException() },
                { called.add("notices"); throw SyncHttpException(403) },
                { called.add("attendance"); Unit }
            ))
            fail("Failure must reach the worker")
        } catch (error: SyncHttpException) {
            assertEquals(403, error.statusCode)
        }
        assertEquals(listOf("timetable", "notices", "attendance"), called)
    }

    @Test fun cancellationStopsRemainingDomains() = runTest {
        var nextCalled = false
        try {
            runIndependentSyncSteps(listOf(
                { throw CancellationException() },
                { nextCalled = true }
            ))
            fail("Cancellation must be propagated")
        } catch (_: CancellationException) { }
        assertFalse(nextCalled)
    }
}
