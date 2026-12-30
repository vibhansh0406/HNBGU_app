package `in`.campusone.app.domain.model

import kotlinx.serialization.Serializable
import `in`.campusone.app.domain.academic.AcademicEnrolmentDraft
import `in`.campusone.app.domain.academic.AcademicRegistrationData

/** Local answers, not an account. No email, token, role or synthetic user ID is stored here. */
@Serializable
data class RegistrationDraft(
    val active: Boolean = false,
    val ownerUid: String = "",
    val name: String = "",
    val campus: String = "",
    val courseId: String = "",
    val semester: Int = 0,
    val section: String = "",
    // Local navigation choice only. The persisted profile's semester remains
    // the canonical academic scope; older drafts can infer year from semester.
    val year: Int = 0,
    val academic: AcademicEnrolmentDraft = AcademicEnrolmentDraft()
) {
    val academicYear: Int
        get() = if (year == 0) yearForSemester(semester) else year

    val semesterOptions: List<Int>
        get() = semesterOptions(8)

    fun semesterOptions(maximum: Int = 8): List<Int> =
        listOf(academicYear * 2 - 1, academicYear * 2).filter { it in 1..maximum }

    fun selectYear(value: Int, maximumSemester: Int = 8): RegistrationDraft {
        if (value !in 1..((maximumSemester + 1) / 2)) return this
        return copy(year = value, semester = semester.takeIf { yearForSemester(it) == value } ?: 0)
    }

    fun selectSemester(value: Int, maximumSemester: Int = 8): RegistrationDraft =
        if (value in semesterOptions(maximumSemester)) copy(year = academicYear, semester = value) else this

    fun valid(step: RegistrationStep, data: AcademicRegistrationData? = null): Boolean = when (step) {
        RegistrationStep.NAME -> name.trim().length in 1..100
        RegistrationStep.CAMPUS -> campus in HnbguAcademicCatalog.campuses
        RegistrationStep.COURSE -> if (data == null) HnbguAcademicCatalog.courses.any { it.first == courseId }
            else data.catalogue.physicalCampuses.any { it.id == catalogueCampusId } &&
                data.catalogue.campusProgrammes(catalogueCampusId).any { it.id == courseId }
        RegistrationStep.YEAR -> semesterOptions(maximumSemester(data)).isNotEmpty()
        RegistrationStep.SEMESTER -> semester in semesterOptions(maximumSemester(data))
        RegistrationStep.SECTION -> section in setOf("A", "B", "C")
        RegistrationStep.ACADEMICS -> data?.errors(academicForScope().answers)?.isEmpty() == true
        RegistrationStep.REVIEW -> true
    }

    val catalogueCampusId: String
        get() = when (campus) {
            HnbguAcademicCatalog.campuses[0] -> "CAMPUS_BIRLA"
            HnbguAcademicCatalog.campuses[1] -> "CAMPUS_CHAURAS"
            else -> ""
        }

    fun maximumSemester(data: AcademicRegistrationData?): Int =
        data?.catalogue?.programme(courseId)?.totalSemesters ?: 8

    fun academicForScope(): AcademicEnrolmentDraft {
        val answers = academic.answers
        val newProgramme = answers.programmeId != courseId || answers.campusId != catalogueCampusId
        val scoped = if (newProgramme) {
            AcademicEnrolmentDraft().answers.copy(programmeId = courseId, campusId = catalogueCampusId)
        } else if (answers.semester != semester) {
            answers.copy(offeringIds = emptyList(), confirmedSubjects = emptyList())
        } else answers
        return academic.edit(scoped.copy(semester = semester, section = section))
    }

    fun forAccount(uid: String): RegistrationDraft =
        if (ownerUid.isNotBlank() && ownerUid != uid) RegistrationDraft(ownerUid = uid)
        else copy(ownerUid = uid)
}

enum class RegistrationStep { NAME, CAMPUS, COURSE, YEAR, SEMESTER, SECTION, ACADEMICS, REVIEW }

fun yearForSemester(semester: Int): Int = if (semester in 1..10) (semester + 1) / 2 else 0

