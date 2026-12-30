package `in`.campusone.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.withTransaction
import `in`.campusone.app.data.local.dao.AcademicCalendarDao
import `in`.campusone.app.data.local.dao.AttendanceDao
import `in`.campusone.app.data.local.dao.CampusLifeDao
import `in`.campusone.app.data.local.dao.ClassStatusDao
import `in`.campusone.app.data.local.dao.CommunityDao
import `in`.campusone.app.data.local.dao.NoticeDao
import `in`.campusone.app.data.local.dao.NoticeReadStateDao
import `in`.campusone.app.data.local.dao.StudyDao
import `in`.campusone.app.data.local.dao.TimetableDao
import `in`.campusone.app.data.local.entity.AcademicCalendarEventEntity
import `in`.campusone.app.data.local.entity.AppNotificationEntity
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.AttendanceLogEntity
import `in`.campusone.app.data.local.entity.AttendancePendingDeleteEntity
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.CampusMapPlaceEntity
import `in`.campusone.app.data.local.entity.ClassStatusEntity
import `in`.campusone.app.data.local.entity.ClubEntity
import `in`.campusone.app.data.local.entity.CommunityCommentEntity
import `in`.campusone.app.data.local.entity.CommunityPostEntity
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.local.entity.DirectorySuggestionEntity
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.data.local.entity.GpaSemesterEntity
import `in`.campusone.app.data.local.entity.LostFoundContactRequestEntity
import `in`.campusone.app.data.local.entity.LostFoundEntity
import `in`.campusone.app.data.local.entity.NoticeEntity
import `in`.campusone.app.data.local.entity.NoticeReadStateEntity
import `in`.campusone.app.data.local.entity.PersonalAttendanceSubjectEntity
import `in`.campusone.app.data.local.entity.StudyResourceEntity
import `in`.campusone.app.data.local.entity.SubjectEntity
import `in`.campusone.app.data.local.entity.SyllabusTopicEntity
import `in`.campusone.app.data.local.entity.TimetableSlotEntity
import `in`.campusone.app.domain.model.AttachmentType
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.UserRole

class RoomConverters {
    @TypeConverter
    fun fromAttendanceStatus(value: AttendanceStatus): String = value.name

    @TypeConverter
    fun toAttendanceStatus(value: String): AttendanceStatus =
        runCatching { AttendanceStatus.valueOf(value) }.getOrDefault(AttendanceStatus.PRESENT)

    @TypeConverter
    fun fromAttachmentType(value: AttachmentType): String = value.name

    @TypeConverter
    fun toAttachmentType(value: String): AttachmentType =
        runCatching { AttachmentType.valueOf(value) }.getOrDefault(AttachmentType.NONE)

    @TypeConverter
    fun fromUserRole(value: UserRole): String = value.name

    @TypeConverter
    fun toUserRole(value: String): UserRole = when (value.uppercase()) {
        "TEACHER", "CLUB_ADMIN" -> UserRole.MODERATOR
        "SUPER_ADMIN" -> UserRole.ADMIN
        else -> runCatching { UserRole.valueOf(value) }.getOrDefault(UserRole.STUDENT)
    }
}

@Database(
    entities = [
        SubjectEntity::class,
        AttendanceLogEntity::class,
        AttendancePendingDeleteEntity::class,
        PersonalAttendanceSubjectEntity::class,
        AcademicCalendarEventEntity::class,
        TimetableSlotEntity::class,
        NoticeEntity::class,
        NoticeReadStateEntity::class,
        StudyResourceEntity::class,
        AssignmentEntity::class,
        ExamEntity::class,
        SyllabusTopicEntity::class,
        GpaSemesterEntity::class,
        ClubEntity::class,
        CampusEventEntity::class,
        LostFoundEntity::class,
        LostFoundContactRequestEntity::class,
        DirectoryContactEntity::class,
        DirectorySuggestionEntity::class,
        CampusMapPlaceEntity::class,
        CommunityPostEntity::class,
        CommunityCommentEntity::class,
        AppNotificationEntity::class,
        ClassStatusEntity::class
    ],
    version = 12,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class CampusOneDatabase : RoomDatabase() {
    abstract fun attendanceDao(): AttendanceDao
    abstract fun academicCalendarDao(): AcademicCalendarDao
    abstract fun timetableDao(): TimetableDao
    abstract fun noticeDao(): NoticeDao
    abstract fun noticeReadStateDao(): NoticeReadStateDao
    abstract fun studyDao(): StudyDao
    abstract fun campusLifeDao(): CampusLifeDao
    abstract fun communityDao(): CommunityDao
    abstract fun classStatusDao(): ClassStatusDao

    /** Purge cached content before showing another account. Keep the owner-scoped attendance ledger. */
    suspend fun clearSessionCache() = withTransaction {
        val db = openHelper.writableDatabase
        SESSION_CACHE_TABLES.forEach { table -> db.execSQL("DELETE FROM `$table`") }
    }

    private companion object {
        val SESSION_CACHE_TABLES = listOf(
            "subjects", "academic_calendar_events", "timetable_slots", "notice_read_states", "notices",
            "study_resources", "assignments", "exams", "syllabus_topics", "gpa_semesters",
            "clubs", "campus_events", "lost_found_contact_requests", "lost_found_items",
            "directory_contacts", "directory_suggestions", "campus_map_places",
            "community_comments", "community_posts", "app_notifications", "class_status"
        )
    }
}
