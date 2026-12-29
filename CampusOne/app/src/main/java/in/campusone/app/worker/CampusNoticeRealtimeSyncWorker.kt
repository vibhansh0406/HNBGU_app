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
 * - Coalesces bursts via per-account unique work name + ExistingWorkPolicy.KEEP.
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
            val noticeIdHint = inputData.getString(KEY_NOTICE_ID)
            val result = repository.syncNoticesIncrementalFromPush(
                sectionKey = profile.sectionKey,
                noticeIdHint = noticeIdHint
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
        private const val KEY_NOTICE_ID = "notice_id_hint"
        private const val MAX_BACKGROUND_JITTER_MS = 15_000L

        /**
         * Enqueues a coalesced, notice-only incremental sync.
         * @param immediate true when app is in foreground or user tapped the notification.
         */
        fun enqueue(
            context: Context,
            accountKey: String = "active",
            noticeIdHint: String? = null,
            immediate: Boolean = false
        ) {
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
                        .putString(KEY_NOTICE_ID, noticeIdHint)
                        .build()
                )
            if (jitterMs > 0L) {
                builder.setInitialDelay(jitterMs, TimeUnit.MILLISECONDS)
            }

            WorkManager.getInstance(context).enqueueUniqueWork(
                "$WORK_PREFIX$accountKey",
                if (immediate) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                builder.build()
            )
        }
    }
}
