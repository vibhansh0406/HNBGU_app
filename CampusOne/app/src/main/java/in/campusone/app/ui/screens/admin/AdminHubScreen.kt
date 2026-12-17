package `in`.campusone.app.ui.screens.admin
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1ListRow

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.extendedColors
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
    title: String = "Admin Panel",
    allowedRoutes: Set<String>? = null
) {
    val state = uiState
    val visibleActions = remember(state.identity, allowedRoutes) {
        adminActions.filter { action ->
            (allowedRoutes == null || action.route in allowedRoutes) &&
                (action.route != "USERS" || state.identity.isOwner) &&
                (action.permission == null ||
                    action.permission?.let { state.identity.can(it) } == true ||
                    // The approved Moderator role includes notice publishing. Keep
                    // its entry point visible while the server identity is refreshing;
                    // Supabase RLS remains the final authorization check.
                    (action.route == "NOTICES" && state.profile.role == UserRole.MODERATOR))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    C1IconButton(onClick = onBack, contentDescription = stringResource(R.string.action_back)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(C1Spacing.md)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(C1Spacing.md))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                items(
                    items = visibleActions,
                    key = { it.route }
                ) { action ->
                    C1ListRow(
                        title = stringResource(action.labelRes),
                        leading = {
                            Icon(
                                imageVector = actionIcon(action.route),
                                contentDescription = stringResource(action.labelRes),
                                tint = extendedColors.brandForeground,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        onClick = { onNavigate(action.route) }
                    )
                }
            }
        }
    }
}

private val adminActions = listOf(
    AdminAction(route = "SUBJECTS", labelRes = R.string.admin_hub_subjects, permission = null),
    AdminAction(route = "TIMETABLE", labelRes = R.string.admin_hub_timetable, permission = AdminPermission.MANAGE_TIMETABLE),
    AdminAction(route = "NOTICES", labelRes = R.string.admin_hub_notices, permission = AdminPermission.MANAGE_NOTICES),
    AdminAction(route = "ASSIGNMENTS", labelRes = R.string.admin_hub_assignments, permission = null),
    AdminAction(route = "EXAMS", labelRes = R.string.admin_hub_exams, permission = null),
    AdminAction(route = "CLUBS", labelRes = R.string.admin_hub_clubs, permission = null),
    AdminAction(route = "EVENTS", labelRes = R.string.admin_hub_events, permission = AdminPermission.MANAGE_EVENTS),
    AdminAction(route = "LOST_FOUND", labelRes = R.string.admin_hub_lost_found, permission = null),
    AdminAction(route = "DIRECTORY", labelRes = R.string.admin_hub_directory, permission = null),
    AdminAction(route = "USERS", labelRes = R.string.admin_hub_users, permission = AdminPermission.VIEW_USERS),
    AdminAction(route = "REVIEW", labelRes = R.string.admin_hub_review, permission = AdminPermission.MODERATE_REPORTS),
    AdminAction(route = "HELP", labelRes = R.string.admin_hub_help, permission = null)
)

private data class AdminAction(
    val route: String,
    @androidx.annotation.StringRes val labelRes: Int,
    val permission: AdminPermission?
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
