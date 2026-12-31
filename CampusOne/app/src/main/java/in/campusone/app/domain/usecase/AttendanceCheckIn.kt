package `in`.campusone.app.domain.usecase

import `in`.campusone.app.domain.model.AttendanceLogItem
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.TimetableSlot
import java.time.LocalDate
import `in`.campusone.app.domain.model.SubjectAttendanceSummary
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * One scheduled class on one calendar date, together with whatever the student
 * has recorded for it. Hierarchy: day -> class occurrence -> attendance log.
 */
data class ClassOccurrence(
    val date: LocalDate,
    val slot: TimetableSlot,
    /** Stable per-slot key, e.g. "t0900". Survives timetable re-publishing. */
    val slotKey: String,
    /** Null means the class has not been marked yet. */
    val status: AttendanceStatus?,
    /**
     * Id of the stored log that backs [status]. Normally equals [logId]; it differs
     * only for old one-per-day "manual" logs that were matched to this class.
     */
    val backingLogId: String?,
    val hasEnded: Boolean,
    /** Stored slot key when an older manual entry supplies this occurrence. */
    val backingSlotKey: String? = null
) {
    val subjectId: String get() = slot.subjectId
    val logId: String get() = AttendanceCheckIn.logId(slot.subjectId, date, slotKey)

    fun mark(status: AttendanceStatus): AttendanceMark =
        AttendanceMark(subjectId, date, backingSlotKey ?: slotKey, status)
}

/** A single attendance write, used for batch updates. */
data class AttendanceMark(
    val subjectId: String,
    val date: LocalDate,
    val slotId: String,
    val status: AttendanceStatus
)

/**
 * Pure rules for the attendance check-in flow. No Android, Room or network types.
 *
 * Log ids stay `${subjectId}_${dateIso}_${slotId}` (the existing contract), but the
 * slot id is now derived from the class start time so two lectures of one subject
 * on the same day are two separate records.
 */
object AttendanceCheckIn {
    private val zone = java.time.ZoneId.of("Asia/Kolkata")

    fun campusDate(atMillis: Long = System.currentTimeMillis()): LocalDate =
        java.time.Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate()

    // An offline write can arrive after midnight. Validate the recorded edit day,
    // not the day WorkManager happened to get a connection.
    fun validEdit(date: LocalDate, editedAt: Long, now: Long): Boolean =
        date == campusDate(editedAt) && date <= campusDate(now)


    /** A personal subject has no official start time. Reuse the saved slot on edits. */
    fun personalClasses(
        date: LocalDate,
        subjects: List<SubjectAttendanceSummary>,
        logs: List<AttendanceLogItem>
    ): List<ClassOccurrence> {
        val bySubject = logs.filter { it.dateEpochDay == date.toEpochDay() }.groupBy { it.subjectId }
        return subjects.filter {
            (it.subjectCode == "EXTRA" && it.subjectId.startsWith("extra_")) ||
                (it.subjectCode == "ENROLLED" && it.subjectId.startsWith("enrolled_"))
        }
            .flatMap { subject ->
                val entries: List<AttendanceLogItem?> = bySubject[subject.subjectId] ?: listOf(null)
                entries.map { log ->
                    val key = log?.slotId ?: "manual"
                    val slot = TimetableSlot(
                        id = logId(subject.subjectId, date, key),
                        subjectId = subject.subjectId, subjectName = subject.subjectName,
                        subjectCode = subject.subjectCode, teacherName = "", roomNumber = "",
                        dayOfWeek = date.dayOfWeek.value, startTime = "", endTime = ""
                    )
                    ClassOccurrence(date, slot, key, log?.status, log?.id, false)
                }
            }
    }

    /** How far back the UI keeps individual logs in memory. */
    const val WINDOW_DAYS = 28

    /** How many past days are scanned for classes that were never marked. */
    const val CATCH_UP_DAYS = 7

    private const val LEGACY_SLOT_PREFIX = "manual"

    fun logId(subjectId: String, date: LocalDate, slotKey: String): String =
        "${subjectId}_${date}_$slotKey"

    /** Slot key for a class that is not on the timetable. Unique per tap. */
    fun extraSlotKey(nowMillis: Long): String = "x$nowMillis"

