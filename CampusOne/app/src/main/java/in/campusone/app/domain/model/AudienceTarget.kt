package `in`.campusone.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Shared audience contract for campus-wide and academic-scope content.
 * Empty selections are never interpreted as "everyone"; use the explicit
 * all* flags or isEntireUniversity to express broad delivery.
 */
@Serializable
data class AudienceTarget(
    val isEntireUniversity: Boolean = false,
    val allCampuses: Boolean = false,
    val campuses: List<String> = emptyList(),
    val allCourses: Boolean = false,
    val courseIds: List<String> = emptyList(),
    val allSemesters: Boolean = false,
    val semesters: List<Int> = emptyList(),
    val allSections: Boolean = false,
    val sections: List<String> = emptyList()
) {
    fun isValid(): Boolean = isEntireUniversity ||
        ((allCampuses || campuses.isNotEmpty()) &&
            (allCourses || courseIds.isNotEmpty()) &&
            (allSemesters || semesters.isNotEmpty()) &&
            (allSections || sections.isNotEmpty()))

    fun matches(profile: UserProfile): Boolean {
        if (isEntireUniversity) return true
        val campusMatches = allCampuses || profile.collegeName in campuses
        val courseMatches = allCourses || profile.courseId in courseIds
        val semesterMatches = allSemesters || profile.semester in semesters
        val sectionMatches = allSections || profile.section.uppercase() in sections.map(String::uppercase)
        return campusMatches && courseMatches && semesterMatches && sectionMatches
    }

    companion object {
        fun forProfile(profile: UserProfile) = AudienceTarget(
            campuses = listOf(profile.collegeName),
            courseIds = listOf(profile.courseId),
            semesters = listOf(profile.semester),
            sections = listOf(profile.section.uppercase())
        )
    }
}
