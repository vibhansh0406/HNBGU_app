package `in`.campusone.app.domain.model

enum class ClassStatusKind {
    CANCELLED,
    ROOM_CHANGED,
    DELAYED,
}

/**
 * A CR's update for one class instance (slot + date). Mirrors the remote
 * `class_status_current` view; [dateIso] is `YYYY-MM-DD`.
 */
data class ClassStatus(
    val id: String = "",
    val sectionKey: String = "",
    val slotId: String,
    val dateIso: String,
    val kind: ClassStatusKind,
    val newRoom: String? = null,
    val newStartTime: String? = null,
    val note: String? = null,
    val createdBy: String = "",
    val createdByName: String? = null,
    val createdAtMillis: Long,
    val pendingSync: Boolean = false,
)
