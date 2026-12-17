package `in`.campusone.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CampusVideoEmbedTest {

    @Test
    fun youtubeWatchShortsAndShortLinksProducePrivacyEnhancedEmbed() {
        assertEquals(
            "https://www.youtube-nocookie.com/embed/abc123XYZ_0?playsinline=1&rel=0",
            campusVideoEmbedUrl("https://www.youtube.com/watch?v=abc123XYZ_0")
        )
        assertEquals(
            "https://www.youtube-nocookie.com/embed/abc123XYZ_0?playsinline=1&rel=0",
            campusVideoEmbedUrl("https://youtu.be/abc123XYZ_0?t=30")
        )
        assertEquals(
            "https://www.youtube-nocookie.com/embed/abc123XYZ_0?playsinline=1&rel=0",
            campusVideoEmbedUrl("https://youtube.com/shorts/abc123XYZ_0")
        )
    }

    @Test
    fun vimeoAndDailymotionProduceProviderEmbeds() {
        assertEquals(
            "https://player.vimeo.com/video/123456789?playsinline=1",
            campusVideoEmbedUrl("https://vimeo.com/123456789")
        )
        assertEquals(
            "https://www.dailymotion.com/embed/video/x8abcde",
            campusVideoEmbedUrl("https://www.dailymotion.com/video/x8abcde")
        )
        assertEquals(
            "https://www.dailymotion.com/embed/video/x8abcde",
            campusVideoEmbedUrl("https://dai.ly/x8abcde")
        )
    }

    @Test
    fun rejectsUnsupportedOrUnsafeUrls() {
        assertNull(campusVideoEmbedUrl("http://www.youtube.com/watch?v=abc123XYZ_0"))
        assertNull(campusVideoEmbedUrl("https://youtube-attacker.example/watch?v=abc123XYZ_0"))
        assertNull(campusVideoEmbedUrl("https://example.com/video/123456"))
        assertNull(campusVideoEmbedUrl("https://vimeo.com/not-a-number"))
    }
}
