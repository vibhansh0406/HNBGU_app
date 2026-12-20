package `in`.campusone.app.data.local.dao

import `in`.campusone.app.data.local.entity.AppNotificationEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSnapshotTest {
    private fun alert(id: String, read: Boolean = false, uid: String = "student") =
        AppNotificationEntity(id, uid, "NOTICE", "Notice", "Body", "NOTICE", id, read, 1L)

    @Test fun staleRefreshCannotResurrectLocalUnread() {
        val merged = mergeNotificationSnapshot("student", setOf("old"), listOf(alert("old"), alert("new")))
        assertTrue(merged[0].isRead)
        assertFalse(merged[1].isRead)
    }

    @Test fun remoteReadStateAndNewMetadataRetained() {
        val incoming = alert("server-read", true).copy(title = "Updated notice")
        assertEquals(listOf(incoming), mergeNotificationSnapshot("student", emptySet(), listOf(incoming)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOtherAccountBeforeCacheReplacement() {
        mergeNotificationSnapshot("student", setOf("old"), listOf(alert("old", uid = "other")))
    }
}
