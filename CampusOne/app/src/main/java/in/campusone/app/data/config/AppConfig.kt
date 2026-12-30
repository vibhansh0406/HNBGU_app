package `in`.campusone.app.data.config

/**
 * Remote configuration read from the `campusone_app_config` RPC.
 *
 * Everything here can be changed from the Supabase dashboard (or the in-app
 * admin settings screen) and reaches users within ~30 minutes WITHOUT a new APK.
 * All fields have safe defaults, so a missing/old server function or an offline
 * device behaves exactly like "no remote config".
 */
data class AppConfig(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val announcementEnabled: Boolean = false,
    val announcementBanner: String = "",
    val registrationEnabled: Boolean = true,
    val resourceUploadsEnabled: Boolean = true,
    val featureNotices: Boolean = true,
    val featureResources: Boolean = true,
    val featureAssignments: Boolean = true,
    val featureEvents: Boolean = true,
    val featureAttendance: Boolean = true,
    val featureClassStatus: Boolean = true,
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val minSupportedVersionCode: Int = 0,
    val updateUrl: String = "",
    val updateNotes: String = "",
    /** Free-form key/value tweaks from platform_settings.remote_config (values as text). */
    val remote: Map<String, String> = emptyMap()
) {
    fun remoteString(key: String, default: String = ""): String = remote[key] ?: default
    fun remoteBool(key: String, default: Boolean = false): Boolean =
        remote[key]?.let { it.equals("true", ignoreCase = true) } ?: default
    fun remoteInt(key: String, default: Int = 0): Int = remote[key]?.toIntOrNull() ?: default

    /** Plain map (JSON-friendly) used for the on-device cache. */
    fun toMap(): Map<String, Any?> = mapOf(
        "maintenance_mode" to maintenanceMode,
        "maintenance_message" to maintenanceMessage,
        "announcement_enabled" to announcementEnabled,
        "announcement_banner" to announcementBanner,
        "registration_enabled" to registrationEnabled,
        "resource_uploads_enabled" to resourceUploadsEnabled,
        "feature_notices" to featureNotices,
        "feature_resources" to featureResources,
        "feature_assignments" to featureAssignments,
        "feature_events" to featureEvents,
        "feature_attendance" to featureAttendance,
        "feature_class_status" to featureClassStatus,
        "latest_version_code" to latestVersionCode,
        "latest_version_name" to latestVersionName,
        "min_supported_version_code" to minSupportedVersionCode,
        "update_url" to updateUrl,
        "update_notes" to updateNotes,
        "remote_config" to remote
    )

    companion object {
        /** Tolerant parser: wrong types or missing keys fall back to defaults, never throw. */
        fun fromMap(map: Map<String, Any?>?): AppConfig {
            if (map == null) return AppConfig()
            fun bool(key: String, default: Boolean): Boolean = when (val v = map[key]) {
                is Boolean -> v
                is String -> v.equals("true", ignoreCase = true)
                else -> default
            }
            fun str(key: String, max: Int): String = (map[key] as? String).orEmpty().take(max)
            fun int(key: String): Int = (map[key] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0

            val remote = HashMap<String, String>()
            (map["remote_config"] as? Map<*, *>)?.forEach { (k, v) ->
                if (k is String && v != null && remote.size < MAX_REMOTE_KEYS) {
                    remote[k.take(64)] = v.toString().take(500)
                }
            }
            return AppConfig(
                maintenanceMode = bool("maintenance_mode", false),
                maintenanceMessage = str("maintenance_message", 2000),
                announcementEnabled = bool("announcement_enabled", false),
                announcementBanner = str("announcement_banner", 500),
                registrationEnabled = bool("registration_enabled", true),
                resourceUploadsEnabled = bool("resource_uploads_enabled", true),
                featureNotices = bool("feature_notices", true),
                featureResources = bool("feature_resources", true),
                featureAssignments = bool("feature_assignments", true),
                featureEvents = bool("feature_events", true),
                featureAttendance = bool("feature_attendance", true),
                featureClassStatus = bool("feature_class_status", true),
                latestVersionCode = int("latest_version_code"),
                latestVersionName = str("latest_version_name", 32),
                minSupportedVersionCode = int("min_supported_version_code"),
                updateUrl = str("update_url", 512),
                updateNotes = str("update_notes", 600),
                remote = remote
            )
        }

        private const val MAX_REMOTE_KEYS = 100
    }
}

enum class UpdateKind { NONE, OPTIONAL, REQUIRED }

data class UpdateStatus(
    val kind: UpdateKind,
    val versionCode: Int = 0,
    val versionName: String = "",
    val notes: String = "",
    val url: String = ""
) {
    companion object {
        val NONE = UpdateStatus(UpdateKind.NONE)
    }
}

/** What the user dismissed last ("Later" on an optional update). */
data class DismissedUpdate(val code: Int = 0, val at: Long = 0L)

/** Pure update decision logic (no Android types, unit-tested on the JVM). */
object UpdatePolicy {
    /**
     * The app only ever opens download links under this prefix, so a bad config
     * row can never point users at some other site. Change it if the repo moves.
     */
    const val UPDATE_URL_PREFIX = "https://github.com/vibhansh0406/HNBGU_app/releases/"

    /** "Later" hides an optional update for this long (or until a newer one ships). */
    const val REMIND_AFTER_MILLIS = 3L * 24 * 60 * 60 * 1000

    fun isSafeUpdateUrl(url: String): Boolean =
        url.length <= 512 && url.startsWith(UPDATE_URL_PREFIX) && url.none { it.isWhitespace() }

    // CI previews are signed for test installs, but are not stable-channel
    // releases. Match the exact CI version naming contract, never a remote flag.
    private val ciPreviewVersion = Regex("""[0-9]+\.[0-9]+\.[0-9]+-ci\.[0-9]+""")

    fun statusForBuild(
        currentVersionCode: Int,
        versionName: String,
        isDebug: Boolean,
        config: AppConfig
    ): UpdateStatus =
        if (isDebug || ciPreviewVersion.matches(versionName)) UpdateStatus.NONE
        else status(currentVersionCode, config)

    fun status(currentVersionCode: Int, config: AppConfig): UpdateStatus {
        val latest = config.latestVersionCode
        if (latest <= currentVersionCode) return UpdateStatus.NONE
        // Fail open: with no valid download link we must never block anybody.
        if (!isSafeUpdateUrl(config.updateUrl)) return UpdateStatus.NONE
        // A "min supported" above "latest" is a typo, not a real force-update.
        val required = config.minSupportedVersionCode in (currentVersionCode + 1)..latest
        return UpdateStatus(
            kind = if (required) UpdateKind.REQUIRED else UpdateKind.OPTIONAL,
            versionCode = latest,
            versionName = config.latestVersionName,
            notes = config.updateNotes,
            url = config.updateUrl
        )
    }

    fun shouldPromptOptional(
        status: UpdateStatus,
        dismissedCode: Int,
        dismissedAt: Long,
        now: Long
    ): Boolean {
        if (status.kind != UpdateKind.OPTIONAL) return false
        val recentlyDismissed = dismissedCode == status.versionCode &&
            (now - dismissedAt) in 0L until REMIND_AFTER_MILLIS
        return !recentlyDismissed
    }
}
