package `in`.campusone.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudienceTargetTest {

    private val approvedModerator = UserProfile(
        role = UserRole.MODERATOR,
        isModeratorApproved = true,
        moderatorScope = "",
        collegeName = "Birla Campus, Srinagar (Garhwal)",
        courseId = "bsc_life",
        semester = 1,
        section = "A"
    )

    @Test
    fun `approved moderator can publish across campuses courses semesters and sections without profile scope`() {
        val target = AudienceTarget(
            campuses = listOf("Chauras Campus, Srinagar (Garhwal)"),
            courseIds = listOf("btech_cse", "bsc_cs"),
            semesters = listOf(1, 3, 5, 8),
            sections = listOf("A", "B", "C")
        )

        assertTrue(approvedModerator.isActiveModerator)
        assertTrue(target.canBePublishedBy(approvedModerator))
    }

    @Test
    fun `moderator always uses shared feed even for own exact section`() {
        val ownAudience = AudienceTarget.forProfile(approvedModerator)
        assertTrue(ownAudience.canBePublishedBy(approvedModerator))
        assertTrue(ownAudience.shouldUseSharedFeed(approvedModerator))
    }

    @Test
    fun `CR exact section does not require shared feed`() {
        val cr = approvedModerator.copy(role = UserRole.CR)
        assertFalse(AudienceTarget.forProfile(cr).shouldUseSharedFeed(cr))
    }

    @Test
    fun `approved moderator can publish to entire HNBGU`() {
        assertTrue(
            AudienceTarget(isEntireUniversity = true)
                .canBePublishedBy(approvedModerator)
        )
    }

    @Test
    fun `unapproved moderator cannot publish even to own profile section`() {
        val unapproved = approvedModerator.copy(isModeratorApproved = false)
        assertFalse(unapproved.isActiveModerator)
        assertFalse(AudienceTarget.forProfile(unapproved).canBePublishedBy(unapproved))
    }

    @Test
    fun `moderator audience rejects unknown campus or course identifiers`() {
        val unknownCampus = AudienceTarget(
            campuses = listOf("Unknown Campus"),
            courseIds = listOf("bsc_life"),
            semesters = listOf(1),
            sections = listOf("A")
        )
        val unknownCourse = AudienceTarget(
            campuses = listOf("Birla Campus, Srinagar (Garhwal)"),
            courseIds = listOf("unknown_course"),
            semesters = listOf(1),
            sections = listOf("A")
        )

        assertFalse(unknownCampus.canBePublishedBy(approvedModerator))
        assertFalse(unknownCourse.canBePublishedBy(approvedModerator))
    }

    @Test
    fun `CR remains restricted to exact profile audience`() {
        val cr = approvedModerator.copy(role = UserRole.CR)
        assertTrue(AudienceTarget.forProfile(cr).canBePublishedBy(cr))

        val otherSection = AudienceTarget(
            campuses = listOf("Chauras Campus, Srinagar (Garhwal)"),
            courseIds = listOf("bsc_life"),
            semesters = listOf(1),
            sections = listOf("B")
        )
        assertFalse(otherSection.canBePublishedBy(cr))
    }
}
