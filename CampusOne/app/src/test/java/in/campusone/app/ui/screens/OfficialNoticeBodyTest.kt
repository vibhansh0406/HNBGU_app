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
    @org.junit.Test fun recoversOnlyVerifiedOfficialPdfSource() {
        val url = "https://www.hnbgu.ac.in/sites/default/files/2026/schedule.PDF?download=1"
        org.junit.Assert.assertEquals(url, officialNoticePdfFallback("Notice\nOfficial source: " + url))
        org.junit.Assert.assertNull(officialNoticePdfFallback("Notice\nOfficial source: https://example.com/schedule.pdf"))
        org.junit.Assert.assertNull(officialPdfUrl("https://hnbgu.ac.in/notice"))
    }
}
