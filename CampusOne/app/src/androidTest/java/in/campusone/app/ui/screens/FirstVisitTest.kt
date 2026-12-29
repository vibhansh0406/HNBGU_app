package `in`.campusone.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1BottomBar
import `in`.campusone.app.ui.components.C1NavDestination
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.navigation.BottomNavTab
import `in`.campusone.app.ui.theme.CampusOneTheme
import `in`.campusone.app.ui.viewmodel.CoreUiState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** No session, account writes or network required. Captures only the test fixture. */
@RunWith(AndroidJUnit4::class)
class FirstVisitTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private fun label(id: Int) = compose.onNodeWithText(context.getString(id))
    private fun shot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureFixture") != "true") return
        compose.waitForIdle()
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        context.openFileOutput("fixture-$name.png", 0).use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }

    @Test fun setupReviewAndEdit() {
        var submissions = 0
        compose.setContent {
            CampusOneTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    OnboardingScreen(initialName = "Naina Joshi", initialEmail = "student@example.invalid",
                        googleEmailKnown = true) { name, _, campus, id, _, sem, section, role ->
                        assertEquals("Naina Joshi", name)
                        assertTrue(campus.startsWith("Birla"))
                        assertEquals("bsc_geology", id)
                        assertEquals(2, sem)
                        assertEquals("A", section)
                        assertEquals(UserRole.STUDENT, role)
                        submissions++
                    }
                }
            }
        }
        label(R.string.action_next).assertIsNotEnabled()
        compose.onNodeWithText("Birla").performScrollTo().performClick()
        shot("identity")
        label(R.string.action_next).performClick()
        label(R.string.action_next).assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("BSc geology")
        val course = "B.Sc. (Hons) Geology"
        compose.onNodeWithText(course).assertIsDisplayed()
        shot("course")
        compose.onNodeWithText(course).performClick()
        label(R.string.action_next).performClick()
        label(R.string.setup_check).assertIsNotEnabled()
        compose.onNodeWithText("1").performScrollTo().performClick()
        compose.onNodeWithText("A").performScrollTo().performClick()
        shot("class")
        label(R.string.setup_check).performClick()
        label(R.string.onboarding_your_class).performScrollTo().performClick()
        compose.onNodeWithText("2").performScrollTo().performClick()
        label(R.string.setup_apply).performClick()
        compose.onNodeWithText(context.getString(R.string.setup_class_value, 2, "A")).assertExists()
        shot("review")
        label(R.string.setup_save).performClick()
        compose.runOnIdle { assertEquals(1, submissions) }
    }

    @Test fun guideTracksNavigationAndFinishes() {
        var tab by mutableStateOf(BottomNavTab.HOME)
        var done by mutableStateOf(false)
        val stops = tourStops(true, true)
        val icons = listOf(Icons.Default.Home, Icons.Default.CheckCircle, Icons.Default.CalendarMonth,
            Icons.Default.Campaign, Icons.Default.GridView)
        val labels = listOf(R.string.river_day_today, R.string.river_attendance, R.string.river_plan,
            R.string.river_notices, R.string.nav_more_short)
        val tabs = labels.mapIndexed { i, res -> C1NavDestination(icons[i], icons[i], context.getString(res)) }
        val state = CoreUiState(isLoading = false, isOnboarded = true,
            profile = UserProfile(uid = "fixture", name = "Naina Joshi", courseId = "bsc_geology",
                semester = 2, section = "A", collegeName = "Birla Campus, Srinagar (Garhwal)"))
        compose.setContent {
            CampusOneTheme(dark = true) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) {
                            if (tab == BottomNavTab.HOME) HomeScreen(state, onOpenAssignment = {}, onOpenProfile = {},
                                onOpenAttendance = {}, onOpenTimetable = {}, onOpenNotices = {}, onOpenNotice = {},
                                onOpenMore = {}, onRetryRefresh = {}, onNightChange = {})
                        }
                        if (!done) CampusTour(tab, stops, tabs, { tab = it }, { done = true })
                        C1BottomBar(tabs, tab.ordinal, { tab = stops[it] })
                    }
                }
            }
        }
        label(R.string.tour_home).assertIsDisplayed()
        shot("guide")
        for (hint in listOf(R.string.tour_attendance, R.string.tour_plan, R.string.tour_notices, R.string.tour_more)) {
            label(R.string.action_next).performClick()
            label(hint).assertIsDisplayed()
        }
        label(R.string.tour_done).performClick()
        label(R.string.tour_more).assertDoesNotExist()
    }
}
