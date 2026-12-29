package `in`.campusone.app.data.repository

import android.app.NotificationManager
import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.campusone.app.data.local.CampusOneDatabase
import `in`.campusone.app.data.local.entity.NoticeReadStateEntity
import `in`.campusone.app.data.preferences.UserPreferencesRepository
import `in`.campusone.app.data.remote.AuthManager
import `in`.campusone.app.data.remote.SupabaseSyncRepository
import `in`.campusone.app.service.noticeAlertKey
import `in`.campusone.app.service.stableNotificationId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun queueReceipts(previous: Set<String>, ids: Set<String>, read: Boolean): Set<String> =
    previous.filterTo(mutableSetOf()) { it.drop(1) !in ids }.apply {
        ids.forEach { add((if (read) "+" else "-") + it) }
    }

internal fun reconcileReceipts(remote: Set<String>, pending: Set<String>): Set<String> =
    remote.toMutableSet().apply {
        for (entry in pending) when (entry.firstOrNull()) {
            '+' -> add(entry.drop(1))
            '-' -> remove(entry.drop(1))
        }
    }

/** Serialize snapshots with uploads without putting a local tap behind a network call. */
@Singleton
class NoticeReceipts @Inject constructor(
    private val db: CampusOneDatabase,
    private val prefs: UserPreferencesRepository,
    private val auth: AuthManager,
    private val cloud: SupabaseSyncRepository,
    @ApplicationContext private val context: Context
) {
    private val local = Mutex()
    private val network = Mutex()
    private val board get() = db.noticeReadStateDao()
    private val inbox get() = db.communityDao()

    private suspend fun active(uid: String) =
        uid.isNotBlank() && auth.currentUserId() == uid && prefs.userProfile.first().uid == uid

    suspend fun mark(uid: String, noticeIds: Collection<String>, read: Boolean = true) {
        val ids = noticeIds.filter(String::isNotBlank).toSet()
        if (ids.isEmpty()) return
        local.withLock {
            if (!active(uid)) return
            prefs.savePendingReceipts(uid, queueReceipts(prefs.pendingReceipts(uid), ids, read))
            applyDelta(uid, if (read) ids else emptySet(), if (read) emptySet() else ids)
        }
        network.withLock { flush(uid) }
    }

    private suspend fun applyDelta(uid: String, add: Set<String>, remove: Set<String>) {
        if (add.isEmpty() && remove.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            add.chunked(400).forEach { ids ->
                board.upsertReadStates(ids.map { NoticeReadStateEntity(it, uid, now) })
            }
            if (add.isNotEmpty()) inbox.inheritNoticeReads(uid)
            remove.chunked(400).forEach { board.deleteReadStates(uid, it) }
        }
        if (add.isNotEmpty()) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val manager = context.getSystemService(NotificationManager::class.java)
            runCatching {
                val keys = add.mapTo(hashSetOf()) { noticeAlertKey(uid, it) }
                for (alert in manager.activeNotifications) {
                    val tag = alert.tag ?: continue
                    if (tag in keys && alert.id == stableNotificationId(tag)) manager.cancel(tag, alert.id)
                }
            }
        }
    }

    private suspend fun trySend(request: suspend () -> Boolean): Boolean = try {
        request()
    } catch (_: java.io.IOException) {
        false // Leave unacknowledged IDs for the next connected sync.
    }

    private suspend fun flush(uid: String) {
        if (!active(uid)) return
        val pending = prefs.pendingReceipts(uid)
        if (pending.isEmpty()) return
        val sent = mutableSetOf<String>()
        pending.filter { it.startsWith("+") }.chunked(100).forEach { batch ->
            if (trySend { cloud.uploadReadNoticeIds(uid, batch.map { it.drop(1) }) }) sent.addAll(batch)
        }
        for (entry in pending) {
            if (entry.startsWith("-") && trySend { cloud.deleteReadNoticeId(uid, entry.drop(1)) }) sent.add(entry)
        }
        if (sent.isNotEmpty()) local.withLock {
            // An opposite tap while the request was running must survive its acknowledgement.
            prefs.savePendingReceipts(uid, prefs.pendingReceipts(uid) - sent)
        }
    }

    suspend fun sync(uid: String): Boolean = network.withLock {
        if (!active(uid)) return@withLock false
        val snapshot = try {
            cloud.downloadReadNoticeIds(uid).getOrNull()
        } catch (_: java.io.IOException) {
            null
        }
        local.withLock {
            if (!active(uid)) return false
            val current = board.getReadNoticeIds(uid).toSet()
            var pending = prefs.pendingReceipts(uid)
            if (snapshot != null && !prefs.receiptsImported.first()) {
                // The previous build kept unsent reads only in Room. Import once.
                val legacy = current - snapshot - pending.map { it.drop(1) }.toSet()
                if (legacy.isNotEmpty()) {
                    pending = queueReceipts(pending, legacy, true)
                    prefs.savePendingReceipts(uid, pending)
                }
                prefs.markReceiptsImported()
            }
            val merged = reconcileReceipts(snapshot ?: current, pending)
            applyDelta(uid, merged - current, current - merged)
        }
        flush(uid)
        snapshot != null
    }

    suspend fun seen(uid: String, id: String): Boolean {
        if (!active(uid)) return true
        return board.hasRead(uid, id) || inbox.hasSeenAlert(uid, id) ||
            ("+" + id) in prefs.pendingReceipts(uid)
    }
}
