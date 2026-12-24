package `in`.campusone.app.data.repository

import `in`.campusone.app.data.local.dao.ClassStatusDao
import `in`.campusone.app.data.local.entity.ClassStatusEntity
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.repository.ClassStatusRemote
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A repeat of the same state inside this window does not notify again. */
private const val NOTIFY_DEDUPE_MILLIS = 5 * 60 * 1000L

@Singleton
class ClassStatusRepository @Inject constructor(
    private val dao: ClassStatusDao,
    private val remote: ClassStatusRemote
) {

    fun observe(sectionKey: String, date: LocalDate): Flow<List<ClassStatus>> =
        dao.observe(sectionKey, date.toString()).map { entities ->
            entities.mapNotNull { it.toModel() }
        }

    /**
     * Mirrors `class_status_current` for [sectionKey] on [date] into Room.
     *
     * Offline-first: a fetch failure returns `Result.failure` without touching
     * the cached rows. Locally queued rows (`pendingSync = true`) are never
     * overwritten or deleted by a refresh: the pending-key filter, synced-row
     * delete and REPLACE upsert run in one Room transaction on
     * [ClassStatusDao.applyRefresh], so a concurrent publish cannot land
     * between the filter and the upsert.
     */
    suspend fun refresh(sectionKey: String, date: LocalDate): Result<Unit> {
        val dateIso = date.toString()
        val remoteRows = try {
            remote.fetchCurrent(sectionKey, dateIso)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return Result.failure(error)
        }
        return try {
            dao.applyRefresh(
                sectionKey = sectionKey,
                dateIso = dateIso,
                remoteRows = remoteRows.map { it.toEntity() }
            )
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /**
     * Publishes a CR status change for one class instance.
     *
     * Online: posts to `class_status_events` and stores the server row with
     * `pendingSync = false`. Offline or on any remote failure: queues the change
     * locally with `pendingSync = true` and returns `Result.failure`.
     * Cancellation is re-thrown, never queued as a failed publish.
     */
    suspend fun publish(
        sectionKey: String,
        slotId: String,
        date: LocalDate,
        kind: ClassStatusKind,
        newRoom: String? = null,
        newStartTime: String? = null,
        note: String? = null
    ): Result<Unit> {
        val dateIso = date.toString()
        // Snapshot the current pending row, if any, before the POST. Only that
        // exact pending edit may be superseded by this publish; a different
        // pending row that appears while the POST is in flight must survive.
        val before = try {
            dao.findForSlotDate(slotId, dateIso)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return Result.failure(error)
        }
        val expectedPendingCreatedAt =
            if (before?.pendingSync == true) before.createdAtMillis else null
        val stored = try {
            remote.publishClassStatus(
                sectionKey = sectionKey,
                slotId = slotId,
                dateIso = dateIso,
                kind = kind,
                newRoom = newRoom,
                newStartTime = newStartTime,
                note = note
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val pending = ClassStatusEntity(
                id = UUID.randomUUID().toString(),
                sectionKey = sectionKey,
                slotId = slotId,
                dateIso = dateIso,
                status = kind.name,
                newRoom = newRoom,
                newStartTime = newStartTime,
                note = note,
                createdBy = "",
                createdAtMillis = System.currentTimeMillis(),
                pendingSync = true
            )
            try {
                dao.upsertAll(listOf(pending))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the original remote failure; the DB error is secondary.
            }
            return Result.failure(error)
        }
        return try {
            dao.upsertSyncedUnlessNewerPending(
                item = stored.toEntity(),
                expectedPendingCreatedAt = expectedPendingCreatedAt
            )
            notifyIfNeeded(before, sectionKey, slotId, dateIso, kind, newRoom, newStartTime, note)
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    /**
     * Replays every locally queued row once, oldest first. Rows that post
     * successfully are replaced with the server row and cleared; failed rows
     * stay pending for the next attempt. Returns how many posts succeeded.
     */
    suspend fun flushPending(): Int {
        var succeeded = 0
        for (row in dao.pending()) {
            val kind = ClassStatusKind.entries
                .firstOrNull { it.name == row.status.uppercase() }
                ?: continue
            val stored = try {
                remote.publishClassStatus(
                    sectionKey = row.sectionKey,
                    slotId = row.slotId,
                    dateIso = row.dateIso,
                    kind = kind,
                    newRoom = row.newRoom,
                    newStartTime = row.newStartTime,
                    note = row.note
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                continue
            }
            try {
                // Only replace the exact pending row that was posted; a newer
                // pending edit for the same key must survive untouched.
                dao.upsertSyncedUnlessNewerPending(
                    item = stored.toEntity(),
                    expectedPendingCreatedAt = row.createdAtMillis
                )
                notifyIfNeeded(row, row.sectionKey, row.slotId, row.dateIso, kind, row.newRoom, row.newStartTime, row.note)
                succeeded++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Stay pending; the next flush retries this row.
            }
        }
        return succeeded
    }

    /**
     * Section-scoped push for one change, deduped against the state that existed
     * before it so a double tap or an immediate re-flush cannot notify twice.
     *
     * The payload is English on purpose: one push fans out to every device in the
     * section, and recipients can have different app languages, so the text has to
     * be localised server-side per device. That is a follow-up, not a client fix.
     */
    private suspend fun notifyIfNeeded(
        previous: ClassStatusEntity?,
        sectionKey: String,
        slotId: String,
        dateIso: String,
        kind: ClassStatusKind,
        newRoom: String?,
        newStartTime: String?,
        note: String?
    ) {
        val now = System.currentTimeMillis()
        val sameStateRecently = previous != null &&
            !previous.pendingSync &&
            previous.status.equals(kind.name, ignoreCase = true) &&
            now - previous.createdAtMillis in 0 until NOTIFY_DEDUPE_MILLIS
        if (sameStateRecently) return
        val title = when (kind) {
            ClassStatusKind.CANCELLED -> "Class cancelled"
            ClassStatusKind.ROOM_CHANGED ->
                newRoom?.takeIf { it.isNotBlank() }?.let { "Room changed to $it" } ?: "Room changed"
            ClassStatusKind.DELAYED ->
                newStartTime?.takeIf { it.isNotBlank() }?.let { "Class delayed to $it" } ?: "Class delayed"
        }
        try {
            remote.notifyChange(sectionKey, title, note.orEmpty(), slotId, dateIso)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Push is best effort: the event is already stored and will sync.
        }
    }

    private fun ClassStatusEntity.toModel(): ClassStatus? {
        val kind = ClassStatusKind.entries
            .firstOrNull { it.name == status.uppercase() }
            ?: return null
        return ClassStatus(
            id = id,
            sectionKey = sectionKey,
            slotId = slotId,
            dateIso = dateIso,
            kind = kind,
            newRoom = newRoom,
            newStartTime = newStartTime,
            note = note,
            createdBy = createdBy,
            createdByName = createdByName,
            createdAtMillis = createdAtMillis,
            pendingSync = pendingSync
        )
    }

    private fun ClassStatus.toEntity(): ClassStatusEntity = ClassStatusEntity(
        id = id,
        sectionKey = sectionKey,
        slotId = slotId,
        dateIso = dateIso,
        status = kind.name,
        newRoom = newRoom,
        newStartTime = newStartTime,
        note = note,
        createdBy = createdBy,
        createdByName = createdByName,
        createdAtMillis = createdAtMillis,
        pendingSync = false
    )
}
