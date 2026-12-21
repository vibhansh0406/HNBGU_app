package `in`.campusone.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class OfficialNoticeBodyTest {
    private val footer = "\n\nClassification: Important\nAudience: Campus\nOfficial source: https://hnbgu.ac.in/"

    @Test fun suppressesLegacyPlaceholderButKeepsAnActualExcerpt() {
        assertEquals("", cleanOfficialNoticeBody("The official PDF copy is attached and available from this notice." + footer))
        val excerpt = "Students must submit the form by Friday."
        assertEquals(excerpt, cleanOfficialNoticeBody(excerpt + footer))
        assertEquals(excerpt, cleanOfficialNoticeBody(excerpt))
    }
}
