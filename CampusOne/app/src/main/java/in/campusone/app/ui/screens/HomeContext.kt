package `in`.campusone.app.ui.screens

import java.time.LocalTime

enum class HomeTimeOfDay { MORNING, AFTERNOON, EVENING }

fun homeTimeOfDay(now: LocalTime): HomeTimeOfDay = when (now.hour) {
    in 5..11 -> HomeTimeOfDay.MORNING
    in 12..16 -> HomeTimeOfDay.AFTERNOON
    else -> HomeTimeOfDay.EVENING
}

fun academicYearForSemester(semester: Int): Int =
    ((semester.coerceIn(1, 8) - 1) / 2) + 1
