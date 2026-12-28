package `in`.campusone.app.ui.screens

import `in`.campusone.app.domain.model.AttachmentType
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import `in`.campusone.app.ui.navigation.MoreSubScreen
import `in`.campusone.app.ui.theme.C1WindowSize

// Widths are the actual remaining space after navigation and parent padding.
internal fun scheduleColumns(availableDp: Float, fontScale: Float): Int {
    val readingWidth = availableDp / fontScale.coerceAtLeast(1f)
    return when {
        readingWidth >= 640f -> 3
        readingWidth >= 320f -> 2
        else -> 1
    }
}

internal fun showNoticePanes(window: C1WindowSize, availableDp: Float, fontScale: Float): Boolean =
    (window == C1WindowSize.LARGE || window == C1WindowSize.EXPANDED) &&
        availableDp >= 736f && fontScale <= 1.3f

// Presentation only. The existing navigation and permission checks own the destination.
internal fun MoreSubScreen.canDrawPortal(identityLoaded: Boolean, owner: Boolean, staff: Boolean): Boolean =
    when {
        this == MoreSubScreen.ACADEMIC_REVIEW_TASKS -> false // Redirect only.
        isSuperAdminSection -> identityLoaded && owner
        isAdminSection -> staff || (identityLoaded && owner)
        else -> true
    }

internal fun showHomeColumns(window: C1WindowSize, availableDp: Float, fontScale: Float): Boolean =
    window != C1WindowSize.COMPACT && availableDp >= 624f && fontScale <= 1.3f

// A delayed class has no confirmed end time. Keep the full rows but hide a misleading time scale.
internal fun dayStripSchedule(
    schedule: List<EvaluatedSlot>,
    statuses: Map<String, ClassStatus>
): List<EvaluatedSlot> {
    if (schedule.any { statuses[it.slot.id]?.kind == ClassStatusKind.DELAYED }) return emptyList()
    return schedule.filterNot { statuses[it.slot.id]?.kind == ClassStatusKind.CANCELLED }
}

// The reader and the feed must agree, including signed URLs and extensionless storage keys.
internal fun isNoticePdf(attachment: String, type: AttachmentType): Boolean =
    attachment.isNotBlank() && (type == AttachmentType.PDF ||
        attachment.substringBefore('?').substringBefore('#').endsWith(".pdf", ignoreCase = true))
