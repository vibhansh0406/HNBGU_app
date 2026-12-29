package `in`.campusone.app.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import `in`.campusone.app.R
import `in`.campusone.app.service.campusNotificationIntent
import `in`.campusone.app.service.campusPresentation
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import `in`.campusone.app.data.remote.isRetryableSyncError
import `in`.campusone.app.data.local.dao.CampusLifeDao
import `in`.campusone.app.data.local.dao.StudyDao
import `in`.campusone.app.data.local.dao.TimetableDao
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.repository.CoreCampusRepository
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.usecase.CampusLifeEngine
import `in`.campusone.app.domain.usecase.ReminderSchedulerLogic
import `in`.campusone.app.domain.usecase.TimetableEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlin.random.Random

@HiltWorker
class CampusSyncAndReminderWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val timetableDao: TimetableDao,
    private val studyDao: StudyDao,
    private val campusLifeDao: CampusLifeDao,
    private val prefs: UserPreferencesRepository
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val profile = prefs.userProfile.first()
        val notificationsEnabled = prefs.notificationsEnabled.first()
        val classRemindersEnabled = notificationsEnabled && prefs.classRemindersEnabled.first()
        val assignmentRemindersEnabled = notificationsEnabled && prefs.assignmentRemindersEnabled.first()
        val examRemindersEnabled = notificationsEnabled && prefs.examRemindersEnabled.first()
        val eventRemindersEnabled = notificationsEnabled && prefs.eventRemindersEnabled.first()
        val nowMillis = System.currentTimeMillis()

        // 1. Check upcoming class reminders offline using local Room timetable
        val entities = timetableDao.getTimetableSnapshot(profile.sectionKey)
        val slots = entities.map {
            TimetableSlot(
                id = it.id,
                subjectId = it.subjectId,
                subjectName = it.subjectName,
                subjectCode = it.subjectCode,
                teacherName = it.teacherName,
                roomNumber = it.roomNumber,
                dayOfWeek = it.dayOfWeek,
                startTime = it.startTime,
                endTime = it.endTime,
                isElective = it.isElective
            )
        }
        val nextClass = TimetableEngine.findNextOrOngoingClass(slots, LocalDateTime.now())
        if (classRemindersEnabled && nextClass != null && !nextClass.isOngoing && nextClass.isToday) {
            if (nextClass.minutesUntilStart in 1..profile.reminderLeadMinutes.coerceAtLeast(15).toLong()) {
                sendNotification(
                    channelId = "campusone_class_reminders",
                    channelName = "Class Reminders",
                    notificationId = nextClass.slot.id.hashCode(),
                    targetType = "CLASS", targetId = nextClass.slot.id,
                    title = appContext.getString(R.string.push_class_soon, nextClass.minutesUntilStart),
                    body = "${nextClass.slot.subjectName} • ${nextClass.slot.roomNumber}"
                )
            }
        }

        // 2. Check Assignment Deadlines (1 day before = 1440m, 2 hours before = 120m)
        val pendingAssignments = studyDao.getPendingAssignmentsSnapshot(profile.sectionKey)
        for (task in pendingAssignments) {
            if (!assignmentRemindersEnabled || !task.reminderEnabled) continue
            val offsets = buildList {
                if (task.remind1DayBefore) add(1440)
                if (task.remind2HoursBefore) add(120)
            }
            val specs = ReminderSchedulerLogic.computeReminderSpecs(
                targetId = task.id,
                title = task.title,
                dueEpochMillis = task.dueDateEpochMillis,
                nowEpochMillis = nowMillis,
                isCompleted = task.isCompleted,
                reminderEnabled = task.reminderEnabled,
                leadOffsetsMinutes = offsets
            )
            for (spec in specs) {
                if (spec.initialDelayMillis in 1..(15 * 60_000L)) {
                    val label = appContext.getString(if (spec.leadOffsetMinutes >= 1440)
                        R.string.push_due_tomorrow else R.string.push_due_two_hours)
                    sendNotification(
                        channelId = "campusone_assignment_reminders",
                        channelName = "Assignment & Exam Deadlines",
                        notificationId = spec.uniqueWorkName.hashCode(),
                        targetType = "ASSIGNMENT", targetId = task.id,
                        title = appContext.getString(R.string.push_assignment_title, label, task.subjectTag),
                        body = task.title
                    )
                }
            }
        }

        // 3. Check Exam Reminders (24 hours & 3 hours before exam)
        val upcomingExams = studyDao.getExamsSnapshot(profile.sectionKey)
        for (exam in upcomingExams) {
            if (!examRemindersEnabled || !exam.reminderEnabled) continue
            val specs = ReminderSchedulerLogic.computeReminderSpecs(
                targetId = exam.id,
                title = exam.subjectName,
                dueEpochMillis = exam.examDateEpochMillis,
                nowEpochMillis = nowMillis,
                isCompleted = false,
                reminderEnabled = exam.reminderEnabled,
                leadOffsetsMinutes = ReminderSchedulerLogic.DEFAULT_EXAM_OFFSETS_MINS
            )
            for (spec in specs) {
                if (spec.initialDelayMillis in 1..(15 * 60_000L)) {
                    sendNotification(
                        channelId = "campusone_assignment_reminders",
                        channelName = "Assignment & Exam Deadlines",
                        notificationId = spec.uniqueWorkName.hashCode(),
                        targetType = "EXAM", targetId = exam.id,
                        title = appContext.getString(R.string.push_exam_title, exam.subjectCode),
                        body = "${exam.subjectName} • ${exam.examDateFormatted} (${exam.roomOrCenter})"
                    )
                }
            }
        }

        // 4. Phase 3: Check Campus Event Reminders (for GOING / INTERESTED events) & 30-Day Lost & Found Auto-Archive
        val rsvpedEvents = campusLifeDao.getRsvpedEventsSnapshot()
        for (event in rsvpedEvents) {
            if (!eventRemindersEnabled) continue
            val specs = ReminderSchedulerLogic.computeReminderSpecs(
                targetId = event.id,
                title = event.title,
                dueEpochMillis = event.eventEpochMillis,
                nowEpochMillis = nowMillis,
                isCompleted = false,
                reminderEnabled = true,
                leadOffsetsMinutes = listOf(event.reminderLeadMinutes)
            )
            for (spec in specs) {
                if (spec.initialDelayMillis in 1..(15 * 60_000L)) {
                    sendNotification(
                        channelId = "campusone_event_reminders",
                        channelName = "Campus Event Reminders",
                        notificationId = spec.uniqueWorkName.hashCode(),
                        targetType = "EVENT", targetId = event.id,
                        title = appContext.getString(R.string.push_event_title, event.clubName),
                        body = "${event.title} • ${event.venue}"
                    )
                }
            }
        }

        // Run 30-day Lost & Found auto-archive cleanup
        val archiveCutoff = nowMillis - CampusLifeEngine.AUTO_ARCHIVE_WINDOW_MILLIS
        campusLifeDao.autoArchiveOldLostFound(archiveCutoff)

        // Keep reminders and local cleanup available offline.
        // Throttle & jitter background network sync (>= 20m interval + 5..45s jitter)
        // so the 15-minute local reminder loop never causes a periodic sync storm.
        CampusConnectedSyncWorker.enqueueIfDue(appContext)
        return Result.success()
    }

    private fun sendNotification(
        channelId: String,
        channelName: String,
        notificationId: Int,
        targetType: String,
        targetId: String,
        title: String,
        body: String
    ) {
        if (!NotificationManagerCompat.from(appContext).areNotificationsEnabled()) return
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            channelId,
            channelName,
            NotificationManager.IMPORTANCE_HIGH
        )
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(appContext, channelId)
            .campusPresentation(appContext, channelId, title, body,
                appContext.getString(when (targetType) {
                    "CLASS" -> R.string.nav_timetable
                    "ASSIGNMENT" -> R.string.inbox_deadlines
                    "EXAM" -> R.string.inbox_exams
                    else -> R.string.inbox_events
                }),
                campusNotificationIntent(appContext, "reminder:$channelId:$notificationId", targetType, targetId))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        manager.notify(notificationId, notification)
    }

    companion object {
        private const val WORK_NAME = "campusone_periodic_sync_and_reminders"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CampusSyncAndReminderWorker>(
                15, TimeUnit.MINUTES
            ).setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

/** Connected sync is separate so local reminders still run without a network. */
@HiltWorker
class CampusConnectedSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: CoreCampusRepository,
    private val prefs: UserPreferencesRepository
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        if (prefs.userProfile.first().uid.isBlank()) return Result.success()
        return when (runConnectedSync(runAttemptCount) { repository.performFullSync() }) {
            SyncDecision.SUCCESS -> Result.success()
            SyncDecision.RETRY -> Result.retry()
            SyncDecision.FAILURE -> Result.failure()
        }
    }

    companion object {
        private const val WORK_NAME = "campusone_connected_periodic_sync"
        private const val PREFS_NAME = "campusone_connected_sync_throttle"
        private const val KEY_LAST_ENQUEUE = "last_enqueue_ms"
        private const val MIN_ENQUEUE_INTERVAL_MS = 20 * 60_000L
        private const val MIN_JITTER_MS = 5_000L
        private const val MAX_JITTER_MS = 45_000L

        fun enqueueIfDue(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val last = prefs.getLong(KEY_LAST_ENQUEUE, 0L)
            if (last > 0L && (now - last) in 0L until MIN_ENQUEUE_INTERVAL_MS) return
            prefs.edit().putLong(KEY_LAST_ENQUEUE, now).apply()
            enqueue(context, jitterMs = Random.nextLong(MIN_JITTER_MS, MAX_JITTER_MS + 1L))
        }

        fun enqueue(context: Context, jitterMs: Long = 0L) {
            val builder = OneTimeWorkRequestBuilder<CampusConnectedSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            if (jitterMs > 0L) {
                builder.setInitialDelay(jitterMs, TimeUnit.MILLISECONDS)
            }
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, builder.build())
        }
    }
}

internal enum class SyncDecision { SUCCESS, RETRY, FAILURE }

internal suspend fun runConnectedSync(attempt: Int, sync: suspend () -> Unit): SyncDecision = try {
    sync()
    SyncDecision.SUCCESS
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    if (isRetryableSyncError(error) && attempt < 3) SyncDecision.RETRY else SyncDecision.FAILURE
}
