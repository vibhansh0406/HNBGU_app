package `in`.campusone.app.domain.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RegistrationPlanTest {
    private val campus = HnbguAcademicCatalog.campuses[1]
    private val bootstrap = UserProfile(
        uid = "student-one", email = "student@example.invalid", name = "Google name",
        courseId = "", courseName = "", semester = 1, section = "A"
    )
    private val draft = RegistrationDraft(
        active = true, name = "Dev", campus = campus, courseId = "bsc_geology", semester = 3, section = "B"
    )

    @Test fun freshRegistrationRequiresRealSelectionsAndAuthenticatedIdentity() {
        assertFalse(RegistrationDraft().valid(RegistrationStep.COURSE))
        val plan = RegistrationPlan(bootstrap, draft)
        assertEquals(registrationQuestions, plan.questions)
        val profile = requireNotNull(plan.completedProfile())
        assertEquals("student-one", profile.uid)
        assertEquals("student@example.invalid", profile.email)
        assertEquals("Dev", profile.name)
        assertEquals("hnbgu_bsc_geology_sem3_secB", profile.sectionKey)
        assertEquals(UserRole.STUDENT, profile.role)
        assertTrue(profile.hasCompletedRegistration())
        assertNull(RegistrationPlan(bootstrap.copy(uid = ""), draft).completedProfile())
        assertNull(RegistrationPlan(bootstrap, draft.copy(section = "")).completedProfile())
        assertNull(RegistrationPlan(bootstrap, draft.copy(courseId = "invented")).completedProfile())
    }

    @Test fun incompleteExistingProfileAsksOnlyMissingFieldsAndPreservesRole() {
        val partial = bootstrap.copy(
            name = "Saved name", courseId = "bsc_life", courseName = "B.Sc. Life Science",
            collegeName = campus, semester = 4, section = "", role = UserRole.MODERATOR,
            moderatorScope = "Science", isModeratorApproved = true, targetAttendancePct = 80
        )
        val plan = RegistrationPlan(partial, draft)
        assertEquals(listOf(RegistrationStep.SECTION), plan.questions)
        val completed = requireNotNull(plan.completedProfile())
        assertEquals("Saved name", completed.name)
        assertEquals("bsc_life", completed.courseId)
        assertEquals(4, completed.semester)
        assertEquals(UserRole.MODERATOR, completed.role)
        assertTrue(completed.isModeratorApproved)
        assertEquals("Science", completed.moderatorScope)
        assertEquals(80, completed.targetAttendancePct)
    }

    @Test fun returningProfileAndLegacyCampusAreNotOverwrittenByDraft() {
        val existing = requireNotNull(RegistrationPlan(bootstrap, draft).completedProfile())
            .copy(collegeName = "HNB Garhwal University (A Central University)")
        assertTrue(existing.hasCompletedRegistration())
        val changed = RegistrationPlan(existing, draft.copy(name = "Other", courseId = "bca", semester = 6))
        assertTrue(changed.questions.isEmpty())
        assertEquals(existing, changed.completedProfile())
        assertFalse(existing.copy(courseId = "").hasCompletedRegistration())
    }

    @Test fun draftSurvivesSerializationButCannotCrossAccounts() {
        val saved = draft.forAccount("student-one")
        val restored = Json.decodeFromString<RegistrationDraft>(Json.encodeToString(saved))
        assertEquals(saved, restored)
        val different = restored.forAccount("student-two")
        assertEquals("student-two", different.ownerUid)
        assertFalse(different.active)
        assertTrue(different.name.isBlank())
        assertNull(RegistrationPlan(bootstrap.copy(uid = "student-two"), restored).completedProfile())
    }

    @Test fun bootstrapDefaultsDoNotCountAsStudentChoices() {
        val plan = RegistrationPlan(bootstrap, RegistrationDraft())
        assertTrue(RegistrationStep.SEMESTER in plan.questions)
        assertTrue(RegistrationStep.SECTION in plan.questions)
        assertFalse(RegistrationStep.NAME in plan.questions) // Google name is available
        assertEquals(0, plan.displayAnswers.semester)
        assertEquals("", plan.displayAnswers.section)
        assertNull(plan.completedProfile())
    }
}
