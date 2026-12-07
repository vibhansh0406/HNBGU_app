package `in`.campusone.app.data.local

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import `in`.campusone.app.di.AppModule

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

    private companion object {
        const val TEST_DATABASE = "campusone-migration-test.db"
    }
}
