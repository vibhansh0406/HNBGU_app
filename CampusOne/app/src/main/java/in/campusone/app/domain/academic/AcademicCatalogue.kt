package `in`.campusone.app.domain.academic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Stable identifiers from the versioned HNBGU research package. */
@Serializable
data class AcademicCatalogue(
    val metadata: CatalogueMetadata,
    val campuses: List<CatalogueCampus>,
    val programmes: List<CatalogueProgramme>,
    val cohorts: List<CatalogueCohort>,
    val disciplines: List<CatalogueDiscipline>,
    @SerialName("subject_groups") val subjectGroups: List<CatalogueSubjectGroup>,
    @SerialName("admission_groups") val admissionGroups: List<CatalogueAdmissionGroup>,
    @SerialName("course_offerings") val offerings: List<CatalogueOffering>
) {
    private val programmeById = programmes.associateBy { it.id }
    private val admissionById = admissionGroups.associateBy { it.id }
    private val disciplineById = disciplines.associateBy { it.id }
    private val clusterByGroup = subjectGroups.associate { it.id to it.cluster }

    val physicalCampuses: List<CatalogueCampus>
        get() = campuses.filter { it.physical }

    fun campusProgrammes(campusId: String): List<CatalogueProgramme> {
        require(physicalCampuses.any { it.id == campusId })
        return programmes.filter {
            it.campusId in setOf(campusId, "CAMPUS_SHARED_BIRLA_CHAURAS", "CAMPUS_SRINAGAR_UNSPECIFIED")
        }
    }

    fun programme(id: String): CatalogueProgramme? = programmeById[id]

    fun admissionGroupsFor(programmeId: String): List<CatalogueAdmissionGroup> =
        admissionGroups.filter { programmeId in it.programmeIds }

    fun majors(admissionGroupId: String): List<CatalogueDiscipline> {
        val allowed = admissionById[admissionGroupId]?.majorGroups.orEmpty()
        return disciplines.filter { it.groupIds.any(allowed::contains) }
    }

    fun minors(admissionGroupId: String, majorId: String): List<CatalogueDiscipline> {
        val allowed = admissionById[admissionGroupId]?.minorGroups.orEmpty()
        val major = disciplineById[majorId] ?: return emptyList()
        return disciplines.filter { discipline ->
            discipline.id != majorId && discipline.groupIds.any(allowed::contains) &&
                clusters(major).intersect(clusters(discipline)).isNotEmpty()
        }
    }

    private fun clusters(discipline: CatalogueDiscipline) =
        discipline.groupIds.mapNotNull(clusterByGroup::get).toSet()

    fun termOfferings(programmeId: String, cohortId: String, semester: Int): List<CatalogueOffering> {
        val programme = programmeById[programmeId] ?: return emptyList()
        if (cohortId !in programme.cohortIds || semester !in 1..programme.totalSemesters) return emptyList()
        return offerings.filter {
            programmeId in it.programmeIds && cohortId == it.cohortId &&
                semester in it.semesters && it.verificationStatus == "VERIFIED"
        }
    }

    /** Evaluate the published FYUP rules once the student has confirmed all three choices. */
    fun validateDisciplines(
        programmeId: String,
        admissionGroupId: String,
        majorId: String,
        minorId: String,
        mdId: String,
        class12Subjects: Set<String>
    ): Set<String> {
        val programme = programmeById[programmeId]
        if (programme?.model != "MODEL_A_FYUP_FLEXIBLE") return setOf("ERR_UNEXPECTED_SUBJECT_PICKER")
        val admission = admissionById[admissionGroupId]
        if (admission == null || programmeId !in admission.programmeIds) return setOf("ERR_INVALID_ADMISSION_GROUP")
        val major = disciplineById[majorId] ?: return setOf("ERR_UNKNOWN_DISCIPLINE")
        val minor = disciplineById[minorId] ?: return setOf("ERR_UNKNOWN_DISCIPLINE")
        val md = disciplineById[mdId] ?: return setOf("ERR_UNKNOWN_DISCIPLINE")
        val studied = class12Subjects.map { it.trim().lowercase() }.toSet()
        return buildSet {
            if (setOf(majorId, minorId, mdId).size != 3) add("ERR_DUPLICATE_DISCIPLINE")
            if (clusters(major).intersect(clusters(minor)).isEmpty()) add("ERR_CROSS_CLUSTER_MAJOR_MINOR")
            else if (major.groupIds.intersect(admission.majorGroups).isEmpty() ||
                minor.groupIds.intersect(admission.minorGroups).isEmpty()
            ) add("ERR_DISCIPLINE_OUTSIDE_ADMISSION_GROUP")
            if (md.class12Conflicts.any { it.trim().lowercase() in studied }) add("ERR_MDID_STUDIED_IN_10_PLUS_2")
        }
    }

    companion object {
        const val ASSET_PATH = "academic/HNBGU_CATALOGUE.json"

        fun parse(text: String): AcademicCatalogue =
            Json { ignoreUnknownKeys = true }.decodeFromString<AcademicCatalogue>(text).also {
                require(it.metadata.version == "1.0.0") { "Unsupported academic catalogue version" }
            }
    }
}

@Serializable
data class CatalogueMetadata(@SerialName("schema_version") val version: String)

@Serializable
data class CatalogueCohort(@SerialName("cohort_id") val id: String, val label: String)

@Serializable
data class CatalogueCampus(
    @SerialName("campus_id") val id: String,
    @SerialName("official_name") val name: String,
    @SerialName("is_physical_campus") val physical: Boolean
)

@Serializable
data class CatalogueProgramme(
    @SerialName("programme_id") val id: String,
    @SerialName("official_name") val name: String,
    @SerialName("teaching_campus_id") val campusId: String,
    @SerialName("curriculum_model") val model: String,
    @SerialName("total_semesters") val totalSemesters: Int,
    @SerialName("applicable_cohort_ids") val cohortIds: List<String>
)

@Serializable
data class CatalogueDiscipline(
    @SerialName("discipline_id") val id: String,
    @SerialName("official_name") val name: String,
    @SerialName("subject_group_ids") val groupIds: Set<String>,
    @SerialName("ten_plus_two_conflict_subjects") val class12Conflicts: Set<String>
)

@Serializable
data class CatalogueSubjectGroup(
    @SerialName("group_id") val id: String,
    @SerialName("major_minor_cluster") val cluster: String?
)

@Serializable
data class CatalogueAdmissionGroup(
    @SerialName("admission_group_id") val id: String,
    @SerialName("official_name") val name: String,
    @SerialName("target_programme_ids") val programmeIds: Set<String>,
    @SerialName("permitted_major_group_ids") val majorGroups: Set<String>,
    @SerialName("permitted_minor_group_ids") val minorGroups: Set<String>
)

@Serializable
data class CatalogueOffering(
    @SerialName("offering_id") val id: String,
    @SerialName("course_code") val code: String?,
    @SerialName("official_title") val title: String,
    val category: String,
    val semesters: Set<Int>,
    @SerialName("applicable_programme_ids") val programmeIds: Set<String>,
    @SerialName("cohort_id") val cohortId: String,
    @SerialName("verification_status") val verificationStatus: String
)
