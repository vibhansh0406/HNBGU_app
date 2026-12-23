package `in`.campusone.app.ui.screens

import `in`.campusone.app.R
import `in`.campusone.app.ui.theme.c1ScreenBackground
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.ClubEntity
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.local.entity.LostFoundEntity
import `in`.campusone.app.domain.model.EventRsvpStatus
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1LiquidToggleChip
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import java.util.Locale

private val CampusPageGreen: Color
    @Composable get() = extendedColors.brandForeground
private val CampusPageGreenSoft: Color
    @Composable get() = MaterialTheme.colorScheme.primaryContainer
private val CampusPageCanvas: Color
    @Composable get() = Color.Transparent
private val CampusPageBlue: Color
    @Composable get() = extendedColors.infoContainer
private val CampusPageOchre: Color
    @Composable get() = extendedColors.warningContainer
private val CampusPageInk: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface
private val CampusPageMuted: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val CampusPageBorder: Color
    @Composable get() = MaterialTheme.colorScheme.outlineVariant

@Composable
fun FlagshipCampusCommunityOverview(
    uiState: StudyAndCampusUiState,
    onBack: () -> Unit,
    onOpenEvents: () -> Unit,
    onOpenLostFound: () -> Unit,
    onOpenDirectory: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    val events = uiState.events.filter { it.isApproved && !it.isFlagged }.sortedBy { it.eventEpochMillis }
    val clubs = uiState.clubs.filter { it.isApproved && !it.isFlagged }
    val items = uiState.lostFoundItems.filter { !it.isArchived && !it.isHidden && !it.isFlagged }.sortedByDescending { it.createdAtMillis }
    val contacts = uiState.directoryContacts
    Column(modifier = Modifier.fillMaxSize().background(CampusPageCanvas)) {
        FlagshipSubHeader(
            title = stringResource(R.string.campus_hub_title),
            onBack = onBack,
            subtitle = stringResource(R.string.campus_hub_subtitle)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().c1ScreenBackground(),
            contentPadding = PaddingValues(15.dp, 10.dp, 15.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            item {
                FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.campus_hub_hero_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                            Text(stringResource(R.string.campus_hub_hero_body), fontSize = 12.sp, color = CampusPageMuted)
                        }
                        Surface(color = CampusPageGreenSoft, shape = CircleShape) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = CampusPageGreen, modifier = Modifier.padding(12.dp).size(23.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OverviewMetric(events.size.toString(), stringResource(R.string.campus_metric_events))
                        OverviewMetric(clubs.size.toString(), stringResource(R.string.campus_metric_societies))
                        OverviewMetric(items.size.toString(), stringResource(R.string.campus_metric_open_items))
                        OverviewMetric(contacts.size.toString(), stringResource(R.string.campus_metric_contacts))
                    }
                }
            }
            item {
                FlagshipSectionTitle(stringResource(R.string.campus_section_events), stringResource(R.string.campus_section_events_sub), stringResource(R.string.home_view_all), onOpenEvents)
                if (events.isEmpty() && clubs.isEmpty()) {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_activity_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_activity_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
            items(events.take(2), key = { "event_" + it.id }) { event ->
                OverviewEventRow(event)
            }
            items(clubs.take(2), key = { "club_" + it.id }) { club ->
                OverviewClubRow(club)
            }
            item {
                FlagshipSectionTitle(stringResource(R.string.campus_lost_found_title), stringResource(R.string.campus_lost_found_subtitle), stringResource(R.string.campus_open_board), onLostFoundSafe(onOpenLostFound))
                if (items.isEmpty()) {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_open_reports_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_open_reports_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
            items(items.take(3), key = { "lost_" + it.id }) { item ->
                OverviewLostFoundRow(item, onOpenLostFound)
            }
            item {
                FlagshipSectionTitle(stringResource(R.string.campus_directory_title), stringResource(R.string.campus_directory_subtitle), stringResource(R.string.campus_directory_action), onOpenDirectory)
                if (contacts.isEmpty()) {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_directory_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_directory_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
            items(contacts.take(3), key = { "contact_" + it.id }) { contact ->
                OverviewContactRow(contact)
            }
        }
    }
}

private fun onLostFoundSafe(action: () -> Unit): (() -> Unit) = action

@Composable
private fun RowScope.OverviewMetric(value: String, label: String) {
    Surface(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = CampusPageGreen)
            Text(label, fontSize = 9.sp, color = CampusPageMuted)
        }
    }
}

@Composable
private fun OverviewEventRow(event: CampusEventEntity) {
    FlagshipCard(contentPadding = PaddingValues(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageBlue, shape = RoundedCornerShape(11.dp)) {
                Icon(Icons.Default.Event, contentDescription = null, tint = extendedColors.info, modifier = Modifier.padding(10.dp).size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(event.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                Text(event.clubName + " · " + event.category.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp, color = CampusPageMuted)
                Text(event.eventDateFormatted + " · " + event.venue, fontSize = 10.sp, color = CampusPageMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun OverviewClubRow(club: ClubEntity) {
    FlagshipCard(contentPadding = PaddingValues(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageGreenSoft, shape = RoundedCornerShape(11.dp)) {
                Text(club.logoEmojiOrUrl, modifier = Modifier.padding(10.dp), fontSize = 20.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(club.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                Text(stringResource(R.string.campus_club_meta, club.category.lowercase().replaceFirstChar { it.uppercase() }, club.memberCount), fontSize = 11.sp, color = CampusPageMuted)
            }
            FlagshipPill(stringResource(if (club.isFollowedByMe) R.string.following_club else R.string.campus_status_active))
        }
    }
}

@Composable
private fun OverviewLostFoundRow(item: LostFoundEntity, onClick: () -> Unit) {
    FlagshipCard(onClick = onClick, contentPadding = PaddingValues(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(color = if (item.type == "LOST") CampusPageOchre else CampusPageBlue, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.padding(11.dp).size(20.dp), tint = CampusPageGreen)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(item.itemTitle, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = CampusPageInk)
                Text(item.location + " · " + item.dateFormatted, fontSize = 10.sp, color = CampusPageMuted)
            }
            FlagshipPill(stringResource(if (item.type == "FOUND") R.string.campus_badge_found else R.string.campus_badge_lost), if (item.type == "FOUND") CampusPageGreenSoft else CampusPageOchre)
        }
    }
}

@Composable
private fun OverviewContactRow(contact: DirectoryContactEntity) {
    FlagshipCard(contentPadding = PaddingValues(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageGreenSoft, shape = RoundedCornerShape(11.dp)) {
                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.padding(10.dp).size(20.dp), tint = CampusPageGreen)
            }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(contact.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = CampusPageInk)
                Text(contact.designation + " · " + contact.officeLocation, fontSize = 10.sp, color = CampusPageMuted)
            }
            if (contact.isEmergencyOrImportant) FlagshipPill(stringResource(R.string.campus_badge_priority), CampusPageOchre, extendedColors.warning)
        }
    }
}

@Composable
fun FlagshipEventsAndClubsScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("ALL") }
    var showCreate by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val events = uiState.events.filter { it.isApproved && !it.isFlagged }
        .filter { category == "ALL" || it.category.equals(category, true) }
        .filter { query.isBlank() || it.title.contains(query, true) || it.clubName.contains(query, true) || it.venue.contains(query, true) }
        .sortedBy { it.eventEpochMillis }
    val clubs = uiState.clubs.filter { it.isApproved && !it.isFlagged }
        .filter { category == "ALL" || it.category.equals(category, true) }
        .filter { query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true) }
    val approvedClubs = uiState.clubs.filter { it.isApproved && !it.isFlagged }
    val canCreate = uiState.profile.role == UserRole.CR || uiState.profile.role == UserRole.ADMIN || uiState.profile.role == UserRole.MODERATOR
    Column(modifier = Modifier.fillMaxSize().background(CampusPageCanvas)) {
        FlagshipSubHeader(
            title = stringResource(R.string.events_clubs),
            onBack = onBack,
            subtitle = stringResource(R.string.campus_events_subtitle),
            actions = {
                if (canCreate) {
                    TextButton(onClick = { showCreate = true }) { Text(stringResource(R.string.campus_create_event), color = CampusPageGreen, fontWeight = FontWeight.SemiBold) }
                }
            }
        )
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                placeholder = { Text(stringResource(R.string.campus_events_search_hint), fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
            )
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("ALL", "TECH", "CULTURAL", "SPORTS", "LITERARY", "SOCIAL").size) { index ->
                    val value = listOf("ALL", "TECH", "CULTURAL", "SPORTS", "LITERARY", "SOCIAL")[index]
                    FilterChip(selected = category == value, onClick = { category = value }, label = {
                        val label = when (value) {
                            "ALL" -> stringResource(R.string.notices_filter_all)
                            "TECH" -> stringResource(R.string.campus_category_tech)
                            "CULTURAL" -> stringResource(R.string.campus_category_cultural)
                            "SPORTS" -> stringResource(R.string.campus_category_sports)
                            "LITERARY" -> stringResource(R.string.campus_category_literary)
                            else -> stringResource(R.string.campus_category_social)
                        }
                        Text(label, fontSize = 11.sp)
                    })
                }
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 15.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            item { FlagshipSectionTitle(stringResource(R.string.campus_section_verified_events), stringResource(R.string.campus_events_published_count, events.size)) }
            if (events.isEmpty()) {
                item {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_events_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_events_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
            items(events, key = { "event_" + it.id }) { event ->
                FlagshipEventCard(event, onRsvp = { status -> viewModel.updateEventRsvp(event.id, status) }, onReport = { viewModel.reportEvent(event.id) })
            }
            item { FlagshipSectionTitle(stringResource(R.string.campus_section_society_directory), stringResource(R.string.campus_societies_approved_count, clubs.size)) }
            if (clubs.isEmpty()) {
                item {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_societies_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_societies_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
            items(clubs, key = { "club_" + it.id }) { club ->
                FlagshipClubCard(club, onFollow = { viewModel.toggleFollowClub(club.id, !club.isFollowedByMe) })
            }
        }
    }
    if (showCreate) {
        var clubIndex by rememberSaveable { mutableIntStateOf(0) }
        var title by rememberSaveable { mutableStateOf("") }
        var description by rememberSaveable { mutableStateOf("") }
        var venue by rememberSaveable { mutableStateOf("") }
        var categoryInput by rememberSaveable { mutableStateOf("TECH") }
        var daysInput by rememberSaveable { mutableStateOf("7") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(stringResource(R.string.campus_propose_event_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (approvedClubs.isEmpty()) {
                        Text(stringResource(R.string.campus_propose_requires_society), color = CampusPageMuted, fontSize = 12.sp)
                    } else {
                        Text(stringResource(R.string.campus_propose_society_label, approvedClubs[clubIndex.coerceIn(0, approvedClubs.lastIndex)].name), color = CampusPageMuted, fontSize = 12.sp)
                        TextButton(onClick = { clubIndex = (clubIndex + 1) % approvedClubs.size }) { Text(stringResource(R.string.campus_choose_another_society)) }
                    }
                    OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.campus_field_event_title)) }, singleLine = true)
                    OutlinedTextField(categoryInput, { categoryInput = it }, label = { Text(stringResource(R.string.campus_field_category_hint)) }, singleLine = true)
                    OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.campus_field_description)) }, minLines = 2)
                    OutlinedTextField(venue, { venue = it }, label = { Text(stringResource(R.string.campus_field_venue)) }, singleLine = true)
                    OutlinedTextField(daysInput, { daysInput = it.filter(Char::isDigit).take(3) }, label = { Text(stringResource(R.string.campus_field_days_from_now)) }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = approvedClubs.isNotEmpty() && title.isNotBlank() && venue.isNotBlank() && (daysInput.toIntOrNull() ?: 0) in 0..365,
                    onClick = {
                        val club = approvedClubs[clubIndex.coerceIn(0, approvedClubs.lastIndex)]
                        val days = daysInput.toInt()
                        viewModel.createClubEvent(club.id, club.name, categoryInput.trim().uppercase(Locale.ROOT), title.trim(), description.trim(), venue.trim(), if (days == 0) context.getString(R.string.campus_date_today) else context.getString(R.string.campus_date_in_days, days), days)
                        showCreate = false
                    }
                ) { Text(stringResource(R.string.campus_submit_proposal)) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun FlagshipEventCard(event: CampusEventEntity, onRsvp: (EventRsvpStatus) -> Unit, onReport: () -> Unit) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageBlue, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = extendedColors.info, modifier = Modifier.padding(11.dp).size(23.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(event.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                Text(stringResource(R.string.campus_organised_by, event.clubName), fontSize = 11.sp, color = CampusPageMuted)
            }
            FlagshipPill(stringResource(R.string.campus_badge_verified), CampusPageGreenSoft, CampusPageGreen)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FlagshipPill(event.category.lowercase().replaceFirstChar { it.uppercase() }, CampusPageBlue, extendedColors.info)
            FlagshipPill(event.eventDateFormatted, CampusPageOchre, extendedColors.warning)
        }
        Text(event.description, fontSize = 12.sp, color = CampusPageMuted, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(Icons.Default.LocationOn, contentDescription = null, tint = CampusPageGreen, modifier = Modifier.size(15.dp))
            Text(event.venue, fontSize = 11.sp, color = CampusPageMuted)
        }
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            C1LiquidToggleChip(
                label = stringResource(R.string.campus_rsvp_going_count, event.goingCount),
                selected = event.myRsvpStatus == "GOING",
                onClick = { onRsvp(if (event.myRsvpStatus == "GOING") EventRsvpStatus.NONE else EventRsvpStatus.GOING) }
            )
            C1LiquidToggleChip(
                label = stringResource(R.string.campus_rsvp_interested_count, event.interestedCount),
                selected = event.myRsvpStatus == "INTERESTED",
                onClick = { onRsvp(if (event.myRsvpStatus == "INTERESTED") EventRsvpStatus.NONE else EventRsvpStatus.INTERESTED) }
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onReport) { Text(stringResource(R.string.community_report), color = CampusPageMuted, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun FlagshipClubCard(club: ClubEntity, onFollow: () -> Unit) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageGreenSoft, shape = RoundedCornerShape(13.dp)) {
                Text(club.logoEmojiOrUrl, modifier = Modifier.padding(12.dp), fontSize = 20.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(club.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = CampusPageInk)
                Text(stringResource(R.string.campus_club_meta, club.category.lowercase().replaceFirstChar { it.uppercase() }, club.memberCount), fontSize = 11.sp, color = CampusPageMuted)
            }
            FlagshipPill(stringResource(if (club.isFollowedByMe) R.string.following_club else R.string.campus_status_active))
        }
        Spacer(Modifier.height(8.dp))
        Text(club.description, fontSize = 12.sp, lineHeight = 17.sp, color = CampusPageMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(club.contactEmail, modifier = Modifier.weight(1f), fontSize = 10.sp, color = CampusPageMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (club.contactEmail.isNotBlank()) {
                TextButton(onClick = onFollow) { Text(stringResource(if (club.isFollowedByMe) R.string.campus_club_joined else R.string.campus_club_join), color = CampusPageGreen) }
            }
        }
    }
}

@Composable
fun FlagshipLostAndFoundScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    var type by rememberSaveable { mutableStateOf("ALL") }
    var query by rememberSaveable { mutableStateOf("") }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var claimItem by remember { mutableStateOf<LostFoundEntity?>(null) }
    val visible = uiState.lostFoundItems.filter { !it.isArchived && !it.isHidden && !it.isFlagged }
        .filter { type == "ALL" || it.type == type }
        .filter { query.isBlank() || it.itemTitle.contains(query, true) || it.description.contains(query, true) || it.location.contains(query, true) }
        .sortedByDescending { it.createdAtMillis }
    val pendingClaims = uiState.contactRequests.filter { request ->
        request.status == "PENDING" && uiState.lostFoundItems.any { it.id == request.itemId && it.posterUid == uiState.profile.uid }
    }
    Column(modifier = Modifier.fillMaxSize().background(CampusPageCanvas)) {
        FlagshipSubHeader(
            title = stringResource(R.string.campus_lost_found_title),
            onBack = onBack,
            subtitle = stringResource(R.string.campus_lost_found_subtitle),
            actions = {
                TextButton(onClick = { showAdd = true }) { Text(stringResource(R.string.campus_report_item), fontWeight = FontWeight.SemiBold) }
            }
        )
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            FlagshipCard(containerColor = CampusPageBlue) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = extendedColors.info, modifier = Modifier.size(20.dp))
                    Column {
                        Text(stringResource(R.string.campus_privacy_title), fontWeight = FontWeight.SemiBold, color = extendedColors.onInfoContainer, fontSize = 13.sp)
                        Text(stringResource(R.string.campus_privacy_body), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f),
                    singleLine = true, shape = RoundedCornerShape(13.dp),
                    placeholder = { Text(stringResource(R.string.campus_lost_search_hint), fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Surface(color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, CampusPageBorder), shape = RoundedCornerShape(13.dp)) {
                    Text(stringResource(R.string.campus_all_campus), modifier = Modifier.padding(horizontal = 10.dp, vertical = 17.dp), fontSize = 10.sp, color = CampusPageMuted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("ALL", "LOST", "FOUND").forEach { key ->
                    FilterChip(selected = type == key, onClick = { type = key }, label = { Text(if (key == "ALL") stringResource(R.string.campus_filter_all_items_count, visible.size) else if (key == "LOST") stringResource(R.string.campus_badge_lost) else stringResource(R.string.campus_badge_found), fontSize = 11.sp) })
                }
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 15.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (pendingClaims.isNotEmpty()) {
                item { FlagshipSectionTitle(stringResource(R.string.campus_section_claim_requests), stringResource(R.string.campus_claim_awaiting, pendingClaims.size)) }
                items(pendingClaims, key = { "request_" + it.id }) { request ->
                    FlagshipCard(containerColor = CampusPageBlue) {
                        Text(stringResource(R.string.campus_claim_request_message, request.requesterName, request.itemTitle), fontWeight = FontWeight.SemiBold, color = CampusPageInk, fontSize = 13.sp)
                        Text(request.message, fontSize = 11.sp, color = CampusPageMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FlagshipPrimaryButton(stringResource(R.string.campus_accept_and_share), onClick = { viewModel.respondToClaimRequest(request, true) }, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { viewModel.respondToClaimRequest(request, false) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.campus_ignore)) }
                        }
                    }
                }
            }
            item { FlagshipSectionTitle(stringResource(R.string.campus_section_reported_items), stringResource(R.string.campus_open_reports_count, visible.size)) }
            if (visible.isEmpty()) {
                item {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_matching_reports_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_matching_reports_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
            items(visible, key = { it.id }) { item ->
                FlagshipLostFoundCard(item, isOwner = item.posterUid == uiState.profile.uid, onClaim = { claimItem = item }, onResolve = { viewModel.resolveLostFound(item.id) }, onReport = { viewModel.reportLostFound(item.id) })
            }
        }
    }
    if (showAdd) {
        FlagshipLostFoundReportDialog(onDismiss = { showAdd = false }) { itemType, category, title, description, location, contact ->
            viewModel.addLostFound(itemType, category, title, description, location, contact)
            showAdd = false
        }
    }
    claimItem?.let { item ->
        var message by remember(item.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { claimItem = null },
            title = { Text(stringResource(R.string.campus_verify_claim_title, item.itemTitle)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.campus_verify_claim_body), fontSize = 12.sp, color = CampusPageMuted)
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text(stringResource(R.string.campus_field_verification_message)) }, minLines = 3)
                }
            },
            confirmButton = { TextButton(enabled = message.isNotBlank(), onClick = { viewModel.sendClaimRequest(item, message.trim()); claimItem = null }) { Text(stringResource(R.string.campus_send_request)) } },
            dismissButton = { TextButton(onClick = { claimItem = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun FlagshipLostFoundCard(item: LostFoundEntity, isOwner: Boolean, onClaim: () -> Unit, onResolve: () -> Unit, onReport: () -> Unit) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlagshipPill(stringResource(if (item.type == "FOUND") R.string.campus_badge_found_upper else R.string.campus_badge_lost_upper), if (item.type == "FOUND") CampusPageGreenSoft else CampusPageOchre, if (item.type == "FOUND") CampusPageGreen else extendedColors.warning)
            Spacer(Modifier.width(7.dp))
            FlagshipPill(item.category.lowercase().replaceFirstChar { it.uppercase() }, CampusPageBlue, extendedColors.info)
            Spacer(Modifier.weight(1f))
            Text(item.dateFormatted, fontSize = 10.sp, color = CampusPageMuted)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = if (item.type == "FOUND") CampusPageGreenSoft else CampusPageOchre, shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.padding(11.dp).size(23.dp), tint = CampusPageGreen)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.itemTitle, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = CampusPageInk)
                Text(item.location, fontSize = 11.sp, color = CampusPageMuted)
                Text(stringResource(R.string.campus_posted_by, item.posterName), fontSize = 10.sp, color = CampusPageMuted)
            }
        }
        if (item.description.isNotBlank()) {
            Spacer(Modifier.height(7.dp))
            Text(item.description, fontSize = 12.sp, color = CampusPageMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (item.isResolved) {
            Spacer(Modifier.height(8.dp))
            FlagshipPill(stringResource(R.string.campus_badge_resolved), CampusPageGreenSoft, CampusPageGreen)
        } else {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isOwner) {
                    FlagshipPrimaryButton(stringResource(R.string.campus_claim_with_verification), onClaim, modifier = Modifier.weight(1f))
                } else {
                    FlagshipPrimaryButton(stringResource(R.string.campus_mark_resolved), onResolve, modifier = Modifier.weight(1f))
                }
                TextButton(onClick = onReport) { Text(stringResource(R.string.community_report), color = CampusPageMuted, fontSize = 11.sp) }
            }
        }
    }
}

@Composable
private fun FlagshipLostFoundReportDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, String, String, String) -> Unit
) {
    var type by rememberSaveable { mutableStateOf("LOST") }
    var category by rememberSaveable { mutableStateOf("ELECTRONICS") }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.campus_report_item_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("LOST", "FOUND").forEach { option ->
                        FilterChip(selected = type == option, onClick = { type = option }, label = { Text(stringResource(if (option == "FOUND") R.string.campus_badge_found_upper else R.string.campus_badge_lost_upper)) })
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.campus_field_item_name)) }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(stringResource(R.string.campus_field_category)) }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text(stringResource(R.string.campus_field_description)) }, minLines = 2)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text(stringResource(R.string.campus_field_last_seen)) }, singleLine = true)
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text(stringResource(R.string.campus_field_preferred_contact)) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(enabled = title.isNotBlank() && location.isNotBlank() && contact.isNotBlank(), onClick = { onSubmit(type, category.uppercase(Locale.ROOT), title.trim(), description.trim(), location.trim(), contact.trim()) }) { Text(stringResource(R.string.campus_submit_report)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

@Composable
fun FlagshipCampusDirectoryScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    var campus by rememberSaveable { mutableStateOf("ALL") }
    var category by rememberSaveable { mutableStateOf("ALL") }
    var correction by remember { mutableStateOf<DirectoryContactEntity?>(null) }
    val context = LocalContext.current
    val filtered = uiState.directoryContacts.filter { contact ->
        (campus == "ALL" || contact.officeLocation.contains(campus, true)) &&
            (category == "ALL" || when (category) {
                "IMPORTANT" -> contact.isEmergencyOrImportant
                else -> contact.category.equals(category, true)
            }) &&
            (query.isBlank() || listOf(contact.name, contact.designation, contact.department, contact.officeLocation, contact.phone, contact.email).any { it.contains(query, true) })
    }.sortedWith(
        compareByDescending<DirectoryContactEntity> { it.isEmergencyOrImportant && it.phone.isNotBlank() }
            .thenByDescending { it.isEmergencyOrImportant }
            .thenByDescending { it.phone.isNotBlank() }
            .thenBy { it.department }
            .thenBy { it.name }
    )
    val emergency = filtered.filter { it.isEmergencyOrImportant }
    val regular = filtered.filterNot { it.isEmergencyOrImportant }
    val grouped = regular.groupBy { it.department }

    Column(modifier = Modifier.fillMaxSize().background(CampusPageCanvas)) {
        FlagshipSubHeader(
            title = stringResource(R.string.campus_directory_title),
            onBack = onBack,
            subtitle = stringResource(R.string.campus_directory_screen_subtitle)
        )
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, shape = RoundedCornerShape(13.dp),
                placeholder = { Text(stringResource(R.string.campus_directory_search_hint), fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = CampusPageMuted) }
            )
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("ALL", "Birla", "Chauras").size) { index ->
                    val key = listOf("ALL", "Birla", "Chauras")[index]
                    FilterChip(selected = campus == key, onClick = { campus = key }, label = {
                        val label = when (key) {
                            "ALL" -> stringResource(R.string.campus_filter_all_contacts)
                            "Birla" -> stringResource(R.string.campus_campus_birla)
                            else -> stringResource(R.string.campus_campus_chauras)
                        }
                        Text(label, fontSize = 11.sp)
                    })
                }
            }
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(listOf("ALL", "IMPORTANT", "FACULTY", "DEPARTMENT", "FACILITY").size) { index ->
                    val key = listOf("ALL", "IMPORTANT", "FACULTY", "DEPARTMENT", "FACILITY")[index]
                    FilterChip(selected = category == key, onClick = { category = key }, label = {
                        val label = when (key) {
                            "ALL" -> stringResource(R.string.notices_filter_all)
                            "IMPORTANT" -> stringResource(R.string.campus_filter_emergency_priority)
                            "FACULTY" -> stringResource(R.string.campus_category_faculty)
                            "DEPARTMENT" -> stringResource(R.string.campus_category_department)
                            else -> stringResource(R.string.campus_category_facility)
                        }
                        Text(label, fontSize = 10.sp)
                    })
                }
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 15.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (emergency.isNotEmpty()) {
                item { FlagshipSectionTitle(stringResource(R.string.campus_section_emergency_desk), stringResource(R.string.campus_priority_contacts_count, emergency.size)) }
                items(emergency, key = { "emergency_" + it.id }) { contact ->
                    FlagshipDirectoryContactCard(contact, onCall = {
                        if (contact.phone.isNotBlank()) runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + contact.phone))) }
                    }, onEmail = {
                        if (contact.email.isNotBlank()) runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + contact.email))) }
                    }, onCorrection = { correction = contact })
                }
            }
            grouped.forEach { (department, departmentContacts) ->
                item(key = "heading_" + department) {
                    FlagshipSectionTitle(department, departmentContacts.firstOrNull()?.officeLocation)
                }
                items(departmentContacts, key = { it.id }) { contact ->
                    FlagshipDirectoryContactCard(contact, onCall = {
                        if (contact.phone.isNotBlank()) runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + contact.phone))) }
                    }, onEmail = {
                        if (contact.email.isNotBlank()) runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + contact.email))) }
                    }, onCorrection = { correction = contact })
                }
            }
            if (filtered.isEmpty()) {
                item {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_contacts_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_contacts_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
        }
    }
    correction?.let { contact ->
        var value by remember(contact.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { correction = null },
            title = { Text(stringResource(R.string.campus_suggest_correction_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.campus_correction_for, contact.name), fontSize = 12.sp, color = CampusPageMuted)
                    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(stringResource(R.string.campus_field_proposed_update)) }, minLines = 3)
                }
            },
            confirmButton = { TextButton(enabled = value.isNotBlank(), onClick = { viewModel.submitDirectoryCorrection(contact.id, contact.name, value.trim()); correction = null }) { Text(stringResource(R.string.campus_submit)) } },
            dismissButton = { TextButton(onClick = { correction = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@Composable
private fun FlagshipDirectoryContactCard(
    contact: DirectoryContactEntity,
    onCall: () -> Unit,
    onEmail: () -> Unit,
    onCorrection: () -> Unit
) {
    FlagshipCard(contentPadding = PaddingValues(13.dp), containerColor = if (contact.isEmergencyOrImportant) extendedColors.warningContainer else MaterialTheme.colorScheme.surface) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                if (contact.isEmergencyOrImportant) FlagshipPill(stringResource(R.string.campus_badge_priority_contact), CampusPageOchre, extendedColors.warning)
                Text(contact.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                Text(contact.designation + " · " + contact.department, fontSize = 11.sp, color = CampusPageMuted)
                Text(contact.officeLocation, fontSize = 10.sp, color = CampusPageGreen, fontWeight = FontWeight.SemiBold)
                if (contact.officeHours.isNotBlank()) Text(contact.officeHours, fontSize = 10.sp, color = CampusPageMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (contact.phone.isNotBlank() || contact.email.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (contact.phone.isNotBlank()) Surface(
                        color = CampusPageGreenSoft,
                        shape = CircleShape,
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onCall)
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = stringResource(R.string.campus_cd_call, contact.name),
                            tint = CampusPageGreen,
                            modifier = Modifier.padding(14.dp).size(20.dp)
                        )
                    }
                    if (contact.email.isNotBlank()) Surface(
                        color = CampusPageBlue,
                        shape = CircleShape,
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onEmail)
                    ) {
                        Icon(
                            Icons.Default.Email,
                            contentDescription = stringResource(R.string.campus_cd_email, contact.name),
                            tint = extendedColors.info,
                            modifier = Modifier.padding(14.dp).size(20.dp)
                        )
                    }
                }
            }
        }
        if (contact.phone.isNotBlank() || contact.email.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text((if (contact.phone.isNotBlank()) contact.phone else "") + (if (contact.phone.isNotBlank() && contact.email.isNotBlank()) " · " else "") + (if (contact.email.isNotBlank()) contact.email else ""), fontSize = 10.sp, color = CampusPageMuted)
        }
        TextButton(onClick = onCorrection, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.campus_suggest_correction_action), fontSize = 10.sp, color = CampusPageGreen) }
    }
}
