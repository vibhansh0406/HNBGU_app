package `in`.campusone.app

import `in`.campusone.app.ui.screens.MoreSubScreen
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationDestinationTest {
    @Test fun normalizeTargetsAndKeepDetailIds() {
        val notice = notificationDestination(" notice ", " n1 ")
        assertEquals(BottomNavTab.NOTICES, notice.tab)
        assertEquals("n1", notice.noticeId)
        val task = notificationDestination("ASSIGNMENT", "t1")
        assertEquals(MoreSubScreen.ASSIGNMENTS, task.screen)
        assertEquals("t1", task.assignmentId)
    }

    @Test fun routeKnownAcademicAndCampusItemsOnly() {
        assertEquals(MoreSubScreen.EXAMS_SYLLABUS, notificationDestination("EXAM", "e").screen)
        assertEquals(MoreSubScreen.NOTES_PYQ, notificationDestination("STUDY_MATERIAL", "r").screen)
        assertEquals(MoreSubScreen.EVENTS_CLUBS, notificationDestination("EVENT", "e").screen)
        assertEquals(MoreSubScreen.NOTIFICATIONS, notificationDestination("SUPER_ADMIN", "x").screen)
        assertEquals(MoreSubScreen.NOTIFICATIONS, notificationDestination("POST", "x").screen)
    }
}
