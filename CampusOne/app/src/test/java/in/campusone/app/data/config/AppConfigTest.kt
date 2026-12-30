package `in`.campusone.app.data.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppConfigTest {
    private val url = "https://github.com/vibhansh0406/HNBGU_app/releases/download/v1.2.0/CampusOne-v1.2.0.apk"

    private fun cfg(latest: Int, min: Int = 0, link: String = url) =
        AppConfig(latestVersionCode = latest, minSupportedVersionCode = min, updateUrl = link, latestVersionName = "1.2.0")

    @Test fun previewChannelDoesNotGetStableForceUpdate() {
        val stable = cfg(latest = 4004006, min = 4004006)
        assertEquals(UpdateKind.NONE, UpdatePolicy.statusForBuild(402117, "1.1.6-ci.2117", false, stable).kind)
        assertEquals(UpdateKind.NONE, UpdatePolicy.statusForBuild(402117, "1.4.1-ci.2117", false, stable).kind)
        assertEquals(UpdateKind.NONE, UpdatePolicy.statusForBuild(1, "1.0.0", true, stable).kind)
        assertEquals(UpdateKind.REQUIRED, UpdatePolicy.statusForBuild(4004005, "1.4.1", false, stable).kind)
        assertEquals(UpdateKind.REQUIRED, UpdatePolicy.statusForBuild(402117, "1.4.1-ci.fake", false, stable).kind)
        assertEquals(UpdateKind.NONE, UpdatePolicy.statusForBuild(4004007, "1.4.1", false, stable).kind)
        assertEquals(UpdateKind.OPTIONAL, UpdatePolicy.statusForBuild(4004005, "1.4.1", false,
            cfg(latest = 4004006)).kind)
    }

    @Test fun upToDateMeansNoUpdate() {
        assertEquals(UpdateKind.NONE, UpdatePolicy.status(100050, cfg(latest = 100050)).kind)
        assertEquals(UpdateKind.NONE, UpdatePolicy.status(100060, cfg(latest = 100050)).kind)
    }

    @Test fun newerLatestIsOptionalByDefault() {
        assertEquals(UpdateKind.OPTIONAL, UpdatePolicy.status(100010, cfg(latest = 100050)).kind)
    }

    @Test fun belowMinSupportedIsRequired() {
        assertEquals(UpdateKind.REQUIRED, UpdatePolicy.status(100010, cfg(latest = 100050, min = 100020)).kind)
        assertEquals(UpdateKind.OPTIONAL, UpdatePolicy.status(100020, cfg(latest = 100050, min = 100020)).kind)
    }

    @Test fun minAboveLatestIsIgnoredAsTypo() {
        assertEquals(UpdateKind.OPTIONAL, UpdatePolicy.status(100010, cfg(latest = 100050, min = 999999)).kind)
    }

    @Test fun unsafeOrMissingUrlNeverBlocks() {
        assertEquals(UpdateKind.NONE, UpdatePolicy.status(1, cfg(latest = 100050, min = 100050, link = "")).kind)
        assertEquals(UpdateKind.NONE, UpdatePolicy.status(1, cfg(latest = 100050, min = 100050, link = "https://evil.example/app.apk")).kind)
        assertFalse(UpdatePolicy.isSafeUpdateUrl("http://github.com/vibhansh0406/HNBGU_app/releases/x"))
        assertFalse(UpdatePolicy.isSafeUpdateUrl("$url evil"))
        assertTrue(UpdatePolicy.isSafeUpdateUrl(url))
    }

    @Test fun dismissedOptionalIsHiddenThenReturns() {
        val status = UpdatePolicy.status(100010, cfg(latest = 100050))
        val now = 2_000_000_000_000L
        assertFalse(UpdatePolicy.shouldPromptOptional(status, 100050, now - 1000, now))
        assertTrue(UpdatePolicy.shouldPromptOptional(status, 100050, now - UpdatePolicy.REMIND_AFTER_MILLIS - 1, now))
        assertTrue(UpdatePolicy.shouldPromptOptional(status, 100040, now - 1000, now))
        val required = UpdatePolicy.status(1, cfg(latest = 100050, min = 100050))
        assertFalse(UpdatePolicy.shouldPromptOptional(required, 0, 0, now))
    }

    @Test fun parserIsTolerant() {
        assertEquals(AppConfig(), AppConfig.fromMap(null))
        val parsed = AppConfig.fromMap(
            mapOf(
                "maintenance_mode" to "true",
                "latest_version_code" to 100050L,
                "min_supported_version_code" to -5,
                "announcement_banner" to 12345,
                "remote_config" to mapOf("support_email" to "a@b.in", "n" to 3, "skip" to null)
            )
        )
        assertTrue(parsed.maintenanceMode)
        assertEquals(100050, parsed.latestVersionCode)
        assertEquals(0, parsed.minSupportedVersionCode)
        assertEquals("", parsed.announcementBanner)
        assertEquals("a@b.in", parsed.remoteString("support_email"))
        assertEquals(3, parsed.remoteInt("n"))
        assertEquals("fallback", parsed.remoteString("skip", "fallback"))
    }

    @Test fun roundTripThroughToMap() {
        val original = AppConfig(
            announcementEnabled = true, announcementBanner = "Exam week", featureNotices = false,
            latestVersionCode = 7, updateUrl = url, remote = mapOf("k" to "v")
        )
        assertEquals(original, AppConfig.fromMap(original.toMap()))
    }
}
