package `in`.campusone.app.data.remote

/** Column order in campusone_owner_overview.days. Counts include the current partial IST day. */
enum class OwnerMetric { PROFILES, NOTICES, RESOURCES, EVENTS, REPORTS, AUDIT }

data class OwnerOverview(
    val atMillis: Long,
    val profiles: Int,
    val onboarded: Int,
    val suspended: Int,
    val moderators: Int,
    val representatives: Int,
    val pendingRoles: Int,
    val pendingReports: Int,
    val pendingReviews: Int,
    val unassigned: Int,
    val submitted: Int,
    val runs: Int,
    val runIssues: Int,
    val notificationFailures: Int,
    private val days: List<List<Int>>
) {
    fun series(metric: OwnerMetric, window: Int): List<Int> {
        require(window == 7 || window == 30)
        return days.takeLast(window).map { it[metric.ordinal] }
    }
}

internal fun decodeOwnerOverview(data: Map<*, *>, days: List<List<Any?>>): OwnerOverview {
    fun count(value: Any?): Int {
        require(value is Number && value.toLong() in 0L..Int.MAX_VALUE.toLong() &&
            value.toDouble() == value.toLong().toDouble())
        return value.toInt()
    }
    val at = (data["at_ms"] as? Number)?.toLong()
    require(at != null && at > 0)
    require(days.size == 30 && days.all { it.size == OwnerMetric.entries.size })
    return OwnerOverview(
        at, count(data["total"]), count(data["onboarded"]), count(data["suspended"]),
        count(data["moderators"]), count(data["reps"]), count(data["roles"]), count(data["reports"]),
        count(data["reviews"]), count(data["unassigned"]), count(data["submitted"]),
        count(data["runs"]), count(data["issues"]), count(data["failures"]),
        days.map { row -> row.map(::count) }
    ).also {
        require(it.onboarded <= it.profiles && it.suspended <= it.profiles)
        require(it.runIssues <= it.runs && it.unassigned.toLong() + it.submitted <= it.pendingReviews)
    }
}
