package `in`.campusone.app.data.repository

import `in`.campusone.app.data.local.dao.ClassStatusDao
import `in`.campusone.app.data.local.entity.ClassStatusEntity
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.repository.ClassStatusRemote
import java.io.IOException
import java.time.LocalDate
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
    }

    private class FakeClassStatusRemote(
        var result: () -> List<ClassStatus> = { emptyList() }
    ) : ClassStatusRemote {
        val calls = mutableListOf<Pair<String, String>>()

        override suspend fun fetchCurrent(sectionKey: String, dateIso: String): List<ClassStatus> {
            calls.add(sectionKey to dateIso)
            return result()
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
}
