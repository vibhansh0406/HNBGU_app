package `in`.campusone.app.data.repository

import `in`.campusone.app.data.local.dao.ClassStatusDao
import `in`.campusone.app.data.local.entity.ClassStatusEntity
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.repository.ClassStatusRemote
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
     * overwritten or deleted by a refresh: `upsertAll` uses REPLACE, so remote
     * rows sharing a pending `(slotId, dateIso)` key are skipped.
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
            val pendingKeys = dao.pending().map { it.slotId to it.dateIso }.toSet()
            dao.deleteSynced(sectionKey, dateIso)
            val fresh = remoteRows
                .filter { (it.slotId to it.dateIso) !in pendingKeys }
                .map { it.toEntity() }
            if (fresh.isNotEmpty()) dao.upsertAll(fresh)
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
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
        createdAtMillis = createdAtMillis,
        pendingSync = false
    )
}