    /** Tapping the status that is already selected clears it (undo). */
    fun toggled(current: AttendanceStatus?, tapped: AttendanceStatus): AttendanceStatus? =
        if (current == tapped) null else tapped

    /**
     * Classes scheduled on [date], in start-time order, each with its recorded status.
     *
     * Electives follow the same rule as the timetable: shown only when the student
     * picked them (or has picked none yet).
     *
     * Old logs written with a "manual" slot id (one per subject per day) are matched,
     * oldest first, to the earliest unmarked class of that subject on that day, so
     * existing history is neither lost nor shown as unmarked.
     */
    fun occurrencesOn(
        date: LocalDate,
        slots: List<TimetableSlot>,
        selectedSubjectIds: Set<String>,
        logs: List<AttendanceLogItem>,
        now: LocalDateTime
    ): List<ClassOccurrence> {
        val dayValue = date.dayOfWeek.value
        val daySlots = slots
            .filter { it.dayOfWeek == dayValue }
            .filter { !it.isElective || selectedSubjectIds.isEmpty() || it.subjectId in selectedSubjectIds }
            .sortedWith(compareBy<TimetableSlot> { startOf(it) }.thenBy { it.subjectName })
        if (daySlots.isEmpty()) return emptyList()

        val iso = date.toString()
        val dayLogs = logs.filter { it.dateIso == iso }
        val byId = dayLogs.associateBy { it.id }
        val legacyBySubject: Map<String, MutableList<AttendanceLogItem>> = dayLogs
            .filter { it.slotId.startsWith(LEGACY_SLOT_PREFIX) }
            .groupBy { it.subjectId }
            .mapValues { entry -> entry.value.sortedBy { it.timestampMillis }.toMutableList() }

        val seen = HashMap<String, Int>()
        return daySlots.map { slot ->
            val base = "t" + slot.startTime.filter { it.isDigit() }
            val dupKey = "${slot.subjectId}|$base"
            val count = (seen[dupKey] ?: 0) + 1
            seen[dupKey] = count
            val key = if (count == 1) base else "${base}_$count"

            val exact = byId[logId(slot.subjectId, date, key)]
            val backing = exact ?: legacyBySubject[slot.subjectId]
                ?.takeIf { it.isNotEmpty() }
                ?.removeAt(0)

            ClassOccurrence(
                date = date,
                slot = slot,
                slotKey = key,
                status = backing?.status,
                backingLogId = backing?.id,
                hasEnded = hasEnded(date, slot, now),
                backingSlotKey = backing?.slotId
            )
        }
    }

    /**
     * Classes from the last [days] days (not including today) that were never marked,
     * most recent day first. Nothing before [trackingSince] is reported, so a new user
     * is not told about weeks that predate the app.
     */
    fun catchUp(
        now: LocalDateTime,
        slots: List<TimetableSlot>,
        selectedSubjectIds: Set<String>,
        logs: List<AttendanceLogItem>,
        trackingSince: LocalDate?,
        days: Int = CATCH_UP_DAYS
    ): List<ClassOccurrence> {
        if (trackingSince == null) return emptyList()
        val today = now.toLocalDate()
        return (1..days)
            .map { today.minusDays(it.toLong()) }
            .filter { !it.isBefore(trackingSince) }
            .flatMap { occurrencesOn(it, slots, selectedSubjectIds, logs, now) }
            .filter { it.status == null }
    }

    private fun startOf(slot: TimetableSlot): LocalTime =
        TimetableEngine.parseTimeOrNull(slot.startTime) ?: LocalTime.MIN

    private fun endOf(slot: TimetableSlot): LocalTime =
        TimetableEngine.parseTimeOrNull(slot.endTime) ?: LocalTime.MAX

    private fun hasEnded(date: LocalDate, slot: TimetableSlot, now: LocalDateTime): Boolean {
        val today = now.toLocalDate()
        return when {
            date.isBefore(today) -> true
            date.isAfter(today) -> false
            else -> {
                val end = TimetableEngine.parseTimeOrNull(slot.endTime) ?: return true
                !now.toLocalTime().isBefore(end)
            }
        }
    }
}
