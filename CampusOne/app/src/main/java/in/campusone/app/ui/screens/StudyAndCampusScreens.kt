package `in`.campusone.app.ui.screens

import `in`.campusone.app.domain.model.UserRole

internal val LocalInboxCount = androidx.compose.runtime.compositionLocalOf { 0 }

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
    SUPER_ADMIN_MONITOR
}

internal val requestableRoles = listOf(UserRole.CR)

internal val screenParent: Map<MoreSubScreen, MoreSubScreen> = mapOf(
    MoreSubScreen.ADMIN_MODERATORS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_SUBJECTS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_TIMETABLE to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_NOTICES to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_ASSIGNMENTS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_EXAMS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_CLUBS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_EVENTS to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_LOST_FOUND to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_DIRECTORY to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ADMIN_MODERATION to MoreSubScreen.ADMIN_PANEL,
    MoreSubScreen.ACADEMIC_REVIEW_TASKS to MoreSubScreen.HUB,
    MoreSubScreen.SUPER_ADMIN_USERS to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_ROLES to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_CONTENT to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_MODERATION to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_SETTINGS to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_AUDIT to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_ANALYTICS to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_ACADEMIC to MoreSubScreen.SUPER_ADMIN,
    MoreSubScreen.SUPER_ADMIN_MONITOR to MoreSubScreen.SUPER_ADMIN
)
