package `in`.campusone.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerOverviewTest {
    private val data = mapOf("at_ms" to 1800000000000L, "total" to 4000L, "onboarded" to 3290L,
        "suspended" to 3L, "moderators" to 8L, "reps" to 6L, "roles" to 2L, "reports" to 0L,
        "reviews" to 501L, "unassigned" to 400L, "submitted" to 99L, "runs" to 72L,
        "issues" to 4L, "failures" to 1L)
    private val days = List(30) { listOf(it, 1, 2, 3, 4, 5) }

    @Test fun latestSevenAndFullMonthUseTheCorrectColumns() {
        val result = decodeOwnerOverview(data, days)
        assertEquals(4000, result.profiles)
        assertEquals(501, result.pendingReviews)
        assertEquals((23..29).toList(), result.series(OwnerMetric.PROFILES, 7))
        assertEquals(150, result.series(OwnerMetric.AUDIT, 30).sum())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsMissingDataInsteadOfShowingZero() {
        decodeOwnerOverview(data - "reports", days)
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesIncompleteTrend() {
        decodeOwnerOverview(data, days.drop(1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInconsistentReviewCounts() {
        decodeOwnerOverview(data + ("reviews" to 3L), days)
    }
}
