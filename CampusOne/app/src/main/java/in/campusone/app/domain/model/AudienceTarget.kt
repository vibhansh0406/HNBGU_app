package `in`.campusone.app.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

private val audienceJsonCodec = Json { ignoreUnknownKeys = true }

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
        if (!isValid()) return false
        val campusMatches = allCampuses || profile.collegeName in campuses
        val courseMatches = allCourses || profile.courseId in courseIds
        val semesterMatches = allSemesters || profile.semester in semesters
        val sectionMatches = allSections || profile.section.uppercase() in sections.map(String::uppercase)
        return campusMatches && courseMatches && semesterMatches && sectionMatches
    }

    /**
     * Moderator publications always use the shared feed, even when the
     * selected audience happens to equal the moderator's own profile section.
     */
    fun shouldUseSharedFeed(profile: UserProfile): Boolean =
        profile.role == UserRole.MODERATOR || this != forProfile(profile)

    fun canBePublishedBy(profile: UserProfile): Boolean {
        if (profile.role == UserRole.ADMIN) return isValid()
        if (profile.role != UserRole.MODERATOR) return this == forProfile(profile)
        if (!profile.isModeratorApproved) return false
        if (!isValid()) return false
        // Approved Moderators can publish to any valid HNBGU audience.
        // Their own profile campus/course/semester/section never limits publishing.
        if (isEntireUniversity) {
            return !allCampuses && campuses.isEmpty() &&
                !allCourses && courseIds.isEmpty() &&
                !allSemesters && semesters.isEmpty() &&
                !allSections && sections.isEmpty()
        }
        val allowedCampuses = HnbguAcademicCatalog.campuses.toSet()
        val allowedCourseIds = HnbguAcademicCatalog.courses.map { it.first }.toSet()
        if (allCampuses && campuses.isNotEmpty()) return false
        if (allCourses && courseIds.isNotEmpty()) return false
        if (allSemesters && semesters.isNotEmpty()) return false
        if (allSections && sections.isNotEmpty()) return false
        if (!allCampuses && campuses.any { it !in allowedCampuses }) return false
        if (!allCourses && courseIds.any { it !in allowedCourseIds }) return false
        if (!allSemesters && semesters.any { it !in 1..8 }) return false
        if (!allSections && sections.any { it.uppercase() !in listOf("A", "B", "C") }) return false
        return true
    }

    fun toJson(): String = audienceJsonCodec.encodeToString(this)

    fun toRemoteObject(): Map<String, Any> = mapOf(
        "isEntireUniversity" to isEntireUniversity,
        "allCampuses" to allCampuses,
        "campuses" to campuses,
        "allCourses" to allCourses,
        "courseIds" to courseIds,
        "allSemesters" to allSemesters,
        "semesters" to semesters,
        "allSections" to allSections,
        "sections" to sections
    )

    companion object {
        fun initialFor(profile: UserProfile): AudienceTarget =
            if (profile.role == UserRole.ADMIN) AudienceTarget() else forProfile(profile)

        fun moderatorCourseId(profile: UserProfile): String? {
            val scope = normalizeModeratorScope(profile.moderatorScope)
            // Existing approved moderators already have a verified course_id in profiles.
            // moderator_scope is legacy/optional metadata and may be blank for older accounts.
            if (profile.courseId.isBlank()) return null
            if (scope.isBlank()) return profile.courseId
            val aliases = mapOf(
                "btechcs" to "btech_cse",
                "btechcse" to "btech_cse",
                "bsccomputerscience" to "bsc_cs",
                "bsccs" to "bsc_cs"
            )
            val aliasCourse = aliases[scope]
            if (aliasCourse != null) return aliasCourse.takeIf { it == profile.courseId }

            val profileCourse = normalizeModeratorScope(profile.courseName)
            val matchesAssignedProfileCourse =
                profileCourse == scope ||
                    normalizeModeratorScope(profile.courseId) == scope ||
                    (scope.length >= 8 && profileCourse.endsWith(scope))
            return profile.courseId.takeIf { matchesAssignedProfileCourse }
        }

        fun forModerator(profile: UserProfile): AudienceTarget {
            if (!profile.isModeratorApproved) return forProfile(profile)
            val scopedCourseId = moderatorCourseId(profile) ?: return forProfile(profile)
            return AudienceTarget(
                campuses = listOf(profile.collegeName),
                courseIds = listOf(scopedCourseId),
                semesters = listOf(profile.semester),
                sections = listOf(profile.section.uppercase())
            )
        }

        private fun normalizeModeratorScope(value: String): String =
            value.lowercase()
                .replace("honours", "")
                .replace("honors", "")
                .replace("hons", "")
                .filter(Char::isLetterOrDigit)

        fun forProfile(profile: UserProfile) = AudienceTarget(
            campuses = listOf(profile.collegeName),
            courseIds = listOf(profile.courseId),
            semesters = listOf(profile.semester),
            sections = listOf(profile.section.uppercase())
        )

        fun fromJson(value: String?): AudienceTarget? =
            value?.takeIf(String::isNotBlank)?.let {
                runCatching { audienceJsonCodec.decodeFromString<AudienceTarget>(it) }.getOrNull()
            }

        fun fromRemote(value: Any?): AudienceTarget? = when (value) {
            is String -> fromJson(value)
            is Map<*, *> -> runCatching {
                AudienceTarget(
                    isEntireUniversity = value["isEntireUniversity"] as? Boolean ?: false,
                    allCampuses = value["allCampuses"] as? Boolean ?: false,
                    campuses = (value["campuses"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                    allCourses = value["allCourses"] as? Boolean ?: false,
                    courseIds = (value["courseIds"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                    allSemesters = value["allSemesters"] as? Boolean ?: false,
                    semesters = (value["semesters"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() } ?: emptyList(),
                    allSections = value["allSections"] as? Boolean ?: false,
                    sections = (value["sections"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                )
            }.getOrNull()
            else -> null
        }
    }
}
