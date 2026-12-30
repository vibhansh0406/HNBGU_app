package `in`.campusone.app.worker

import android.content.Context
import androidx.work.Data
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.repository.CoreCampusRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Notice-specific incremental sync triggered by FCM NOTICE data messages.
 *
 * Replaces the legacy full forceRefresh=true sync (which also pulled timetable,
 * academic calendar, and attendance logs across every device simultaneously):
 * - Syncs ONLY notices (reusing p_known SHA-256 manifest delta) + notice_reads.
 * - Serializes pushes in a durable per-account chain, without dropping a change
 *   that arrives while another worker is running.
 * - Spreads background syncs with bounded randomized jitter (0..15s) while
 *   keeping foreground/user-opened refreshes immediate (0s delay).
 */
@HiltWorker
class CampusNoticeRealtimeSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: CoreCampusRepository,
    private val prefs: UserPreferencesRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val profile = prefs.userProfile.first()
            if (profile.uid.isBlank() || profile.sectionKey.isBlank()) {
                return Result.success()
            }
            val expectedUserId = inputData.getString(KEY_ACCOUNT)
            // A worker queued for a previous account must not write the active account.
            if (expectedUserId.isNullOrBlank() || expectedUserId != profile.uid) return Result.success()
            val result = repository.syncNoticesIncrementalFromPush(
                sectionKey = profile.sectionKey,
                expectedUserId = expectedUserId
            )
            if (result.isSuccess) Result.success() else Result.retry()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_PREFIX = "campusone_notice_incremental_sync_"
        private const val KEY_ACCOUNT = "expected_account_id"
        private const val MAX_BACKGROUND_JITTER_MS = 15_000L

        /**
         * Enqueues a durable, notice-only incremental sync.
         * @param immediate true when app is in foreground or user tapped the notification.
         */
        fun enqueue(
            context: Context,
            accountKey: String,
            immediate: Boolean = false
        ) {
            if (accountKey.isBlank() || accountKey == "active") return
            val jitterMs = if (immediate) 0L else Random.nextLong(0L, MAX_BACKGROUND_JITTER_MS + 1L)
            val builder = OneTimeWorkRequestBuilder<CampusNoticeRealtimeSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15,
                    TimeUnit.SECONDS
                )
                .setInputData(
                    Data.Builder()
                        .putString(KEY_ACCOUNT, accountKey)
                        .build()
                )
            if (jitterMs > 0L) {
                builder.setInitialDelay(jitterMs, TimeUnit.MILLISECONDS)
            }

            WorkManager.getInstance(context).enqueueUniqueWork(
                "$WORK_PREFIX$accountKey",
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                builder.build()
            )
        }
    }
}
