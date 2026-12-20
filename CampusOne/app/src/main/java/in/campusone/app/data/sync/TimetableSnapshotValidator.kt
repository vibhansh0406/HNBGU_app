package `in`.campusone.app.data.sync

/** A malformed remote row cannot become an invented class or clear the cached timetable. */
object TimetableSnapshotValidator {
    private val clock = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

    fun isValid(row: Map<String, Any>): Boolean {
        val id = row["id"] as? String ?: return false
        val subject = row["subject_name"] as? String ?: return false
        val number = row["day_of_week"] as? Number ?: return false
        val day = number.toInt()
        val start = row["start_time"] as? String ?: return false
        val end = row["end_time"] as? String ?: return false
        return id.isNotBlank() && subject.isNotBlank() &&
            day in 1..7 && number.toDouble() == day.toDouble() &&
            clock.matches(start) && clock.matches(end) && start < end
    }
}
