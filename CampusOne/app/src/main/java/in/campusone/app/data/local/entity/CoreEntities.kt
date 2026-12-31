package `in`.campusone.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import `in`.campusone.app.domain.model.AttachmentType
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.UserRole

@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey val subjectId: String,
    val sectionKey: String,
    val subjectName: String,
    val subjectCode: String,
    val teacherName: String,
    val isElective: Boolean = false,
    val isEnrolled: Boolean = true,
    val credits: Int = 4
)

@Entity(
    tableName = "attendance_logs",
    primaryKeys = ["ownerId", "id"],
    indices = [
        Index(value = ["ownerId", "subjectId", "dateIso", "slotId"], unique = true),
        Index(value = ["ownerId", "dateEpochDay"])
    ]
)
data class AttendanceLogEntity(
    val id: String, // Deterministic within an account.
    val ownerId: String = "",
    val subjectId: String,
    val dateEpochDay: Long,
    val dateIso: String,
    val slotId: String,
    val status: AttendanceStatus,
    val note: String = "",
    val isSynced: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val subjectName: String? = null
)

@Entity(
    tableName = "personal_attendance_subjects",
    primaryKeys = ["ownerId", "subjectId"],
    indices = [Index(value = ["ownerId", "sectionKey"])]
)
data class PersonalAttendanceSubjectEntity(
    val ownerId: String,
    val subjectId: String,
    val sectionKey: String,
    val subjectName: String
)

@Entity(tableName = "attendance_pending_deletes", primaryKeys = ["ownerId", "id"])
data class AttendancePendingDeleteEntity(val ownerId: String, val id: String)

@Entity(
    tableName = "timetable_slots",
    indices = [Index(value = ["sectionKey", "dayOfWeek"])]
)
data class TimetableSlotEntity(
    @PrimaryKey val id: String,
    val sectionKey: String,
    val subjectId: String,
    val subjectName: String,
    val subjectCode: String,
    val teacherName: String,
    val roomNumber: String,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val startTime: String, // "09:00"
    val endTime: String,   // "10:00"
    val isElective: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val audienceJson: String? = null
)

@Entity(
    tableName = "academic_calendar_events",
    indices = [Index(value = ["sectionKey", "eventDateIso", "eventType"])]
)
data class AcademicCalendarEventEntity(
    @PrimaryKey val id: String,
    val sectionKey: String,
    val sourceDocumentKey: String,
    val title: String,
    val description: String,
    val eventDateIso: String,
    val eventType: String,
    val courseCode: String,
    val courseName: String,
    val semester: Int?,
    val audienceJson: String?,
    val sourceUrl: String,
    val sourcePageUrl: String,
    val confidence: Double,
    val isOfficial: Boolean,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "notices",
    indices = [Index(value = ["sectionKey", "isPinned", "createdAtMillis"])]
)
data class NoticeEntity(
    @PrimaryKey val id: String,
    val sectionKey: String,
    val title: String,
    val body: String,
    val attachmentUrl: String? = null,
    val attachmentType: AttachmentType = AttachmentType.NONE,
    val isPinned: Boolean = false,
    val category: String = "GENERAL",
    val priority: String = "NORMAL",
    val isOfficial: Boolean = false,
    val authorUid: String,
    val authorName: String,
    val authorRole: UserRole,
    val createdAtMillis: Long,
    val isRead: Boolean = false,
    val audienceJson: String? = null,
    val isHidden: Boolean = false
)

@Entity(
    tableName = "notice_read_states",
    primaryKeys = ["noticeId", "userId"],
    indices = [Index(value = ["userId"])]
)
data class NoticeReadStateEntity(
    val noticeId: String,
    val userId: String,
    val readAtMillis: Long
)

fun NoticeEntity.toRemoteMap(): Map<String, Any> = mapOf<String, Any>(
    "id" to id,
    "section_key" to sectionKey,
    "title" to title,
    "body" to body,
    "attachment_url" to attachmentUrl.orEmpty(),
    "attachment_type" to attachmentType.name,
    "is_pinned" to isPinned,
    "is_hidden" to isHidden,
    "category" to category,
    "priority" to priority,
    "is_official" to isOfficial,
    "author_uid" to authorUid,
    "author_name" to authorName,
    "author_role" to authorRole.name,
    "created_at" to createdAtMillis,
    "is_read" to isRead,
    "audience" to (AudienceTarget.fromJson(audienceJson) ?: AudienceTarget()).toRemoteObject()
)

