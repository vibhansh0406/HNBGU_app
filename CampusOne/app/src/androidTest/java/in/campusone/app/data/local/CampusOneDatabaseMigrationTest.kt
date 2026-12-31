package `in`.campusone.app.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import `in`.campusone.app.data.local.entity.AttendancePendingDeleteEntity
import `in`.campusone.app.di.AppModule
import `in`.campusone.app.domain.model.AttendanceStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@RunWith(AndroidJUnit4::class)
class CampusOneDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        CampusOneDatabase::class.java
    )

    @Test
    fun migrate5To6_preservesNoticesAndAddsAudienceColumns() {
        helper.createDatabase(TEST_DATABASE, 5).apply {
            execSQL(
                """
                INSERT INTO `notices`
                    (`id`, `sectionKey`, `title`, `body`, `attachmentType`, `isPinned`,
                     `category`, `priority`, `isOfficial`, `authorUid`, `authorName`,
                     `authorRole`, `createdAtMillis`, `isRead`)
                VALUES
                    ('migration-notice', 'hnbgu_cse_1', 'Retained', 'Body', 'NONE', 0,
                     'GENERAL', 'NORMAL', 0, 'uid', 'Author', 'ADMIN', 123, 0)
                """.trimIndent()
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(
            TEST_DATABASE,
            6,
            true,
            AppModule.MIGRATION_5_6
        )

        db.query(
            "SELECT `title`, `category`, `audienceJson` FROM `notices` WHERE `id` = ?",
            arrayOf("migration-notice")
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Retained", cursor.getString(0))
            assertEquals("GENERAL", cursor.getString(1))
            assertTrue(cursor.isNull(2))
        }

        val notificationColumns = mutableSetOf<String>()
        db.query("PRAGMA table_info(`app_notifications`)").use { cursor ->
            val name = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) notificationColumns += cursor.getString(name)
        }
        assertTrue("attachmentUrl" in notificationColumns)
        assertTrue("attachmentType" in notificationColumns)

        db.close()
    }

    @Test
    fun migrate11To12_keepsPrivateAttendanceAcrossSessionCacheClears() = runBlocking {
        val ownerA = "account-a"
        val ownerB = "account-b"
        val section = "test_section"
        val attendanceId = "bio_2026-12-30_t0900"
        helper.createDatabase(ATTENDANCE_DATABASE, 11).use { oldDb ->
            oldDb.execSQL(
                """
                INSERT INTO subjects
                    (subjectId, sectionKey, subjectName, subjectCode, teacherName, isElective, isEnrolled, credits)
                VALUES ('bio', '$section', 'Biology', 'BIO', '', 0, 1, 4),
                       ('extra_manual', '$section', 'Field work', 'EXTRA', '', 0, 1, 4)
                """.trimIndent()
            )
            oldDb.execSQL(
                """
                INSERT INTO attendance_logs
                    (id, ownerId, subjectId, dateEpochDay, dateIso, slotId, status,
                     note, isSynced, updatedAtMillis)
                VALUES ('$attendanceId', '$ownerA', 'bio', 20817, '2026-12-30', 't0900',
                        'PRESENT', 'Retain this note', 0, 1798600000000)
                """.trimIndent()
            )
        }
        helper.runMigrationsAndValidate(ATTENDANCE_DATABASE, 12, true, AppModule.MIGRATION_11_12).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, CampusOneDatabase::class.java, ATTENDANCE_DATABASE).build()
        try {
            val dao = db.attendanceDao()
            val original = dao.observeAllLogs(ownerA).first().single()
            assertEquals(AttendanceStatus.PRESENT, original.status)
            assertEquals("Biology", original.subjectName)
            assertEquals("Retain this note", original.note)
            assertTrue(dao.getUnsyncedLogs(ownerA).isNotEmpty())
            assertTrue(dao.observePersonalSubjects(ownerB, section).first().isEmpty())
            dao.claimUnscopedPersonalSubjects(ownerA)
            dao.upsertAttendanceLog(original.copy(ownerId = ownerB, status = AttendanceStatus.ABSENT, note = ""))
            dao.queueAttendanceDeletes(listOf(AttendancePendingDeleteEntity(ownerA, "queued-clear")))

            db.clearSessionCache()
            assertTrue(dao.observeAllSectionSubjects(section).first().isEmpty())
            assertEquals("Field work", dao.observePersonalSubjects(ownerA, section).first().single().subjectName)
            assertTrue(dao.observePersonalSubjects(ownerB, section).first().isEmpty())
            assertEquals(listOf(original), dao.observeAllLogs(ownerA).first())
            val other = dao.observeAllLogs(ownerB).first().single()
            assertEquals(AttendanceStatus.ABSENT, other.status)
            assertEquals("", other.note)
            assertEquals(listOf("queued-clear"), dao.pendingAttendanceDeletes(ownerA))
            assertTrue(dao.pendingAttendanceDeletes(ownerB).isEmpty())
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DATABASE = "campusone-migration-test.db"
        const val ATTENDANCE_DATABASE = "campusone-attendance-migration-test.db"
    }
}
