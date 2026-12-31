package `in`.campusone.app.domain.academic

import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AcademicEnrolmentAnswers(
    @SerialName("catalogue_version") val catalogueVersion: String = "1.0.0",
    @SerialName("physical_campus_id") val campusId: String = "",
    @SerialName("programme_id") val programmeId: String = "",
    @SerialName("cohort_id") val cohortId: String = "",
    @SerialName("term_id") val termId: String = "",
    val semester: Int = 0,
    val section: String = "",
    @SerialName("admission_group_id") val admissionGroupId: String = "",
    @SerialName("major_discipline_id") val majorId: String = "",
    @SerialName("minor_discipline_id") val minorId: String = "",
    @SerialName("md_id_discipline_id") val mdId: String = "",
    @SerialName("class_12_subjects") val class12Subjects: List<String> = emptyList(),
    @SerialName("class_12_reviewed") val class12Reviewed: Boolean = false,
    @SerialName("bcom_minor_track") val bcomMinorTrack: String = "",
    @SerialName("offering_ids") val offeringIds: List<String> = emptyList(),
    @SerialName("confirmed_subjects") val confirmedSubjects: List<String> = emptyList()
)

@Serializable
data class AcademicEnrolmentDraft(
    val requestId: String = "",
    val answers: AcademicEnrolmentAnswers = AcademicEnrolmentAnswers()
) {
    fun edit(next: AcademicEnrolmentAnswers): AcademicEnrolmentDraft =
        if (next == answers && requestId.isNotEmpty()) this
        else AcademicEnrolmentDraft(requestId = UUID.randomUUID().toString(), answers = next)
}

/** Only prospectus windows are supplied. They are reference material for the student's confirmation. */
@Serializable
data class AcademicTerm(
    @SerialName("term_id") val id: String,
    val parity: String,
    @SerialName("prospectus_start_date") val start: String,
    @SerialName("prospectus_end_date") val end: String
)

@Serializable
private data class AcademicTermSource(val sessions: List<AcademicTermSession>)

@Serializable
private data class AcademicTermSession(val terms: List<AcademicTerm>)

data class AcademicRegistrationData(val catalogue: AcademicCatalogue, val terms: List<AcademicTerm>) {
    fun errors(answers: AcademicEnrolmentAnswers): Set<String> = buildSet {
        val programme = catalogue.programme(answers.programmeId)
        val campusKnown = catalogue.physicalCampuses.any { it.id == answers.campusId }
        if (!campusKnown || programme == null ||
            catalogue.campusProgrammes(answers.campusId).none { it.id == answers.programmeId }
        ) add("ERR_PROGRAMME_NOT_OFFERED_AT_BIRLA_CHAURAS")
        if (programme == null || answers.cohortId !in programme.cohortIds ||
            answers.semester !in 1..programme.totalSemesters || terms.none { it.id == answers.termId } ||
            answers.section !in setOf("A", "B", "C")
        ) add("ERR_PROGRAMME_TERM_UNAVAILABLE")

        if (programme?.model == "MODEL_A_FYUP_FLEXIBLE") {
            if (!answers.class12Reviewed) add("ERR_CLASS_12_NOT_CONFIRMED")
            addAll(catalogue.validateDisciplines(
                answers.programmeId, answers.admissionGroupId, answers.majorId,
                answers.minorId, answers.mdId, answers.class12Subjects.toSet()
            ))
        }
        if (answers.programmeId == "PROG_UG_BCOM_FYUP" && answers.semester >= 3 &&
            answers.bcomMinorTrack !in setOf("ECONOMICS", "ACCOUNTING_AND_FINANCE")
        ) add("ERR_BCOM_MINOR_REQUIRED")
        val eligible = catalogue.termOfferings(answers.programmeId, answers.cohortId, answers.semester).map { it.id }.toSet()
        if (answers.offeringIds.any { it !in eligible }) add("ERR_PAPER_NOT_IN_CURRICULUM")
        if (answers.catalogueVersion != catalogue.metadata.version ||
            answers.offeringIds.size + answers.confirmedSubjects.size > 40
        ) add("ERR_INVALID_ACADEMIC_SELECTION")
    }

    companion object {
        fun parse(catalogue: String, calendar: String): AcademicRegistrationData =
            AcademicRegistrationData(
                AcademicCatalogue.parse(catalogue),
                Json { ignoreUnknownKeys = true }.decodeFromString<AcademicTermSource>(calendar)
                    .sessions.flatMap { it.terms }
            )
    }
}
