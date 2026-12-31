package `in`.campusone.app.domain.academic

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.RegistrationDraft
import `in`.campusone.app.domain.model.RegistrationPlan
import `in`.campusone.app.domain.model.RegistrationStep
import `in`.campusone.app.domain.model.UserProfile

class AcademicRegistrationPlanTest {
    private val assets = File("src/main/assets")
    private val data = AcademicRegistrationData.parse(
        File(assets, AcademicCatalogue.ASSET_PATH).readText(),
        File(assets, "academic/ACADEMIC_TERMS.json").readText()
    )
    private val bootstrap = UserProfile(
        uid = "test-student", email = "student@example.invalid", name = "",
        courseId = "", courseName = "", collegeName = "", onboardingCompleted = false
    )
    private val imba = RegistrationDraft(
        ownerUid = bootstrap.uid, name = "Synthetic Student",
        campus = HnbguAcademicCatalog.campuses[1], courseId = "PROG_INT_IMBA", year = 5, semester = 10, section = "A"
    )

    @Test
    fun supportsVerifiedTenSemesterProgrammeWithoutChangingCohort() {
        assertEquals(listOf(9, 10), imba.semesterOptions(imba.maximumSemester(data)))
        val awaitingAcademicAnswers = RegistrationPlan(bootstrap, imba, data)
        assertNull(awaitingAcademicAnswers.completedProfile())
        val scoped = imba.academicForScope()
        val confirmed = imba.copy(academic = scoped.edit(scoped.answers.copy(
            termId = "2026_27_EVEN", cohortId = "COHORT_REGULATORY_STANDARD"
        )))
        val completed = RegistrationPlan(bootstrap, confirmed, data).completedProfile()
        assertNotNull(completed)
        assertEquals("prog_int_imba", completed?.courseId)
        assertEquals(10, completed?.semester)
        assertFalse(confirmed.copy(campus = HnbguAcademicCatalog.campuses[0]).valid(RegistrationStep.COURSE, data))
    }

    @Test
    fun rejectsMissingBcomMinorAndCanKeepFallbackSubject() {
        val answers = AcademicEnrolmentAnswers(
            campusId = "CAMPUS_CHAURAS", programmeId = "PROG_UG_BCOM_FYUP", cohortId = "COHORT_FYUP_2026_ONWARDS",
            termId = "2026_27_ODD", semester = 3, section = "A"
        )
        assertTrue("ERR_BCOM_MINOR_REQUIRED" in data.errors(answers))
        assertTrue("ERR_PROGRAMME_NOT_OFFERED_AT_BIRLA_CHAURAS" in data.errors(answers.copy(campusId = "CAMPUS_BIRLA")))
        assertTrue(data.errors(answers.copy(bcomMinorTrack = "ECONOMICS", confirmedSubjects = listOf("Student confirmed paper"))).isEmpty())
    }

    @Test
    fun retainsReturningProfileScope() {
        val profile = bootstrap.copy(
            name = "Existing Student", collegeName = HnbguAcademicCatalog.campuses[0],
            courseId = "bsc_cs", courseName = "Existing Computer Science", semester = 3, section = "B",
            onboardingCompleted = true
        )
        val plan = RegistrationPlan(profile, imba, data)
        assertFalse(plan.usesCatalogue)
        assertEquals(profile, plan.completedProfile())
    }
}
