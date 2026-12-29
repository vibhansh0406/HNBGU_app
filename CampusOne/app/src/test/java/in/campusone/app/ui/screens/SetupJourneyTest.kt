package `in`.campusone.app.ui.screens

import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.ui.navigation.BottomNavTab
import org.junit.Assert.*
import org.junit.Test

class SetupJourneyTest {
    @Test fun academicDefaultsCannotSlipThrough() {
        val campus = HnbguAcademicCatalog.campuses.first()
        assertFalse(canAdvanceSetup(0, true, "", -1, 0, ""))
        assertTrue(canAdvanceSetup(0, true, campus, -1, 0, ""))
        assertFalse(canAdvanceSetup(1, true, campus, -1, 0, ""))
        assertFalse(canAdvanceSetup(2, true, campus, 0, 0, "A"))
        assertFalse(canAdvanceSetup(3, true, campus, 0, 1, ""))
        assertFalse(canAdvanceSetup(3, false, campus, 0, 1, "A"))
        assertTrue(canAdvanceSetup(3, true, campus, 0, 1, "A"))
    }

    @Test fun courseIdStaysStableAcrossSearch() {
        val choices = matchingCourses("BSc geoLogy")
        assertEquals("bsc_geology", HnbguAcademicCatalog.courses[choices.single()].first)
        assertEquals(choices, matchingCourses("B.Sc. geology"))
        assertTrue(matchingCourses("nonexistent").isEmpty())
    }

    @Test fun tourRequiresCompletedSetupAndYieldsToPush() {
        assertTrue(mayStartTour("a", "a", true, false))
        assertFalse(mayStartTour(null, "a", true, false))
        assertFalse(mayStartTour("b", "a", true, false))
        assertFalse(mayStartTour("a", "a", false, false))
        assertFalse(mayStartTour("a", "a", true, true))
        assertEquals(BottomNavTab.entries.toList(), tourStops(true, true))
        assertEquals(listOf(BottomNavTab.HOME, BottomNavTab.TIMETABLE, BottomNavTab.MORE), tourStops(false, false))
    }
}
