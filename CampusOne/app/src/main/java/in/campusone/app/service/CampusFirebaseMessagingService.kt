package `in`.campusone.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import `in`.campusone.app.R
import `in`.campusone.app.data.local.dao.NoticeReadStateDao
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.data.remote.SupabaseSyncRepository
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.worker.CampusNoticeRealtimeSyncWorker
import javax.inject.Inject

/** Notification channel IDs for CampusOne notification categories. */
object NotificationChannels {
    const val ANNOUNCEMENTS = "campusone_announcements_v2"
    const val NOTICES = "campusone_notices_v2"
    const val EXAMS = "campusone_exams_v2"
    const val ASSIGNMENTS = "campusone_assignments_v2"
    const val STUDY_MATERIAL = "campusone_study_material_v2"
    const val ADMIN_ALERTS = "campusone_admin_alerts_v2"

    const val ANNOUNCEMENTS_NAME = "College Announcements"
    const val NOTICES_NAME = "Section Notices"
    const val EXAMS_NAME = "Exam Updates"
    const val ASSIGNMENTS_NAME = "Assignments"
    const val STUDY_MATERIAL_NAME = "Study Material"
    const val ADMIN_ALERTS_NAME = "Administrative Alerts"
}

/** Notification categories mapped to channel IDs. */
object NotificationCategory {
    const val ANNOUNCEMENT = "announcement"
    const val NOTICE = "notice"
    const val EXAM = "exam"
    const val ASSIGNMENT = "assignment"
    const val STUDY_MATERIAL = "study_material"
    const val ADMIN_ALERT = "admin_alert"
}

/** Stable ID used with the digest key so FCM retries replace, rather than stack, notifications. */
internal fun stableNotificationId(dedupeKey: String): Int =
    dedupeKey.hashCode() and Int.MAX_VALUE

/**
 * Firebase Messaging Service for CampusOne.
 *
 * Handles FCM token generation, refresh, and incoming message processing.
 * FCM tokens are registered with Supabase via the device_tokens table.
 * Notification payloads are displayed as local notifications with deep-link support.
 */
@AndroidEntryPoint
class CampusFirebaseMessagingService : FirebaseMessagingService() {

    @Inject
    lateinit var authManager: AuthManager

    @Inject
    lateinit var supabaseSync: SupabaseSyncRepository

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var noticeReadStateDao: NoticeReadStateDao

    private val notificationManagerCompat by lazy {
        NotificationManagerCompat.from(this)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    /** Creates all notification channels required by CampusOne. */
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val manager = ContextCompat.getSystemService(this, NotificationManager::class.java) as NotificationManager
        val channels = listOf(
            NotificationChannel(
                NotificationChannels.ANNOUNCEMENTS,
                NotificationChannels.ANNOUNCEMENTS_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "University-wide announcements from the admin"
            enableVibration(true)
            enableLights(true)
            },
            NotificationChannel(
                NotificationChannels.NOTICES,
                NotificationChannels.NOTICES_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Section-level notices from CRs and faculty"
            enableVibration(true)
            enableLights(true)
            },
            NotificationChannel(
                NotificationChannels.EXAMS,
                NotificationChannels.EXAMS_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Exam schedule and update notifications"
            enableVibration(true)
            enableLights(true)
            },
            NotificationChannel(
                NotificationChannels.ASSIGNMENTS,
                NotificationChannels.ASSIGNMENTS_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Assignment and deadline reminders"
            enableVibration(true)
            enableLights(true)
            },
            NotificationChannel(
                NotificationChannels.STUDY_MATERIAL,
                NotificationChannels.STUDY_MATERIAL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "New study material and resource uploads"
            enableVibration(true)
            enableLights(true)
            },
            NotificationChannel(
                NotificationChannels.ADMIN_ALERTS,
                NotificationChannels.ADMIN_ALERTS_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Critical administrative alerts"
                enableVibration(true)
                enableLights(true)
            }
        )
        manager.createNotificationChannels(channels)
    }

