package `in`.campusone.app.domain.model

import kotlinx.serialization.Serializable

/** Local answers, not an account. No email, token, role or synthetic user ID is stored here. */
@Serializable
data class RegistrationDraft(
    val active: Boolean = false,
    val ownerUid: String = "",
    val name: String = "",
    val campus: String = "",
    val courseId: String = "",
    val semester: Int = 0,
    val section: String = ""
) {
    fun valid(step: RegistrationStep): Boolean = when (step) {
        RegistrationStep.NAME -> name.trim().length in 1..100
        RegistrationStep.CAMPUS -> campus in HnbguAcademicCatalog.campuses
        RegistrationStep.COURSE -> HnbguAcademicCatalog.courses.any { it.first == courseId }
        RegistrationStep.SEMESTER -> semester in 1..8
        RegistrationStep.SECTION -> section in setOf("A", "B", "C")
        RegistrationStep.REVIEW -> true
    }

    fun forAccount(uid: String): RegistrationDraft =
        if (ownerUid.isNotBlank() && ownerUid != uid) RegistrationDraft(ownerUid = uid)
        else copy(ownerUid = uid)
}

enum class RegistrationStep { NAME, CAMPUS, COURSE, SEMESTER, SECTION, REVIEW }

val registrationQuestions = RegistrationStep.entries.filter { it != RegistrationStep.REVIEW }

/** Legacy completed profiles may use the institution name instead of a specific campus. */
fun UserProfile.hasCompletedRegistration(): Boolean =
    onboardingCompleted && uid.isNotBlank() && email.isNotBlank() && name.isNotBlank() &&
        collegeName.isNotBlank() && courseId.isNotBlank() && courseName.isNotBlank() &&
        semester in 1..8 && section in setOf("A", "B", "C")

/**
 * Existing academic values win. A bootstrap-only row has no course and its
 * database defaults (semester 1 / section A) are not student selections.
 * The Google-provided name on such a row can be replaced by an explicitly
 * entered name, but only after reviewing the authenticated account.
 */
data class RegistrationPlan(val profile: UserProfile, val draft: RegistrationDraft) {
    private val answers = draft.forAccount(profile.uid)
    private val bootstrapOnly = !profile.onboardingCompleted && profile.courseId.isBlank() &&
        profile.collegeName !in HnbguAcademicCatalog.campuses
    private val hasCourse = profile.courseId.isNotBlank()
    private val knownCourse = HnbguAcademicCatalog.courses.firstOrNull { it.first == profile.courseId }
    private val knownCourseName = profile.courseName.ifBlank { knownCourse?.second.orEmpty() }

    val questions: List<RegistrationStep> = buildList {
        if (profile.name.isBlank() || (bootstrapOnly && answers.active)) add(RegistrationStep.NAME)
        if (profile.collegeName.isBlank() ||
            (!profile.onboardingCompleted && profile.collegeName !in HnbguAcademicCatalog.campuses)) add(RegistrationStep.CAMPUS)
        if (!hasCourse || knownCourseName.isBlank()) add(RegistrationStep.COURSE)
        if ((!hasCourse && !profile.onboardingCompleted) || profile.semester !in 1..8) add(RegistrationStep.SEMESTER)
        if ((!hasCourse && !profile.onboardingCompleted) || profile.section !in setOf("A", "B", "C")) add(RegistrationStep.SECTION)
    }

    val displayAnswers: RegistrationDraft = answers.copy(
        name = if (RegistrationStep.NAME in questions) answers.name else profile.name,
        campus = if (RegistrationStep.CAMPUS in questions) answers.campus else profile.collegeName,
        courseId = if (RegistrationStep.COURSE in questions) answers.courseId else profile.courseId,
        semester = if (RegistrationStep.SEMESTER in questions) answers.semester else profile.semester,
        section = if (RegistrationStep.SECTION in questions) answers.section else profile.section
    )

    fun completedProfile(): UserProfile? {
        if (profile.uid.isBlank() || profile.email.isBlank() || !questions.all(displayAnswers::valid)) return null
        val courseName = if (RegistrationStep.COURSE in questions) {
            HnbguAcademicCatalog.courses.firstOrNull { it.first == displayAnswers.courseId }?.second.orEmpty()
        } else knownCourseName
        return profile.copy(
            name = displayAnswers.name.trim(),
            collegeName = displayAnswers.campus,
            courseId = displayAnswers.courseId,
            courseName = courseName,
            semester = displayAnswers.semester,
            section = displayAnswers.section,
            onboardingCompleted = true
        ).takeIf { it.hasCompletedRegistration() }
    }
}
