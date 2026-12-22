package `in`.campusone.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusDestinationTest {

    @Test fun adminSectionsReturnToAdminPanel() {
        assertEquals(MoreSubScreen.ADMIN_PANEL, MoreSubScreen.ADMIN_NOTICES.parent)
        assertEquals(MoreSubScreen.ADMIN_PANEL, MoreSubScreen.ADMIN_MODERATION.parent)
        assertEquals(MoreSubScreen.HUB, MoreSubScreen.ADMIN_PANEL.parent)
    }

    @Test fun superAdminSectionsReturnToSuperAdmin() {
        assertEquals(MoreSubScreen.SUPER_ADMIN, MoreSubScreen.SUPER_ADMIN_USERS.parent)
        assertEquals(MoreSubScreen.SUPER_ADMIN, MoreSubScreen.SUPER_ADMIN_ACADEMIC.parent)
        assertEquals(MoreSubScreen.SUPER_ADMIN, MoreSubScreen.SUPER_ADMIN_MONITOR.parent)
        assertEquals(MoreSubScreen.SUPER_ADMIN, MoreSubScreen.SUPER_ADMIN_PUSH_TEST.parent)
        assertEquals(MoreSubScreen.SUPER_ADMIN, MoreSubScreen.SUPER_ADMIN_SECURITY.parent)
        assertEquals(MoreSubScreen.HUB, MoreSubScreen.SUPER_ADMIN.parent)
    }

    @Test fun studentScreensReturnToHub() {
        assertEquals(MoreSubScreen.HUB, MoreSubScreen.PROFILE.parent)
        assertEquals(MoreSubScreen.HUB, MoreSubScreen.COMMUNITY.parent)
        assertEquals(MoreSubScreen.HUB, MoreSubScreen.ACADEMIC_REVIEW_TASKS.parent)
        assertEquals(MoreSubScreen.HUB, MoreSubScreen.HUB.parent)
    }

    @Test fun sectionFlagsMatchRolePortals() {
        assertTrue(MoreSubScreen.ADMIN_PANEL.isAdminSection)
        assertTrue(MoreSubScreen.ADMIN_EXAMS.isAdminSection)
        assertTrue(MoreSubScreen.SUPER_ADMIN.isSuperAdminSection)
        assertTrue(MoreSubScreen.SUPER_ADMIN_ROLES.isSuperAdminSection)
        assertTrue(MoreSubScreen.SUPER_ADMIN_MONITOR.isSuperAdminSection)
        assertTrue(MoreSubScreen.SUPER_ADMIN_SECURITY.isSuperAdminSection)
        assertFalse(MoreSubScreen.SUPER_ADMIN_ROLES.isAdminSection)
        assertFalse(MoreSubScreen.ACADEMIC_REVIEW_TASKS.isAdminSection)
        assertFalse(MoreSubScreen.ACADEMIC_REVIEW_TASKS.isSuperAdminSection)
        assertFalse(MoreSubScreen.PROFILE.isAdminSection)
        assertFalse(MoreSubScreen.PROFILE.isSuperAdminSection)
    }

    @Test fun tabFromIndexIsSafe() {
        assertEquals(BottomNavTab.HOME, BottomNavTab.fromIndex(0))
        assertEquals(BottomNavTab.MORE, BottomNavTab.fromIndex(4))
        assertNull(BottomNavTab.fromIndex(5))
        assertNull(BottomNavTab.fromIndex(-1))
    }
}
