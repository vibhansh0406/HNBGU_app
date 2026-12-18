package `in`.campusone.app

import `in`.campusone.app.ui.screens.MoreSubScreen

internal enum class GlobalPage { INBOX, PROFILE }

internal data class NotificationDestination(
    val tab: BottomNavTab = BottomNavTab.MORE,
    val screen: MoreSubScreen? = null,
    val noticeId: String? = null,
    val assignmentId: String? = null
) {
    /** Utility pages are overlays; the caller must keep the active academic tab intact. */
    val globalPage: GlobalPage?
        get() = when (screen) {
            MoreSubScreen.NOTIFICATIONS -> GlobalPage.INBOX
            MoreSubScreen.PROFILE -> GlobalPage.PROFILE
            else -> null
        }
}

/** Only known destinations can be opened. MoreHub verifies staff identity before rendering. */
internal fun notificationDestination(type: String, id: String): NotificationDestination {
    val key = id.trim().takeIf { it.isNotEmpty() }
    return when (type.trim().uppercase()) {
        "NOTICE" -> NotificationDestination(BottomNavTab.NOTICES, noticeId = key)
        "TIMETABLE", "CLASS" -> NotificationDestination(BottomNavTab.TIMETABLE)
        "ASSIGNMENT" -> NotificationDestination(screen = MoreSubScreen.ASSIGNMENTS, assignmentId = key)
        "EXAM" -> NotificationDestination(screen = MoreSubScreen.EXAMS_SYLLABUS)
        "STUDY_MATERIAL", "RESOURCE" -> NotificationDestination(screen = MoreSubScreen.NOTES_PYQ)
        "EVENT", "CLUB" -> NotificationDestination(screen = MoreSubScreen.EVENTS_CLUBS)
        "LOST_FOUND" -> NotificationDestination(screen = MoreSubScreen.LOST_FOUND)
        "ADMIN" -> NotificationDestination(screen = MoreSubScreen.ADMIN_PANEL)
        "ACADEMIC_REVIEW" -> NotificationDestination(screen = MoreSubScreen.ACADEMIC_REVIEW_TASKS)
        "ROLE_REQUEST" -> NotificationDestination(screen = MoreSubScreen.SUPER_ADMIN_ROLES)
        "PROFILE" -> NotificationDestination(screen = MoreSubScreen.PROFILE)
        else -> NotificationDestination(screen = MoreSubScreen.NOTIFICATIONS)
    }
}
