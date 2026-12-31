package `in`.campusone.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import `in`.campusone.app.data.local.CampusOneDatabase
import `in`.campusone.app.data.local.dao.AcademicCalendarDao
import `in`.campusone.app.data.local.dao.AttendanceDao
import `in`.campusone.app.data.local.dao.CampusLifeDao
import `in`.campusone.app.data.local.dao.ClassStatusDao
import `in`.campusone.app.data.local.dao.CommunityDao
import `in`.campusone.app.data.local.dao.NoticeDao
import `in`.campusone.app.data.local.dao.NoticeReadStateDao
import `in`.campusone.app.data.local.dao.StudyDao
import `in`.campusone.app.data.local.dao.TimetableDao
import `in`.campusone.app.data.remote.SupabaseSyncRepository
import `in`.campusone.app.domain.repository.ClassStatusRemote
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE study_resources ADD COLUMN fileHash TEXT NOT NULL DEFAULT ''")
        }
    }

    /**
     * Version 4 -> 5: community, in-app notifications, and notice categories.
     * Additive only; attendance, timetable, resources and campus data stay intact.
     */
    private val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `community_posts` (
                    `id` TEXT NOT NULL,
                    `collegeId` TEXT NOT NULL,
                    `authorUid` TEXT NOT NULL,
                    `authorName` TEXT NOT NULL,
                    `authorRole` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `body` TEXT NOT NULL,
                    `likeCount` INTEGER NOT NULL,
                    `commentCount` INTEGER NOT NULL,
                    `isLiked` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_community_posts_createdAtMillis` " +
                    "ON `community_posts` (`createdAtMillis`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_community_posts_category_createdAtMillis` " +
                    "ON `community_posts` (`category`, `createdAtMillis`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `community_comments` (
                    `id` TEXT NOT NULL,
                    `postId` TEXT NOT NULL,
                    `authorUid` TEXT NOT NULL,
                    `authorName` TEXT NOT NULL,
                    `authorRole` TEXT NOT NULL,
                    `body` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_community_comments_postId_createdAtMillis` " +
                    "ON `community_comments` (`postId`, `createdAtMillis`)"
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `app_notifications` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `type` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `body` TEXT NOT NULL,
                    `targetType` TEXT NOT NULL,
                    `targetId` TEXT NOT NULL,
                    `isRead` INTEGER NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_app_notifications_userId_isRead_createdAtMillis` " +
                    "ON `app_notifications` (`userId`, `isRead`, `createdAtMillis`)"
            )
            db.execSQL("ALTER TABLE notices ADD COLUMN category TEXT NOT NULL DEFAULT 'GENERAL'")
            db.execSQL("ALTER TABLE notices ADD COLUMN priority TEXT NOT NULL DEFAULT 'NORMAL'")
            db.execSQL("ALTER TABLE notices ADD COLUMN isOfficial INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE app_notifications ADD COLUMN attachmentUrl TEXT")
            db.execSQL("ALTER TABLE app_notifications ADD COLUMN attachmentType TEXT")
            db.execSQL("ALTER TABLE notices ADD COLUMN audienceJson TEXT")
            db.execSQL("ALTER TABLE assignments ADD COLUMN audienceJson TEXT")
            db.execSQL("ALTER TABLE study_resources ADD COLUMN audienceJson TEXT")
            db.execSQL("ALTER TABLE campus_events ADD COLUMN audienceJson TEXT")
            db.execSQL("ALTER TABLE timetable_slots ADD COLUMN audienceJson TEXT")
        }
    }

    private val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notices ADD COLUMN isHidden INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE study_resources ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
        }
    }

    private val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS academic_calendar_events (
                    id TEXT NOT NULL,
                    sectionKey TEXT NOT NULL,
                    sourceDocumentKey TEXT NOT NULL,
                    title TEXT NOT NULL,
                    description TEXT NOT NULL,
                    eventDateIso TEXT NOT NULL,
                    eventType TEXT NOT NULL,
                    courseCode TEXT NOT NULL,
                    courseName TEXT NOT NULL,
                    semester INTEGER,
                    audienceJson TEXT,
                    sourceUrl TEXT NOT NULL,
                    sourcePageUrl TEXT NOT NULL,
                    confidence REAL NOT NULL,
                    isOfficial INTEGER NOT NULL,
                    updatedAtMillis INTEGER NOT NULL,
                    PRIMARY KEY(id)
                )
            """.trimIndent())
            db.execSQL("CREATE INDEX IF NOT EXISTS index_academic_calendar_events_sectionKey_eventDateIso_eventType ON academic_calendar_events(sectionKey, eventDateIso, eventType)")
        }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("""
                CREATE TABLE IF NOT EXISTS `notice_read_states` (
                    `noticeId` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `readAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`noticeId`, `userId`)
                )
            """.trimIndent())
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_notice_read_states_userId` " +
                    "ON `notice_read_states` (`userId`)"
            )
        }
    }

    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE attendance_logs ADD COLUMN ownerId TEXT NOT NULL DEFAULT ''")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_attendance_logs_ownerId ON attendance_logs(ownerId)")
        }
    }

    /**
     * Version 10 -> 11: local mirror of `class_status_current`.
     * Additive only; existing attendance, timetable and notice data stay intact.
     */
    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `class_status` (
                    `id` TEXT NOT NULL,
                    `sectionKey` TEXT NOT NULL,
                    `slotId` TEXT NOT NULL,
                    `dateIso` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `newRoom` TEXT,
                    `newStartTime` TEXT,
                    `note` TEXT,
                    `createdBy` TEXT NOT NULL,
                    `createdByName` TEXT,
                    `createdAtMillis` INTEGER NOT NULL,
                    `pendingSync` INTEGER NOT NULL,
                    PRIMARY KEY(`slotId`, `dateIso`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_class_status_sectionKey_dateIso` " +
                    "ON `class_status` (`sectionKey`, `dateIso`)"
            )
        }
    }

    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE attendance_logs_v12 (
                    ownerId TEXT NOT NULL,
                    id TEXT NOT NULL,
                    subjectId TEXT NOT NULL,
                    dateEpochDay INTEGER NOT NULL,
                    dateIso TEXT NOT NULL,
                    slotId TEXT NOT NULL,
                    status TEXT NOT NULL,
                    note TEXT NOT NULL,
                    isSynced INTEGER NOT NULL,
                    updatedAtMillis INTEGER NOT NULL,
                    subjectName TEXT,
                    PRIMARY KEY (ownerId, id)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO attendance_logs_v12
                  (ownerId, id, subjectId, dateEpochDay, dateIso, slotId, status, note,
                   isSynced, updatedAtMillis, subjectName)
                SELECT log.ownerId, log.id, log.subjectId, log.dateEpochDay, log.dateIso,
                       log.slotId, log.status, log.note, log.isSynced, log.updatedAtMillis, subj.subjectName
                FROM attendance_logs log LEFT JOIN subjects subj ON subj.subjectId = log.subjectId
                """.trimIndent()
            )
            db.execSQL("DROP TABLE attendance_logs")
            db.execSQL("ALTER TABLE attendance_logs_v12 RENAME TO attendance_logs")
            db.execSQL("CREATE UNIQUE INDEX index_attendance_logs_ownerId_subjectId_dateIso_slotId ON attendance_logs (ownerId, subjectId, dateIso, slotId)")
            db.execSQL("CREATE INDEX index_attendance_logs_ownerId_dateEpochDay ON attendance_logs (ownerId, dateEpochDay)")
            db.execSQL(
                "CREATE TABLE attendance_pending_deletes (ownerId TEXT NOT NULL, id TEXT NOT NULL, PRIMARY KEY (ownerId, id))"
            )

            db.execSQL(
                """
                CREATE TABLE personal_attendance_subjects (
                    ownerId TEXT NOT NULL,
                    subjectId TEXT NOT NULL,
                    sectionKey TEXT NOT NULL,
                    subjectName TEXT NOT NULL,
                    PRIMARY KEY (ownerId, subjectId)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX index_personal_attendance_subjects_ownerId_sectionKey ON personal_attendance_subjects (ownerId, sectionKey)")
            // The prior profile in DataStore identifies the old cache owner.
            // Wait for that binding before exposing these subjects to an account.
            db.execSQL(
                """
                INSERT INTO personal_attendance_subjects (ownerId, subjectId, sectionKey, subjectName)
                SELECT '', subjectId, sectionKey, subjectName FROM subjects
                WHERE subjectCode = 'EXTRA' AND substr(subjectId, 1, 6) = 'extra_'
                """.trimIndent()
            )
            db.execSQL("DELETE FROM subjects WHERE subjectCode = 'EXTRA' AND substr(subjectId, 1, 6) = 'extra_'")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CampusOneDatabase {
        return Room.databaseBuilder(
            context,
            CampusOneDatabase::class.java,
            "campusone_offline.db"
        )
            .addMigrations(
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12
            )
            // Versions 1-2 predate schema tracking (pre-launch builds), so only those
            // may reset the local DB. Every shipped version from 3 onward has an
            // explicit, data-preserving migration. A BLANKET fallback would wipe
            // attendance/assignments, and a fallback start version that is also a
            // Migration start crashes Room's builder, so the two lists must not overlap.
            .fallbackToDestructiveMigrationFrom(1, 2)
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }

    @Provides
    fun provideAcademicCalendarDao(db: CampusOneDatabase): AcademicCalendarDao = db.academicCalendarDao()

    @Provides
    fun provideAttendanceDao(db: CampusOneDatabase): AttendanceDao = db.attendanceDao()

    @Provides
    fun provideTimetableDao(db: CampusOneDatabase): TimetableDao = db.timetableDao()

    @Provides
    fun provideNoticeDao(db: CampusOneDatabase): NoticeDao = db.noticeDao()

    @Provides
    fun provideNoticeReadStateDao(db: CampusOneDatabase): NoticeReadStateDao = db.noticeReadStateDao()

    @Provides
    fun provideStudyDao(db: CampusOneDatabase): StudyDao = db.studyDao()

    @Provides
    fun provideCampusLifeDao(db: CampusOneDatabase): CampusLifeDao = db.campusLifeDao()

    @Provides
    fun provideCommunityDao(db: CampusOneDatabase): CommunityDao = db.communityDao()

    @Provides
    fun provideClassStatusDao(db: CampusOneDatabase): ClassStatusDao = db.classStatusDao()

    @Provides
    fun provideClassStatusRemote(supabaseSync: SupabaseSyncRepository): ClassStatusRemote = supabaseSync
}
