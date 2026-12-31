package `in`.campusone.app.domain.usecase

import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.model.UserProfile
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

enum class AgendaKind { CLASS, ASSIGNMENT, EXAM }

data class AgendaEntry(
    val id: String,
    val kind: AgendaKind,
    val title: String,
    val detail: String,
    val date: LocalDate,
    val time: LocalTime? = null,
    val isLive: Boolean = false,
    val isOverdue: Boolean = false
)

/** Derives a bounded seven-day agenda exclusively from existing local, scoped data. */
object SmartAgenda {
    fun build(
        profile: UserProfile,
        slots: List<TimetableSlot>,
        assignments: List<AssignmentEntity>,
        exams: List<ExamEntity>,
        now: ZonedDateTime,
        featuredClassId: String? = null,
        preview: Boolean = true
    ): List<AgendaEntry> {
        val today = now.toLocalDate()
        val horizon = today.plusDays(6)
        val entries = mutableListOf<AgendaEntry>()
        TimetableEngine.evaluateTodaySchedule(slots, now.toLocalDateTime(), profile.selectedSubjectIds.toSet())
            .filter { it.state != SlotLiveState.COMPLETED && it.slot.id != featuredClassId }
            .forEach { evaluated ->
                val slot = evaluated.slot
                val start = TimetableEngine.parseTimeOrNull(slot.startTime) ?: return@forEach
                val end = TimetableEngine.parseTimeOrNull(slot.endTime) ?: return@forEach
                if (end <= start || slot.subjectName.isBlank()) return@forEach
                entries += AgendaEntry(slot.id, AgendaKind.CLASS, slot.subjectName,
                    listOfNotNull("${slot.startTime} – ${slot.endTime}", slot.roomNumber.takeIf(String::isNotBlank)).joinToString(" · "),
                    today, start, evaluated.state == SlotLiveState.ONGOING)
            }
        entries += calendarTasks(profile, assignments, exams, now.zone, today).filter {
            it.date <= horizon && (it.date >= today || it.isOverdue)
        }
        // Avoid a large backlog of old deadlines hiding today's classes and exams.
        // Apply priority before the preview cap, even on days with eight or more classes.
        val order = compareBy<AgendaEntry> { it.date }.thenBy {
            when {
                it.isLive -> 0
                it.date == today && it.kind == AgendaKind.EXAM -> 1
                it.date == today && it.kind == AgendaKind.ASSIGNMENT -> 2
                else -> 3
            }
        }.thenBy { it.time ?: LocalTime.MAX }.thenBy { it.kind }.thenBy { it.id }
        val unique = entries.distinctBy { it.kind to it.id }
        if (!preview) return unique.sortedWith(order)
        return unique.filterNot { it.isOverdue }.sortedWith(order).take(8) +
            unique.filter { it.isOverdue }.sortedWith(order).take(2)
    }

    fun calendarTasks(
        profile: UserProfile,
        assignments: List<AssignmentEntity>,
        exams: List<ExamEntity>,
        zone: java.time.ZoneId,
        today: LocalDate = LocalDate.now(zone)
    ): List<AgendaEntry> {
        val entries = mutableListOf<AgendaEntry>()
        if (profile.uid.isNotBlank()) {
            assignments.filter {
                it.sectionKey == profile.sectionKey && !it.isCompleted && it.title.isNotBlank() &&
                    it.dueDateEpochMillis > 0 && it.dueDateFormatted.isNotBlank() &&
                    (AudienceTarget.fromJson(it.audienceJson)?.takeIf { target -> target.isValid() }
                        ?.matches(profile) != false)
            }.forEach { assignment ->
                val date = Instant.ofEpochMilli(assignment.dueDateEpochMillis).atZone(zone).toLocalDate()
                entries += AgendaEntry(assignment.id, AgendaKind.ASSIGNMENT, assignment.title,
                    assignment.subjectTag, date, isOverdue = date < today && assignment.isAddedToPersonalList)
            }
            exams.filter { it.sectionKey == profile.sectionKey && it.examTitle.isNotBlank() }.forEach { exam ->
                // Exam dates are calendar dates, never a guessed midnight/time from the epoch field.
                val date = runCatching { LocalDate.parse(exam.examDateIso) }.getOrNull() ?: return@forEach
                entries += AgendaEntry(exam.id, AgendaKind.EXAM, exam.examTitle,
                    listOf(exam.subjectName, exam.examTimeFormatted, exam.roomOrCenter)
                        .filter(String::isNotBlank).joinToString(" · "), date)
            }
        }
        return entries
    }
}
