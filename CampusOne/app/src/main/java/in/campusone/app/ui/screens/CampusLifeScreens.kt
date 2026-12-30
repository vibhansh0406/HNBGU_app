package `in`.campusone.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.ClubEntity
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.local.entity.LostFoundEntity
import `in`.campusone.app.domain.model.EventRsvpStatus
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.LostFoundMatcher
import `in`.campusone.app.ui.components.C1AppBar
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1FilterChip
import `in`.campusone.app.ui.components.C1LiquidToggleChip
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState

// ============================================================================
// EVENTS & CLUBS SCREEN
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsAndClubsScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Events, 1 = Clubs
    var showCreateEventDialog by remember { mutableStateOf(false) }

    val canCreateEvents = uiState.profile.role == UserRole.CR ||
        uiState.profile.role == UserRole.ADMIN ||
        uiState.profile.role == UserRole.MODERATOR

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            C1AppBar(
                title = stringResource(R.string.campus_events_title),
                onBack = { }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0 && canCreateEvents) {
                FloatingActionButton(onClick = { showCreateEventDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.campus_event_create))
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier
            .fillMaxSize()
            
            .padding(innerPadding)
        ) {
            Column(Modifier.fillMaxSize()) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(stringResource(R.string.adm_events_tab)) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(stringResource(R.string.adm_clubs_tab)) })
                }
            when (selectedTab) {
                0 -> EventsList(
                    events = uiState.events.filter { it.isApproved && !it.isFlagged },
                    onRsvp = { event, status -> viewModel.updateEventRsvp(event.id, status) }
                )
                else -> ClubsList(
                    clubs = uiState.clubs.filter { it.isApproved && !it.isFlagged },
                    onToggleFollow = { club, follow -> viewModel.toggleFollowClub(club.id, follow) }
                )
            }
            }
        }
    }

    if (showCreateEventDialog) {
        CreateEventDialog(
            clubs = uiState.clubs.filter { it.isApproved },
            onDismiss = { showCreateEventDialog = false },
            onCreate = { clubId, clubName, category, title, desc, venue, dateFormatted, daysFromNow ->
                viewModel.createClubEvent(clubId, clubName, category, title, desc, venue, dateFormatted, daysFromNow)
                showCreateEventDialog = false
            }
        )
    }
}

