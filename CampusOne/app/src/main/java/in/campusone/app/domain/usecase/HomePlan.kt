package `in`.campusone.app.domain.usecase

import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.model.UserProfile
import java.time.ZonedDateTime

/** One clock and one subject selection for the hero, progress strip and agenda. */
internal data class HomePlan(
    val next: NextClassResult?,
    val today: List<EvaluatedSlot>,
    val agenda: List<AgendaEntry>
) {
    companion object {
        fun build(
            profile: UserProfile,
            slots: List<TimetableSlot>,
            assignments: List<AssignmentEntity>,
            exams: List<ExamEntity>,
            now: ZonedDateTime
        ): HomePlan {
            val valid = slots.filter { slot ->
                val start = TimetableEngine.parseTimeOrNull(slot.startTime) ?: return@filter false
                val end = TimetableEngine.parseTimeOrNull(slot.endTime) ?: return@filter false
                end > start && slot.subjectName.isNotBlank()
            }
            val subjects = profile.selectedSubjectIds.toSet()
            val local = now.toLocalDateTime()
            val next = TimetableEngine.findNextOrOngoingClass(valid, local, subjects)
            val today = TimetableEngine.evaluateTodaySchedule(valid, local, subjects)
            val agenda = SmartAgenda.build(profile, valid, assignments, exams, now,
                featuredClassId = next?.takeIf { it.isToday }?.slot?.id)
            return HomePlan(next, today, agenda)
        }
    }
}
