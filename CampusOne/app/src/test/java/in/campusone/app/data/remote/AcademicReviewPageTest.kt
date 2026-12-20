package `in`.campusone.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AcademicReviewPageTest {
    private fun row(id: String, time: Long = 100): Map<String, Any> = mapOf("id" to id, "created_at" to time)
    private fun payload(total: Int, more: Boolean) = mapOf(
        "total" to total, "unassigned" to total, "in_progress" to 0, "submitted" to 0, "has_more" to more
    )

    @Test fun cursorUsesLastRowEvenWhenTimestampTies() {
        val page = decodeAcademicReviewPage(payload(129, true), listOf(row("b"), row("a")), 2)
        assertEquals(AcademicReviewCursor(100, "a"), page.next)
        assertEquals(129, page.counts.total)
    }

    @Test fun appendDeduplicatesAndUsesNewBoundary() {
        val first = decodeAcademicReviewPage(payload(3, true), listOf(row("b"), row("a")), 2)
        val last = decodeAcademicReviewPage(payload(3, false), listOf(row("a"), row("z", 99)), 2)
        val merged = first.append(last)
        assertEquals(listOf("b", "a", "z"), merged.rows.map { it["id"] })
        assertNull(merged.next)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPartialPageWhenServerClaimsMore() {
        decodeAcademicReviewPage(payload(3, true), listOf(row("a")), 2)
    }
}
