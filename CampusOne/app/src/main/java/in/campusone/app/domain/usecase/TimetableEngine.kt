package `in`.campusone.app.domain.usecase

import `in`.campusone.app.domain.model.TimetableSlot
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class SlotLiveState {
    COMPLETED,
    ONGOING,
    UP_NEXT,
    UPCOMING_LATER
}

data class EvaluatedSlot(
    val slot: TimetableSlot,
    val state: SlotLiveState,
    val minutesUntilStart: Long? = null,
    val minutesRemaining: Long? = null
)

data class NextClassResult(
    val slot: TimetableSlot,
    val isOngoing: Boolean,
    val isToday: Boolean,
    val minutesUntilStart: Long
)

object TimetableEngine {
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val singleDigitHourFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")

    fun parseTime(hhMm: String): LocalTime = LocalTime.parse(hhMm.trim(), timeFormatter)

    /**
     * Never throws. Accepts "09:00" and "9:00"; returns null for a row that was
     * published with a time this app cannot read, so one bad row cannot take the
     * whole timetable down.
     */
    fun parseTimeOrNull(hhMm: String): LocalTime? {
        val value = hhMm.trim()
        return runCatching { LocalTime.parse(value, timeFormatter) }
            .recoverCatching { LocalTime.parse(value, singleDigitHourFormatter) }
            .getOrNull()
    }

    private fun isParsable(slot: TimetableSlot): Boolean {
        val start = parseTimeOrNull(slot.startTime) ?: return false
        val end = parseTimeOrNull(slot.endTime) ?: return false
        return slot.dayOfWeek in 1..7 && end.isAfter(start)
    }

    // A class starting in 20 seconds is still a minute away on a minute-resolution display.
    private fun minutesBetween(start: LocalTime, end: LocalTime): Long =
        Duration.between(start.withSecond(0).withNano(0), end).toMinutes()

    /**
     * Evaluates today's slots in chronological order and marks COMPLETED, ONGOING,
     * the single earliest upcoming class as UP_NEXT, and remaining as UPCOMING_LATER.
     */
    fun evaluateTodaySchedule(
        allSlots: List<TimetableSlot>,
        now: LocalDateTime,
        selectedSubjectIds: Set<String> = emptySet()
    ): List<EvaluatedSlot> {
        val todayDayValue = now.dayOfWeek.value
        val currentTime = now.toLocalTime()

        val filtered = allSlots
            .filter { it.dayOfWeek == todayDayValue }
            .filter { !it.isElective || selectedSubjectIds.isEmpty() || it.subjectId in selectedSubjectIds }
            .filter { isParsable(it) }
            .sortedBy { parseTimeOrNull(it.startTime) ?: LocalTime.MAX }

        var upNextAssigned = false
        return filtered.map { slot ->
            val start = parseTimeOrNull(slot.startTime) ?: LocalTime.MIN
            val end = parseTimeOrNull(slot.endTime) ?: LocalTime.MAX

            when {
                !currentTime.isBefore(end) -> {
                    EvaluatedSlot(slot, SlotLiveState.COMPLETED)
                }
                !currentTime.isBefore(start) && currentTime.isBefore(end) -> {
                    val rem = minutesBetween(currentTime, end)
                    EvaluatedSlot(slot, SlotLiveState.ONGOING, minutesRemaining = rem)
                }
                else -> {
                    val until = minutesBetween(currentTime, start)
                    val state = if (!upNextAssigned) {
                        upNextAssigned = true
                        SlotLiveState.UP_NEXT
                    } else {
                        SlotLiveState.UPCOMING_LATER
                    }
                    EvaluatedSlot(slot, state, minutesUntilStart = until)
                }
            }
        }
    }

    /**
     * Finds the currently ongoing class or the next upcoming class across the week
     * (used by Home Dashboard and Glance Home-Screen Widget).
     */
    fun findNextOrOngoingClass(
        allSlots: List<TimetableSlot>,
        now: LocalDateTime,
        selectedSubjectIds: Set<String> = emptySet()
    ): NextClassResult? {
        val eligible = allSlots
            .filter { !it.isElective || selectedSubjectIds.isEmpty() || it.subjectId in selectedSubjectIds }
            .filter { isParsable(it) }
        if (eligible.isEmpty()) return null

        val currentDay = now.dayOfWeek.value
        val currentTime = now.toLocalTime()

        // 1. Check today's remaining or ongoing classes first
        val todaySlots = eligible
            .filter { it.dayOfWeek == currentDay }
            .sortedBy { parseTimeOrNull(it.startTime) ?: LocalTime.MAX }

        for (slot in todaySlots) {
            val start = parseTimeOrNull(slot.startTime) ?: continue
            val end = parseTimeOrNull(slot.endTime) ?: continue
            if (!currentTime.isBefore(start) && currentTime.isBefore(end)) {
                return NextClassResult(
                    slot = slot,
                    isOngoing = true,
                    isToday = true,
                    minutesUntilStart = 0L
                )
            }
            if (currentTime.isBefore(start)) {
                return NextClassResult(
                    slot = slot,
                    isOngoing = false,
                    isToday = true,
                    minutesUntilStart = minutesBetween(currentTime, start)
                )
            }
        }

        // 2. Look ahead up to 7 days for the next scheduled class
        for (offset in 1..7) {
            val targetDay = ((currentDay - 1 + offset) % 7) + 1
            val daySlots = eligible
                .filter { it.dayOfWeek == targetDay }
                .sortedBy { parseTimeOrNull(it.startTime) ?: LocalTime.MAX }
            if (daySlots.isNotEmpty()) {
                val firstSlot = daySlots.first()
                val nextDate = now.toLocalDate().plusDays(offset.toLong())
                val nextDateTime = LocalDateTime.of(
                    nextDate,
                    parseTimeOrNull(firstSlot.startTime) ?: continue
                )
                val mins = Duration.between(now.withSecond(0).withNano(0), nextDateTime).toMinutes()
                return NextClassResult(
                    slot = firstSlot,
                    isOngoing = false,
                    isToday = false,
                    minutesUntilStart = mins
                )
            }
        }
        return null
    }
}
