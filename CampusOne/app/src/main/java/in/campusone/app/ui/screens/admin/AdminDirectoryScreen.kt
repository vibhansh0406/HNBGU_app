package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.theme.C1Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import `in`.campusone.app.ui.theme.extendedColors

@Composable
fun AdminDirectoryScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val canManage = uiState.identity.isSuperAdmin ||
        (uiState.profile.role == UserRole.ADMIN && uiState.can(AdminPermission.MODERATE_REPORTS))
    var draft by remember { mutableStateOf<DirectoryContactEntity?>(null) }
    var deleting by remember { mutableStateOf<DirectoryContactEntity?>(null) }
    var saving by remember { mutableStateOf(false) }
    Scaffold(
        floatingActionButton = {
            if (canManage) FloatingActionButton(onClick = {
                draft = DirectoryContactEntity(id = java.util.UUID.randomUUID().toString(), collegeId = uiState.collegeId,
                    name = "", department = "", designation = "", phone = "", email = "", officeLocation = "", officeHours = "")
            }) { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.adm_directory_add)) }
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)
    ) { padding ->
        StaffList(padding, uiState.directory.size, uiState.remoteLoading) {
            items(uiState.directory, key = { it.id }) { contact ->
                StaffRecord(modifier = Modifier.fillMaxWidth()) {
                    SelectionContainer {
                        Column(Modifier.padding(vertical = C1Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                            Text(contact.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            val role = listOf(contact.designation, contact.department)
                                .filter(String::isNotBlank).joinToString(" · ")
                            if (role.isNotEmpty()) Text(role, style = MaterialTheme.typography.bodyMedium)
                            if (contact.officeLocation.isNotBlank()) Text(contact.officeLocation,
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (contact.phone.isNotBlank()) Text(contact.phone,
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = extendedColors.brandForeground)
                            if (contact.email.isNotBlank()) Text(contact.email, style = MaterialTheme.typography.bodyMedium)
                            if (canManage) Row {
                                IconButton(onClick = { draft = contact }) { Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.adm_directory_edit)) }
                                IconButton(onClick = { deleting = contact }) { Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.community_delete)) }
                            }
                        }
                    }
                }
            }
        }
    }

    draft?.let { contact ->
        AlertDialog(
            onDismissRequest = { if (!saving) draft = null },
            title = { Text(stringResource(if (uiState.directory.any { it.id == contact.id }) R.string.adm_directory_edit else R.string.adm_directory_add)) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    C1TextField(value = contact.name, onValueChange = { draft = contact.copy(name = it) }, label = stringResource(R.string.adm_directory_name))
                    C1TextField(value = contact.category, onValueChange = { draft = contact.copy(category = it) }, label = stringResource(R.string.adm_club_category))
                    C1TextField(value = contact.department, onValueChange = { draft = contact.copy(department = it) }, label = stringResource(R.string.adm_directory_department))
                    C1TextField(value = contact.designation, onValueChange = { draft = contact.copy(designation = it) }, label = stringResource(R.string.adm_directory_designation))
                    C1TextField(value = contact.phone, onValueChange = { draft = contact.copy(phone = it) }, label = stringResource(R.string.adm_directory_phone))
                    C1TextField(value = contact.email, onValueChange = { draft = contact.copy(email = it) }, label = stringResource(R.string.adm_club_email))
                    C1TextField(value = contact.officeLocation, onValueChange = { draft = contact.copy(officeLocation = it) }, label = stringResource(R.string.adm_directory_location))
                    C1TextField(value = contact.officeHours, onValueChange = { draft = contact.copy(officeHours = it) }, label = stringResource(R.string.adm_directory_hours))
                }
            },
            confirmButton = { TextButton(enabled = !saving && contact.name.isNotBlank(), onClick = {
                saving = true
                viewModel.saveDirectoryContact(contact.copy(name = contact.name.trim())) { ok ->
                    saving = false
                    if (ok) draft = null
                }
            }) { Text(stringResource(R.string.adm_directory_save)) } },
            dismissButton = { TextButton(enabled = !saving, onClick = { draft = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
    deleting?.let { contact ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.community_delete)) },
            text = { Text(stringResource(R.string.adm_directory_delete, contact.name)) },
            confirmButton = { TextButton(onClick = { viewModel.deleteDirectoryContact(contact.id); deleting = null }) { Text(stringResource(R.string.community_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}
