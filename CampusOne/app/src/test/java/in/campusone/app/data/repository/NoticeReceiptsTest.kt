package `in`.campusone.app.data.repository

import `in`.campusone.app.service.acceptPushRecipient
import `in`.campusone.app.service.noticeAlertKey
import org.junit.Assert.*
import org.junit.Test

class NoticeReceiptsTest {
    @Test fun offlineTapWinsOverStaleSnapshot() {
        val reads = queueReceipts(emptySet(), setOf("a", "b"), true)
        assertEquals(setOf("a", "b", "c"), reconcileReceipts(setOf("c"), reads))
        val undo = queueReceipts(reads, setOf("a"), false)
        assertEquals(setOf("b"), reconcileReceipts(setOf("a"), undo))
        assertEquals(setOf("-a"), undo - reads)
    }

    @Test fun confirmedRemoteUnreadSurvivesNextSync() {
        assertEquals(setOf("b"), reconcileReceipts(setOf("b"), emptySet()))
    }

    @Test fun receiptIsScopedToAccountAndTarget() {
        assertFalse(acceptPushRecipient(null, null))
        assertFalse(acceptPushRecipient("b", "a"))
        assertTrue(acceptPushRecipient("a", "a"))
        assertTrue(acceptPushRecipient("a", null))
        assertNotEquals(noticeAlertKey("a", "1"), noticeAlertKey("b", "1"))
        assertNotEquals(noticeAlertKey("a", "1"), noticeAlertKey("a", "2"))
    }
}
