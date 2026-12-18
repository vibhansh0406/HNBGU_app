package `in`.campusone.app.ui.screens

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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1ContentState
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1LoadingState
import `in`.campusone.app.ui.components.C1StateHost
import `in`.campusone.app.data.local.entity.CampusEventEntity
import `in`.campusone.app.data.local.entity.ClubEntity
import `in`.campusone.app.data.local.entity.DirectoryContactEntity
import `in`.campusone.app.data.local.entity.LostFoundEntity
import `in`.campusone.app.domain.model.EventRsvpStatus
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.windowSize
import androidx.compose.foundation.layout.heightIn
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

private val EVENT_CATEGORIES = listOf("ALL", "TECH", "CULTURAL", "SPORTS", "LITERARY", "SOCIAL")
private val CAMPUS_FILTERS = listOf("ALL", "Birla", "Chauras")
private val DIRECTORY_CATEGORIES = listOf("ALL", "IMPORTANT", "FACULTY", "DEPARTMENT", "FACILITY")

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
    val events = remember(uiState.events) { uiState.events.filter { it.isApproved && !it.isFlagged }.sortedBy { it.eventEpochMillis } }
    val clubs = remember(uiState.clubs) { uiState.clubs.filter { it.isApproved && !it.isFlagged } }
    val items = remember(uiState.lostFoundItems) {
        uiState.lostFoundItems.filter { !it.isArchived && !it.isHidden && !it.isFlagged }.sortedByDescending { it.createdAtMillis }
    }
    val contacts = uiState.directoryContacts
    Column(modifier = Modifier.fillMaxSize().background(CampusPageCanvas)) {
        FlagshipSubHeader(
            title = stringResource(R.string.campus_title),
            onBack = onBack,
            subtitle = stringResource(R.string.campus_subtitle)
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().c1ScreenBackground(),
            contentPadding = PaddingValues(start = C1Spacing.pagePadding(windowSize), end = C1Spacing.pagePadding(windowSize), top = C1Spacing.sm, bottom = C1Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            item {
                FlagshipCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.campus_hero_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = CampusPageInk)
                            Text(stringResource(R.string.campus_hero_subtitle), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
                        }
                        Surface(color = CampusPageGreenSoft, shape = CircleShape) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = CampusPageGreen, modifier = Modifier.padding(C1Spacing.md).size(23.dp))
                        }
                    }
                    Spacer(Modifier.height(C1Spacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        OverviewMetric(events.size.toString(), stringResource(R.string.campus_metric_events))
                        OverviewMetric(clubs.size.toString(), stringResource(R.string.campus_metric_societies))
                        OverviewMetric(items.size.toString(), stringResource(R.string.campus_metric_open_items))
                        OverviewMetric(contacts.size.toString(), stringResource(R.string.campus_metric_contacts))
                    }
                }
            }
            item {
                FlagshipSectionTitle(stringResource(R.string.campus_events_section), stringResource(R.string.campus_events_section_subtitle), stringResource(R.string.attendance_view_all), onOpenEvents)
                if (events.isEmpty() && clubs.isEmpty()) {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_events_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_events_message), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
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
                FlagshipSectionTitle(stringResource(R.string.campus_lf_title), stringResource(R.string.campus_lf_subtitle), stringResource(R.string.campus_open_board), onLostFoundSafe(onOpenLostFound))
                if (items.isEmpty()) {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_lf_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_lf_message), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
                    }
                }
            }
            items(items.take(3), key = { "lost_" + it.id }) { item ->
                OverviewLostFoundRow(item, onOpenLostFound)
            }
            item {
                FlagshipSectionTitle(stringResource(R.string.campus_directory_title), stringResource(R.string.campus_directory_section_subtitle), stringResource(R.string.campus_open_directory), onOpenDirectory)
                if (contacts.isEmpty()) {
                    FlagshipCard {
                        Text(stringResource(R.string.campus_empty_directory_title), fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                        Text(stringResource(R.string.campus_empty_directory_message), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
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
    Surface(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.surface, shape = C1Radius.control) {
        Column(modifier = Modifier.padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = CampusPageGreen)
            Text(label, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
        }
    }
}

@Composable
private fun OverviewEventRow(event: CampusEventEntity) {
    FlagshipCard(contentPadding = PaddingValues(C1Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageBlue, shape = RoundedCornerShape(11.dp)) {
                Icon(Icons.Default.Event, contentDescription = null, tint = extendedColors.info, modifier = Modifier.padding(C1Spacing.sm).size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(event.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                Text(event.clubName + " · " + event.category.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
                Text(event.eventDateFormatted + " · " + event.venue, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun OverviewClubRow(club: ClubEntity) {
    FlagshipCard(contentPadding = PaddingValues(C1Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageGreenSoft, shape = RoundedCornerShape(11.dp)) {
                Text(club.logoEmojiOrUrl, modifier = Modifier.padding(C1Spacing.sm), style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(club.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = CampusPageInk)
                Text(club.category.lowercase().replaceFirstChar { it.uppercase() } + " · " + stringResource(R.string.campus_members_count, club.memberCount), style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
            }
            FlagshipPill(stringResource(if (club.isFollowedByMe) R.string.campus_following else R.string.campus_active))
        }
    }
}

@Composable
private fun OverviewLostFoundRow(item: LostFoundEntity, onClick: () -> Unit) {
    FlagshipCard(modifier = Modifier.clickable(onClick = onClick), contentPadding = PaddingValues(C1Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            Surface(color = if (item.type == "LOST") CampusPageOchre else CampusPageBlue, shape = C1Radius.control) {
                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.padding(C1Spacing.md).size(20.dp), tint = CampusPageGreen)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(item.itemTitle, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall, color = CampusPageInk)
                Text(item.location + " · " + item.dateFormatted, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
            }
            FlagshipPill(if (item.type == "FOUND") "Found" else "Lost", if (item.type == "FOUND") CampusPageGreenSoft else CampusPageOchre)
        }
    }
}

@Composable
private fun OverviewContactRow(contact: DirectoryContactEntity) {
    FlagshipCard(contentPadding = PaddingValues(C1Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageGreenSoft, shape = RoundedCornerShape(11.dp)) {
                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.padding(C1Spacing.sm).size(20.dp), tint = CampusPageGreen)
            }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(contact.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall, color = CampusPageInk)
                Text(contact.designation + " · " + contact.officeLocation, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
            }
            if (contact.isEmergencyOrImportant) FlagshipPill("Priority", CampusPageOchre, extendedColors.warning)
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
    val events = remember(uiState.events, category, query) {
        uiState.events.filter { it.isApproved && !it.isFlagged }
            .filter { category == "ALL" || it.category.equals(category, true) }
            .filter { query.isBlank() || it.title.contains(query, true) || it.clubName.contains(query, true) || it.venue.contains(query, true) }
            .sortedBy { it.eventEpochMillis }
    }
    val clubs = remember(uiState.clubs, category, query) {
        uiState.clubs.filter { it.isApproved && !it.isFlagged }
            .filter { category == "ALL" || it.category.equals(category, true) }
            .filter { query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true) }
    }
    val approvedClubs = remember(uiState.clubs) { uiState.clubs.filter { it.isApproved && !it.isFlagged } }
    val canCreate = uiState.profile.role == UserRole.CR || uiState.profile.role == UserRole.ADMIN || uiState.profile.role == UserRole.MODERATOR
    val contentState = when {
        uiState.isLoading -> C1ContentState.Loading
        uiState.dataRefreshError -> C1ContentState.Error
        events.isEmpty() && clubs.isEmpty() -> C1ContentState.Empty
        else -> C1ContentState.Content
    }
    Column(modifier = Modifier.fillMaxSize().background(CampusPageCanvas)) {
        FlagshipSubHeader(
            title = stringResource(R.string.campus_events_screen_title),
            onBack = onBack,
            subtitle = stringResource(R.string.campus_events_screen_subtitle),
            actions = {
                if (canCreate) {
                    C1Button(
                        text = stringResource(R.string.campus_create_event),
                        onClick = { showCreate = true },
                        intent = C1ButtonIntent.PRIMARY
                    )
                }
            }
        )
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = C1Spacing.pagePadding(windowSize), vertical = C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = C1Radius.control,
                placeholder = { Text(stringResource(R.string.campus_search_events), style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
            )
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                items(EVENT_CATEGORIES, key = { it }, contentType = { "category" }) { value ->
                    FilterChip(selected = category == value, onClick = { category = value }, label = { Text(if (value == "ALL") stringResource(R.string.notifications_filter_all) else value.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall) })
                }
            }
        }
        C1StateHost(
            state = contentState,
            modifier = Modifier.fillMaxSize(),
            loading = { C1LoadingState() },
            empty = {
                C1EmptyState(
                    icon = Icons.Default.Event,
                    title = stringResource(R.string.campus_empty_title),
                    message = stringResource(R.string.campus_empty_hint),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            error = {
                C1ErrorState(
                    title = stringResource(R.string.campus_refresh_error_title),
                    message = stringResource(R.string.campus_refresh_error_hint),
                    retryLabel = stringResource(R.string.action_retry),
                    onRetry = viewModel::refreshStudyAndCampus
                )
            },
            content = {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = C1Spacing.pagePadding(windowSize), vertical = C1Spacing.xs), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            item { FlagshipSectionTitle(stringResource(R.string.campus_verified_events), stringResource(R.string.campus_events_published, events.size)) }
            if (events.isEmpty()) {
                item {
                    C1EmptyState(
                        icon = Icons.Default.Event,
                        title = stringResource(R.string.events_empty_title),
                        message = stringResource(R.string.events_empty_hint),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            items(events, key = { "event_" + it.id }) { event ->
                FlagshipEventCard(event, onRsvp = { status -> viewModel.updateEventRsvp(event.id, status) }, onReport = { viewModel.reportEvent(event.id) })
            }
            item { FlagshipSectionTitle("Institutional Society Directory", clubs.size.toString() + " approved societies") }
            if (clubs.isEmpty()) {
                item {
                    C1EmptyState(
                        icon = Icons.Default.Groups,
                        title = stringResource(R.string.clubs_empty_title),
                        message = stringResource(R.string.clubs_empty_hint),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            items(clubs, key = { "club_" + it.id }) { club ->
                FlagshipClubCard(club, onFollow = { viewModel.toggleFollowClub(club.id, !club.isFollowedByMe) })
            }
        }
        }
    )
    }
    if (showCreate) {
        var clubIndex by rememberSaveable { mutableIntStateOf(0) }
        var title by rememberSaveable { mutableStateOf("") }
        var description by rememberSaveable { mutableStateOf("") }
        var venue by rememberSaveable { mutableStateOf("") }
        var categoryInput by rememberSaveable { mutableStateOf("TECH") }
        var daysInput by rememberSaveable { mutableStateOf("7") }
        val todayLabel = stringResource(R.string.due_today)
        val inDaysFormat = stringResource(R.string.in_days)
        C1Dialog(
            title = stringResource(R.string.campus_propose_title),
            onDismiss = { showCreate = false },
            confirmLabel = stringResource(R.string.campus_submit_proposal),
            onConfirm = {
                val club = approvedClubs[clubIndex.coerceIn(0, approvedClubs.lastIndex)]
                val days = daysInput.toInt()
                viewModel.createClubEvent(
                    club.id,
                    club.name,
                    categoryInput.trim().uppercase(Locale.ROOT),
                    title.trim(),
                    description.trim(),
                    venue.trim(),
                    if (days == 0) todayLabel else String.format(inDaysFormat, days),
                    days
                )
                showCreate = false
            },
            dismissLabel = stringResource(R.string.action_cancel),
            confirmEnabled = approvedClubs.isNotEmpty() && title.isNotBlank() && venue.isNotBlank() &&
                (daysInput.toIntOrNull() ?: 0) in 0..365,
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    if (approvedClubs.isEmpty()) {
                        Text(stringResource(R.string.campus_society_required), color = CampusPageMuted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(stringResource(R.string.campus_society_label, approvedClubs[clubIndex.coerceIn(0, approvedClubs.lastIndex)].name), color = CampusPageMuted, style = MaterialTheme.typography.bodySmall)
                        C1Button(
                            text = stringResource(R.string.campus_choose_society),
                            onClick = { clubIndex = (clubIndex + 1) % approvedClubs.size },
                            intent = C1ButtonIntent.GHOST
                        )
                    }
                    C1TextField(value = title, onValueChange = { title = it }, label = stringResource(R.string.campus_field_event_title))
                    C1TextField(value = categoryInput, onValueChange = { categoryInput = it }, label = stringResource(R.string.campus_field_category))
                    C1TextField(value = description, onValueChange = { description = it }, label = stringResource(R.string.campus_field_description), minLines = 2)
                    C1TextField(value = venue, onValueChange = { venue = it }, label = stringResource(R.string.campus_field_venue))
                    C1TextField(value = daysInput, onValueChange = { daysInput = it.filter(Char::isDigit).take(3) }, label = stringResource(R.string.campus_field_days))
                }
            }
        )
    }
}

@Composable
private fun FlagshipEventCard(event: CampusEventEntity, onRsvp: (EventRsvpStatus) -> Unit, onReport: () -> Unit) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageBlue, shape = C1Radius.control) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = extendedColors.info, modifier = Modifier.padding(C1Spacing.md).size(23.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(event.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = CampusPageInk)
                Text(stringResource(R.string.campus_organised_by, event.clubName), style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
            }
            FlagshipPill("Verified", CampusPageGreenSoft, CampusPageGreen)
        }
        Spacer(Modifier.height(C1Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            FlagshipPill(event.category.lowercase().replaceFirstChar { it.uppercase() }, CampusPageBlue, extendedColors.info)
            FlagshipPill(event.eventDateFormatted, CampusPageOchre, extendedColors.warning)
        }
        Text(event.description, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Icon(Icons.Default.LocationOn, contentDescription = null, tint = CampusPageGreen, modifier = Modifier.size(C1Spacing.lg))
            Text(event.venue, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
        }
        Spacer(Modifier.height(C1Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            FilterChip(modifier = Modifier.heightIn(min = C1Height.touch), selected = event.myRsvpStatus == "GOING", onClick = { onRsvp(if (event.myRsvpStatus == "GOING") EventRsvpStatus.NONE else EventRsvpStatus.GOING) }, label = { Text(stringResource(R.string.campus_going, event.goingCount), style = MaterialTheme.typography.labelSmall) })
            FilterChip(modifier = Modifier.heightIn(min = C1Height.touch), selected = event.myRsvpStatus == "INTERESTED", onClick = { onRsvp(if (event.myRsvpStatus == "INTERESTED") EventRsvpStatus.NONE else EventRsvpStatus.INTERESTED) }, label = { Text(stringResource(R.string.campus_interested, event.interestedCount), style = MaterialTheme.typography.labelSmall) })
            Spacer(Modifier.weight(1f))
            C1Button(
                text = stringResource(R.string.campus_report),
                onClick = onReport,
                intent = C1ButtonIntent.GHOST
            )
        }
    }
}

@Composable
private fun FlagshipClubCard(club: ClubEntity, onFollow: () -> Unit) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = CampusPageGreenSoft, shape = C1Radius.control) {
                Text(club.logoEmojiOrUrl, modifier = Modifier.padding(C1Spacing.md), style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(club.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = CampusPageInk)
                Text(club.category.lowercase().replaceFirstChar { it.uppercase() } + " · " + stringResource(R.string.campus_members_count, club.memberCount), style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
            }
            FlagshipPill(stringResource(if (club.isFollowedByMe) R.string.campus_following else R.string.campus_active))
        }
        Spacer(Modifier.height(C1Spacing.sm))
        Text(club.description, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(C1Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(club.contactEmail, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = CampusPageMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (club.contactEmail.isNotBlank()) {
                C1Button(
                    text = if (club.isFollowedByMe) "Joined" else "Join society",
                    onClick = onFollow,
                    intent = C1ButtonIntent.PRIMARY
                )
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
    val visible = remember(uiState.lostFoundItems, type, query) {
        uiState.lostFoundItems.filter { !it.isArchived && !it.isHidden && !it.isFlagged }
            .filter { type == "ALL" || it.type == type }
            .filter { query.isBlank() || it.itemTitle.contains(query, true) || it.description.contains(query, true) || it.location.contains(query, true) }
            .sortedByDescending { it.createdAtMillis }
    }
    val pendingClaims = remember(uiState.contactRequests, uiState.lostFoundItems, uiState.profile.uid) {
        uiState.contactRequests.filter { request ->
            request.status == "PENDING" && uiState.lostFoundItems.any { it.id == request.itemId && it.posterUid == uiState.profile.uid }
        }
    }
    val contentState = when {
        uiState.isLoading -> C1ContentState.Loading
        uiState.dataRefreshError -> C1ContentState.Error
        uiState.lostFoundItems.isEmpty() -> C1ContentState.Empty
        else -> C1ContentState.Content
    }
    Column(modifier = Modifier.fillMaxSize().background(CampusPageCanvas)) {
        FlagshipSubHeader(
            title = stringResource(R.string.campus_lf_title),
            onBack = onBack,
            subtitle = stringResource(R.string.campus_lf_subtitle),
            actions = {
                C1Button(
                    text = stringResource(R.string.campus_report_item_btn),
                    onClick = { showAdd = true },
                    intent = C1ButtonIntent.PRIMARY
                )
            }
        )
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = C1Spacing.pagePadding(windowSize), vertical = C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            FlagshipCard(containerColor = CampusPageBlue) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = extendedColors.info, modifier = Modifier.size(20.dp))
                    Column {
                        Text(stringResource(R.string.campus_private_protocol), fontWeight = FontWeight.Bold, color = extendedColors.onInfoContainer, style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.campus_private_protocol_msg), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f),
                    singleLine = true, shape = C1Radius.control,
                    placeholder = { Text(stringResource(R.string.campus_search_items), style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(C1Spacing.xl)) }
                )
                Surface(color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, CampusPageBorder), shape = C1Radius.control) {
                    Text(stringResource(R.string.campus_all_campus), modifier = Modifier.padding(horizontal = C1Spacing.md, vertical = C1Spacing.lg), style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                listOf("ALL", "LOST", "FOUND").forEach { key ->
                    FilterChip(selected = type == key, onClick = { type = key }, label = { Text(when (key) { "ALL" -> stringResource(R.string.campus_all_items, visible.size); "LOST" -> stringResource(R.string.campus_lost); else -> stringResource(R.string.campus_found) }, style = MaterialTheme.typography.labelSmall) })
                }
            }
        }
        C1StateHost(
            state = contentState,
            modifier = Modifier.fillMaxSize(),
            loading = { C1LoadingState() },
            empty = {
                C1EmptyState(
                    icon = Icons.Default.Folder,
                    title = stringResource(R.string.lostfound_empty_title),
                    message = stringResource(R.string.lostfound_empty_hint),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            error = {
                C1ErrorState(
                    title = stringResource(R.string.campus_refresh_error_title),
                    message = stringResource(R.string.campus_refresh_error_hint),
                    retryLabel = stringResource(R.string.action_retry),
                    onRetry = viewModel::refreshStudyAndCampus
                )
            },
            content = {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = C1Spacing.pagePadding(windowSize), vertical = C1Spacing.xs), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            if (pendingClaims.isNotEmpty()) {
                item { FlagshipSectionTitle("Claim requests", pendingClaims.size.toString() + " awaiting your response") }
                items(pendingClaims, key = { "request_" + it.id }) { request ->
                    FlagshipCard(containerColor = CampusPageBlue) {
                        Text(stringResource(R.string.campus_wants_contact, request.requesterName, request.itemTitle), fontWeight = FontWeight.SemiBold, color = CampusPageInk, style = MaterialTheme.typography.titleSmall)
                        Text(request.message, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            FlagshipPrimaryButton("Accept & share", onClick = { viewModel.respondToClaimRequest(request, true) }, modifier = Modifier.weight(1f))
                            C1Button(
                                text = stringResource(R.string.campus_ignore),
                                onClick = { viewModel.respondToClaimRequest(request, false) },
                                intent = C1ButtonIntent.OUTLINED,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            item { FlagshipSectionTitle("Reported items", visible.size.toString() + " open reports") }
            if (visible.isEmpty()) {
                item {
                    C1EmptyState(
                        icon = Icons.Default.Folder,
                        title = stringResource(R.string.lostfound_empty_title),
                        message = stringResource(R.string.lostfound_empty_hint),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            items(visible, key = { it.id }) { item ->
                FlagshipLostFoundCard(item, isOwner = item.posterUid == uiState.profile.uid, onClaim = { claimItem = item }, onResolve = { viewModel.resolveLostFound(item.id) }, onReport = { viewModel.reportLostFound(item.id) })
            }
        }
        }
    )
    }
    if (showAdd) {
        FlagshipLostFoundReportDialog(onDismiss = { showAdd = false }) { itemType, category, title, description, location, contact ->
            viewModel.addLostFound(itemType, category, title, description, location, contact)
            showAdd = false
        }
    }
    claimItem?.let { item ->
        var message by remember(item.id) { mutableStateOf("") }
        C1Dialog(
            title = stringResource(R.string.campus_claim_title, item.itemTitle),
            onDismiss = { claimItem = null },
            confirmLabel = stringResource(R.string.campus_send_request),
            onConfirm = {
                viewModel.sendClaimRequest(item, message.trim())
                claimItem = null
            },
            dismissLabel = stringResource(R.string.action_cancel),
            confirmEnabled = message.isNotBlank(),
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    Text(stringResource(R.string.campus_claim_hint), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
                    C1TextField(value = message, onValueChange = { message = it }, label = stringResource(R.string.campus_field_verification), minLines = 3)
                }
            }
        )
    }
}

@Composable
private fun FlagshipLostFoundCard(item: LostFoundEntity, isOwner: Boolean, onClaim: () -> Unit, onResolve: () -> Unit, onReport: () -> Unit) {
    FlagshipCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlagshipPill(if (item.type == "FOUND") "FOUND" else "LOST", if (item.type == "FOUND") CampusPageGreenSoft else CampusPageOchre, if (item.type == "FOUND") CampusPageGreen else extendedColors.warning)
            Spacer(Modifier.width(7.dp))
            FlagshipPill(item.category.lowercase().replaceFirstChar { it.uppercase() }, CampusPageBlue, extendedColors.info)
            Spacer(Modifier.weight(1f))
            Text(item.dateFormatted, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
        }
        Spacer(Modifier.height(C1Spacing.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = if (item.type == "FOUND") CampusPageGreenSoft else CampusPageOchre, shape = C1Radius.control) {
                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.padding(C1Spacing.md).size(23.dp), tint = CampusPageGreen)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.itemTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = CampusPageInk)
                Text(item.location, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
                Text(stringResource(R.string.campus_posted_by, item.posterName), style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
            }
        }
        if (item.description.isNotBlank()) {
            Spacer(Modifier.height(C1Spacing.sm))
            Text(item.description, style = MaterialTheme.typography.bodySmall, color = CampusPageMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (item.isResolved) {
            Spacer(Modifier.height(C1Spacing.sm))
            FlagshipPill("Resolved", CampusPageGreenSoft, CampusPageGreen)
        } else {
            Spacer(Modifier.height(C1Spacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isOwner) {
                    FlagshipPrimaryButton("Claim with verification", onClaim, modifier = Modifier.weight(1f))
                } else {
                    FlagshipPrimaryButton("Mark resolved", onResolve, modifier = Modifier.weight(1f))
                }
                C1Button(
                    text = stringResource(R.string.campus_report),
                    onClick = onReport,
                    intent = C1ButtonIntent.GHOST
                )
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
    C1Dialog(
        title = stringResource(R.string.campus_report_item),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.campus_submit_report),
        onConfirm = {
            onSubmit(
                type,
                category.uppercase(Locale.ROOT),
                title.trim(),
                description.trim(),
                location.trim(),
                contact.trim()
            )
        },
        dismissLabel = stringResource(R.string.action_cancel),
        confirmEnabled = title.isNotBlank() && location.isNotBlank() && contact.isNotBlank(),
        dismissOnClickOutside = false,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    listOf("LOST", "FOUND").forEach { option ->
                        FilterChip(selected = type == option, onClick = { type = option }, label = { Text(option) })
                    }
                }
                C1TextField(value = title, onValueChange = { title = it }, label = stringResource(R.string.campus_field_item_name))
                C1TextField(value = category, onValueChange = { category = it }, label = stringResource(R.string.campus_field_category_plain))
                C1TextField(value = description, onValueChange = { description = it }, label = stringResource(R.string.campus_field_description), minLines = 2)
                C1TextField(value = location, onValueChange = { location = it }, label = stringResource(R.string.campus_field_last_seen))
                C1TextField(value = contact, onValueChange = { contact = it }, label = stringResource(R.string.campus_field_contact))
            }
        }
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
    val filtered = remember(uiState.directoryContacts, campus, category, query) {
        uiState.directoryContacts.filter { contact ->
            (campus == "ALL" || contact.officeLocation.contains(campus, true)) &&
                (category == "ALL" || when (category) {
                    "IMPORTANT" -> contact.isEmergencyOrImportant
                    else -> contact.category.equals(category, true)
                }) &&
                (query.isBlank() || listOf(contact.name, contact.designation, contact.department, contact.officeLocation, contact.phone, contact.email).any { it.contains(query, true) })
        }.sortedWith(compareByDescending<DirectoryContactEntity> { it.isEmergencyOrImportant }.thenBy { it.department }.thenBy { it.name })
    }
    val emergency = remember(filtered) { filtered.filter { it.isEmergencyOrImportant } }
    val regular = remember(filtered) { filtered.filterNot { it.isEmergencyOrImportant } }
    val grouped = remember(regular) { regular.groupBy { it.department } }
    val contentState = when {
        uiState.isLoading -> C1ContentState.Loading
        uiState.dataRefreshError -> C1ContentState.Error
        uiState.directoryContacts.isEmpty() -> C1ContentState.Empty
        else -> C1ContentState.Content
    }

    Column(modifier = Modifier.fillMaxSize().background(CampusPageCanvas)) {
        FlagshipSubHeader(
            title = stringResource(R.string.campus_directory_title),
            onBack = onBack,
            subtitle = stringResource(R.string.campus_directory_screen_subtitle)
        )
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = C1Spacing.pagePadding(windowSize), vertical = C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, shape = C1Radius.control,
                placeholder = { Text(stringResource(R.string.campus_search_directory), style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = CampusPageMuted) }
            )
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                items(CAMPUS_FILTERS, key = { it }, contentType = { "campus" }) { key ->
                    FilterChip(selected = campus == key, onClick = { campus = key }, label = { Text(if (key == "ALL") stringResource(R.string.campus_all_contacts) else stringResource(R.string.campus_campus_name, key), style = MaterialTheme.typography.labelSmall) })
                }
            }
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                items(DIRECTORY_CATEGORIES, key = { it }, contentType = { "directory_category" }) { key ->
                    FilterChip(selected = category == key, onClick = { category = key }, label = { Text(if (key == "IMPORTANT") stringResource(R.string.campus_emergency_priority) else key.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall) })
                }
            }
        }
        C1StateHost(
            state = contentState,
            modifier = Modifier.fillMaxSize(),
            loading = { C1LoadingState() },
            empty = {
                C1EmptyState(
                    icon = Icons.Default.Search,
                    title = stringResource(R.string.directory_empty_title),
                    message = stringResource(R.string.directory_empty_hint),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            error = {
                C1ErrorState(
                    title = stringResource(R.string.campus_refresh_error_title),
                    message = stringResource(R.string.campus_refresh_error_hint),
                    retryLabel = stringResource(R.string.action_retry),
                    onRetry = viewModel::refreshStudyAndCampus
                )
            },
            content = {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = C1Spacing.pagePadding(windowSize), vertical = C1Spacing.xs), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            if (emergency.isNotEmpty()) {
                item { FlagshipSectionTitle("Emergency & Priority Desk", emergency.size.toString() + " priority contacts") }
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
                    C1EmptyState(
                        icon = Icons.Default.Search,
                        title = stringResource(R.string.directory_empty_title),
                        message = stringResource(R.string.directory_empty_hint),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        }
    )
    }
    correction?.let { contact ->
        var value by remember(contact.id) { mutableStateOf("") }
        C1Dialog(
            title = stringResource(R.string.campus_suggest_title),
            onDismiss = { correction = null },
            confirmLabel = stringResource(R.string.campus_submit),
            onConfirm = {
                viewModel.submitDirectoryCorrection(contact.id, contact.name, value.trim())
                correction = null
            },
            dismissLabel = stringResource(R.string.action_cancel),
            confirmEnabled = value.isNotBlank(),
            dismissOnClickOutside = false,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    Text(stringResource(R.string.campus_for_contact, contact.name), style = MaterialTheme.typography.bodySmall, color = CampusPageMuted)
                    C1TextField(value = value, onValueChange = { value = it }, label = stringResource(R.string.campus_field_proposed), minLines = 3)
                }
            }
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
                if (contact.isEmergencyOrImportant) FlagshipPill("Priority contact", CampusPageOchre, extendedColors.warning)
                Text(contact.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = CampusPageInk)
                Text(contact.designation + " · " + contact.department, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
                Text(contact.officeLocation, style = MaterialTheme.typography.labelSmall, color = CampusPageGreen, fontWeight = FontWeight.SemiBold)
                if (contact.officeHours.isNotBlank()) Text(contact.officeHours, style = MaterialTheme.typography.labelSmall, color = CampusPageMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (contact.phone.isNotBlank() || contact.email.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    if (contact.phone.isNotBlank()) Surface(color = CampusPageGreenSoft, shape = CircleShape, modifier = Modifier.size(48.dp).clickable(onClick = onCall)) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Call, contentDescription = stringResource(R.string.campus_call_contact, contact.name), tint = CampusPageGreen, modifier = Modifier.size(20.dp)) } }
                    if (contact.email.isNotBlank()) Surface(color = CampusPageBlue, shape = CircleShape, modifier = Modifier.size(48.dp).clickable(onClick = onEmail)) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Email, contentDescription = stringResource(R.string.campus_email_contact, contact.name), tint = extendedColors.info, modifier = Modifier.size(20.dp)) } }
                }
            }
        }
        if (contact.phone.isNotBlank() || contact.email.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text((if (contact.phone.isNotBlank()) contact.phone else "") + (if (contact.phone.isNotBlank() && contact.email.isNotBlank()) " · " else "") + (if (contact.email.isNotBlank()) contact.email else ""), style = MaterialTheme.typography.labelSmall, color = CampusPageMuted)
        }
        C1Button(
            text = stringResource(R.string.campus_suggest_correction),
            onClick = onCorrection,
            intent = C1ButtonIntent.PRIMARY
        )
    }
}