@Composable
private fun EventsList(
    events: List<CampusEventEntity>,
    onRsvp: (CampusEventEntity, EventRsvpStatus) -> Unit
) {
    if (events.isEmpty()) {
        C1EmptyState(
            icon = Icons.Default.Event,
            title = stringResource(R.string.campus_events_empty_title),
            message = stringResource(R.string.campus_events_empty_hint)
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(C1Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        items(events, key = { it.id }) { event ->
            C1SurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(C1Spacing.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Event, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.width(C1Spacing.sm))
                        Text(event.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                    Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(event.clubName, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(C1Spacing.xs))
                    Text(event.description, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                    Text("Venue: ${event.venue} | ${event.eventDateFormatted}", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        C1LiquidToggleChip(
                            label = stringResource(R.string.campus_events_going_label, event.goingCount),
                            selected = event.myRsvpStatus == "GOING",
                            onClick = {
                                onRsvp(event, if (event.myRsvpStatus == "GOING") EventRsvpStatus.NONE else EventRsvpStatus.GOING)
                            }
                        )
                        C1LiquidToggleChip(
                            label = stringResource(R.string.campus_events_interested_label, event.interestedCount),
                            selected = event.myRsvpStatus == "INTERESTED",
                            onClick = {
                                onRsvp(event, if (event.myRsvpStatus == "INTERESTED") EventRsvpStatus.NONE else EventRsvpStatus.INTERESTED)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClubsList(
    clubs: List<ClubEntity>,
    onToggleFollow: (ClubEntity, Boolean) -> Unit
) {
    if (clubs.isEmpty()) {
        C1EmptyState(
            icon = Icons.Default.Group,
            title = stringResource(R.string.campus_clubs_empty_title),
            message = stringResource(R.string.campus_clubs_empty_hint)
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(C1Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        items(clubs, key = { it.id }) { club ->
            C1SurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(C1Spacing.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(club.logoEmojiOrUrl, style = MaterialTheme.typography.headlineMedium)
                        Spacer(modifier = Modifier.width(C1Spacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(club.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("${club.category} • ${club.memberCount} members", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                    Text(club.description, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                    Text(club.contactEmail, style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        C1FilterChip(
                            label = if (club.isFollowedByMe) "Following" else "Follow",
                            selected = club.isFollowedByMe,
                            onClick = { onToggleFollow(club, !club.isFollowedByMe) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateEventDialog(
    clubs: List<ClubEntity>,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, String, String, String, Int) -> Unit
) {
    var clubIndex by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("TECH") }
    var daysFromNow by remember { mutableStateOf("7") }
    val days = daysFromNow.toIntOrNull()?.takeIf { it > 0 } ?: 7
    val daysLabel = pluralStringResource(R.plurals.event_in_days, days, days)

    C1Dialog(
        title = stringResource(R.string.campus_event_propose),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_create),
        onConfirm = {
            if (clubs.isNotEmpty() && title.isNotBlank() && venue.isNotBlank()) {
                val club = clubs[clubIndex.coerceIn(0, clubs.lastIndex)]
                onCreate(club.id, club.name, category.uppercase(), title.trim(), desc.trim(), venue.trim(), daysLabel, days)
            }
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                if (clubs.isEmpty()) {
                    Text("No approved clubs available.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Club: ${clubs[clubIndex.coerceIn(0, clubs.lastIndex)].name}", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { clubIndex = (clubIndex + 1) % clubs.size }) { Text("Switch club") }
                }
                C1TextField(
                    value = title,
                    onValueChange = { title = it },
                    label = stringResource(R.string.campus_field_event_title),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = stringResource(R.string.campus_field_description),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(
                    value = venue,
                    onValueChange = { venue = it },
                    label = stringResource(R.string.campus_field_venue),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(
                    value = category,
                    onValueChange = { category = it },
                    label = stringResource(R.string.campus_field_category_examples),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(
                    value = daysFromNow,
                    onValueChange = { daysFromNow = it },
                    label = stringResource(R.string.campus_field_days_from_now),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(C1Spacing.md))
            }
        }
    )
}

// ============================================================================
// LOST & FOUND SCREEN
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LostAndFoundScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel
) {
    var selectedType by rememberSaveable { mutableStateOf("ALL") } // ALL / LOST / FOUND
    var showAddDialog by remember { mutableStateOf(false) }
    var claimItem by remember { mutableStateOf<LostFoundEntity?>(null) }

    val items = uiState.lostFoundItems
        .filter { !it.isArchived && !it.isHidden && !it.isFlagged }
        .filter { selectedType == "ALL" || it.type == selectedType }
    val myLostItems = items.filter {
        it.type == "LOST" && it.posterUid == uiState.profile.uid
    }
    val possibleMatchIds = remember(items, uiState.profile.uid) {
        myLostItems.flatMap { LostFoundMatcher.matches(it, items) }
            .map { it.item.id }
            .toSet()
    }
    val orderedItems = items.sortedWith(
        compareByDescending<LostFoundEntity> { it.id in possibleMatchIds }
            .thenByDescending { it.createdAtMillis }
    )

    Scaffold(
        topBar = {
            C1AppBar(
                title = stringResource(R.string.campus_lost_found_title),
                onBack = { }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.campus_report_item))
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier
            .fillMaxSize()
            
            .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = C1Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
            ) {
                listOf("ALL", "LOST", "FOUND").forEach { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type) }
                    )
                }
            }
            val myPendingClaims = uiState.contactRequests.filter { req ->
                req.status == "PENDING" && uiState.lostFoundItems.any {
                    it.id == req.itemId && it.posterUid == uiState.profile.uid
                }
            }
            if (myPendingClaims.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.campus_claims_header),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm)
                )
                myPendingClaims.forEach { req ->
                    C1SurfaceCard(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = C1Spacing.lg, vertical = C1Spacing.xs),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Column(modifier = Modifier.padding(C1Spacing.md)) {
                            Text(
                                text = stringResource(R.string.campus_claim_request_from, req.requesterName),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                C1Button(text = stringResource(R.string.campus_claim_accept), onClick = { viewModel.respondToClaimRequest(req, true) }, intent = C1ButtonIntent.PRIMARY)
                                C1Button(text = stringResource(R.string.campus_ignore), onClick = { viewModel.respondToClaimRequest(req, false) }, intent = C1ButtonIntent.GHOST)
                            }
                        }
                    }
                }
            }
            val myRequests = uiState.contactRequests.filter {
                it.requesterUid == uiState.profile.uid
            }
            if (myRequests.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.lost_found_my_requests),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm)
                )
                myRequests.forEach { req ->
                    C1SurfaceCard(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = C1Spacing.lg, vertical = C1Spacing.xs),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(modifier = Modifier.padding(C1Spacing.md)) {
                            Text(
                                text = req.itemTitle,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = when (req.status) {
                                    "ACCEPTED" -> stringResource(
                                        R.string.lost_found_claim_accepted,
                                        req.revealedContactInfo.orEmpty()
                                    )
                                    "IGNORED" -> stringResource(R.string.lost_found_claim_ignored)
                                    else -> stringResource(R.string.lost_found_claim_pending)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (items.isEmpty()) {
                C1EmptyState(
                    icon = Icons.Default.Search,
                    title = stringResource(R.string.lost_found_empty_title),
                    message = stringResource(R.string.lost_found_empty_hint)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(C1Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    items(orderedItems, key = { it.id }) { item ->
                        C1SurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Column(modifier = Modifier.padding(C1Spacing.lg)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = item.type,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (item.type == "LOST") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(C1Spacing.sm))
                                    Text(item.category, style = MaterialTheme.typography.labelSmall)
                                    if (item.id in possibleMatchIds) {
                                        Spacer(modifier = Modifier.width(C1Spacing.sm))
                                        C1StatusChip(
                                            text = stringResource(R.string.lost_found_possible_match),
                                            tone = C1Tone.SUCCESS
                                        )
                                    }
                                    if (item.isResolved) {
                                        Spacer(modifier = Modifier.width(C1Spacing.sm))
                                        Text("Resolved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                    }
                                }
                                Spacer(modifier = Modifier.height(C1Spacing.sm))
                                Text(item.itemTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(item.description, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                                if (!item.photoUri.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                                    AsyncImage(
                                        model = item.photoUri,
                                        contentDescription = stringResource(R.string.lost_found_item_photo_desc, item.itemTitle),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                                Spacer(modifier = Modifier.height(C1Spacing.xs))
                                Text("Location: ${item.location} | ${item.dateFormatted}", style = MaterialTheme.typography.bodySmall)
                                Text("Posted by ${item.posterName}", style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(C1Spacing.sm))
                                Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                    if (!item.isResolved) {
                                        C1Button(text = stringResource(R.string.campus_claim_action), onClick = { claimItem = item }, intent = C1ButtonIntent.OUTLINED)
                                        if (item.posterUid == uiState.profile.uid) {
                                            C1Button(text = stringResource(R.string.campus_mark_resolved), onClick = { viewModel.resolveLostFound(item.id) }, intent = C1ButtonIntent.DANGER)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddLostFoundDialog(
            onDismiss = { showAddDialog = false },
            onSubmit = { type, category, title, desc, location, contact, photoUri ->
                viewModel.addLostFound(type, category, title, desc, location, contact, photoUri)
                showAddDialog = false
            }
        )
    }

    claimItem?.let { item ->
        ClaimRequestDialog(
            item = item,
            onDismiss = { claimItem = null },
            onSubmit = { message ->
                viewModel.sendClaimRequest(item, message)
                claimItem = null
            }
        )
    }
}

@Composable
private fun AddLostFoundDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, String, String, String, String?) -> Unit
) {
    var type by remember { mutableStateOf("LOST") }
    var category by remember { mutableStateOf("ELECTRONICS") }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<String?>(null) }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) photoUri = uri.toString() }

    C1Dialog(
        title = stringResource(R.string.campus_report_item),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_submit),
        onConfirm = {
            if (title.isNotBlank() && location.isNotBlank() && contact.isNotBlank()) {
                onSubmit(type, category.uppercase(), title.trim(), desc.trim(), location.trim(), contact.trim(), photoUri)
            }
        },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    listOf("LOST", "FOUND").forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                    }
                }
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(value = category, onValueChange = { category = it }, label = stringResource(R.string.notice_composer_category), modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(value = title, onValueChange = { title = it }, label = stringResource(R.string.campus_field_item_title), modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(value = desc, onValueChange = { desc = it }, label = stringResource(R.string.campus_field_description), modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(value = location, onValueChange = { location = it }, label = stringResource(R.string.campus_field_location), modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                C1TextField(value = contact, onValueChange = { contact = it }, label = stringResource(R.string.campus_field_contact_private), modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(C1Spacing.sm))
                photoUri?.let { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = stringResource(R.string.lost_found_selected_photo_desc),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                C1Button(
                    text = stringResource(
                        if (photoUri == null) R.string.lost_found_add_photo else R.string.lost_found_change_photo
                    ),
                    onClick = { photoPicker.launch("image/*") },
                    intent = C1ButtonIntent.GHOST
                )
                Spacer(modifier = Modifier.height(C1Spacing.md))
            }
        }
    )
}

@Composable
private fun ClaimRequestDialog(
    item: LostFoundEntity,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var message by remember { mutableStateOf("") }

    C1Dialog(
        title = stringResource(R.string.campus_contact_title, item.posterName),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.campus_send_request),
        onConfirm = { if (message.isNotBlank()) onSubmit(message.trim()) },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text(
                    stringResource(R.string.campus_claim_privacy_note, item.posterName),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(C1Spacing.md))
                C1TextField(
                    value = message,
                    onValueChange = { message = it },
                    label = stringResource(R.string.campus_claim_message_label),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(C1Spacing.md))
            }
        }
    )
}

// ============================================================================
// CAMPUS DIRECTORY SCREEN
// ============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampusDirectoryScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") }
    var correctionContact by remember { mutableStateOf<DirectoryContactEntity?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val contacts = uiState.directoryContacts
        .filter { selectedCategory == "ALL" || it.category == selectedCategory }
        .filter {
            searchQuery.isBlank() ||
                it.name.contains(searchQuery, ignoreCase = true) ||
                it.department.contains(searchQuery, ignoreCase = true) ||
                it.designation.contains(searchQuery, ignoreCase = true)
        }

    val categories = listOf(
        "ALL", "IMPORTANT_OFFICE", "FACULTY", "DEPARTMENT",
        "FACILITY", "CAMPUS", "EMERGENCY", "HOSTEL_MEDICAL"
    )

    Scaffold(
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                C1AppBar(title = stringResource(R.string.campus_directory_title), onBack = { })
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    C1TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = stringResource(R.string.campus_directory_search),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        modifier = Modifier
                            .widthIn(max = 900.dp)
                            .fillMaxWidth()
                            .padding(horizontal = C1Spacing.lg)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 900.dp)
                    .fillMaxWidth()
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = C1Spacing.lg,
                    vertical = C1Spacing.sm
                ),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
            ) {
                // Compact source shortcuts replace the tall banner. The whole page,
                // including this row, remains inside the same scroll container.
                item(key = "official_sources") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Text(
                                "HNBGU sources",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        item {
                            TextButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hnbgu.ac.in/index.php/srinagar-campus")))
                            }) { Text("Departments") }
                        }
                        item {
                            TextButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://hnbgu.ac.in/rti-list-of-officers")))
                            }) { Text("Officers") }
                        }
                        item {
                            TextButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://library.hnbgu.ac.in/pages.pl?p=elibrary")))
                            }) { Text("E-Library") }
                        }
                    }
                }
                item(key = "directory_categories") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                    ) {
                        items(categories, key = { it }) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(if (cat == "ALL") "All" else cat.replace('_', ' ')) }
                            )
                        }
                    }
                }
                if (contacts.isEmpty()) {
                    item(key = "directory_empty") {
                        C1EmptyState(
                            icon = Icons.Default.Search,
                            title = stringResource(R.string.directory_empty_title),
                            message = stringResource(R.string.directory_empty_hint),
                            compact = true
                        )
                    }
                } else {
                    items(contacts, key = { it.id }) { contact ->
                        C1SurfaceCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Column(modifier = Modifier.padding(C1Spacing.lg)) {
                                Text(contact.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${contact.designation}, ${contact.department}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(modifier = Modifier.height(C1Spacing.xs))
                                Text("Office: ${contact.officeLocation}", style = MaterialTheme.typography.bodySmall)
                                if (contact.officeHours.isNotBlank()) {
                                    Text(
                                        contact.officeHours,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (contact.phone.isNotBlank() || contact.email.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(C1Spacing.sm))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (contact.phone.isNotBlank()) {
                                            C1Button(
                                                text = stringResource(R.string.campus_action_call),
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phone}"))
                                                        )
                                                    }
                                                },
                                                icon = { Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                            )
                                        }
                                        if (contact.email.isNotBlank()) {
                                            C1Button(
                                                text = stringResource(R.string.campus_action_email),
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(
                                                            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${contact.email}"))
                                                        )
                                                    }
                                                },
                                                intent = C1ButtonIntent.OUTLINED,
                                                icon = { Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                            )
                                        }
                                    }
                                }
                                C1Button(
                                    text = stringResource(R.string.campus_suggest_correction_action),
                                    onClick = { correctionContact = contact },
                                    intent = C1ButtonIntent.GHOST,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    correctionContact?.let { contact ->
        SuggestCorrectionDialog(
            contact = contact,
            onDismiss = { correctionContact = null },
            onSubmit = { change ->
                viewModel.submitDirectoryCorrection(contact.id, contact.name, change)
                correctionContact = null
            }
        )
    }
}

@Composable
private fun SuggestCorrectionDialog(
    contact: DirectoryContactEntity,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var change by remember { mutableStateOf("") }

    C1Dialog(
        title = stringResource(R.string.campus_suggest_correction_action),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.action_submit),
        onConfirm = { if (change.isNotBlank()) onSubmit(change.trim()) },
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text("For: ${contact.name}", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(C1Spacing.md))
                C1TextField(
                    value = change,
                    onValueChange = { change = it },
                    label = stringResource(R.string.campus_field_proposed_change),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(C1Spacing.md))
            }
        }
    )
}

// ============================================================================
// SHARED HELPERS
// ============================================================================