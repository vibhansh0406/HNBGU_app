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
import `in`.campusone.app.data.local.dao.AttendanceDao
import `in`.campusone.app.data.local.dao.CampusLifeDao
import `in`.campusone.app.data.local.dao.CommunityDao
import `in`.campusone.app.data.local.dao.NoticeDao
import `in`.campusone.app.data.local.dao.StudyDao
import `in`.campusone.app.data.local.dao.TimetableDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    private val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE study_resources ADD COLUMN fileHash TEXT NOT NULL DEFAULT ''")
        }
    }

    private val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notices ADD COLUMN audienceJson TEXT")
            db.execSQL("ALTER TABLE assignments ADD COLUMN audienceJson TEXT")
            db.execSQL("ALTER TABLE study_resources ADD COLUMN audienceJson TEXT")
            db.execSQL("ALTER TABLE campus_events ADD COLUMN audienceJson TEXT")
            db.execSQL("ALTER TABLE timetable_slots ADD COLUMN audienceJson TEXT")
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
            .addMigrations(MIGRATION_3_4, MIGRATION_5_6)
            // Versions 1-4 have no path to 5 (pre-launch builds), so only those may
            // reset the local DB. A BLANKET fallbackToDestructiveMigration() would wipe
            // every student's attendance/assignments on any future schema bump that
            // forgets a Migration. From now on a missing Migration fails loudly in
            // dev/CI instead of silently deleting user data. See AGENT_TASK_APP_UPDATE_SYSTEM.md.
            .fallbackToDestructiveMigrationFrom(1, 2, 3, 4)
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }

    @Provides
    fun provideAttendanceDao(db: CampusOneDatabase): AttendanceDao = db.attendanceDao()

    @Provides
    fun provideTimetableDao(db: CampusOneDatabase): TimetableDao = db.timetableDao()

    @Provides
    fun provideNoticeDao(db: CampusOneDatabase): NoticeDao = db.noticeDao()

    @Provides
    fun provideStudyDao(db: CampusOneDatabase): StudyDao = db.studyDao()

    @Provides
    fun provideCampusLifeDao(db: CampusOneDatabase): CampusLifeDao = db.campusLifeDao()

    @Provides
    fun provideCommunityDao(db: CampusOneDatabase): CommunityDao = db.communityDao()
}
