package `in`.campusone.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import `in`.campusone.app.data.local.entity.ClubEntity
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
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.viewmodel.AdminViewModel.AdminUiState

@Composable
fun AdminEventsScreen(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val canManage = uiState.identityLoaded && !uiState.sessionExpired && uiState.can(AdminPermission.MANAGE_EVENTS)
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CampusEventEntity?>(null) }
    var deleting by remember { mutableStateOf<CampusEventEntity?>(null) }
    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (canManage) FloatingActionButton(onClick = { editing = null; showDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.adm_add_event))
            }
        }
    ) { padding ->
        StaffList(padding, uiState.events.size, uiState.remoteLoading) {
            items(uiState.events, key = { it.id }) { event ->
                StaffRecord(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(vertical = C1Spacing.md),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(listOf(event.clubName, event.category).filter { it.isNotBlank() }.joinToString(" · "),
                            color = extendedColors.brandForeground)
                        Text("${event.eventDateFormatted} · ${event.venue}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (event.description.isNotBlank()) Text(event.description)
                        if (canManage) Row(verticalAlignment = Alignment.CenterVertically) {
                            PublicationApproval(event.isApproved) { viewModel.approveEvent(event.id) }
                            IconButton(onClick = { editing = event; showDialog = true }) {
                                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.campus_edit_event))
                            }
                            if (uiState.can(AdminPermission.MODERATE_REPORTS)) {
                                IconButton(onClick = { deleting = event }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.community_delete))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showDialog && canManage) {
        CampusEventEditorDialog(uiState, viewModel, initial = editing, onDismiss = { showDialog = false })
    }
    deleting?.let { event ->
        AlertDialog(onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.community_delete)) },
            text = { Text(stringResource(R.string.campus_delete_event_confirm, event.title)) },
            confirmButton = { TextButton(onClick = { viewModel.deleteEvent(event.id); deleting = null }) { Text(stringResource(R.string.community_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
}

/** One event editor for the campus feed and staff manager. Organizer is a real club ID, or an explicit campus event. */
@Composable
fun CampusEventEditorDialog(
    uiState: AdminUiState,
    viewModel: AdminViewModel,
    initial: CampusEventEntity? = null,
    initialClubId: String = "",
    onDismiss: () -> Unit
) {
    val clubs = uiState.clubs.filter { it.isApproved && !it.isFlagged && it.collegeId == uiState.collegeId }
    val timezone = java.time.ZoneId.of("Asia/Kolkata")
    val formatter = java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
        .withResolverStyle(java.time.format.ResolverStyle.STRICT)
    val id = rememberSaveable { initial?.id ?: java.util.UUID.randomUUID().toString() }
    var clubId by rememberSaveable { mutableStateOf(initial?.clubId ?: initialClubId) }
    var expanded by remember { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(initial?.category ?: "OTHER") }
    var description by rememberSaveable { mutableStateOf(initial?.description.orEmpty()) }
    var venue by rememberSaveable { mutableStateOf(initial?.venue.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(initial?.let {
        java.time.Instant.ofEpochMilli(it.eventEpochMillis).atZone(timezone).format(formatter)
    }.orEmpty()) }
    var audience by remember { mutableStateOf(AudienceTarget.fromJson(initial?.audienceJson) ?:
        AudienceTarget(isEntireUniversity = true)) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val epoch = runCatching { java.time.LocalDateTime.parse(date.trim(), formatter).atZone(timezone).toInstant().toEpochMilli() }.getOrNull()
    val generalLabel = stringResource(R.string.campus_general_event)
    val selectedClub = clubs.firstOrNull { it.id == clubId }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(if (initial == null) R.string.adm_add_event else R.string.campus_edit_event)) },
        text = {
            Column(Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text(stringResource(R.string.adm_field_club), style = MaterialTheme.typography.labelLarge)
                OutlinedButton(onClick = { expanded = true }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                    Text(if (clubId.isBlank()) generalLabel else selectedClub?.name ?: stringResource(R.string.campus_choose_organizer))
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text(generalLabel) }, onClick = { clubId = ""; expanded = false })
                    clubs.forEach { club ->
                        DropdownMenuItem(text = { Text(club.name) }, onClick = { clubId = club.id; expanded = false })
                    }
                }
                C1TextField(value = title, onValueChange = { title = it }, label = stringResource(R.string.adm_field_event_title), enabled = !saving)
                C1TextField(value = description, onValueChange = { description = it }, label = stringResource(R.string.campus_field_description), singleLine = false, enabled = !saving)
                C1TextField(value = venue, onValueChange = { venue = it }, label = stringResource(R.string.campus_field_venue), enabled = !saving)
                C1TextField(value = date, onValueChange = { date = it }, label = stringResource(R.string.campus_event_datetime_ist),
                    isError = date.isNotBlank() && epoch == null, enabled = !saving)
                CampusCategorySelector(value = category, onChange = { category = it }, enabled = !saving)
                AudienceTargetingSelector(value = audience, onValueChange = { if (!saving) audience = it },
                    modifier = Modifier.fillMaxWidth(), lockedCampus = null, lockedCourseId = null)
                if (failed) Text(stringResource(R.string.campus_mutation_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && title.isNotBlank() && venue.isNotBlank() &&
                epoch != null && (initial != null || epoch > System.currentTimeMillis()) &&
                (clubId.isBlank() || selectedClub != null) && audience.isValid(), onClick = {
                val eventEpoch = epoch ?: return@TextButton
                saving = true
                failed = false
                val base = initial ?: CampusEventEntity(id = id, collegeId = uiState.collegeId, clubId = clubId,
                    clubName = selectedClub?.name.orEmpty(), title = "", description = "", venue = "",
                    eventDateFormatted = "", eventEpochMillis = eventEpoch)
                val event = base.copy(clubId = clubId, clubName = selectedClub?.name.orEmpty(),
                    category = category.trim().uppercase(java.util.Locale.ROOT).ifBlank { "OTHER" },
                    title = title.trim(), description = description.trim(), venue = venue.trim(),
                    eventDateFormatted = date.trim(), eventEpochMillis = eventEpoch, isApproved = true,
                    updatedAtMillis = System.currentTimeMillis(), audienceJson = audience.toJson())
                viewModel.saveEvent(event) { ok -> saving = false; if (ok) onDismiss() else failed = true }
            }) { Text(stringResource(if (saving) R.string.campus_saving else R.string.adm_publish_event)) }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
fun CampusCategorySelector(value: String, onChange: (String) -> Unit, enabled: Boolean = true) {
    val categories = listOf("TECH" to R.string.campus_category_tech, "CULTURAL" to R.string.campus_category_cultural,
        "SPORTS" to R.string.campus_category_sports, "LITERARY" to R.string.campus_category_literary,
        "SOCIAL" to R.string.campus_category_social, "WORKSHOP" to R.string.campus_category_workshop,
        "OTHER" to R.string.campus_category_other)
    var expanded by remember { mutableStateOf(false) }
    Text(stringResource(R.string.adm_field_category_event), style = MaterialTheme.typography.labelLarge)
    OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        val label = categories.firstOrNull { it.first == value }?.second
        Text(if (label != null) stringResource(label) else value)
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        categories.forEach { (key, label) ->
            DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { onChange(key); expanded = false })
        }
    }
}
