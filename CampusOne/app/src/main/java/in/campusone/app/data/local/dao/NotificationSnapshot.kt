package `in`.campusone.app.data.local.dao

import `in`.campusone.app.data.local.entity.AppNotificationEntity

/** A read receipt is monotonic. Reject cross-account snapshots before replacing Room rows. */
internal fun mergeNotificationSnapshot(
    userId: String,
    locallyRead: Set<String>,
    incoming: List<AppNotificationEntity>
): List<AppNotificationEntity> {
    require(incoming.all { it.userId == userId }) { "Wrong notification account" }
    return incoming.map { if (!it.isRead && it.id in locallyRead) it.copy(isRead = true) else it }
}
