package `in`.campusone.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicCachePolicyTest {

    private val validNotice = mapOf<String, Any>(
        "id" to "n1",
        "section_key" to "global",
        "source_origin" to "HNBGU_AUTO",
        "is_hidden" to false,
        "is_official" to true,
        "title" to "Exam Circular",
        "audience" to mapOf("isEntireUniversity" to true)
    )

    private val validCalendar = mapOf<String, Any>(
        "id" to "c1",
        "source_key" to "sk1",
        "title" to "Winter Break",
        "course_code" to "",
        "is_official" to true,
        "audience" to mapOf("isEntireUniversity" to true)
    )

    @Test
    fun `public cache URL validation requires clean HTTPS URL`() {
        assertTrue(PublicCachePolicy.isValidPublicCacheUrl("https://cache.campusone.workers.dev"))
        assertFalse(PublicCachePolicy.isValidPublicCacheUrl(""))
        assertFalse(PublicCachePolicy.isValidPublicCacheUrl("http://cache.campusone.workers.dev"))
        assertFalse(PublicCachePolicy.isValidPublicCacheUrl("https://user:pass@cache.campusone.workers.dev"))
        assertFalse(PublicCachePolicy.isValidPublicCacheUrl("https://cache.campusone.workers.dev/bad path"))
    }

    @Test
    fun `public notice eligibility rejects hidden, private, manual, targeted, and disallowed keys`() {
        assertTrue(PublicCachePolicy.isPublicNoticeEligible(validNotice))
        assertFalse(PublicCachePolicy.isPublicNoticeEligible(validNotice + ("is_hidden" to true)))
        assertFalse(PublicCachePolicy.isPublicNoticeEligible(validNotice + ("is_official" to false)))
        assertFalse(PublicCachePolicy.isPublicNoticeEligible(validNotice + ("section_key" to "bsc_sem3")))
        assertFalse(PublicCachePolicy.isPublicNoticeEligible(validNotice + ("source_origin" to "MANUAL")))
        assertFalse(
            PublicCachePolicy.isPublicNoticeEligible(
                validNotice + ("audience" to mapOf("isEntireUniversity" to true, "courseIds" to listOf("bsc_cs")))
            )
        )
        assertFalse(PublicCachePolicy.isPublicNoticeEligible(validNotice + ("author_uid" to "secret")))
    }

    @Test
    fun `public calendar eligibility rejects scoped, unofficial, and disallowed keys`() {
        assertTrue(PublicCachePolicy.isPublicCalendarEligible(validCalendar))
        assertFalse(PublicCachePolicy.isPublicCalendarEligible(validCalendar + ("is_official" to false)))
        assertFalse(PublicCachePolicy.isPublicCalendarEligible(validCalendar + ("course_code" to "CS301")))
        assertFalse(PublicCachePolicy.isPublicCalendarEligible(validCalendar + ("semester" to 3)))
        assertFalse(PublicCachePolicy.isPublicCalendarEligible(validCalendar + ("source_hash" to "abc")))
    }

    @Test
    fun `authoritative merge prevents stale deletions and duplicates`() {
        val authoritative = listOf(
            validNotice + ("title" to "Updated Title"),
            validNotice + mapOf("id" to "n1", "title" to "Duplicate Dropped")
        )
        val stalePublic = listOf(
            validNotice + ("title" to "Stale Title"),
            validNotice + mapOf("id" to "deleted_notice", "title" to "Should Not Resurrect")
        )
        val merged = PublicCachePolicy.mergeAuthoritativeWithPublic(authoritative, stalePublic, keyField = "id")
        assertEquals(1, merged.size)
        assertEquals("n1", merged[0]["id"])
        assertEquals("Updated Title", merged[0]["title"])
    }

    @Test
    fun `dedupeByKey uses source_key with id fallback for calendar events`() {
        val rows = listOf(
            validCalendar,
            validCalendar + ("id" to "c1-dup"),
            validCalendar + mapOf("id" to "c2", "source_key" to "")
        )
        val deduped = PublicCachePolicy.dedupeByKey(rows, keyField = "source_key")
        assertEquals(2, deduped.size)
        assertEquals("sk1", deduped[0]["source_key"])
        assertEquals("c2", deduped[1]["id"])
    }
}
