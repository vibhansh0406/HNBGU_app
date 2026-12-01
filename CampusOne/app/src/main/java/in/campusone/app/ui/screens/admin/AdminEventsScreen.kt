package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.AudienceTargetingSelector
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminEventsScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val canManageEvents = uiState.can(AdminPermission.MANAGE_EVENTS)
    val moderatorCourseId = if (uiState.profile.role == UserRole.MODERATOR) {
        AudienceTarget.moderatorCourseId(uiState.profile)
    } else null
    val canChooseAudience = uiState.profile.role == UserRole.ADMIN ||
        (uiState.profile.role == UserRole.MODERATOR && uiState.profile.isModeratorApproved && moderatorCourseId != null)
    val initialAudienceTarget = if (uiState.profile.role == UserRole.MODERATOR) {
        AudienceTarget.forModerator(uiState.profile)
    } else {
        AudienceTarget.initialFor(uiState.profile)
    }
    val lockedModeratorCampus = if (uiState.profile.role == UserRole.MODERATOR) uiState.profile.collegeName else null

    var showDialog by rememberSaveable { mutableStateOf(false) }
    var clubName by rememberSaveable { mutableStateOf("CampusOne") }
    var category by rememberSaveable { mutableStateOf("TECH") }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var venue by rememberSaveable { mutableStateOf("") }
    var eventDate by rememberSaveable { mutableStateOf("") }
    var audienceTarget by remember(
        uiState.profile.uid,
        uiState.profile.role,
        uiState.profile.moderatorScope,
        uiState.profile.courseId,
        uiState.profile.collegeName
    ) { mutableStateOf(initialAudienceTarget) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Manage Events") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            if (canManageEvents) {
                FloatingActionButton(
                    onClick = {
                        clubName = "CampusOne"
                        category = "TECH"
                        title = ""
                        description = ""
                        venue = ""
                        eventDate = ""
                        audienceTarget = initialAudienceTarget
                        showDialog = true
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Event")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = C1Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            items(uiState.events, key = { it.id }) { event ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(C1Spacing.lg)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${event.clubName} • ${event.category}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extendedColors.brandForeground
                                )
                                Text(
                                    text = "${event.eventDateFormatted} • ${event.venue}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (event.description.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(C1Spacing.xs))
                                    Text(text = event.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                Checkbox(
                                    checked = event.isApproved,
                                    onCheckedChange = { viewModel.approveEvent(event.id) }
                                )
                                IconButton(onClick = { viewModel.deleteEvent(event.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Add Campus Event") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    C1TextField(value = clubName, onValueChange = { clubName = it }, label = "Club / Organizer", singleLine = true)
                    C1TextField(value = title, onValueChange = { title = it }, label = "Event Title", singleLine = true)
                    C1TextField(value = description, onValueChange = { description = it }, label = "Description", singleLine = false)
                    C1TextField(value = venue, onValueChange = { venue = it }, label = "Venue", singleLine = true)
                    C1TextField(value = eventDate, onValueChange = { eventDate = it }, label = "Event Date / Time", singleLine = true)
                    C1TextField(value = category, onValueChange = { category = it }, label = "Category (TECH / CULTURAL / SPORTS / WORKSHOP)", singleLine = true)
                    if (canChooseAudience) {
                        AudienceTargetingSelector(
                            value = audienceTarget,
                            onValueChange = { audienceTarget = it },
                            modifier = Modifier.fillMaxWidth(),
                            lockedCampus = lockedModeratorCampus,
                            lockedCourseId = moderatorCourseId
                        )
                    } else {
                        Text(
                            "Audience: Your assigned academic section",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                C1Button(
                    text = "Publish Event",
                    onClick = {
                        val now = System.currentTimeMillis()
                        val event = CampusEventEntity(
                            id = java.util.UUID.randomUUID().toString(),
                            collegeId = uiState.collegeId,
                            clubId = "club_gdsc_hnbgu",
                            clubName = clubName.ifBlank { "CampusOne" },
                            category = category.ifBlank { "TECH" },
                            title = title.trim(),
                            description = description.trim(),
                            venue = venue.trim(),
                            eventDateFormatted = eventDate.trim(),
                            eventEpochMillis = now,
                            isApproved = true,
                            updatedAtMillis = now,
                            audienceJson = audienceTarget.toJson()
                        )
                        viewModel.saveEvent(event)
                        showDialog = false
                    },
                    intent = C1ButtonIntent.PRIMARY,
                    enabled = title.isNotBlank() && venue.isNotBlank() && eventDate.isNotBlank()
                )
            },
            dismissButton = {
                C1Button(
                    text = "Cancel",
                    onClick = { showDialog = false },
                    intent = C1ButtonIntent.GHOST
                )
            }
        )
    }
}
