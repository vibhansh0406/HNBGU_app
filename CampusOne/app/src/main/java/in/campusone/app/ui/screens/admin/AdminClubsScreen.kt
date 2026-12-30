package `in`.campusone.app.ui.screens.admin

import `in`.campusone.app.ui.theme.C1Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import `in`.campusone.app.data.local.entity.ClubEntity
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.ui.components.C1TextField
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.theme.extendedColors

@Composable
fun AdminClubsScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val canManage = uiState.identityLoaded && !uiState.sessionExpired && uiState.can(AdminPermission.MANAGE_EVENTS)
    var draft by remember { mutableStateOf<ClubEntity?>(null) }
    var deleting by remember { mutableStateOf<ClubEntity?>(null) }
    Scaffold(
        floatingActionButton = {
            if (canManage) FloatingActionButton(onClick = {
                draft = ClubEntity(id = java.util.UUID.randomUUID().toString(), collegeId = uiState.collegeId,
                    name = "", description = "", category = "OTHER", memberCount = 0, contactEmail = "",
                    socialLink = "", adminUid = uiState.profile.uid, adminName = uiState.profile.name, isApproved = true)
            }) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.adm_add_club)) }
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { padding ->
        StaffList(padding, uiState.clubs.size, uiState.remoteLoading) {
            items(uiState.clubs, key = { it.id }) { club ->
                StaffRecord(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = C1Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Text(club.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(club.category, style = MaterialTheme.typography.bodyMedium, color = extendedColors.brandForeground)
                        Text(stringResource(R.string.adm_club_meta, club.memberCount, club.adminName),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (club.description.isNotBlank()) {
                            Text(club.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (canManage) {
                            Row {
                                PublicationApproval(club.isApproved) { viewModel.approveClub(club.id) }
                                IconButton(onClick = { draft = club }) {
                                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.adm_edit_club))
                                }
                                if (uiState.can(AdminPermission.MODERATE_REPORTS)) {
                                    IconButton(onClick = { deleting = club }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.community_delete))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    draft?.let { club ->
        ClubEditorDialog(initial = club, isEditing = uiState.clubs.any { it.id == club.id },
            viewModel = viewModel, onDismiss = { draft = null })
    }
    deleting?.let { club ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.community_delete)) },
            text = { Text(stringResource(R.string.adm_club_delete_confirm, club.name)) },
            confirmButton = { TextButton(onClick = { viewModel.deleteClub(club.id); deleting = null }) { Text(stringResource(R.string.community_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
fun ClubEditorDialog(initial: ClubEntity, isEditing: Boolean, viewModel: AdminViewModel, onDismiss: () -> Unit) {
    var draft by remember(initial.id) { mutableStateOf(initial) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val club = draft
        AlertDialog(
            onDismissRequest = { if (!saving) onDismiss() },
            title = { Text(stringResource(if (isEditing) R.string.adm_edit_club else R.string.adm_add_club)) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    C1TextField(value = club.name, onValueChange = { draft = club.copy(name = it) }, label = stringResource(R.string.adm_club_name), singleLine = true)
                    C1TextField(value = club.category, onValueChange = { draft = club.copy(category = it) }, label = stringResource(R.string.adm_club_category), singleLine = true)
                    C1TextField(value = club.description, onValueChange = { draft = club.copy(description = it) }, label = stringResource(R.string.campus_field_description), singleLine = false)
                    C1TextField(value = club.contactEmail, onValueChange = { draft = club.copy(contactEmail = it) }, label = stringResource(R.string.adm_club_email), singleLine = true)
                    if (failed) Text(stringResource(R.string.campus_mutation_failed), color = MaterialTheme.colorScheme.error)
                    C1TextField(value = club.socialLink, onValueChange = { draft = club.copy(socialLink = it) }, label = stringResource(R.string.adm_club_link), singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = !saving && club.name.isNotBlank() && club.category.isNotBlank(), onClick = {
                    saving = true
                    failed = false
                    viewModel.saveClub(club.copy(name = club.name.trim(), category = club.category.trim().uppercase(),
                        updatedAtMillis = System.currentTimeMillis())) { ok ->
                        saving = false
                        if (ok) onDismiss() else failed = true
                    }
                }) { Text(stringResource(if (saving) R.string.campus_saving else R.string.adm_club_save)) }
            },
            dismissButton = { TextButton(enabled = !saving, onClick = { onDismiss() }) { Text(stringResource(R.string.action_cancel)) } }
        )
}
