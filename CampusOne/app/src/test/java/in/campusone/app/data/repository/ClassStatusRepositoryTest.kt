package `in`.campusone.app.data.repository

import `in`.campusone.app.data.local.dao.ClassStatusDao
import `in`.campusone.app.data.local.entity.ClassStatusEntity
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.repository.ClassStatusRemote
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassStatusRepositoryTest {

    private val sectionKey = "hnbgu_bsc_cs_sem3_secA"
    private val date = LocalDate.of(2026, 12, 24)
    private val dateIso = "2026-12-24"

    /** Hand-written DAO fake that mirrors Room's REPLACE and delete behaviour. */
    private class FakeClassStatusDao : ClassStatusDao {
        val rows = MutableStateFlow<List<ClassStatusEntity>>(emptyList())

        override fun observe(sectionKey: String, dateIso: String): Flow<List<ClassStatusEntity>> =
            rows.map { all ->
                all.filter { it.sectionKey == sectionKey && it.dateIso == dateIso }
                    .sortedBy { it.slotId }
            }

        override suspend fun upsertAll(items: List<ClassStatusEntity>) {
            // OnConflictStrategy.REPLACE on primary key (slotId, dateIso).
            val byKey = LinkedHashMap<Pair<String, String>, ClassStatusEntity>()
            rows.value.forEach { byKey[it.slotId to it.dateIso] = it }
            items.forEach { byKey[it.slotId to it.dateIso] = it }
            rows.value = byKey.values.toList()
        }

        override suspend fun deleteSynced(sectionKey: String, dateIso: String) {
            rows.value = rows.value.filterNot {
                it.sectionKey == sectionKey && it.dateIso == dateIso && !it.pendingSync
            }
        }

        override suspend fun pending(): List<ClassStatusEntity> =
            rows.value.filter { it.pendingSync }.sortedBy { it.createdAtMillis }

        override suspend fun findForSlotDate(slotId: String, dateIso: String): ClassStatusEntity? =
            rows.value.firstOrNull { it.slotId == slotId && it.dateIso == dateIso }

        var transactionalRefreshCalls = 0

        override suspend fun applyRefresh(
            sectionKey: String,
            dateIso: String,
            remoteRows: List<ClassStatusEntity>
        ) {
            transactionalRefreshCalls++
            super<ClassStatusDao>.applyRefresh(sectionKey, dateIso, remoteRows)
        }
    }

    private data class PublishCall(
        val sectionKey: String,
        val slotId: String,
        val dateIso: String,
        val kind: ClassStatusKind,
        val newRoom: String?,
        val newStartTime: String?,
        val note: String?
    )

    private class FakeClassStatusRemote(
        var result: () -> List<ClassStatus> = { emptyList() }
    ) : ClassStatusRemote {
        val calls = mutableListOf<Pair<String, String>>()
        val published = mutableListOf<PublishCall>()
        var publishError: ((PublishCall) -> Exception?)? = null
        var onPublish: (suspend (PublishCall) -> Unit)? = null

        override suspend fun fetchCurrent(sectionKey: String, dateIso: String): List<ClassStatus> {
            calls.add(sectionKey to dateIso)
            return result()
        }

        val notified = mutableListOf<String>()
        var notifyError: Exception? = null

        override suspend fun notifyChange(
            sectionKey: String,
            title: String,
            body: String,
            slotId: String,
            dateIso: String
        ): Boolean {
            notifyError?.let { throw it }
            notified.add(title)
            return true
        }

        override suspend fun publishClassStatus(
            sectionKey: String,
            slotId: String,
            dateIso: String,
            kind: ClassStatusKind,
            newRoom: String?,
            newStartTime: String?,
            note: String?
        ): ClassStatus {
            val call = PublishCall(
                sectionKey = sectionKey,
                slotId = slotId,
                dateIso = dateIso,
                kind = kind,
                newRoom = newRoom,
                newStartTime = newStartTime,
                note = note
            )
            published.add(call)
            onPublish?.invoke(call)
            publishError?.invoke(call)?.let { throw it }
            return ClassStatus(
                id = "remote-published-${published.size}",
                sectionKey = sectionKey,
                slotId = slotId,
                dateIso = dateIso,
                kind = kind,
                newRoom = newRoom,
                newStartTime = newStartTime,
                note = note,
                createdBy = "cr-uid",
                createdAtMillis = 9_000L + published.size,
                pendingSync = false
            )
        }
    }

    private fun entity(
        id: String = "entity-1",
        slotId: String = "slot-1",
        status: String = "CANCELLED",
        newRoom: String? = null,
        newStartTime: String? = null,
        note: String? = null,
        createdAtMillis: Long = 1_000L,
        pendingSync: Boolean = false
    ): ClassStatusEntity = ClassStatusEntity(
        id = id,
        sectionKey = sectionKey,
        slotId = slotId,
        dateIso = dateIso,
        status = status,
        newRoom = newRoom,
        newStartTime = newStartTime,
        note = note,
        createdBy = "cr-uid",
        createdAtMillis = createdAtMillis,
        pendingSync = pendingSync
    )

    @Test
    fun refreshMapsRemoteRowsIntoObservedClassStatus() = runTest {
        val dao = FakeClassStatusDao()
        val remote = FakeClassStatusRemote {
            listOf(
                ClassStatus(
                    id = "status-1",
                    sectionKey = sectionKey,
                    slotId = "slot-1",
                    dateIso = dateIso,
                    kind = ClassStatusKind.ROOM_CHANGED,
                    newRoom = "204",
                    note = "Lab shifted",
                    createdBy = "cr-uid",
                    createdAtMillis = 1_000L
                )
            )
        }
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.refresh(sectionKey, date)

        assertTrue(result.isSuccess)
        assertEquals(listOf(sectionKey to dateIso), remote.calls)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(1, observed.size)
        val row = observed.single()
        assertEquals("status-1", row.id)
        assertEquals(sectionKey, row.sectionKey)
        assertEquals("slot-1", row.slotId)
        assertEquals(dateIso, row.dateIso)
        assertEquals(ClassStatusKind.ROOM_CHANGED, row.kind)
        assertEquals("204", row.newRoom)
        assertEquals("Lab shifted", row.note)
        assertEquals("cr-uid", row.createdBy)
        assertEquals(1_000L, row.createdAtMillis)
        assertFalse(row.pendingSync)
    }

    @Test
    fun failedRefreshReturnsFailureAndKeepsCachedRows() = runTest {
        val dao = FakeClassStatusDao()
        val cached = entity(id = "cached-1", slotId = "slot-1", status = "CANCELLED")
        dao.rows.value = listOf(cached)
        val remote = FakeClassStatusRemote { throw IOException("offline") }
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.refresh(sectionKey, date)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(listOf(cached), dao.rows.value)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(1, observed.size)
        assertEquals("cached-1", observed.single().id)
        assertEquals(ClassStatusKind.CANCELLED, observed.single().kind)
    }

    @Test
    fun refreshKeepsPendingRowWhenRemoteHasSameSlotAndDate() = runTest {
        val dao = FakeClassStatusDao()
        val pending = entity(
            id = "local-1",
            slotId = "slot-1",
            status = "DELAYED",
            newStartTime = "10:15",
            note = "queued offline",
            createdAtMillis = 2_000L,
            pendingSync = true
        )
        val staleSynced = entity(
            id = "old-2",
            slotId = "slot-2",
            status = "CANCELLED",
            createdAtMillis = 100L
        )
        dao.rows.value = listOf(pending, staleSynced)
        val remote = FakeClassStatusRemote {
            listOf(
                ClassStatus(
                    id = "remote-1",
                    sectionKey = sectionKey,
                    slotId = "slot-1",
                    dateIso = dateIso,
                    kind = ClassStatusKind.CANCELLED,
                    createdBy = "other-cr",
                    createdAtMillis = 3_000L
                ),
                ClassStatus(
                    id = "remote-2",
                    sectionKey = sectionKey,
                    slotId = "slot-2",
                    dateIso = dateIso,
                    kind = ClassStatusKind.ROOM_CHANGED,
                    newRoom = "301",
                    createdBy = "cr-2",
                    createdAtMillis = 2_500L
                )
            )
        }
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.refresh(sectionKey, date)

        assertTrue(result.isSuccess)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(listOf("slot-1", "slot-2"), observed.map { it.slotId })

        val pendingAfter = observed.first { it.slotId == "slot-1" }
        assertTrue(pendingAfter.pendingSync)
        assertEquals(ClassStatusKind.DELAYED, pendingAfter.kind)
        assertEquals("10:15", pendingAfter.newStartTime)
        assertEquals("local-1", pendingAfter.id)
        assertEquals("queued offline", pendingAfter.note)
        assertEquals(2_000L, pendingAfter.createdAtMillis)

        val refreshed = observed.first { it.slotId == "slot-2" }
        assertEquals("remote-2", refreshed.id)
        assertEquals(ClassStatusKind.ROOM_CHANGED, refreshed.kind)
        assertEquals("301", refreshed.newRoom)
        assertEquals(2_500L, refreshed.createdAtMillis)
        assertFalse(refreshed.pendingSync)
    }

    @Test
    fun pendingRowForAnotherDateDoesNotBlockRemoteUpsert() = runTest {
        val dao = FakeClassStatusDao()
        val pendingOnAnotherDate = entity(
            id = "local-old",
            slotId = "slot-1",
            status = "DELAYED",
            createdAtMillis = 500L,
            pendingSync = true
        ).copy(dateIso = "2026-12-23")
        dao.rows.value = listOf(pendingOnAnotherDate)
        val remote = FakeClassStatusRemote {
            listOf(
                ClassStatus(
                    id = "remote-today",
                    sectionKey = sectionKey,
                    slotId = "slot-1",
                    dateIso = dateIso,
                    kind = ClassStatusKind.CANCELLED,
                    createdBy = "cr-uid",
                    createdAtMillis = 2_000L
                )
            )
        }
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.refresh(sectionKey, date)

        assertTrue(result.isSuccess)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(1, observed.size)
        assertEquals("remote-today", observed.single().id)
        assertEquals(ClassStatusKind.CANCELLED, observed.single().kind)
        assertFalse(observed.single().pendingSync)
        // The pending row on the other date is untouched.
        assertEquals(listOf(pendingOnAnotherDate), dao.rows.value.filter { it.dateIso == "2026-12-23" })
    }

    @Test
    fun refreshDeletesSyncedRowAbsentFromRemoteButKeepsPendingRowAbsentFromRemote() = runTest {
        val dao = FakeClassStatusDao()
        val staleSynced = entity(
            id = "stale-1",
            slotId = "slot-1",
            status = "CANCELLED",
            createdAtMillis = 500L,
            pendingSync = false
        )
        val pendingAbsent = entity(
            id = "local-2",
            slotId = "slot-2",
            status = "DELAYED",
            newStartTime = "10:15",
            createdAtMillis = 2_000L,
            pendingSync = true
        )
        dao.rows.value = listOf(staleSynced, pendingAbsent)
        // Remote has no row for either slot.
        val remote = FakeClassStatusRemote { emptyList() }
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.refresh(sectionKey, date)

        assertTrue(result.isSuccess)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(listOf("slot-2"), observed.map { it.slotId })
        val survivor = observed.single()
        assertTrue(survivor.pendingSync)
        assertEquals("local-2", survivor.id)
        assertEquals(ClassStatusKind.DELAYED, survivor.kind)
        assertEquals("10:15", survivor.newStartTime)
        assertEquals(listOf(pendingAbsent), dao.rows.value)
    }

    @Test
    fun refreshRunsThroughSingleTransactionalDaoMethodAndStillProtectsPending() = runTest {
        val dao = FakeClassStatusDao()
        val pending = entity(
            id = "local-1",
            slotId = "slot-1",
            status = "DELAYED",
            createdAtMillis = 2_000L,
            pendingSync = true
        )
        dao.rows.value = listOf(pending)
        val remote = FakeClassStatusRemote {
            listOf(
                ClassStatus(
                    id = "remote-1",
                    sectionKey = sectionKey,
                    slotId = "slot-1",
                    dateIso = dateIso,
                    kind = ClassStatusKind.CANCELLED,
                    createdBy = "other-cr",
                    createdAtMillis = 3_000L
                ),
                ClassStatus(
                    id = "remote-2",
                    sectionKey = sectionKey,
                    slotId = "slot-2",
                    dateIso = dateIso,
                    kind = ClassStatusKind.ROOM_CHANGED,
                    newRoom = "301",
                    createdBy = "cr-2",
                    createdAtMillis = 2_500L
                )
            )
        }
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.refresh(sectionKey, date)

        assertTrue(result.isSuccess)
        // Repository must delegate the whole refresh atomically to the DAO
        // transaction; calling pending/deleteSynced/upsertAll separately
        // leaves this counter at zero.
        assertEquals(1, dao.transactionalRefreshCalls)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(listOf("slot-1", "slot-2"), observed.map { it.slotId })
        assertEquals("local-1", observed.first { it.slotId == "slot-1" }.id)
        assertTrue(observed.first { it.slotId == "slot-1" }.pendingSync)
        assertEquals("remote-2", observed.first { it.slotId == "slot-2" }.id)
        assertFalse(observed.first { it.slotId == "slot-2" }.pendingSync)
    }

    @Test
    fun publishWhenRemoteFailsQueuesPendingRowAndReturnsFailure() = runTest {
        val dao = FakeClassStatusDao()
        val remote = FakeClassStatusRemote()
        remote.publishError = { IOException("offline") }
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.publish(
            sectionKey = sectionKey,
            slotId = "slot-1",
            date = date,
            kind = ClassStatusKind.DELAYED,
            newRoom = null,
            newStartTime = "10:15",
            note = "queued offline"
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(
            listOf(
                PublishCall(
                    sectionKey = sectionKey,
                    slotId = "slot-1",
                    dateIso = dateIso,
                    kind = ClassStatusKind.DELAYED,
                    newRoom = null,
                    newStartTime = "10:15",
                    note = "queued offline"
                )
            ),
            remote.published
        )
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(1, observed.size)
        val row = observed.single()
        assertEquals(sectionKey, row.sectionKey)
        assertEquals("slot-1", row.slotId)
        assertEquals(dateIso, row.dateIso)
        assertEquals(ClassStatusKind.DELAYED, row.kind)
        assertEquals("10:15", row.newStartTime)
        assertEquals("queued offline", row.note)
        assertTrue(row.pendingSync)
        assertEquals(1, dao.pending().size)
    }

    @Test
    fun publishWhenRemoteSucceedsStoresSyncedRowWithoutDuplicate() = runTest {
        val dao = FakeClassStatusDao()
        // An older local row for the same slot must be replaced, not duplicated.
        dao.rows.value = listOf(
            entity(
                id = "local-old",
                slotId = "slot-1",
                status = "DELAYED",
                createdAtMillis = 500L,
                pendingSync = true
            )
        )
        val remote = FakeClassStatusRemote()
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.publish(
            sectionKey = sectionKey,
            slotId = "slot-1",
            date = date,
            kind = ClassStatusKind.ROOM_CHANGED,
            newRoom = "204",
            newStartTime = null,
            note = "Lab shifted"
        )

        assertTrue(result.isSuccess)
        assertEquals(
            listOf(
                PublishCall(
                    sectionKey = sectionKey,
                    slotId = "slot-1",
                    dateIso = dateIso,
                    kind = ClassStatusKind.ROOM_CHANGED,
                    newRoom = "204",
                    newStartTime = null,
                    note = "Lab shifted"
                )
            ),
            remote.published
        )
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(1, observed.size)
        val row = observed.single()
        assertEquals("remote-published-1", row.id)
        assertEquals("slot-1", row.slotId)
        assertEquals(ClassStatusKind.ROOM_CHANGED, row.kind)
        assertEquals("204", row.newRoom)
        assertEquals("Lab shifted", row.note)
        assertEquals("cr-uid", row.createdBy)
        assertEquals(9_001L, row.createdAtMillis)
        assertFalse(row.pendingSync)
        assertTrue(dao.pending().isEmpty())
    }

    @Test
    fun flushPendingPostsEachPendingRowOnceClearsFlagsAndSecondCallPostsNothing() = runTest {
        val dao = FakeClassStatusDao()
        val pendingCancelled = entity(
            id = "local-1",
            slotId = "slot-1",
            status = "CANCELLED",
            note = "class off",
            createdAtMillis = 1_000L,
            pendingSync = true
        )
        val pendingDelayed = entity(
            id = "local-2",
            slotId = "slot-2",
            status = "DELAYED",
            newStartTime = "10:15",
            createdAtMillis = 2_000L,
            pendingSync = true
        )
        val synced = entity(
            id = "synced-3",
            slotId = "slot-3",
            status = "ROOM_CHANGED",
            newRoom = "301",
            createdAtMillis = 3_000L,
            pendingSync = false
        )
        dao.rows.value = listOf(pendingDelayed, synced, pendingCancelled)
        val remote = FakeClassStatusRemote()
        val repository = ClassStatusRepository(dao, remote)

        val first = repository.flushPending()

        assertEquals(2, first)
        assertEquals(
            listOf(
                PublishCall(sectionKey, "slot-1", dateIso, ClassStatusKind.CANCELLED, null, null, "class off"),
                PublishCall(sectionKey, "slot-2", dateIso, ClassStatusKind.DELAYED, null, "10:15", null)
            ),
            remote.published
        )
        assertTrue(dao.pending().isEmpty())
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(listOf("slot-1", "slot-2", "slot-3"), observed.map { it.slotId })
        assertTrue(observed.none { it.pendingSync })
        assertEquals("remote-published-1", observed.first { it.slotId == "slot-1" }.id)
        assertEquals("remote-published-2", observed.first { it.slotId == "slot-2" }.id)
        assertEquals("synced-3", observed.first { it.slotId == "slot-3" }.id)

        val second = repository.flushPending()

        assertEquals(0, second)
        assertEquals(2, remote.published.size)
    }

    @Test
    fun flushPendingKeepsFailedRowPendingWhilePostingTheRest() = runTest {
        val dao = FakeClassStatusDao()
        val failing = entity(
            id = "local-1",
            slotId = "slot-1",
            status = "CANCELLED",
            createdAtMillis = 1_000L,
            pendingSync = true
        )
        val succeeding = entity(
            id = "local-2",
            slotId = "slot-2",
            status = "ROOM_CHANGED",
            newRoom = "204",
            createdAtMillis = 2_000L,
            pendingSync = true
        )
        dao.rows.value = listOf(failing, succeeding)
        val remote = FakeClassStatusRemote()
        remote.publishError = { call ->
            if (call.slotId == "slot-1") IOException("still offline") else null
        }
        val repository = ClassStatusRepository(dao, remote)

        val first = repository.flushPending()

        assertEquals(1, first)
        assertEquals(listOf("slot-1", "slot-2"), remote.published.map { it.slotId })
        assertEquals(listOf("slot-1"), dao.pending().map { it.slotId })
        val observed = repository.observe(sectionKey, date).first()
        assertTrue(observed.first { it.slotId == "slot-1" }.pendingSync)
        assertFalse(observed.first { it.slotId == "slot-2" }.pendingSync)

        remote.publishError = null
        val second = repository.flushPending()

        assertEquals(1, second)
        assertEquals(listOf("slot-1", "slot-2", "slot-1"), remote.published.map { it.slotId })
        assertTrue(dao.pending().isEmpty())
        assertTrue(repository.observe(sectionKey, date).first().none { it.pendingSync })
    }

    @Test
    fun publishRethrowsCancellationWithoutQueueingPendingRow() = runTest {
        val dao = FakeClassStatusDao()
        val remote = FakeClassStatusRemote()
        remote.publishError = { CancellationException("cancelled") }
        val repository = ClassStatusRepository(dao, remote)

        val thrown = try {
            repository.publish(
                sectionKey = sectionKey,
                slotId = "slot-1",
                date = date,
                kind = ClassStatusKind.CANCELLED,
                newRoom = null,
                newStartTime = null,
                note = null
            )
            null
        } catch (cancelled: CancellationException) {
            cancelled
        }

        assertTrue(thrown is CancellationException)
        assertEquals(1, remote.published.size)
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(dao.pending().isEmpty())
    }

    @Test
    fun flushPendingRethrowsCancellationAndLeavesRowPending() = runTest {
        val dao = FakeClassStatusDao()
        val pending = entity(
            id = "local-1",
            slotId = "slot-1",
            status = "CANCELLED",
            createdAtMillis = 1_000L,
            pendingSync = true
        )
        dao.rows.value = listOf(pending)
        val remote = FakeClassStatusRemote()
        remote.publishError = { CancellationException("cancelled") }
        val repository = ClassStatusRepository(dao, remote)

        val thrown = try {
            repository.flushPending()
            null
        } catch (cancelled: CancellationException) {
            cancelled
        }

        assertTrue(thrown is CancellationException)
        assertEquals(1, remote.published.size)
        assertEquals(listOf(pending), dao.pending())
    }

    @Test
    fun flushPendingDoesNotClobberNewerPendingEditQueuedWhilePosting() = runTest {
        val dao = FakeClassStatusDao()
        val pendingA = entity(
            id = "local-a",
            slotId = "slot-1",
            status = "CANCELLED",
            note = "first edit",
            createdAtMillis = 1_000L,
            pendingSync = true
        )
        dao.rows.value = listOf(pendingA)
        val newerPendingB = entity(
            id = "local-b",
            slotId = "slot-1",
            status = "DELAYED",
            newStartTime = "11:00",
            note = "newer edit",
            createdAtMillis = 2_000L,
            pendingSync = true
        )
        val remote = FakeClassStatusRemote()
        remote.onPublish = { call ->
            if (call.note == "first edit") {
                // Simulates the CR publishing a newer edit while A's POST is in flight.
                dao.upsertAll(listOf(newerPendingB))
            }
        }
        val repository = ClassStatusRepository(dao, remote)

        val flushed = repository.flushPending()

        assertEquals(1, flushed)
        assertEquals(1, remote.published.size)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(1, observed.size)
        val survivor = observed.single()
        assertEquals("local-b", survivor.id)
        assertEquals(ClassStatusKind.DELAYED, survivor.kind)
        assertEquals("11:00", survivor.newStartTime)
        assertEquals("newer edit", survivor.note)
        assertEquals(2_000L, survivor.createdAtMillis)
        assertTrue(survivor.pendingSync)
        assertEquals(listOf(newerPendingB), dao.pending())
    }

    @Test
    fun publishSuccessDoesNotClobberNewerPendingEditQueuedWhilePosting() = runTest {
        val dao = FakeClassStatusDao()
        val newerPendingB = entity(
            id = "local-b",
            slotId = "slot-1",
            status = "DELAYED",
            newStartTime = "11:00",
            note = "queued while online post was in flight",
            createdAtMillis = 2_000L,
            pendingSync = true
        )
        val remote = FakeClassStatusRemote()
        remote.onPublish = { call ->
            if (call.note == "online edit") {
                dao.upsertAll(listOf(newerPendingB))
            }
        }
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.publish(
            sectionKey = sectionKey,
            slotId = "slot-1",
            date = date,
            kind = ClassStatusKind.ROOM_CHANGED,
            newRoom = "204",
            newStartTime = null,
            note = "online edit"
        )

        assertTrue(result.isSuccess)
        assertEquals(1, remote.published.size)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(1, observed.size)
        val survivor = observed.single()
        assertEquals("local-b", survivor.id)
        assertEquals(ClassStatusKind.DELAYED, survivor.kind)
        assertEquals("11:00", survivor.newStartTime)
        assertEquals("queued while online post was in flight", survivor.note)
        assertEquals(2_000L, survivor.createdAtMillis)
        assertTrue(survivor.pendingSync)
        assertEquals(listOf(newerPendingB), dao.pending())
    }

    @Test
    fun publishSuccessReplacesOlderPendingRowThatExistedBeforePost() = runTest {
        val dao = FakeClassStatusDao()
        val olderPendingA = entity(
            id = "local-a",
            slotId = "slot-1",
            status = "CANCELLED",
            note = "older offline edit",
            createdAtMillis = 1_000L,
            pendingSync = true
        )
        dao.rows.value = listOf(olderPendingA)
        val remote = FakeClassStatusRemote()
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.publish(
            sectionKey = sectionKey,
            slotId = "slot-1",
            date = date,
            kind = ClassStatusKind.ROOM_CHANGED,
            newRoom = "204",
            newStartTime = null,
            note = "online edit"
        )

        assertTrue(result.isSuccess)
        assertEquals(1, remote.published.size)
        val observed = repository.observe(sectionKey, date).first()
        assertEquals(1, observed.size)
        val row = observed.single()
        assertEquals("remote-published-1", row.id)
        assertEquals(ClassStatusKind.ROOM_CHANGED, row.kind)
        assertEquals("204", row.newRoom)
        assertEquals("online edit", row.note)
        assertEquals("cr-uid", row.createdBy)
        assertEquals(9_001L, row.createdAtMillis)
        assertFalse(row.pendingSync)
        assertTrue(dao.pending().isEmpty())
    }

    @Test
    fun publishNotifiesTheSectionOnceForANewState() = runTest {
        val dao = FakeClassStatusDao()
        val remote = FakeClassStatusRemote()
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.publish(
            sectionKey = sectionKey,
            slotId = "slot-1",
            date = date,
            kind = ClassStatusKind.CANCELLED
        )

        assertTrue(result.isSuccess)
        assertEquals(listOf("Class cancelled"), remote.notified)
    }

    @Test
    fun publishDoesNotNotifyAgainForTheSameRecentState() = runTest {
        val dao = FakeClassStatusDao()
        // The stored state is already CANCELLED and was written moments ago, so a
        // second identical publish is a double tap, not news for the section.
        dao.rows.value = listOf(
            entity(
                id = "stored",
                slotId = "slot-1",
                status = "CANCELLED",
                createdAtMillis = System.currentTimeMillis(),
                pendingSync = false
            )
        )
        val remote = FakeClassStatusRemote()
        val repository = ClassStatusRepository(dao, remote)

        val result = repository.publish(
            sectionKey = sectionKey,
            slotId = "slot-1",
            date = date,
            kind = ClassStatusKind.CANCELLED
        )

        assertTrue(result.isSuccess)
        assertTrue(remote.notified.isEmpty())
    }
}
