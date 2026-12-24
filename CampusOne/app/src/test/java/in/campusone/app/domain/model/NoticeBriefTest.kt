package `in`.campusone.app.domain.model

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NoticeBriefTest {

    private val body = """
        The last date for submitting examination forms is 18 December 2026.
        Students of B.Sc. Computer Science Semester 3 are eligible.
        Submit the form at the examination cell before 5 PM.
    """.trimIndent()

    @Test
    fun acceptsGroundedBrief() {
        val raw = """
            {"summary":"Exam forms close on 18 December 2026 for B.Sc. CS Semester 3.","deadlines":["18 December 2026"],"eligibility":["B.Sc. Computer Science Semester 3"],"action":"Submit the form at the examination cell before 5 PM.","citations":["The last date for submitting examination forms is 18 December 2026.","Students of B.Sc. Computer Science Semester 3 are eligible."],"language":"en"}
        """.trimIndent()
        assertNotNull(NoticeBriefParser.parse(raw, body))
    }

    @Test
    fun rejectsUncitedBrief() {
        val raw = """{"summary":"Exam forms close on 18 December 2026 for all students.","citations":[],"language":"en"}"""
        assertNull(NoticeBriefParser.parse(raw, body))
    }

    @Test
    fun rejectsCitationThatIsNotInTheNotice() {
        val raw = """{"summary":"A useful summary that is long enough to pass validation.","citations":["This sentence does not exist in the notice body at all."],"language":"en"}"""
        assertNull(NoticeBriefParser.parse(raw, body))
    }
}
