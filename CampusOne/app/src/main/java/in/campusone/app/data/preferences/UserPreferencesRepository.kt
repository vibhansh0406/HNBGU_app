package `in`.campusone.app.data.preferences

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.campusone.app.domain.model.RegistrationDraft
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "campusone_prefs")

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Normalize roles from older app versions before deserializing the saved profile.
    // Teacher and Club Admin are retired; their legacy profile records map to Moderator.
    private fun decodeUserProfile(raw: String): UserProfile {
        val normalized = Regex("\"role\"\\s*:\\s*\"(?:TEACHER|CLUB_ADMIN)\"")
            .replace(raw, "\"role\":\"MODERATOR\"")
        return runCatching { json.decodeFromString<UserProfile>(normalized) }
            .map { if (it.reminderLeadMinutes < 15) it.copy(reminderLeadMinutes = 15) else it }
            .getOrDefault(UserProfile())
    }

    private object Keys {
        val IS_ONBOARDED = booleanPreferencesKey("is_onboarded")
        val REGISTRATION_DRAFT = stringPreferencesKey("registration_draft")
        val INTRO_SEEN = booleanPreferencesKey("intro_seen")
        val USER_PROFILE_JSON = stringPreferencesKey("user_profile_json")
        val NIGHT_MODE = booleanPreferencesKey("night_mode")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag") // "en" or "hi"
        val LAST_TIMETABLE_SYNC = longPreferencesKey("last_timetable_sync")
        val LAST_NOTICE_SYNC = longPreferencesKey("last_notice_sync")
        val TARGET_ATTENDANCE_PCT = intPreferencesKey("target_attendance_pct")
        val REMINDER_LEAD_MINS = intPreferencesKey("reminder_lead_mins")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val ANNOUNCEMENTS_ENABLED = booleanPreferencesKey("announcements_enabled")
        val NOTICES_ENABLED = booleanPreferencesKey("notices_enabled")
        val EXAM_UPDATES_ENABLED = booleanPreferencesKey("exam_updates_enabled")
        val ASSIGNMENT_UPDATES_ENABLED = booleanPreferencesKey("assignment_updates_enabled")
        val STUDY_MATERIAL_UPDATES_ENABLED = booleanPreferencesKey("study_material_updates_enabled")
        val CLASS_REMINDERS_ENABLED = booleanPreferencesKey("class_reminders_enabled")
        val ASSIGNMENT_REMINDERS_ENABLED = booleanPreferencesKey("assignment_reminders_enabled")
        val EXAM_REMINDERS_ENABLED = booleanPreferencesKey("exam_reminders_enabled")
        val EVENT_REMINDERS_ENABLED = booleanPreferencesKey("event_reminders_enabled")
        val PENDING_ATTENDANCE_DELETES = stringSetPreferencesKey("pending_attendance_deletes")
        val SAVED_NOTICE_IDS = stringSetPreferencesKey("saved_notice_ids")
    }

    // Only pending notice IDs survive logout, isolated by the account that made
    // the change. No profile, notice text or credentials are kept in this queue.
    private fun receiptKey(uid: String) = stringSetPreferencesKey(
        "receipt_queue_" + java.util.UUID.nameUUIDFromBytes(uid.toByteArray())
    )

    internal suspend fun pendingReceipts(uid: String): Set<String> =
        context.dataStore.data.first()[receiptKey(uid)].orEmpty()

    internal suspend fun savePendingReceipts(uid: String, entries: Set<String>) {
        context.dataStore.edit { data ->
            val key = receiptKey(uid)
            if (entries.isEmpty()) data.remove(key) else data[key] = entries
        }
    }

    internal val receiptsImported: Flow<Boolean> =
        context.dataStore.data.map { it[booleanPreferencesKey("receipts_imported")] == true }

    internal suspend fun markReceiptsImported() {
        context.dataStore.edit { it[booleanPreferencesKey("receipts_imported")] = true }
    }

    val isOnboarded: Flow<Boolean> = context.dataStore.data.map { it[Keys.IS_ONBOARDED] ?: false }

    val hasSeenIntro: Flow<Boolean> = context.dataStore.data.map { it[Keys.INTRO_SEEN] ?: false }

    suspend fun markIntroSeen() {
        context.dataStore.edit { prefs -> prefs[Keys.INTRO_SEEN] = true }
    }

    /**
     * Remove account-scoped preferences before sign-out or when a different
     * Google account signs in. Theme, language and reminder choices stay.
     */
    suspend fun clearUserScoped() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.REGISTRATION_DRAFT)
            prefs.remove(Keys.IS_ONBOARDED)
            prefs.remove(Keys.USER_PROFILE_JSON)
            prefs.remove(Keys.SAVED_NOTICE_IDS)
            prefs.remove(Keys.PENDING_ATTENDANCE_DELETES)
            prefs.remove(Keys.LAST_TIMETABLE_SYNC)
            prefs.remove(Keys.LAST_NOTICE_SYNC)
        }
    }

    val registrationDraft: Flow<RegistrationDraft> = context.dataStore.data.map { prefs ->
        prefs[Keys.REGISTRATION_DRAFT]?.let {
            runCatching { json.decodeFromString<RegistrationDraft>(it) }.getOrNull()
        } ?: RegistrationDraft()
    }

    suspend fun saveRegistrationDraft(draft: RegistrationDraft) {
        context.dataStore.edit { prefs ->
            if (draft == RegistrationDraft()) prefs.remove(Keys.REGISTRATION_DRAFT)
            else prefs[Keys.REGISTRATION_DRAFT] = json.encodeToString(draft)
        }
    }

    val userProfile: Flow<UserProfile> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.USER_PROFILE_JSON]
        if (raw.isNullOrBlank()) {
            UserProfile()
        } else {
            decodeUserProfile(raw)
        }
    }

    // Keep personal course choices out of shared subjects and remote role payloads.
    private fun studyKey(profile: UserProfile) =
        stringPreferencesKey("study_choices_${profile.uid}_${profile.sectionKey}")

    fun studyChoices(profile: UserProfile): Flow<Map<String, String>> = context.dataStore.data.map {
        it[studyKey(profile)]?.let { raw -> json.decodeFromString<Map<String, String>>(raw) } ?: emptyMap()
    }

    suspend fun setStudyChoice(profile: UserProfile, key: String, value: String) {
        context.dataStore.edit { data ->
            val current = data[Keys.USER_PROFILE_JSON]?.let(::decodeUserProfile) ?: return@edit
            if (current.uid.isBlank() || current.uid != profile.uid || current.sectionKey != profile.sectionKey) return@edit
            val storage = studyKey(profile)
            val choices = data[storage]?.let { json.decodeFromString<Map<String, String>>(it) }.orEmpty()
            data[storage] = json.encodeToString(if (value.isBlank()) choices - key else choices + (key to value))
        }
    }

    val darkMode: Flow<Boolean> = context.dataStore.data.map { it[Keys.NIGHT_MODE] ?: false }
    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NIGHT_MODE] = enabled }
    }

    val languageTag: Flow<String> = context.dataStore.data.map { it[Keys.LANGUAGE_TAG] ?: "en" }
    val notificationsEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.NOTIFICATIONS_ENABLED] ?: true
    }
    val announcementsEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.ANNOUNCEMENTS_ENABLED] ?: true }
    val noticesEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.NOTICES_ENABLED] ?: true }
    val examUpdatesEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.EXAM_UPDATES_ENABLED] ?: true }
    val assignmentUpdatesEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.ASSIGNMENT_UPDATES_ENABLED] ?: true }
    val studyMaterialUpdatesEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.STUDY_MATERIAL_UPDATES_ENABLED] ?: true }
    val classRemindersEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.CLASS_REMINDERS_ENABLED] ?: true }
    val assignmentRemindersEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.ASSIGNMENT_REMINDERS_ENABLED] ?: true }
    val examRemindersEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.EXAM_REMINDERS_ENABLED] ?: true }
    val eventRemindersEnabled: Flow<Boolean> = context.dataStore.data.map { it[Keys.EVENT_REMINDERS_ENABLED] ?: true }

    /** Locally saved notice bookmarks. Device-scoped and private to this install. */
    val savedNoticeIds: Flow<Set<String>> = context.dataStore.data.map {
        it[Keys.SAVED_NOTICE_IDS] ?: emptySet()
    }

    suspend fun toggleSavedNotice(noticeId: String) {
        if (noticeId.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_NOTICE_IDS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(noticeId)) current.remove(noticeId)
            prefs[Keys.SAVED_NOTICE_IDS] = current
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setNotificationCategoryEnabled(category: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            when (category) {
                "announcement" -> prefs[Keys.ANNOUNCEMENTS_ENABLED] = enabled
                "notice" -> prefs[Keys.NOTICES_ENABLED] = enabled
                "exam" -> prefs[Keys.EXAM_UPDATES_ENABLED] = enabled
                "assignment" -> prefs[Keys.ASSIGNMENT_UPDATES_ENABLED] = enabled
                "study_material" -> prefs[Keys.STUDY_MATERIAL_UPDATES_ENABLED] = enabled
            }
        }
    }

    suspend fun isNotificationCategoryEnabled(category: String): Boolean {
        val settings = context.dataStore.data.map { prefs ->
            (prefs[Keys.NOTIFICATIONS_ENABLED] ?: true) && when (category) {
                "announcement" -> prefs[Keys.ANNOUNCEMENTS_ENABLED] ?: true
                "notice" -> prefs[Keys.NOTICES_ENABLED] ?: true
                "exam" -> prefs[Keys.EXAM_UPDATES_ENABLED] ?: true
                "assignment" -> prefs[Keys.ASSIGNMENT_UPDATES_ENABLED] ?: true
                "study_material" -> prefs[Keys.STUDY_MATERIAL_UPDATES_ENABLED] ?: true
                else -> true
            }
        }
        return settings.first()
    }

    suspend fun setLocalReminderEnabled(category: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            when (category) {
                "class" -> prefs[Keys.CLASS_REMINDERS_ENABLED] = enabled
                "assignment" -> prefs[Keys.ASSIGNMENT_REMINDERS_ENABLED] = enabled
                "exam" -> prefs[Keys.EXAM_REMINDERS_ENABLED] = enabled
                "event" -> prefs[Keys.EVENT_REMINDERS_ENABLED] = enabled
            }
        }
    }

    suspend fun saveUserProfile(profile: UserProfile, markOnboarded: Boolean = true) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_PROFILE_JSON] = json.encodeToString(profile)
            prefs[Keys.TARGET_ATTENDANCE_PCT] = profile.targetAttendancePct
            prefs[Keys.REMINDER_LEAD_MINS] = profile.reminderLeadMinutes
            // The server's onboarding_completed flag is the source of truth.
            // markOnboarded=true (e.g. after local onboarding completion) also sets it.
            prefs[Keys.IS_ONBOARDED] = profile.onboardingCompleted || markOnboarded
        }
    }

    /**
     * Attendance log ids the student cleared on this device whose cloud copy has not
     * been deleted yet (offline, or sync was off). Flushed by the repository.
     */
    suspend fun pendingAttendanceDeletes(): Set<String> =
        context.dataStore.data.first()[Keys.PENDING_ATTENDANCE_DELETES] ?: emptySet()

    suspend fun addPendingAttendanceDeletes(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.dataStore.edit { prefs ->
            prefs[Keys.PENDING_ATTENDANCE_DELETES] =
                (prefs[Keys.PENDING_ATTENDANCE_DELETES] ?: emptySet()) + ids
        }
    }

    suspend fun removePendingAttendanceDeletes(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.dataStore.edit { prefs ->
            val remaining = (prefs[Keys.PENDING_ATTENDANCE_DELETES] ?: emptySet()) - ids.toSet()
            if (remaining.isEmpty()) prefs.remove(Keys.PENDING_ATTENDANCE_DELETES)
            else prefs[Keys.PENDING_ATTENDANCE_DELETES] = remaining
        }
    }

    suspend fun updateTargetAttendance(targetPct: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.USER_PROFILE_JSON]?.let {
                runCatching { decodeUserProfile(it) }.getOrNull()
            } ?: UserProfile()
            val updated = current.copy(targetAttendancePct = targetPct.coerceIn(50, 100))
            prefs[Keys.USER_PROFILE_JSON] = json.encodeToString(updated)
            prefs[Keys.TARGET_ATTENDANCE_PCT] = updated.targetAttendancePct
        }
    }

    suspend fun updateReminderLeadTime(minutes: Int) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.USER_PROFILE_JSON]?.let {
                runCatching { json.decodeFromString<UserProfile>(it) }.getOrNull()
            } ?: UserProfile()
            val updated = current.copy(reminderLeadMinutes = minutes.coerceIn(15, 60))
            prefs[Keys.USER_PROFILE_JSON] = json.encodeToString(updated)
            prefs[Keys.REMINDER_LEAD_MINS] = updated.reminderLeadMinutes
        }
    }

    suspend fun switchLanguage(langTag: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_TAG] = langTag
        }
        val appLocale = LocaleListCompat.forLanguageTags(langTag)
        AppCompatDelegate.setApplicationLocales(appLocale)
    }

    suspend fun getLastSyncTimestamps(): Pair<Long, Long> {
        var ttSync = 0L
        var noticeSync = 0L
        context.dataStore.edit { prefs ->
            ttSync = prefs[Keys.LAST_TIMETABLE_SYNC] ?: 0L
            noticeSync = prefs[Keys.LAST_NOTICE_SYNC] ?: 0L
        }
        return ttSync to noticeSync
    }

    suspend fun updateSyncTimestamps(timetableSync: Long? = null, noticeSync: Long? = null) {
        context.dataStore.edit { prefs ->
            timetableSync?.let { prefs[Keys.LAST_TIMETABLE_SYNC] = it }
            noticeSync?.let { prefs[Keys.LAST_NOTICE_SYNC] = it }
        }
    }

    /** Most recent successful server sync for either timetable or notices. */
    val lastSyncTimestamps: Flow<Pair<Long, Long>> = context.dataStore.data.map { prefs ->
        val timetable = prefs[Keys.LAST_TIMETABLE_SYNC] ?: 0L
        val notices = prefs[Keys.LAST_NOTICE_SYNC] ?: 0L
        timetable to notices
    }
}
