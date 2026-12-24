package `in`.campusone.app.domain.usecase

import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.model.UserProfile
import java.time.ZonedDateTime

/**
 * One clock and one subject selection for the hero, progress strip and agenda.
 * [cancelledNext] is the class that would have been next if it were not
 * cancelled, so the hero can name it in one line while [next] already points
 * at the next non-cancelled class.
 */
internal data class HomePlan(
    val next: NextClassResult?,
    val today: List<EvaluatedSlot>,
    val agenda: List<AgendaEntry>,
    val cancelledNext: NextClassResult? = null
) {
    companion object {
        fun build(
            profile: UserProfile,
            slots: List<TimetableSlot>,
            assignments: List<AssignmentEntity>,
            exams: List<ExamEntity>,
            now: ZonedDateTime,
            statuses: Map<String, ClassStatus> = emptyMap()
        ): HomePlan {
            val valid = slots.filter { slot ->
                val start = TimetableEngine.parseTimeOrNull(slot.startTime) ?: return@filter false
                val end = TimetableEngine.parseTimeOrNull(slot.endTime) ?: return@filter false
                end > start && slot.subjectName.isNotBlank()
            }
            val subjects = profile.selectedSubjectIds.toSet()
            val local = now.toLocalDateTime()
            val rawNext = TimetableEngine.findNextOrOngoingClass(valid, local, subjects)
            val cancelledTodayIds = statuses
                .filterValues { it.kind == ClassStatusKind.CANCELLED }
                .keys
            val nextWasCancelled = rawNext != null &&
                rawNext.isToday &&
                rawNext.slot.id in cancelledTodayIds
            val next = if (nextWasCancelled) {
                // A cancellation applies to today's instance only; the same
                // weekly slot on a later day is not cancelled.
                val todayDow = local.dayOfWeek.value
                TimetableEngine.findNextOrOngoingClass(
                    valid.filterNot { it.id in cancelledTodayIds && it.dayOfWeek == todayDow },
                    local,
                    subjects
                )
            } else {
                rawNext
            }
            val cancelledNext = rawNext?.takeIf { nextWasCancelled }
            val today = TimetableEngine.evaluateTodaySchedule(valid, local, subjects)
            val agenda = SmartAgenda.build(profile, valid, assignments, exams, now,
                featuredClassId = next?.takeIf { it.isToday }?.slot?.id)
            return HomePlan(next, today, agenda, cancelledNext)
        }
    }
}
