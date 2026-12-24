package `in`.campusone.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index

/**
 * Local mirror of `class_status_current`, keyed by class instance (slot + date).
 * [status] stores the remote status string (`CANCELLED`, `ROOM_CHANGED`, `DELAYED`).
 */
@Entity(
    tableName = "class_status",
    primaryKeys = ["slotId", "dateIso"],
    indices = [Index(value = ["sectionKey", "dateIso"])]
)
data class ClassStatusEntity(
    val id: String = "",
    val sectionKey: String,
    val slotId: String,
    val dateIso: String,
    val status: String,
    val newRoom: String? = null,
    val newStartTime: String? = null,
    val note: String? = null,
    val createdBy: String = "",
    val createdByName: String? = null,
    val createdAtMillis: Long,
    val pendingSync: Boolean = false
)
