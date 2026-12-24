package `in`.campusone.app.domain.repository

import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind

/**
 * Remote read source for the current CR class status of one section on one date
 * (`class_status_current`) and append-only write target (`class_status_events`).
 * Implementations throw on network, server or session failure; callers treat
 * that as a normal offline state and keep cached rows.
 */
interface ClassStatusRemote {
    suspend fun fetchCurrent(sectionKey: String, dateIso: String): List<ClassStatus>

    /**
     * Appends one event to `class_status_events` and returns the stored row
     * (with the server-assigned id and timestamp). Throws on failure.
     */
    suspend fun publishClassStatus(
        sectionKey: String,
        slotId: String,
        dateIso: String,
        kind: ClassStatusKind,
        newRoom: String?,
        newStartTime: String?,
        note: String?
    ): ClassStatus

    /**
     * Pushes the change to the section. Best effort: a failure here must never
     * fail the publish, because the event is already stored.
     */
    suspend fun notifyChange(
        sectionKey: String,
        title: String,
        body: String,
        slotId: String,
        dateIso: String
    ): Boolean
}
