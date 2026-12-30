package `in`.campusone.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import `in`.campusone.app.data.local.entity.AcademicCalendarEventEntity
import `in`.campusone.app.data.local.entity.AttendanceLogEntity
import `in`.campusone.app.data.local.entity.AttendancePendingDeleteEntity
import `in`.campusone.app.data.local.entity.ClassStatusEntity
import `in`.campusone.app.data.local.entity.NoticeEntity
import `in`.campusone.app.data.local.entity.NoticeReadStateEntity
import `in`.campusone.app.data.local.entity.PersonalAttendanceSubjectEntity
import `in`.campusone.app.data.local.entity.SubjectEntity
import `in`.campusone.app.data.local.entity.TimetableSlotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM subjects WHERE sectionKey = :sectionKey AND isEnrolled = 1 ORDER BY subjectName ASC")
    fun observeEnrolledSubjects(sectionKey: String): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects WHERE sectionKey = :sectionKey ORDER BY subjectName ASC")
    fun observeAllSectionSubjects(sectionKey: String): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM personal_attendance_subjects WHERE ownerId = :ownerId AND sectionKey = :sectionKey ORDER BY subjectName ASC")
    fun observePersonalSubjects(ownerId: String, sectionKey: String): Flow<List<PersonalAttendanceSubjectEntity>>

    @Insert
    suspend fun insertPersonalSubject(subject: PersonalAttendanceSubjectEntity)

    @Query("DELETE FROM personal_attendance_subjects WHERE ownerId = :ownerId AND substr(subjectId, 1, 9) = 'enrolled_'")
    suspend fun removeEnrolmentSubjects(ownerId: String)

    @Insert
    suspend fun insertEnrolmentSubjects(subjects: List<PersonalAttendanceSubjectEntity>)

    @Transaction
    suspend fun replaceEnrolmentSubjects(ownerId: String, subjects: List<PersonalAttendanceSubjectEntity>) {
        removeEnrolmentSubjects(ownerId)
        insertEnrolmentSubjects(subjects)
    }

    @Query("""
        SELECT subjectId, subjectName FROM subjects WHERE subjectId IN (:subjectIds)
        UNION ALL
        SELECT subjectId, subjectName FROM personal_attendance_subjects
        WHERE ownerId = :ownerId AND subjectId IN (:subjectIds)
    """)
    suspend fun attendanceSubjectNames(ownerId: String, subjectIds: List<String>): List<AttendanceSubjectName>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubjects(subjects: List<SubjectEntity>)

    @Query("UPDATE subjects SET isEnrolled = :enrolled WHERE subjectId = :subjectId")
    suspend fun setSubjectEnrollment(subjectId: String, enrolled: Boolean)

    @Query("DELETE FROM subjects WHERE subjectId = :subjectId")
    suspend fun deleteSubject(subjectId: String)

    @Query("SELECT * FROM attendance_logs WHERE ownerId = :ownerId ORDER BY dateEpochDay DESC, updatedAtMillis DESC")
    fun observeAllLogs(ownerId: String): Flow<List<AttendanceLogEntity>>

    @Query("SELECT * FROM attendance_logs WHERE ownerId = :ownerId AND subjectId = :subjectId ORDER BY dateEpochDay DESC")
    fun observeLogsForSubject(ownerId: String, subjectId: String): Flow<List<AttendanceLogEntity>>

    @Query("SELECT * FROM attendance_logs WHERE ownerId = :ownerId AND dateEpochDay BETWEEN :startEpochDay AND :endEpochDay ORDER BY dateEpochDay DESC")
    fun observeLogsInDateRange(ownerId: String, startEpochDay: Long, endEpochDay: Long): Flow<List<AttendanceLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttendanceLog(log: AttendanceLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttendanceLogs(logs: List<AttendanceLogEntity>)

    @Query("SELECT EXISTS(SELECT 1 FROM attendance_logs WHERE ownerId = :ownerId)")
    suspend fun hasLogs(ownerId: String): Boolean

    @Query("SELECT * FROM attendance_logs WHERE ownerId = :ownerId AND id IN (:ids)")
    suspend fun logsById(ownerId: String, ids: List<String>): List<AttendanceLogEntity>

    @Query("SELECT id FROM attendance_logs WHERE ownerId = :ownerId AND dateEpochDay = :day AND id IN (:ids)")
    suspend fun editableIds(ownerId: String, day: Long, ids: List<String>): List<String>

    @Query("DELETE FROM attendance_logs WHERE ownerId = :ownerId AND id IN (:ids)")
    suspend fun deleteAttendanceLogs(ownerId: String, ids: List<String>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun queueAttendanceDeletes(deletes: List<AttendancePendingDeleteEntity>)

    @Query("SELECT id FROM attendance_pending_deletes WHERE ownerId = :ownerId")
    suspend fun pendingAttendanceDeletes(ownerId: String): List<String>

    @Query("DELETE FROM attendance_pending_deletes WHERE ownerId = :ownerId AND id IN (:ids)")
    suspend fun removePendingAttendanceDeletes(ownerId: String, ids: List<String>)

    @Query("SELECT * FROM attendance_logs WHERE isSynced = 0 AND ownerId = :ownerId")
    suspend fun getUnsyncedLogs(ownerId: String): List<AttendanceLogEntity>

    @Query("UPDATE attendance_logs SET isSynced = 1 WHERE id IN (:ids) AND ownerId = :ownerId")
    suspend fun markLogsSynced(ownerId: String, ids: List<String>)

    /** Call once with the account stored by the old app, if it is known. */
    @Query("UPDATE OR IGNORE attendance_logs SET ownerId = :ownerId WHERE ownerId = ''")
    suspend fun claimUnscopedLogs(ownerId: String)

    @Query("UPDATE OR IGNORE personal_attendance_subjects SET ownerId = :ownerId WHERE ownerId = ''")
    suspend fun claimUnscopedPersonalSubjects(ownerId: String)
}

data class AttendanceSubjectName(val subjectId: String, val subjectName: String)

@Dao
interface TimetableDao {
    @Query("SELECT * FROM timetable_slots WHERE sectionKey = :sectionKey ORDER BY dayOfWeek ASC, startTime ASC")
    fun observeTimetable(sectionKey: String): Flow<List<TimetableSlotEntity>>

    @Query("SELECT * FROM timetable_slots WHERE sectionKey = :sectionKey ORDER BY dayOfWeek ASC, startTime ASC")
    suspend fun getTimetableSnapshot(sectionKey: String): List<TimetableSlotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSlots(slots: List<TimetableSlotEntity>)

    @Query("DELETE FROM timetable_slots WHERE id = :slotId")
    suspend fun deleteSlot(slotId: String)

    @Query("DELETE FROM timetable_slots WHERE sectionKey = :sectionKey")
    suspend fun clearSectionTimetable(sectionKey: String)

    @Transaction
    suspend fun replaceSectionTimetable(sectionKey: String, newSlots: List<TimetableSlotEntity>) {
        clearSectionTimetable(sectionKey)
        upsertSlots(newSlots)
    }
}

@Dao
interface AcademicCalendarDao {
    @Query("SELECT * FROM academic_calendar_events WHERE sectionKey = :sectionKey ORDER BY eventDateIso ASC, title ASC")
    fun observeEvents(sectionKey: String): Flow<List<AcademicCalendarEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEvents(events: List<AcademicCalendarEventEntity>)

    @Query("DELETE FROM academic_calendar_events WHERE sectionKey = :sectionKey")
    suspend fun clearSectionEvents(sectionKey: String)

    @Transaction
    suspend fun replaceSectionEvents(sectionKey: String, events: List<AcademicCalendarEventEntity>) {
        clearSectionEvents(sectionKey)
        upsertEvents(events)
    }
}

@Dao
interface NoticeDao {
    // Student feed remains strictly newest-first; pin and official are badges, not sort overrides.
    @Query("SELECT * FROM notices WHERE sectionKey = :sectionKey AND isHidden = 0 ORDER BY createdAtMillis DESC")
    fun observeNotices(sectionKey: String): Flow<List<NoticeEntity>>

    // Moderation workspace includes held items so staff can restore them.
    @Query("SELECT * FROM notices WHERE sectionKey = :sectionKey ORDER BY createdAtMillis DESC")
    fun observeNoticesForModeration(sectionKey: String): Flow<List<NoticeEntity>>

    @Query("DELETE FROM notices WHERE id = :id")
    suspend fun deleteNotice(id: String)

    @Query("SELECT COUNT(*) FROM notices WHERE sectionKey = :sectionKey AND isRead = 0 AND isHidden = 0")
    fun observeUnreadCount(sectionKey: String): Flow<Int>

    @Query("SELECT id FROM notices WHERE sectionKey = :sectionKey AND isRead = 1")
    suspend fun getReadNoticeIds(sectionKey: String): List<String>

    @Query("SELECT id FROM notices WHERE sectionKey = :sectionKey AND isHidden = 0")
    suspend fun getVisibleNoticeIds(sectionKey: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotices(notices: List<NoticeEntity>)

    @Query("DELETE FROM notices WHERE sectionKey = :sectionKey")
    suspend fun clearSectionNotices(sectionKey: String)

    @Transaction
    suspend fun replaceSectionNotices(sectionKey: String, notices: List<NoticeEntity>) {
        clearSectionNotices(sectionKey)
        upsertNotices(notices)
    }

    @Query("UPDATE notices SET isHidden = :hidden WHERE id = :noticeId")
    suspend fun setNoticeHidden(noticeId: String, hidden: Boolean)

    @Query("UPDATE notices SET isPinned = :pinned WHERE id = :noticeId")
    suspend fun setNoticePinned(noticeId: String, pinned: Boolean)

    @Query("UPDATE notices SET isRead = 1 WHERE id = :noticeId")
    suspend fun markNoticeAsRead(noticeId: String)

    @Query("UPDATE notices SET isRead = 0 WHERE id = :noticeId")
    suspend fun markNoticeAsUnread(noticeId: String)

    @Query("UPDATE notices SET isRead = 1 WHERE sectionKey = :sectionKey")
    suspend fun markAllAsRead(sectionKey: String)
}


@Dao
interface NoticeReadStateDao {
    @Query("SELECT EXISTS(SELECT 1 FROM notice_read_states WHERE userId = :userId AND noticeId = :id)")
    suspend fun hasRead(userId: String, id: String): Boolean

    @Query("DELETE FROM notice_read_states WHERE userId = :userId AND noticeId IN (:ids)")
    suspend fun deleteReadStates(userId: String, ids: List<String>)

    @Query("SELECT noticeId FROM notice_read_states WHERE userId = :userId")
    fun observeReadNoticeIds(userId: String): Flow<List<String>>

    @Query("SELECT noticeId FROM notice_read_states WHERE userId = :userId")
    suspend fun getReadNoticeIds(userId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReadStates(states: List<NoticeReadStateEntity>)

    @Query("DELETE FROM notice_read_states WHERE userId = :userId AND noticeId = :noticeId")
    suspend fun deleteReadState(userId: String, noticeId: String)
}

@Dao
interface ClassStatusDao {
    @Query("SELECT * FROM class_status WHERE sectionKey = :sectionKey AND dateIso = :dateIso ORDER BY slotId ASC")
    fun observe(sectionKey: String, dateIso: String): Flow<List<ClassStatusEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ClassStatusEntity>)

    @Query("DELETE FROM class_status WHERE sectionKey = :sectionKey AND dateIso = :dateIso AND pendingSync = 0")
    suspend fun deleteSynced(sectionKey: String, dateIso: String)

    @Query("SELECT * FROM class_status WHERE pendingSync = 1 ORDER BY createdAtMillis ASC")
    suspend fun pending(): List<ClassStatusEntity>

    /**
     * Applies one remote snapshot for [sectionKey] on [dateIso] atomically.
     * Reading the pending keys, deleting synced rows and upserting the fresh
     * rows happen in one Room transaction so a concurrent local publish cannot
     * slip between the pending-key filter and the REPLACE upsert.
     */
    @Transaction
    suspend fun applyRefresh(
        sectionKey: String,
        dateIso: String,
        remoteRows: List<ClassStatusEntity>
    ) {
        val pendingKeys = pending().map { it.slotId to it.dateIso }.toSet()
        deleteSynced(sectionKey, dateIso)
        val fresh = remoteRows
            .filter { (it.slotId to it.dateIso) !in pendingKeys }
        if (fresh.isNotEmpty()) upsertAll(fresh)
    }

    @Query("SELECT * FROM class_status WHERE slotId = :slotId AND dateIso = :dateIso LIMIT 1")
    suspend fun findForSlotDate(slotId: String, dateIso: String): ClassStatusEntity?

    /**
     * Stores a successfully published server row unless a newer local pending
     * edit now owns the same `(slotId, dateIso)` key. Check and write happen in
     * one Room transaction so a concurrent publish cannot slip in between.
     *
     * [expectedPendingCreatedAt] identifies the pending row that was just
     * posted; only that exact pending row may be replaced. Pass null when there
     * was no snapshot (online publish), so any pending row survives.
     */
    @Transaction
    suspend fun upsertSyncedUnlessNewerPending(
        item: ClassStatusEntity,
        expectedPendingCreatedAt: Long?
    ) {
        val current = findForSlotDate(item.slotId, item.dateIso)
        val canReplace = when {
            current == null -> true
            !current.pendingSync -> true
            expectedPendingCreatedAt != null &&
                current.createdAtMillis == expectedPendingCreatedAt -> true
            else -> false
        }
        if (canReplace) upsertAll(listOf(item))
    }
}
