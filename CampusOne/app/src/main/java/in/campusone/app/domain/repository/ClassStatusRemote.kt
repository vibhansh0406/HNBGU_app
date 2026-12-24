package `in`.campusone.app.domain.repository

import `in`.campusone.app.domain.model.ClassStatus

/**
 * Remote read source for the current CR class status of one section on one date
 * (`class_status_current`). Implementations throw on network, server or session
 * failure; callers treat that as a normal offline state and keep cached rows.
 */
interface ClassStatusRemote {
    suspend fun fetchCurrent(sectionKey: String, dateIso: String): List<ClassStatus>
}
