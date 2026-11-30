package `in`.campusone.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.screens.MoreSubScreen

/**
 * Student-level destinations only. Admin, moderator and super-admin screens are
 * deliberately absent: privileged routes stay behind the role-gated More hub.
 */
@Composable
fun rememberAppCommands(
    showShortcuts: Boolean,
    onTab: (Int) -> Unit,
    onMore: (MoreSubScreen) -> Unit
): List<C1Command> {
    val go = stringResource(R.string.cmd_group_go)
    val study = stringResource(R.string.cmd_group_study)
    val campus = stringResource(R.string.cmd_group_campus)
    val account = stringResource(R.string.cmd_group_account)
    fun key(n: Int) = if (showShortcuts) "Ctrl+$n" else null
    return listOf(
        C1Command("tab_home", stringResource(R.string.nav_home), go, Icons.Filled.Home, "dashboard today next class", key(1)) { onTab(0) },
        C1Command("tab_attendance", stringResource(R.string.nav_attendance), go, Icons.Filled.CheckCircle, "bunk present absent percentage safe", key(2)) { onTab(1) },
        C1Command("tab_timetable", stringResource(R.string.nav_timetable), go, Icons.Filled.Schedule, "schedule class routine period", key(3)) { onTab(2) },
        C1Command("tab_notices", stringResource(R.string.nav_notices), go, Icons.Filled.Campaign, "announcement circular board", key(4)) { onTab(3) },
        C1Command("more_notes", stringResource(R.string.cmd_notes), study, Icons.Filled.Description, "pdf study material pyq papers previous year") { onMore(MoreSubScreen.NOTES_PYQ) },
        C1Command("more_assignments", stringResource(R.string.cmd_assignments), study, Icons.AutoMirrored.Filled.Assignment, "homework deadline submission") { onMore(MoreSubScreen.ASSIGNMENTS) },
        C1Command("more_exams", stringResource(R.string.cmd_exams), study, Icons.Filled.Quiz, "exam date syllabus datesheet") { onMore(MoreSubScreen.EXAMS_SYLLABUS) },
        C1Command("more_community", stringResource(R.string.cmd_community), campus, Icons.Filled.Forum, "feed posts discussion") { onMore(MoreSubScreen.COMMUNITY) },
        C1Command("more_events", stringResource(R.string.cmd_events), campus, Icons.Filled.Event, "club fest meetup") { onMore(MoreSubScreen.EVENTS_CLUBS) },
        C1Command("more_lostfound", stringResource(R.string.cmd_lostfound), campus, Icons.Filled.Search, "lost found missing") { onMore(MoreSubScreen.LOST_FOUND) },
        C1Command("more_directory", stringResource(R.string.cmd_directory), campus, Icons.Filled.Contacts, "hod phone contact helpline proctor") { onMore(MoreSubScreen.DIRECTORY) },
        C1Command("more_notifications", stringResource(R.string.cmd_notifications), account, Icons.Filled.Notifications, "alerts inbox bell") { onMore(MoreSubScreen.NOTIFICATIONS) },
        C1Command("more_profile", stringResource(R.string.cmd_profile), account, Icons.Filled.Person, "account name course semester section") { onMore(MoreSubScreen.PROFILE) },
        C1Command("more_settings", stringResource(R.string.cmd_settings), account, Icons.Filled.Settings, "theme dark language hindi reminders") { onMore(MoreSubScreen.SETTINGS) },
        C1Command("more_privacy", stringResource(R.string.cmd_privacy), account, Icons.Filled.Lock, "policy data") { onMore(MoreSubScreen.PRIVACY_POLICY) }
    )
}
