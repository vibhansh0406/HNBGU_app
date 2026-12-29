package `in`.campusone.app

import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.service.notificationLine
import `in`.campusone.app.ui.screens.canComposeNotice
import org.junit.Assert.*
import org.junit.Test

class StudentSurfaceTest {
    @Test fun publicationRequiresTheRightRoleAndApproval() {
        assertFalse(canComposeNotice(UserRole.STUDENT, true))
        assertFalse(canComposeNotice(UserRole.MODERATOR, false))
        assertTrue(canComposeNotice(UserRole.MODERATOR, true))
        assertTrue(canComposeNotice(UserRole.ADMIN, false))
        assertTrue(canComposeNotice(UserRole.CR, false))
    }

    @Test fun notificationPreviewKeepsHindiAndFoldsSpacing() {
        assertEquals("समय बदला है", notificationLine("  समय\r\nबदला\u00a0है  "))
        assertEquals("CS 201 · 10:45", notificationLine("CS 201\t·\n10:45"))
        assertEquals("", notificationLine("\n\r "))
    }

    @Test fun budgetHonoursBuildAndDeviceSignalsIndependently() {
        val regular = DeviceBudget.choose(false, false, 256)
        assertFalse(regular.compact)
        assertFalse(DeviceBudget.choose(false, false, null).compact)
        for (budget in listOf(DeviceBudget.choose(true, false, 256),
            DeviceBudget.choose(false, true, 256), DeviceBudget.choose(false, false, 128))) {
            assertTrue(budget.compact)
            assertTrue(budget.memoryBytes < regular.memoryBytes)
            assertTrue(budget.diskBytes < regular.diskBytes)
        }
    }
}
