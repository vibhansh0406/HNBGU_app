package `in`.campusone.app.data.remote

import android.content.Context
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.tasks.Task
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.Result

@Singleton
class AuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val supabaseClient: SupabaseClient,
    val config: SupabaseConfig
) {

    // Registration, FCM and background sync can all request a fresh session.
    // Serialise token rotation and account transitions to avoid racing refresh
    // tokens or re-establishing an account while logout is clearing it.
    private val sessionMutex = Mutex()

    private val googleSignInClient: GoogleSignInClient by lazy {
        val builder = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestProfile()
        if (config.googleWebClientId.isNotBlank()) {
            builder.requestIdToken(config.googleWebClientId)
        }
        GoogleSignIn.getClient(context, builder.build())
    }

    /** True when a Google web client ID is available for ID-token sign-in. */
    val isGoogleSignInConfigured: Boolean
        get() = config.googleWebClientId.isNotBlank()

    /** Observable Supabase session (survives process restarts). */
    val session: StateFlow<SupabaseSession?> = supabaseClient.sessionFlow

    /** Initialize Google Sign-In client (call once). */
    fun initGoogleSignIn() {
        googleSignInClient // force initialization
    }

    /** Get the sign-in intent for launching from Activity. */
    fun getSignInIntent(): android.content.Intent = googleSignInClient.signInIntent

    /** Handle the result from onActivityResult. Returns the Google ID token. */
    fun handleSignInResult(data: android.content.Intent?): Task<GoogleSignInAccount> {
        val task = GoogleSignIn.getSignedInAccountFromIntent(data)
        return task
    }

    /** Exchange Google ID token with Supabase. Returns the Supabase session. */
    suspend fun signInWithGoogle(idToken: String): Result<SupabaseSession> = sessionMutex.withLock {
        try {
            val session = supabaseClient.auth.signInWithIdToken("google", idToken)
            if (session != null && !session.user?.id.isNullOrBlank() &&
                !session.user?.email.isNullOrBlank() && !session.accessToken.isNullOrBlank()) {
                Result.success(session)
            } else {
                // A malformed exchange must never leave a half-authenticated
                // session in the local session store.
                if (session != null) supabaseClient.auth.signOut()
                Result.failure(IllegalStateException("Supabase sign-in returned incomplete identity"))
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Sign out from Supabase. */
    suspend fun signOut(): Result<Unit> = sessionMutex.withLock {
        try {
            // Clear Google's cached selection before exposing signed-out UI.
            // This does not revoke Google consent and permits account switching.
            kotlinx.coroutines.withTimeoutOrNull(3_000L) {
                try {
                    googleSignInClient.signOut().await()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Google cache clearing is best-effort; Supabase logout is required.
                }
            }
            supabaseClient.auth.signOut()
            Result.success(Unit)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Get current Supabase session. */
    fun currentSession(): SupabaseSession? = supabaseClient.auth.currentSession

    /** Get current Supabase user ID. */
    fun currentUserId(): String? = supabaseClient.auth.currentUser?.id

    /** Get the signed-in account email (Supabase session, then Google). */
    fun currentUserEmail(): String? =
        supabaseClient.auth.currentUser?.email
            ?: GoogleSignIn.getLastSignedInAccount(context)?.email

    /** Google avatar URL from Supabase Auth metadata (avatar_url / picture). */
    fun currentUserAvatarUrl(): String? =
        supabaseClient.auth.currentUser?.avatarUrl?.takeIf { it.isNotBlank() }

    /** Listen to auth state changes. */
    fun onAuthStateChanged(callback: (SupabaseSession?) -> Unit) {
        supabaseClient.auth.authStateChanges(callback)
    }

    /** Create a Supabase user profile record after sign-in. */
    suspend fun ensureUserProfile(
        uid: String,
        email: String?,
        name: String?,
        role: String = "STUDENT"
    ): Result<Unit> {
        return try {
            if (currentUserId() != uid) return Result.failure(IllegalStateException("Account changed"))
            // The row is created through a SECURITY DEFINER function so the
            // server decides the role; the client value is only a hint.
            val response = supabaseClient.rpc(
                "campusone_bootstrap_profile",
                mapOf("p_name" to (name ?: ""), "p_email" to (email ?: ""))
            )
            val ok = (response.data as? Map<String, Any>)?.get("ok") == true
            if (ok) Result.success(Unit)
            else Result.failure(Exception(response.error ?: "Failed to save profile"))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Refreshes the access token when it is close to expiry. A revoked or
     * expired session cannot be refreshed, so the caller learns about it and can
     * drop privileged access immediately.
     */
    suspend fun ensureFreshToken(): Boolean = sessionMutex.withLock {
        val session = supabaseClient.auth.currentSession ?: return@withLock false
        val expiresAt = session.expiresAt
        val refreshToken = session.refreshToken
        if (expiresAt > 0L && System.currentTimeMillis() < expiresAt - 60_000L) return@withLock true
        if (refreshToken.isNullOrBlank()) return@withLock false
        supabaseClient.auth.refreshSession(refreshToken)
    }

    /**
     * Force a refresh after an Edge Function rejects an otherwise active session.
     * Used only for a single retry of an authenticated notification request.
     */
    suspend fun refreshAccessToken(): String? = sessionMutex.withLock {
        val refreshToken = supabaseClient.auth.currentSession?.refreshToken
            ?.takeIf { it.isNotBlank() } ?: return@withLock null
        val refreshed = runCatching {
            supabaseClient.auth.refreshSession(refreshToken)
        }.getOrDefault(false)
        if (refreshed) {
            supabaseClient.auth.currentSession?.accessToken?.takeIf { it.isNotBlank() }
        } else null
    }
}