val registrationQuestions = RegistrationStep.entries.filter { it !in setOf(RegistrationStep.ACADEMICS, RegistrationStep.REVIEW) }
val catalogueRegistrationQuestions = registrationQuestions + RegistrationStep.ACADEMICS

/** Legacy completed profiles may use the institution name instead of a specific campus. */
fun UserProfile.hasCompletedRegistration(): Boolean =
    onboardingCompleted && uid.isNotBlank() && email.isNotBlank() && name.isNotBlank() &&
        collegeName.isNotBlank() && courseId.isNotBlank() && courseName.isNotBlank() &&
        semester in 1..10 && section in setOf("A", "B", "C")

/**
 * Existing academic values win. A bootstrap-only row has no course and its
 * database defaults (semester 1 / section A) are not student selections.
 * The Google-provided name on such a row can be replaced by an explicitly
 * entered name, but only after reviewing the authenticated account.
 */
data class RegistrationPlan(
    val profile: UserProfile,
    val draft: RegistrationDraft,
    val data: AcademicRegistrationData? = null
) {
    private val answers = draft.forAccount(profile.uid)
    private val bootstrapOnly = !profile.onboardingCompleted && profile.courseId.isBlank() &&
        profile.collegeName !in HnbguAcademicCatalog.campuses
    private val hasCourse = profile.courseId.isNotBlank()
    val usesCatalogue: Boolean get() = !hasCourse && !profile.onboardingCompleted && data != null
    private val knownCourse = HnbguAcademicCatalog.courses.firstOrNull { it.first == profile.courseId }
    private val knownCourseName = profile.courseName.ifBlank { knownCourse?.second.orEmpty() }

    val questions: List<RegistrationStep> = buildList {
        if (profile.name.isBlank() || (bootstrapOnly && answers.active)) add(RegistrationStep.NAME)
        if (profile.collegeName.isBlank() ||
            (!profile.onboardingCompleted && profile.collegeName !in HnbguAcademicCatalog.campuses)) add(RegistrationStep.CAMPUS)
        if (!hasCourse || knownCourseName.isBlank()) add(RegistrationStep.COURSE)
        if ((!hasCourse && !profile.onboardingCompleted) || profile.semester !in 1..10) {
            add(RegistrationStep.YEAR)
            add(RegistrationStep.SEMESTER)
        }
        if ((!hasCourse && !profile.onboardingCompleted) || profile.section !in setOf("A", "B", "C")) add(RegistrationStep.SECTION)
        if (usesCatalogue) add(RegistrationStep.ACADEMICS)
    }

    val displayAnswers: RegistrationDraft = answers.copy(
        name = if (RegistrationStep.NAME in questions) answers.name else profile.name,
        campus = if (RegistrationStep.CAMPUS in questions) answers.campus else profile.collegeName,
        courseId = if (RegistrationStep.COURSE in questions) answers.courseId else profile.courseId,
        semester = if (RegistrationStep.SEMESTER in questions) answers.semester else profile.semester,
        year = if (RegistrationStep.YEAR in questions) answers.year else yearForSemester(profile.semester),
        section = if (RegistrationStep.SECTION in questions) answers.section else profile.section
    )

    fun completedProfile(): UserProfile? {
        val catalogueData = data.takeIf { usesCatalogue }
        if (profile.uid.isBlank() || profile.email.isBlank() || !questions.all { displayAnswers.valid(it, catalogueData) }) return null
        val courseName = if (RegistrationStep.COURSE in questions) {
            catalogueData?.catalogue?.programme(displayAnswers.courseId)?.name
                ?: HnbguAcademicCatalog.courses.firstOrNull { it.first == displayAnswers.courseId }?.second.orEmpty()
        } else knownCourseName
        return profile.copy(
            name = displayAnswers.name.trim(),
            collegeName = displayAnswers.campus,
            courseId = if (usesCatalogue) displayAnswers.courseId.lowercase() else displayAnswers.courseId,
            courseName = courseName,
            semester = displayAnswers.semester,
            section = displayAnswers.section,
            onboardingCompleted = true
        ).takeIf { it.hasCompletedRegistration() }
    }
}
