package `in`.campusone.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationDeduplicationTest {
    @Test
    fun sameDigestKeyAlwaysMapsToTheSameNotificationId() {
        val key = "a8b91f4e7c4d5a2f"
        assertEquals(stableNotificationId(key), stableNotificationId(key))
    }

    @Test
    fun notificationIdIsAlwaysNonNegative() {
        assertTrue(stableNotificationId("digest-with-negative-hash") >= 0)
        assertTrue(stableNotificationId("digest-with-positive-hash") >= 0)
    }
}
