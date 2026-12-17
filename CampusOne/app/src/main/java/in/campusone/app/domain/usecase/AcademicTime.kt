package `in`.campusone.app.domain.usecase

import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Emits immediately on subscription and on wall-clock minute boundaries.
 * Collect downstream of the Room queries so time changes never trigger a network sync.
 */
internal fun academicMinutes(): Flow<Long> = flow {
    while (true) {
        emit(System.currentTimeMillis())
        delay(60_000L - System.currentTimeMillis() % 60_000L)
    }
}

internal fun calendarDaysUntil(
    eventMillis: Long,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault()
): Long {
    val event = Instant.ofEpochMilli(eventMillis).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return event.toEpochDay() - today.toEpochDay()
}