    /** Called when FCM registration token is generated or refreshed. */
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        CoroutineScope(Dispatchers.IO).launch {
            registerFcmToken(token)
        }
    }

    /** Registers the FCM token with Supabase device_tokens table. */
    private suspend fun registerFcmToken(token: String) {
        val uid = authManager.currentUserId() ?: return
        val email = authManager.currentUserEmail() ?: ""
        val deviceName = android.os.Build.MODEL

        val result = supabaseSync.registerDeviceToken(
            uid = uid,
            fcmToken = token,
            devicePlatform = "android",
            deviceName = deviceName,
            email = email
        )

        if (!result) {
            // Token registration failed; will be retried on next token refresh
            // or when the app next signs in.
        }
    }

    /** Handles incoming FCM messages. */
    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val data = remoteMessage.data
        // The ingestion backend publishes validated calendar rows before it
        // dispatches the notice digest. Refresh Room immediately on that push,
        // independently of whether this user muted the notification category.
        if (data["target_type"].equals("NOTICE", ignoreCase = true)) {
            CampusNoticeRealtimeSyncWorker.enqueue(
                context = applicationContext,
                accountKey = authManager.currentUserId()?.takeIf { it.isNotBlank() } ?: "active",
                noticeIdHint = data["target_id"]?.takeIf { it.isNotBlank() },
                immediate = false
            )
        }
        // Server sends data-only messages. Complete rendering before this FCM
        // callback returns; a detached coroutine can be killed with the service
        // process and silently drop the heads-up notification.
        if (data.isEmpty()) {
            android.util.Log.w("CampusOneFCM", "Received FCM message without data payload")
            return
        }

        runBlocking {
            withContext(Dispatchers.IO) {
                runCatching {
                    val title = data["title"] ?: "CampusOne"
                    val body = data["body"] ?: "New notification"
                    val category = data["category"] ?: NotificationCategory.NOTICE
                    val targetType = data["target_type"]?.takeIf { it.isNotBlank() } ?: category
                    val targetId = data["target_id"] ?: ""
                    val dedupeKey = data["dedupe_key"]?.takeIf { it.isNotBlank() }
                        ?: if (targetId.isNotBlank()) "$targetType:$targetId" else "$category:$title:$body"
                    showNotificationIfEnabled(
                        title = title,
                        body = body,
                        category = category,
                        targetType = targetType,
                        targetId = targetId,
                        dedupeKey = dedupeKey
                    )
                }.onFailure { error ->
                    android.util.Log.e("CampusOneFCM", "Failed to display incoming push notification", error)
                }
            }
        }
    }

    private suspend fun showNotificationIfEnabled(
        title: String,
        body: String,
        category: String,
        targetType: String,
        targetId: String,
        dedupeKey: String
    ) {
        if (!notificationManagerCompat.areNotificationsEnabled()) {
            android.util.Log.w("CampusOneFCM", "Notifications are disabled at Android app level")
            return
        }
        if (!userPreferencesRepository.isNotificationCategoryEnabled(category)) {
            android.util.Log.i("CampusOneFCM", "Notification suppressed by in-app category preference: $category")
            return
        }
        // Cross-device consistency: never alert a student for a notice already marked read on another device.
        if (targetType.equals("NOTICE", ignoreCase = true) && targetId.isNotBlank()) {
            val uid = authManager.currentUserId().orEmpty()
            if (uid.isNotBlank() && targetId in noticeReadStateDao.getReadNoticeIds(uid)) {
                android.util.Log.i("CampusOneFCM", "Notification suppressed: notice $targetId already read")
                return
            }
        }
        showNotification(title, body, category, targetType, targetId, dedupeKey)
    }

    /** Displays a local notification with deep-link support. */
    private fun showNotification(
        title: String,
        body: String,
        category: String,
        targetType: String,
        targetId: String,
        dedupeKey: String
    ) {
        val channelId = when (category) {
            NotificationCategory.ANNOUNCEMENT -> NotificationChannels.ANNOUNCEMENTS
            NotificationCategory.NOTICE -> NotificationChannels.NOTICES
            NotificationCategory.EXAM -> NotificationChannels.EXAMS
            NotificationCategory.ASSIGNMENT -> NotificationChannels.ASSIGNMENTS
            NotificationCategory.STUDY_MATERIAL -> NotificationChannels.STUDY_MATERIAL
            NotificationCategory.ADMIN_ALERT -> NotificationChannels.ADMIN_ALERTS
            else -> NotificationChannels.NOTICES
        }

        val categoryLabel = getString(when (category) {
            NotificationCategory.ANNOUNCEMENT -> R.string.nav_notices
            NotificationCategory.NOTICE -> R.string.nav_notices
            NotificationCategory.EXAM -> R.string.inbox_exams
            NotificationCategory.ASSIGNMENT -> R.string.inbox_deadlines
            NotificationCategory.STUDY_MATERIAL -> R.string.inbox_study
            NotificationCategory.ADMIN_ALERT -> R.string.push_admin
            else -> R.string.inbox_update
        })
        val pendingIntent = campusNotificationIntent(this, dedupeKey, targetType, targetId)
        val notification = NotificationCompat.Builder(this, channelId)
            .campusPresentation(this, channelId, title, body, categoryLabel, pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(when (category) {
                NotificationCategory.ANNOUNCEMENT -> NotificationCompat.CATEGORY_EVENT
                NotificationCategory.NOTICE -> NotificationCompat.CATEGORY_MESSAGE
                NotificationCategory.EXAM -> NotificationCompat.CATEGORY_EVENT
                NotificationCategory.ASSIGNMENT -> NotificationCompat.CATEGORY_REMINDER
                NotificationCategory.STUDY_MATERIAL -> NotificationCompat.CATEGORY_RECOMMENDATION
                NotificationCategory.ADMIN_ALERT -> NotificationCompat.CATEGORY_ALARM
                else -> NotificationCompat.CATEGORY_MESSAGE
            })
            .build()

        notificationManagerCompat.notify(
            dedupeKey,
            stableNotificationId(dedupeKey),
            notification
        )
    }
}
