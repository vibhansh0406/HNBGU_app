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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1FilterChip
import `in`.campusone.app.ui.components.C1LiquidToggleChip
import `in`.campusone.app.ui.components.C1SearchBar
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1MaxContentWidth
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.c1FocusRing
import `in`.campusone.app.ui.theme.windowSize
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
                }
            }
            item {
                FlagshipSectionTitle(stringResource(R.string.campus_section_events), null, stringResource(R.string.home_view_all), onOpenEvents)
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
                FlagshipSectionTitle(stringResource(R.string.campus_lost_found_title), null, stringResource(R.string.campus_open_board), onLostFoundSafe(onOpenLostFound))
                if (items.isEmpty()) {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_open_reports_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_open_reports_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
            items(items.take(2), key = { "lost_" + it.id }) { item ->
                OverviewLostFoundRow(item, onOpenLostFound)
            }
            item {
                FlagshipSectionTitle(stringResource(R.string.campus_directory_title), null, stringResource(R.string.campus_directory_action), onOpenDirectory)
                if (contacts.isEmpty()) {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_directory_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_directory_body), fontSize = 12.sp, color = CampusPageMuted)
                    }
                }
            }
            items(contacts.take(2), key = { "contact_" + it.id }) { contact ->
                OverviewContactRow(contact)
            }
        }
    }
}

