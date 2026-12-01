package `in`.campusone.app.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.remote.SupabaseSyncRepository
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModeratorRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: UserPreferencesRepository,
    private val supabaseSync: SupabaseSyncRepository
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val Context.moderatorStore by preferencesDataStore(name = "campusone_moderators")
    private object ModKeys {
        val MODERATOR_LIST_JSON = stringPreferencesKey("moderator_list_json")
    }

    /** All registered moderator profiles (local, for admin appointment). */
    val moderators: Flow<List<UserProfile>> = context.moderatorStore.data.map {
        val raw = it[ModKeys.MODERATOR_LIST_JSON]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<UserProfile>>(raw) }.getOrDefault(emptyList())
        }
    }

    /** Current logged-in profile (from main prefs). */
    val currentProfile: Flow<UserProfile> = prefs.userProfile

    /** Refresh the Admin roster from authoritative Supabase profiles. */
    suspend fun refreshModerators() {
        val rows = supabaseSync.adminListModerators()
        if (rows.isEmpty()) return
        val profiles = rows.mapNotNull { row ->
            val uid = row["id"] as? String ?: return@mapNotNull null
            val role = runCatching {
                UserRole.valueOf((row["role"] as? String ?: "MODERATOR").uppercase())
            }.getOrDefault(UserRole.MODERATOR)
            UserProfile(
                uid = uid,
                name = row["full_name"] as? String ?: "",
                email = row["email"] as? String ?: "",
                role = role,
                verifiedRole = row["verified_role"] as? Boolean ?: false,
                collegeId = row["college_id"] as? String ?: "hnbgu",
                collegeName = row["college_name"] as? String ?: "",
                courseId = row["course_id"] as? String ?: "",
                courseName = row["course_name"] as? String ?: "",
                semester = (row["semester"] as? Number)?.toInt() ?: 1,
                section = row["section"] as? String ?: "A",
                moderatorScope = row["moderator_scope"] as? String ?: "",
                isModeratorApproved = row["is_moderator_approved"] as? Boolean ?: false,
                onboardingCompleted = row["onboarding_completed"] as? Boolean ?: false
            )
        }
        context.moderatorStore.edit { store ->
            store[ModKeys.MODERATOR_LIST_JSON] = json.encodeToString(profiles)
        }
    }

    /**
     * Appoint a user as moderator for a given department scope.
     * Only an Admin can call this. The moderator is NOT active until `isApproved = true`.
     */
    suspend fun appointModerator(
        profile: UserProfile,
        scope: String,
        approvedByAdmin: Boolean
    ) {
        require(profile.role == UserRole.MODERATOR) { "Only MODERATOR role can be appointed with a scope." }
        val updated = profile.copy(
            role = UserRole.MODERATOR,
            moderatorScope = scope.trim(),
            isModeratorApproved = approvedByAdmin,
            verifiedRole = approvedByAdmin
        )
        saveModeratorProfile(updated)
    }

    /** Revoke moderator status (back to STUDENT). */
    suspend fun revokeModerator(uid: String) {
        val list = moderators.first()
        val target = list.find { it.uid == uid } ?: return
        val updated = target.copy(
            role = UserRole.STUDENT,
            moderatorScope = "",
            isModeratorApproved = false,
            verifiedRole = false
        )
        saveModeratorProfile(updated)
    }

    /** Approve or un-approve a moderator appointment. */
    suspend fun setModeratorApproval(uid: String, approved: Boolean) {
        val list = moderators.first()
        val target = list.find { it.uid == uid } ?: return
        val updated = target.copy(
            isModeratorApproved = approved,
            verifiedRole = approved
        )
        saveModeratorProfile(updated)
    }

    /** Update a moderator's scope. */
    suspend fun updateModeratorScope(uid: String, newScope: String): Boolean {
        val scope = newScope.trim()
        if (uid.isBlank() || scope.isBlank()) return false

        // Persist the Admin-approved scope to the authoritative Supabase profile.
        // A local-only update leaves hierarchy publishing locked for the user.
        if (!supabaseSync.adminSetModeratorScope(uid, scope)) return false

        val list = moderators.first()
        val target = list.find { it.uid == uid } ?: return true
        saveModeratorProfile(target.copy(moderatorScope = scope))
        return true
    }

    private suspend fun saveModeratorProfile(profile: UserProfile) {
        val list = moderators.first().toMutableList()
        list.removeAll { it.uid == profile.uid }
        list.add(profile)
        context.moderatorStore.edit { prefs ->
            prefs[ModKeys.MODERATOR_LIST_JSON] = json.encodeToString(list)
        }
    }
}

