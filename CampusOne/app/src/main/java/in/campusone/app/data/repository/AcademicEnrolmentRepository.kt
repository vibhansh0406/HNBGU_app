package `in`.campusone.app.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.data.local.dao.AttendanceDao
import `in`.campusone.app.data.local.entity.PersonalAttendanceSubjectEntity
import `in`.campusone.app.data.remote.SupabaseClient
import `in`.campusone.app.data.remote.SyncHttpException
import `in`.campusone.app.domain.academic.AcademicCatalogue
import `in`.campusone.app.domain.academic.AcademicEnrolmentAnswers
import `in`.campusone.app.domain.academic.AcademicEnrolmentDraft
import `in`.campusone.app.domain.academic.AcademicRegistrationData

data class ConfirmedAcademicEnrolment(val id: String, val answers: AcademicEnrolmentAnswers)
data class AcademicProgressionPrompt(val termId: String, val semester: Int)

@Singleton
class AcademicEnrolmentRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: SupabaseClient,
    private val auth: AuthManager,
    private val attendanceDao: AttendanceDao
) {
    private val rosterMutex = Mutex()
    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val changes = _changes.asSharedFlow()
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val bundled by lazy {
        fun read(path: String) = context.assets.open(path).bufferedReader().use { it.readText() }
        AcademicRegistrationData.parse(read(AcademicCatalogue.ASSET_PATH), read("academic/ACADEMIC_TERMS.json"))
    }

    suspend fun data(): AcademicRegistrationData = withContext(Dispatchers.IO) { bundled }

    suspend fun current(owner: String): ConfirmedAcademicEnrolment? {
        check(owner.isNotBlank() && auth.currentUserId() == owner)
        val response = client.from("student_academic_enrolments")
            .select("id,request")
            .eq("owner_id", owner)
            .or("archived_at.is.null")
            .limit(2)
            .execute()
        if (!response.isSuccess) throw SyncHttpException(response.statusCode)
        check(auth.currentUserId() == owner)
        val rows = response.data as? List<*> ?: error("Academic enrolment response is malformed")
        if (rows.isEmpty()) return null
        val row = rows.single() as? Map<*, *> ?: error("Academic enrolment response is malformed")
        val id = row["id"] as? String ?: error("Academic enrolment id is missing")
        val request = when (val raw = row["request"]) {
            is JSONObject -> raw
            is Map<*, *> -> JSONObject(raw)
            else -> error("Academic enrolment answers are missing")
        }
        return ConfirmedAcademicEnrolment(id, json.decodeFromString<AcademicEnrolmentAnswers>(request.toString()))
    }

    suspend fun confirm(
        owner: String, expectedPreviousId: String?, draft: AcademicEnrolmentDraft
    ): ConfirmedAcademicEnrolment {
        check(auth.currentUserId() == owner && owner.isNotBlank())
        check(data().errors(draft.answers).isEmpty())
        val current = current(owner)
        if (current != null && current.answers == draft.answers) return current
        check(current?.id == expectedPreviousId)
        check(auth.currentUserId() == owner)
        val response = client.rpc("campusone_confirm_academic_enrolment", mapOf(
            "p_requested_id" to draft.requestId,
            "p_previous_id" to (expectedPreviousId ?: JSONObject.NULL),
            "p_answers" to JSONObject(json.encodeToString(draft.answers))
        ))
        if (!response.isSuccess) throw SyncHttpException(response.statusCode)
        return checkNotNull(current(owner)).also {
            check(it.id == draft.requestId && it.answers == draft.answers)
            _changes.tryEmit(owner)
        }
    }

    /** Null means the account still uses the legacy section timetable. Empty is a valid reviewed result. */
    suspend fun timetable(owner: String): List<Map<String, Any>>? {
        if (current(owner) == null) return null
        val result = client.rpc("campusone_my_academic_timetable")
        if (!result.isSuccess) throw SyncHttpException(result.statusCode)
        check(auth.currentUserId() == owner)
        @Suppress("UNCHECKED_CAST")
        return result.data as? List<Map<String, Any>> ?: error("Academic timetable response is malformed")
    }

    suspend fun progressionPrompt(owner: String, sourceId: String): AcademicProgressionPrompt? {
        check(auth.currentUserId() == owner)
        val response = client.from("student_academic_progression_prompts")
            .select("target_term_id,target_semester")
            .eq("owner_id", owner)
            .eq("source_enrolment_id", sourceId)
            .limit(1)
            .execute()
        if (!response.isSuccess) throw SyncHttpException(response.statusCode)
        check(auth.currentUserId() == owner)
        val rows = response.data as? List<*> ?: error("Progression response is malformed")
        if (rows.isEmpty()) return null
        val row = rows.single() as? Map<*, *> ?: error("Progression response is malformed")
        return AcademicProgressionPrompt(
            termId = row["target_term_id"] as? String ?: error("Term is missing"),
            semester = (row["target_semester"] as? Number)?.toInt() ?: error("Semester is missing")
        )
    }

    suspend fun correctionStatuses(owner: String, enrolmentId: String): Map<Int, String> {
        check(auth.currentUserId() == owner)
        val response = client.from("academic_subject_corrections")
            .select("position,status")
            .eq("owner_id", owner)
            .eq("enrolment_id", enrolmentId)
            .execute()
        if (!response.isSuccess) throw SyncHttpException(response.statusCode)
        check(auth.currentUserId() == owner)
        val rows = response.data as? List<*> ?: error("Unrecognized correction response")
        return rows.associate { raw ->
            val row = raw as? Map<*, *> ?: error("Invalid correction")
            val position = (row["position"] as? Number)?.toInt() ?: error("Correction position is missing")
            position to (row["status"] as? String ?: error("Correction status is missing"))
        }
    }

    suspend fun requestCorrection(owner: String, enrolmentId: String, position: Int, evidence: String): Map<Int, String> {
        check(auth.currentUserId() == owner && evidence.trim().length in 1..500)
        val result = client.rpc("campusone_request_academic_subject_correction", mapOf(
            "p_enrolment_id" to enrolmentId, "p_position" to position, "p_evidence_note" to evidence.trim()
        ))
        if (!result.isSuccess) throw SyncHttpException(result.statusCode)
        return correctionStatuses(owner, enrolmentId).also { check(position in it) }
    }

    /** Replace only the active roster. Historical marks and ordinary personal subjects remain in Room. */
    suspend fun refreshAttendanceRoster(owner: String, sectionKey: String) = rosterMutex.withLock {
        require(sectionKey.isNotBlank())
        val latest = current(owner)
        val roster = if (latest == null) emptyList() else {
            val answers = latest.answers
            val catalogue = data().catalogue
            check(answers.catalogueVersion == catalogue.metadata.version)
            val eligible = catalogue.termOfferings(answers.programmeId, answers.cohortId, answers.semester).associateBy { it.id }
            val termScope = listOf(answers.termId, answers.programmeId, answers.cohortId, answers.semester).joinToString("_")
            val catalogued = answers.offeringIds.map { id ->
                val offering = eligible.getValue(id)
                PersonalAttendanceSubjectEntity(owner, "enrolled_${termScope}_$id", sectionKey, offering.title)
            }
            val fallback = answers.confirmedSubjects.mapIndexed { index, label ->
                PersonalAttendanceSubjectEntity(owner, "enrolled_${latest.id}_${index + 1}", sectionKey, label)
            }
            catalogued + fallback
        }
        check(auth.currentUserId() == owner)
        attendanceDao.replaceEnrolmentSubjects(owner, roster)
    }
}
