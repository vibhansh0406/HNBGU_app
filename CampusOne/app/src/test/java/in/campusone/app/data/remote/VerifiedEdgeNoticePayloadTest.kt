package `in`.campusone.app.data.remote

import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest

class VerifiedEdgeNoticePayloadTest {
    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    @Test fun verifiesUnicodeEscapesAndMetadata() {
        val head = "{\"id\":\"x\",\"title\":"
        val tail = ",\"author_uid\":\"owner\"}"
        val exact = head + "\"हिन्दी \\\"x\\\"\",\"body\":\"line\\nslash/\\\\\"" + tail
        assertEquals(exact, VerifiedEdgeNoticePayload.hydrate(head, tail, "हिन्दी \"x\"", "line\nslash/\\", hash(exact)))
        assertNull(VerifiedEdgeNoticePayload.hydrate(head, tail, "stale", "line\nslash/\\", hash(exact)))
    }

    @Test fun checksNullAndCalendarDescription() {
        val head = "{\"title\":"
        val tail = ",\"event_date\":\"2027-01-01\"}"
        val exact = head + "null,\"description\":\"holiday\"" + tail
        assertEquals(exact, VerifiedEdgeNoticePayload.hydrate(head, tail, null, "holiday", hash(exact), "description"))
        assertNull(VerifiedEdgeNoticePayload.hydrate(head, tail, 3, "holiday", hash(exact), "description"))
        assertNull(VerifiedEdgeNoticePayload.hydrate(head, tail, null, "holiday", hash(exact), "private"))
    }
}
