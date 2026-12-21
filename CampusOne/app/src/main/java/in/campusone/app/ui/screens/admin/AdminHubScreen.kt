package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.HubGroupCard
import `in`.campusone.app.ui.components.HubRowItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.automirrored.filled.HelpCenter
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.domain.model.UserRole

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHubScreen(
    uiState: AdminViewModel.AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit,
    onManageModerators: () -> Unit,
    onNavigate: (String) -> Unit,
    title: String = stringResource(R.string.admin_panel),
    allowedRoutes: Set<String>? = null
) {
    val identity = uiState.identity
    val approvedModerator = uiState.profile.role == UserRole.MODERATOR && uiState.profile.isModeratorApproved
    val staff = identity.isOwner || (uiState.profile.role == UserRole.ADMIN && identity.permissions.isNotEmpty()) || approvedModerator
    if (!uiState.identityLoaded) {
        C1SkeletonRows(modifier = Modifier.padding(C1Spacing.lg), rows = 3)
        return
    }
    if (!staff || identity.isSuspended || uiState.sessionExpired) {
        Text(stringResource(R.string.owner_denied), Modifier.padding(C1Spacing.lg))
        return
    }
    val visible = adminActions.filter { action ->
        (allowedRoutes == null || action.route in allowedRoutes) &&
            (action.route != "USERS" || identity.isOwner) &&
            (action.permission == null || identity.can(action.permission) ||
                (action.route == "NOTICES" && approvedModerator))
    }
    val scheme = MaterialTheme.colorScheme
    val pad = C1Spacing.pagePadding(windowSize)
    LazyColumn(
        modifier = Modifier.fillMaxSize().c1ScreenBackground(),
        contentPadding = PaddingValues(horizontal = pad, vertical = C1Spacing.md),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)
    ) {
        if (allowedRoutes != null) item("section") { C1SectionHeader(title) }
        if (visible.isEmpty()) item { Text(stringResource(R.string.owner_denied)) }
        if (visible.any { it.route == "NOTICES" }) item("notices") {
            C1SurfaceCard(onClick = { onNavigate("NOTICES") }, containerColor = scheme.primary,
                borderColor = scheme.primary, contentPadding = PaddingValues(C1Spacing.xl)) {
                Icon(Icons.Default.Notifications, null, tint = scheme.onPrimary)
                Text(stringResource(R.string.owner_notices), Modifier.padding(top = C1Spacing.sm),
                    style = MaterialTheme.typography.headlineSmall, color = scheme.onPrimary)
                Text(stringResource(R.string.owner_notice_ops), Modifier.padding(top = C1Spacing.xs),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimary)
            }
        }
        visible.filter { it.route != "NOTICES" }.groupBy { it.group }.forEach { (label, group) ->
            item(key = label) {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    C1SectionHeader(stringResource(label))
                    HubGroupCard(group.map { action ->
                        HubRowItem(stringResource(action.label), icon = actionIcon(action.route)) {
                            onNavigate(action.route)
                        }
                    })
                }
            }
        }
    }
}

private data class AdminAction(val route: String, val label: Int, val group: Int, val permission: AdminPermission? = null)

private val adminActions = listOf(
    AdminAction("NOTICES", R.string.owner_notices, R.string.owner_academic_ops, AdminPermission.MANAGE_NOTICES),
    AdminAction("TIMETABLE", R.string.admin_manage_timetable, R.string.owner_academic_ops, AdminPermission.MANAGE_TIMETABLE),
    AdminAction("SUBJECTS", R.string.admin_manage_subjects, R.string.owner_academic_ops),
    AdminAction("ASSIGNMENTS", R.string.admin_manage_assignments, R.string.owner_academic_ops),
    AdminAction("EXAMS", R.string.admin_manage_exams, R.string.owner_academic_ops),
    AdminAction("CLUBS", R.string.admin_manage_clubs, R.string.owner_campus_ops),
    AdminAction("EVENTS", R.string.admin_manage_events, R.string.owner_campus_ops, AdminPermission.MANAGE_EVENTS),
    AdminAction("LOST_FOUND", R.string.admin_manage_lost_found, R.string.owner_campus_ops),
    AdminAction("DIRECTORY", R.string.admin_manage_directory, R.string.owner_campus_ops),
    AdminAction("USERS", R.string.admin_manage_users, R.string.owner_access_ops, AdminPermission.VIEW_USERS),
    AdminAction("REVIEW", R.string.owner_reports, R.string.owner_access_ops, AdminPermission.MODERATE_REPORTS)
)

private fun actionIcon(route: String) = when (route) {
    "SUBJECTS" -> Icons.Default.School
    "TIMETABLE" -> Icons.Default.Schedule
    "NOTICES" -> Icons.Default.Notifications
    "ASSIGNMENTS" -> Icons.AutoMirrored.Filled.Assignment
    "EXAMS" -> Icons.Default.School
    "CLUBS" -> Icons.Default.Group
    "EVENTS" -> Icons.Default.Group
    "LOST_FOUND" -> Icons.Default.LocationOn
    "DIRECTORY" -> Icons.Default.People
    "USERS" -> Icons.Default.People
    "REVIEW" -> Icons.Default.Policy
    "HELP" -> Icons.AutoMirrored.Filled.HelpCenter
    else -> Icons.AutoMirrored.Filled.HelpCenter
}
