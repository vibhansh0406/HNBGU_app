package `in`.campusone.app.domain.usecase

import `in`.campusone.app.data.local.entity.LostFoundEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LostFoundMatcherTest {

    private fun item(
        id: String,
        type: String,
        title: String,
        description: String,
        category: String = "ELECTRONICS",
        location: String = "Central Library",
        createdAt: Long = 1_000_000L,
        hidden: Boolean = false,
        resolved: Boolean = false
    ) = LostFoundEntity(
        id = id,
        collegeId = "hnbgu",
        type = type,
        category = category,
        itemTitle = title,
        description = description,
        location = location,
        posterUid = "u1",
        posterName = "Student",
        preferredContactMethod = "email",
        isHidden = hidden,
        isResolved = resolved,
        createdAtMillis = createdAt
    )

    @Test
    fun matchesOppositeTypeWithSharedDetails() {
        val lost = item("l1", "LOST", "Black wallet", "Black leather wallet with student ID")
        val found = item("f1", "FOUND", "Black wallet found", "Black leather wallet near library desk")
        val matches = LostFoundMatcher.matches(lost, listOf(found))
        assertEquals(1, matches.size)
        assertEquals("f1", matches.first().item.id)
    }

    @Test
    fun ignoresSameTypeHiddenOrResolvedCandidates() {
        val lost = item("l1", "LOST", "Black wallet", "Black leather wallet")
        val sameType = item("l2", "LOST", "Black wallet", "Black leather wallet")
        val hidden = item("f1", "FOUND", "Black wallet", "Black leather wallet", hidden = true)
        val resolved = item("f2", "FOUND", "Black wallet", "Black leather wallet", resolved = true)
        assertTrue(LostFoundMatcher.matches(lost, listOf(sameType, hidden, resolved)).isEmpty())
    }

    @Test
    fun ignoresUnrelatedCategoryAndLocation() {
        val lost = item("l1", "LOST", "Blue umbrella", "Folding umbrella", category = "OTHER", location = "Hostel A")
        val found = item("f1", "FOUND", "Calculator", "Scientific calculator", category = "ELECTRONICS", location = "Physics Lab")
        assertTrue(LostFoundMatcher.matches(lost, listOf(found)).isEmpty())
    }
}
