package `in`.campusone.app.ui.navigation

/** Top-level tabs. Ordinal order is the bottom-bar / shortcut (Ctrl+1..5) order. */
enum class BottomNavTab {
    HOME, ATTENDANCE, TIMETABLE, NOTICES, MORE;

    companion object {
        /** Null for out-of-range indices (e.g. a stale shortcut index). */
        fun fromIndex(index: Int): BottomNavTab? = entries.getOrNull(index)
    }
}

/** Sub-screens inside the More hub, including the role-gated admin portals. */
enum class MoreSubScreen {
    HUB,
    CAMPUS_COMMUNITY,
    COMMUNITY,
    NOTIFICATIONS,
    PROFILE,
    SETTINGS,
    NOTES_PYQ,
    ASSIGNMENTS,
    EXAMS_SYLLABUS,
    EVENTS_CLUBS,
    LOST_FOUND,
    DIRECTORY,
    PRIVACY_POLICY,
    ADMIN_PANEL,
    ADMIN_MODERATORS,
    ADMIN_SUBJECTS,
    ADMIN_TIMETABLE,
    ADMIN_NOTICES,
    ADMIN_ASSIGNMENTS,
    ADMIN_EXAMS,
    ADMIN_CLUBS,
    ADMIN_EVENTS,
    ADMIN_LOST_FOUND,
    ADMIN_DIRECTORY,
    ADMIN_MODERATION,
    ACADEMIC_REVIEW_TASKS,
    SUPER_ADMIN,
    SUPER_ADMIN_USERS,
    SUPER_ADMIN_ROLES,
    SUPER_ADMIN_CONTENT,
    SUPER_ADMIN_MODERATION,
    SUPER_ADMIN_SETTINGS,
    SUPER_ADMIN_AUDIT,
    SUPER_ADMIN_ANALYTICS,
    SUPER_ADMIN_ACADEMIC,
    SUPER_ADMIN_MONITOR,
    SUPER_ADMIN_PUSH_TEST,
    SUPER_ADMIN_SECURITY;

    /** Parent for system Back. Admin sections return to ADMIN_PANEL, super-admin to SUPER_ADMIN, rest to HUB. */
    val parent: MoreSubScreen
        get() = when (this) {
            ADMIN_MODERATORS, ADMIN_SUBJECTS, ADMIN_TIMETABLE, ADMIN_NOTICES,
            ADMIN_ASSIGNMENTS, ADMIN_EXAMS, ADMIN_CLUBS, ADMIN_EVENTS,
            ADMIN_LOST_FOUND, ADMIN_DIRECTORY, ADMIN_MODERATION -> ADMIN_PANEL
            SUPER_ADMIN_USERS, SUPER_ADMIN_ROLES, SUPER_ADMIN_CONTENT,
            SUPER_ADMIN_MODERATION, SUPER_ADMIN_SETTINGS, SUPER_ADMIN_AUDIT,
            SUPER_ADMIN_ANALYTICS, SUPER_ADMIN_ACADEMIC, SUPER_ADMIN_MONITOR,
            SUPER_ADMIN_PUSH_TEST, SUPER_ADMIN_SECURITY -> SUPER_ADMIN
            else -> HUB
        }

    /** True for ADMIN_PANEL and every ADMIN_* section (moderator portal). */
    val isAdminSection: Boolean get() = name.startsWith("ADMIN_")

    /** True for SUPER_ADMIN and every SUPER_ADMIN_* section (owner portal). */
    val isSuperAdminSection: Boolean get() = name.startsWith("SUPER_ADMIN")
}