private fun onLostFoundSafe(action: () -> Unit): (() -> Unit) = action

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampusList(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val ws = windowSize
    Column(
        modifier = Modifier.fillMaxSize().c1ScreenBackground().imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.semantics(mergeDescendants = true) { heading() }) {
            FlagshipSubHeader(title = title, onBack = onBack)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).widthIn(max = C1MaxContentWidth(ws)).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = C1Spacing.pagePadding(ws), vertical = C1Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        subtitle, style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    if (actionLabel != null && onAction != null) {
                        TextButton(onClick = onAction, modifier = Modifier.heightIn(min = C1Height.touch)) {
                            Text(actionLabel)
                        }
                    }
                }
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampusFilters(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        options.forEach { (key, label) ->
            C1FilterChip(label = label, selected = selected == key, onClick = { onSelect(key) })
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
    val filtered = query.isNotBlank() || category != "ALL"
    val clearFilters: () -> Unit = {
        query = ""
        category = "ALL"
    }
    CampusList(
        title = stringResource(R.string.events_clubs),
        subtitle = stringResource(R.string.campus_events_subtitle),
        onBack = onBack,
        actionLabel = if (canCreate) stringResource(R.string.campus_create_event) else null,
        onAction = if (canCreate) ({ showCreate = true }) else null
    ) {
        item {
            C1SearchBar(
                value = query, onValueChange = { query = it },
                hint = stringResource(R.string.campus_events_search_hint), onClear = { query = "" }
            )
        }
        item {
            CampusFilters(
                listOf(
                    "ALL" to stringResource(R.string.notices_filter_all),
                    "TECH" to stringResource(R.string.campus_category_tech),
                    "CULTURAL" to stringResource(R.string.campus_category_cultural),
                    "SPORTS" to stringResource(R.string.campus_category_sports),
                    "LITERARY" to stringResource(R.string.campus_category_literary),
                    "SOCIAL" to stringResource(R.string.campus_category_social)
                ),
                category
            ) { category = it }
        }
        item { C1SectionHeader(stringResource(R.string.campus_section_verified_events), subtitle = stringResource(R.string.campus_events_published_count, events.size)) }
        if (events.isEmpty()) {
            item {
                C1EmptyState(
                    icon = Icons.Default.Event,
                    title = stringResource(R.string.campus_empty_events_title),
                    message = stringResource(R.string.campus_empty_events_body),
                    actionLabel = if (filtered) stringResource(R.string.notice_clear_filters) else null,
                    onAction = if (filtered) clearFilters else null,
                    compact = true
                )
            }
        }
        items(events, key = { "event_" + it.id }) { event ->
            FlagshipEventCard(event, onRsvp = { status -> viewModel.updateEventRsvp(event.id, status) }, onReport = { viewModel.reportEvent(event.id) })
        }
        item { C1SectionHeader(stringResource(R.string.campus_section_society_directory), subtitle = stringResource(R.string.campus_societies_approved_count, clubs.size)) }
        if (clubs.isEmpty()) {
            item {
                C1EmptyState(
                    icon = Icons.Default.Groups,
                    title = stringResource(R.string.campus_empty_societies_title),
                    message = stringResource(R.string.campus_empty_societies_body),
                    actionLabel = if (filtered) stringResource(R.string.notice_clear_filters) else null,
                    onAction = if (filtered) clearFilters else null,
                    compact = true
                )
            }
        }
        items(clubs, key = { "club_" + it.id }) { club ->
            FlagshipClubCard(club, onFollow = { viewModel.toggleFollowClub(club.id, !club.isFollowedByMe) })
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
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    if (approvedClubs.isEmpty()) {
                        Text(stringResource(R.string.campus_propose_requires_society), color = CampusPageMuted, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(stringResource(R.string.campus_propose_society_label, approvedClubs[clubIndex.coerceIn(0, approvedClubs.lastIndex)].name), color = CampusPageMuted, style = MaterialTheme.typography.bodyMedium)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagshipEventCard(event: CampusEventEntity, onRsvp: (EventRsvpStatus) -> Unit, onReport: () -> Unit) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageBlue, shape = C1Radius.sm) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = extendedColors.info, modifier = Modifier.padding(C1Spacing.md).size(23.dp))
            }
            Spacer(Modifier.width(C1Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                Text(stringResource(R.string.campus_organised_by, event.clubName), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
            }
        }
        Spacer(Modifier.height(C1Spacing.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
        ) {
            FlagshipPill(stringResource(R.string.campus_badge_verified), CampusPageGreenSoft, CampusPageGreen)
            FlagshipPill(event.category.lowercase().replaceFirstChar { it.uppercase() }, CampusPageBlue, extendedColors.info)
            FlagshipPill(event.eventDateFormatted, CampusPageOchre, extendedColors.warning)
        }
        Spacer(Modifier.height(C1Spacing.sm))
        Text(event.description, style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            Icon(Icons.Default.LocationOn, contentDescription = null, tint = CampusPageGreen, modifier = Modifier.size(15.dp))
            Text(event.venue, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
        }
        Spacer(Modifier.height(C1Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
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
            TextButton(onClick = onReport, modifier = Modifier.heightIn(min = C1Height.touch)) {
                Text(stringResource(R.string.community_report))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagshipClubCard(club: ClubEntity, onFollow: () -> Unit) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageGreenSoft, shape = C1Radius.sm) {
                Text(
                    club.logoEmojiOrUrl, modifier = Modifier.widthIn(max = 64.dp).padding(C1Spacing.sm),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(C1Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(club.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, color = CampusPageInk)
                Text(stringResource(R.string.campus_club_meta, club.category.lowercase().replaceFirstChar { it.uppercase() }, club.memberCount), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
            }
        }
        Spacer(Modifier.height(C1Spacing.sm))
        FlagshipPill(stringResource(if (club.isFollowedByMe) R.string.following_club else R.string.campus_status_active))
        Spacer(Modifier.height(C1Spacing.xs))
        Text(club.description, style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
        Spacer(Modifier.height(C1Spacing.sm))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(club.contactEmail, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
            if (club.contactEmail.isNotBlank()) {
                TextButton(onClick = onFollow, modifier = Modifier.heightIn(min = C1Height.touch)) { Text(stringResource(if (club.isFollowedByMe) R.string.campus_club_joined else R.string.campus_club_join), color = CampusPageGreen) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    val filtered = query.isNotBlank() || type != "ALL"
    CampusList(
        title = stringResource(R.string.campus_lost_found_title),
        subtitle = stringResource(R.string.campus_lost_found_subtitle),
        onBack = onBack,
        actionLabel = stringResource(R.string.campus_report_item),
        onAction = { showAdd = true }
    ) {
        item {
            FlagshipCard(containerColor = CampusPageBlue) {
                Text(
                    stringResource(R.string.campus_privacy_title),
                    style = MaterialTheme.typography.titleSmall, color = extendedColors.onInfoContainer,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    stringResource(R.string.campus_privacy_body),
                    style = MaterialTheme.typography.bodyMedium, color = extendedColors.onInfoContainer
                )
            }
        }
        item {
            C1SearchBar(
                value = query, onValueChange = { query = it },
                hint = stringResource(R.string.campus_lost_search_hint), onClear = { query = "" }
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                Text(stringResource(R.string.campus_all_campus), style = MaterialTheme.typography.labelLarge, color = CampusPageMuted)
                CampusFilters(
                    listOf(
                        "ALL" to stringResource(R.string.campus_filter_all_items_count, visible.size),
                        "LOST" to stringResource(R.string.campus_badge_lost),
                        "FOUND" to stringResource(R.string.campus_badge_found)
                    ),
                    type
                ) { type = it }
            }
        }
        if (pendingClaims.isNotEmpty()) {
            item { C1SectionHeader(stringResource(R.string.campus_section_claim_requests), subtitle = stringResource(R.string.campus_claim_awaiting, pendingClaims.size)) }
            items(pendingClaims, key = { "request_" + it.id }) { request ->
                FlagshipCard(containerColor = CampusPageBlue) {
                    Text(stringResource(R.string.campus_claim_request_message, request.requesterName, request.itemTitle), fontWeight = FontWeight.SemiBold, color = CampusPageInk, style = MaterialTheme.typography.titleSmall)
                    Text(request.message, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        FlagshipPrimaryButton(stringResource(R.string.campus_accept_and_share), onClick = { viewModel.respondToClaimRequest(request, true) })
                        OutlinedButton(onClick = { viewModel.respondToClaimRequest(request, false) }, modifier = Modifier.heightIn(min = C1Height.touch)) { Text(stringResource(R.string.campus_ignore)) }
                    }
                }
            }
        }
        item { C1SectionHeader(stringResource(R.string.campus_section_reported_items), subtitle = stringResource(R.string.campus_open_reports_count, visible.size)) }
        if (visible.isEmpty()) {
            item {
                C1EmptyState(
                    icon = Icons.Default.Key,
                    title = stringResource(R.string.campus_empty_matching_reports_title),
                    message = stringResource(R.string.campus_empty_matching_reports_body),
                    actionLabel = if (filtered) stringResource(R.string.notice_clear_filters) else null,
                    onAction = if (filtered) ({ query = ""; type = "ALL" }) else null,
                    compact = true
                )
            }
        }
        items(visible, key = { it.id }) { item ->
            FlagshipLostFoundCard(item, isOwner = item.posterUid == uiState.profile.uid, onClaim = { claimItem = item }, onResolve = { viewModel.resolveLostFound(item.id) }, onReport = { viewModel.reportLostFound(item.id) })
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
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    C1SectionHeader(stringResource(R.string.campus_verify_claim_title, item.itemTitle))
                    Text(stringResource(R.string.campus_verify_claim_body), style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text(stringResource(R.string.campus_field_verification_message)) }, minLines = 3)
                }
            },
            confirmButton = { TextButton(enabled = message.isNotBlank(), onClick = { viewModel.sendClaimRequest(item, message.trim()); claimItem = null }) { Text(stringResource(R.string.campus_send_request)) } },
            dismissButton = { TextButton(onClick = { claimItem = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagshipLostFoundCard(item: LostFoundEntity, isOwner: Boolean, onClaim: () -> Unit, onResolve: () -> Unit, onReport: () -> Unit) {
    FlagshipCard {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            FlagshipPill(stringResource(if (item.type == "FOUND") R.string.campus_badge_found_upper else R.string.campus_badge_lost_upper), if (item.type == "FOUND") CampusPageGreenSoft else CampusPageOchre, if (item.type == "FOUND") CampusPageGreen else extendedColors.warning)
            FlagshipPill(item.category.lowercase().replaceFirstChar { it.uppercase() }, CampusPageBlue, extendedColors.info)
            Text(item.dateFormatted, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
        }
        Spacer(Modifier.height(C1Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = if (item.type == "FOUND") CampusPageGreenSoft else CampusPageOchre, shape = C1Radius.sm) {
                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.padding(C1Spacing.md).size(23.dp), tint = CampusPageGreen)
            }
            Spacer(Modifier.width(C1Spacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.itemTitle, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, color = CampusPageInk)
                Text(item.location, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
                Text(stringResource(R.string.campus_posted_by, item.posterName), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
            }
        }
        if (item.description.isNotBlank()) {
            Spacer(Modifier.height(C1Spacing.sm))
            Text(item.description, style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
        }
        if (item.isResolved) {
            Spacer(Modifier.height(C1Spacing.sm))
            FlagshipPill(stringResource(R.string.campus_badge_resolved), CampusPageGreenSoft, CampusPageGreen)
        } else {
            Spacer(Modifier.height(C1Spacing.sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                if (!isOwner) {
                    FlagshipPrimaryButton(stringResource(R.string.campus_claim_with_verification), onClaim)
                } else {
                    FlagshipPrimaryButton(stringResource(R.string.campus_mark_resolved), onResolve)
                }
                TextButton(onClick = onReport, modifier = Modifier.heightIn(min = C1Height.touch)) {
                    Text(stringResource(R.string.community_report))
                }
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
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                CampusFilters(
                    listOf(
                        "LOST" to stringResource(R.string.campus_badge_lost_upper),
                        "FOUND" to stringResource(R.string.campus_badge_found_upper)
                    ),
                    type
                ) { type = it }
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

    val hasFilters = query.isNotBlank() || campus != "ALL" || category != "ALL"
    CampusList(
        title = stringResource(R.string.campus_directory_title),
        subtitle = stringResource(R.string.campus_directory_screen_subtitle),
        onBack = onBack
    ) {
        item {
            C1SearchBar(
                value = query, onValueChange = { query = it },
                hint = stringResource(R.string.campus_directory_search_hint), onClear = { query = "" }
            )
        }
        item {
            CampusFilters(
                listOf(
                    "ALL" to stringResource(R.string.campus_filter_all_contacts),
                    "Birla" to stringResource(R.string.campus_campus_birla),
                    "Chauras" to stringResource(R.string.campus_campus_chauras)
                ),
                campus
            ) { campus = it }
        }
        item {
            CampusFilters(
                listOf(
                    "ALL" to stringResource(R.string.notices_filter_all),
                    "IMPORTANT" to stringResource(R.string.campus_filter_emergency_priority),
                    "FACULTY" to stringResource(R.string.campus_category_faculty),
                    "DEPARTMENT" to stringResource(R.string.campus_category_department),
                    "FACILITY" to stringResource(R.string.campus_category_facility)
                ),
                category
            ) { category = it }
        }
        if (emergency.isNotEmpty()) {
            item { C1SectionHeader(stringResource(R.string.campus_section_emergency_desk), subtitle = stringResource(R.string.campus_priority_contacts_count, emergency.size)) }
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
                C1SectionHeader(department, subtitle = departmentContacts.firstOrNull()?.officeLocation)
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
                C1EmptyState(
                    icon = Icons.Default.Call,
                    title = stringResource(R.string.campus_empty_contacts_title),
                    message = stringResource(R.string.campus_empty_contacts_body),
                    actionLabel = if (hasFilters) stringResource(R.string.notice_clear_filters) else null,
                    onAction = if (hasFilters) ({ query = ""; campus = "ALL"; category = "ALL" }) else null,
                    compact = true
                )
            }
        }
    }
    correction?.let { contact ->
        var value by remember(contact.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { correction = null },
            title = { Text(stringResource(R.string.campus_suggest_correction_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Text(stringResource(R.string.campus_correction_for, contact.name), style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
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
    FlagshipCard(contentPadding = PaddingValues(C1Spacing.md), containerColor = if (contact.isEmergencyOrImportant) extendedColors.warningContainer else MaterialTheme.colorScheme.surface) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                if (contact.isEmergencyOrImportant) FlagshipPill(stringResource(R.string.campus_badge_priority_contact), CampusPageOchre, extendedColors.warning)
                Text(contact.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                Text(contact.designation + " · " + contact.department, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
                Text(contact.officeLocation, style = MaterialTheme.typography.bodySmall, color = CampusPageGreen, fontWeight = FontWeight.SemiBold)
                if (contact.officeHours.isNotBlank()) Text(contact.officeHours, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
            }
            if (contact.phone.isNotBlank() || contact.email.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    if (contact.phone.isNotBlank()) Surface(
                        color = CampusPageGreenSoft,
                        shape = CircleShape,
                        modifier = Modifier.size(C1Height.touch).c1FocusRing(CircleShape).clip(CircleShape).clickable(role = Role.Button, onClick = onCall)
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = stringResource(R.string.campus_cd_call, contact.name),
                            tint = CampusPageGreen,
                            modifier = Modifier.padding(C1Spacing.md).size(24.dp)
                        )
                    }
                    if (contact.email.isNotBlank()) Surface(
                        color = CampusPageBlue,
                        shape = CircleShape,
                        modifier = Modifier.size(C1Height.touch).c1FocusRing(CircleShape).clip(CircleShape).clickable(role = Role.Button, onClick = onEmail)
                    ) {
                        Icon(
                            Icons.Default.Email,
                            contentDescription = stringResource(R.string.campus_cd_email, contact.name),
                            tint = extendedColors.info,
                            modifier = Modifier.padding(C1Spacing.md).size(24.dp)
                        )
                    }
                }
            }
        }
        if (contact.phone.isNotBlank() || contact.email.isNotBlank()) {
            Spacer(Modifier.height(C1Spacing.sm))
            Text((if (contact.phone.isNotBlank()) contact.phone else "") + (if (contact.phone.isNotBlank() && contact.email.isNotBlank()) " · " else "") + (if (contact.email.isNotBlank()) contact.email else ""), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
        }
        TextButton(onClick = onCorrection, modifier = Modifier.heightIn(min = C1Height.touch)) {
            Text(stringResource(R.string.campus_suggest_correction_action))
        }
    }
}
