package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.navigation.MoreSubScreen
import `in`.campusone.app.ui.theme.C1WindowSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DaybookLayoutTest {
    @Test fun timetableUsesRemainingWidthAndFontScale() {
        assertEquals(1, scheduleColumns(288f, 1f))
        assertEquals(2, scheduleColumns(328f, 1f))
        assertEquals(1, scheduleColumns(328f, 1.3f))
        assertEquals(2, scheduleColumns(624f, 1.3f))
        assertEquals(3, scheduleColumns(840f, 1.3f))
        assertEquals(2, scheduleColumns(840f, 2f))
    }

    @Test fun noticePanesNeedEnoughSpaceForBothTheIndexAndReader() {
        assertFalse(showNoticePanes(C1WindowSize.MEDIUM, 752f, 1f))
        assertFalse(showNoticePanes(C1WindowSize.LARGE, 735f, 1f))
        assertTrue(showNoticePanes(C1WindowSize.LARGE, 736f, 1.3f))
        assertFalse(showNoticePanes(C1WindowSize.EXPANDED, 1120f, 1.5f))
        assertTrue(showNoticePanes(C1WindowSize.EXPANDED, 1120f, 1f))
    }

    @Test fun restoredStaffPagesDoNotFlashForStudentsOrWhileOwnerIsLoading() {
        for (page in MoreSubScreen.entries.filter { it.isAdminSection || it.isSuperAdminSection }) {
            assertFalse(page.canDrawPortal(identityLoaded = true, owner = false, staff = false))
            assertFalse(page.canDrawPortal(identityLoaded = false, owner = true, staff = false))
            assertTrue(page.canDrawPortal(identityLoaded = true, owner = true, staff = false))
            assertEquals(page.isAdminSection, page.canDrawPortal(identityLoaded = true, owner = false, staff = true))
        }
    }

    @Test fun reviewLinksRedirectAndPublicPagesDoNotWaitForStaffIdentity() {
        assertFalse(MoreSubScreen.ACADEMIC_REVIEW_TASKS.canDrawPortal(true, true, true))
        assertTrue(MoreSubScreen.NOTES_PYQ.canDrawPortal(false, false, false))
        assertTrue(MoreSubScreen.NOTIFICATIONS.canDrawPortal(false, false, false))
    }
}
