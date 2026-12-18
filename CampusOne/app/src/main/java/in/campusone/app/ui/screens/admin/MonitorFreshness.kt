package `in`.campusone.app.ui.screens.admin

internal enum class MonitorFreshness { HISTORICAL, RUNNING, STALE_HEARTBEAT, RECENT, LATE, UNKNOWN }

/** Freshness describes telemetry recency, not the success of the last run. */
internal fun monitorFreshness(
    status: String,
    isLatest: Boolean,
    startedAt: Long,
    finishedAt: Long,
    heartbeatAt: Long,
    now: Long
): MonitorFreshness {
    if (!isLatest) return MonitorFreshness.HISTORICAL
    if (status.equals("RUNNING", ignoreCase = true)) {
        return if (heartbeatAt <= 0L || now - heartbeatAt > 15 * 60_000L) {
            MonitorFreshness.STALE_HEARTBEAT
        } else MonitorFreshness.RUNNING
    }
    val lastActivity = maxOf(startedAt, finishedAt, heartbeatAt)
    if (lastActivity <= 0L || lastActivity > now + 5 * 60_000L) return MonitorFreshness.UNKNOWN
    return if (now - lastActivity > 35 * 60_000L) MonitorFreshness.LATE else MonitorFreshness.RECENT
}
