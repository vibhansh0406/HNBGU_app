package `in`.campusone.app.ui.screens

import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.ui.navigation.BottomNavTab

internal fun canAdvanceSetup(
    step: Int, identityReady: Boolean, campus: String, course: Int, semester: Int, section: String
): Boolean {
    if (!identityReady || campus !in HnbguAcademicCatalog.campuses || step !in 0..3) return false
    if (step >= 1 && course !in HnbguAcademicCatalog.courses.indices) return false
    return step < 2 || (semester in 1..8 && section in listOf("A", "B", "C"))
}

private val punctuation = Regex("[.()\\s_&-]+")
private fun keyFor(text: String) = text.lowercase().replace(punctuation, "")

internal fun matchingCourses(query: String): List<Int> {
    val terms = query.trim().split(Regex("\\s+")).map(::keyFor)
    val courses = HnbguAcademicCatalog.courses
    return courses.indices.filter { index ->
        val (id, label) = courses[index]
        val key = keyFor(id) + " " + keyFor(label.replace("(Hons)", "")) + " " + keyFor(label)
        terms.all { it in key }
    }
}

internal fun tourStops(attendance: Boolean, notices: Boolean) = buildList {
    add(BottomNavTab.HOME)
    if (attendance) add(BottomNavTab.ATTENDANCE)
    add(BottomNavTab.TIMETABLE)
    if (notices) add(BottomNavTab.NOTICES)
    add(BottomNavTab.MORE)
}

internal fun mayStartTour(savedBy: String?, activeUser: String, onboarded: Boolean, deepLink: Boolean) =
    onboarded && activeUser.isNotBlank() && savedBy == activeUser && !deepLink
