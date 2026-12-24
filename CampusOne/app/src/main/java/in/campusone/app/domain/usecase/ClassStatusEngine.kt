package `in`.campusone.app.domain.usecase

import `in`.campusone.app.data.local.entity.TimetableSlotEntity
import `in`.campusone.app.domain.model.ClassStatus
import java.time.LocalDate

/**
 * Resolves which status event is in effect for each slot on a given campus
 * date. Pure: the caller supplies the date (computed in Asia/Kolkata), never
 * the device clock.
 */
object ClassStatusEngine {
    fun effective(
        slots: List<TimetableSlotEntity>,
        statuses: List<ClassStatus>,
        date: LocalDate,
    ): Map<String, ClassStatus> {
        val todaySlotIds = slots
            .filter { it.dayOfWeek == date.dayOfWeek.value }
            .map { it.id }
            .toSet()
        if (todaySlotIds.isEmpty()) return emptyMap()
        val dateIso = date.toString()
        return statuses
            .asSequence()
            .filter { it.dateIso == dateIso }
            .filter { it.slotId in todaySlotIds }
            .groupBy { it.slotId }
            .mapValues { (_, events) -> events.maxBy { it.createdAtMillis } }
    }
}
