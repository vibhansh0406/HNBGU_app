package `in`.campusone.app.data.remote

import kotlinx.coroutines.flow.StateFlow

interface SupabaseClient {

    fun from(table: String): SupabaseQueryBuilder

    /** Call a Postgres function (Supabase RPC). */
    suspend fun rpc(function: String, params: Map<String, Any> = emptyMap()): SupabaseResponse

    val auth: SupabaseAuth

    /** Observable session so the UI reacts to sign-in/sign-out. */
    val sessionFlow: StateFlow<SupabaseSession?>
}

interface SupabaseQueryBuilder {
    fun select(columns: String): SupabaseQueryBuilder
    fun eq(column: String, value: Any): SupabaseQueryBuilder
    fun neq(column: String, value: Any): SupabaseQueryBuilder
    fun inArray(column: String, values: List<String>): SupabaseQueryBuilder
    fun lt(column: String, value: Any): SupabaseQueryBuilder
    fun gte(column: String, value: Any): SupabaseQueryBuilder
    fun or(filter: String): SupabaseQueryBuilder
    fun order(column: String, ascending: Boolean): SupabaseQueryBuilder
    fun limit(count: Int): SupabaseQueryBuilder
    fun readTimeout(timeoutMillis: Int): SupabaseQueryBuilder
    fun single(): SupabaseQueryBuilder
    suspend fun upsert(data: Map<String, Any>): SupabaseResponse
    suspend fun upsert(data: List<Map<String, Any>>): SupabaseResponse
    suspend fun upsert(data: List<Map<String, Any>>, onConflict: String): SupabaseResponse
    suspend fun insert(data: Map<String, Any>): SupabaseResponse
    suspend fun update(data: Map<String, Any>): SupabaseResponse
    suspend fun delete(): SupabaseResponse
    suspend fun execute(): SupabaseResponse
}

class SyncHttpException(val statusCode: Int) : Exception("Sync request failed (HTTP $statusCode)")

internal fun isRetryableSyncError(error: Exception): Boolean =
    error is java.io.IOException || (error is SyncHttpException &&
        (error.statusCode == 0 || error.statusCode in 500..599))

/** Attempt independent domains even if one fails. Permanent errors take precedence. */
internal suspend fun runIndependentSyncSteps(steps: List<suspend () -> Unit>) {
    val errors = mutableListOf<Exception>()
    for (step in steps) {
        try {
            step()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            errors.add(error)
        }
    }
    val error = errors.firstOrNull { !isRetryableSyncError(it) } ?: errors.firstOrNull()
    if (error != null) throw error
}

data class SupabaseResponse(
    val data: Any?,
    val error: String? = null,
    val statusCode: Int = 0
) {
    val isSuccess: Boolean
        get() = error == null && statusCode in 200..299
}

interface SupabaseAuth {
    suspend fun signInWithIdToken(provider: String, token: String): SupabaseSession?
    suspend fun signOut()
    /** Exchanges a refresh token for a new access token. False when revoked. */
    suspend fun refreshSession(refreshToken: String): Boolean
    val currentSession: SupabaseSession?
    val currentUser: SupabaseUser?
    fun authStateChanges(callback: (SupabaseSession?) -> Unit): Unit
}

data class SupabaseSession(
    val accessToken: String?,
    val refreshToken: String? = null,
    val expiresAt: Long = 0L,
    val user: SupabaseUser? = null
)

data class SupabaseUser(
    val id: String?,
    val email: String? = null,
    val avatarUrl: String? = null
)