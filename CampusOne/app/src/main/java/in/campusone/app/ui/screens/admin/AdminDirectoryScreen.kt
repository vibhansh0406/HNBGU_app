package `in`.campusone.app.ui.screens.admin

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState
import `in`.campusone.app.ui.theme.extendedColors
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDirectoryScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val canManageDirectory = uiState.can(AdminPermission.MANAGE_DIRECTORY)
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DirectoryContactEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<DirectoryContactEntity?>(null) }
    var name by remember { mutableStateOf("") }
    var designation by remember { mutableStateOf("") }
    var department by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("IMPORTANT_OFFICE") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var officeHours by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(false) }

    fun beginEdit(contact: DirectoryContactEntity?) {
        editing = contact
        name = contact?.name.orEmpty()
        designation = contact?.designation.orEmpty()
        department = contact?.department.orEmpty()
        category = contact?.category ?: "IMPORTANT_OFFICE"
        phone = contact?.phone.orEmpty()
        email = contact?.email.orEmpty()
        location = contact?.officeLocation.orEmpty()
        officeHours = contact?.officeHours.orEmpty()
        priority = contact?.isEmergencyOrImportant ?: false
        showEditor = true
    }

    val orderedContacts = remember(uiState.directory) {
        uiState.directory.sortedWith(
            compareByDescending<DirectoryContactEntity> {
                it.isEmergencyOrImportant && it.phone.isNotBlank()
            }.thenByDescending { it.phone.isNotBlank() }
                .thenByDescending { it.isEmergencyOrImportant }
                .thenBy { it.department.lowercase() }
                .thenBy { it.name.lowercase() }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Campus Directory") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            if (canManageDirectory) {
                ExtendedFloatingActionButton(
                    onClick = { beginEdit(null) },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Add contact") }
                )
            }
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = uiState.remoteLoading,
            onRefresh = viewModel::refreshRemoteData,
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp)
            ) {
                item {
                    Text(
                        text = "${uiState.directory.size} campus contacts",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (orderedContacts.isEmpty()) {
                    item {
                        Text(
                            "No directory contacts are available yet.",
                            modifier = Modifier.padding(vertical = 24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(orderedContacts, key = { it.id }) { contact ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        contact.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        contact.designation,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        contact.department,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (canManageDirectory) {
                                    Row {
                                        IconButton(onClick = { beginEdit(contact) }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit contact")
                                        }
                                        IconButton(onClick = { deleteTarget = contact }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete contact")
                                        }
                                    }
                                }
                            }
                            Text(contact.officeLocation, style = MaterialTheme.typography.bodySmall)
                            if (contact.phone.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        contact.phone,
                                        color = extendedColors.brandForeground,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            context.startActivity(
                                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone}"))
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = "Call ${contact.name}")
                                    }
                                }
                            } else {
                                Text(
                                    "Phone number not published",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (contact.email.isNotBlank()) {
                                Text(contact.email, style = MaterialTheme.typography.bodySmall)
                            }
                            if (contact.officeHours.isNotBlank()) {
                                Text(
                                    contact.officeHours,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (contact.isEmergencyOrImportant && contact.phone.isNotBlank()) {
                                Text(
                                    "Priority contact",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extendedColors.brandForeground,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(64.dp)) }
            }
        }
    }

    if (showEditor && canManageDirectory) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editing == null) "Add directory contact" else "Edit directory contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(designation, { designation = it }, label = { Text("Designation") }, singleLine = true)
                    OutlinedTextField(department, { department = it }, label = { Text("Department / office") }, singleLine = true)
                    OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text("Published phone number") }, singleLine = true)
                    OutlinedTextField(email, { email = it }, label = { Text("Official email") }, singleLine = true)
                    OutlinedTextField(location, { location = it }, label = { Text("Office / campus location") }, singleLine = true)
                    OutlinedTextField(officeHours, { officeHours = it }, label = { Text("Office hours / note") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = priority, onCheckedChange = { priority = it })
                        Text("Mark as priority / important")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val item = DirectoryContactEntity(
                            id = editing?.id ?: "directory_${UUID.randomUUID()}",
                            collegeId = editing?.collegeId ?: uiState.collegeId,
                            category = category.trim().ifBlank { "FACULTY" },
                            department = department.trim(),
                            name = name.trim(),
                            designation = designation.trim(),
                            phone = phone.trim(),
                            email = email.trim(),
                            officeLocation = location.trim(),
                            officeHours = officeHours.trim(),
                            isEmergencyOrImportant = priority
                        )
                        viewModel.saveDirectoryContact(item)
                        showEditor = false
                    }
                ) { Text("Publish") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { contact ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete contact?") },
            text = { Text("Remove ${contact.name} from the shared campus directory?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteDirectoryContact(contact.id)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}
