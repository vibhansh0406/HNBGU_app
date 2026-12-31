package `in`.campusone.app.ui.screens

import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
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
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.ui.screens.admin.ClubEditorDialog
import `in`.campusone.app.ui.screens.admin.CampusEventEditorDialog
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
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        Text(club.name, style = MaterialTheme.typography.titleMedium, color = CampusPageInk)
        Text(stringResource(R.string.campus_club_meta, categoryName(club.category), club.memberCount),
            style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
        if (club.isFollowedByMe) Text(stringResource(R.string.following_club),
            style = MaterialTheme.typography.labelLarge, color = CampusPageGreen)
    }
}

@Composable
private fun categoryName(raw: String): String = when (raw.uppercase()) {
    "TECH" -> stringResource(R.string.campus_category_tech)
    "CULTURAL" -> stringResource(R.string.campus_category_cultural)
    "SPORTS" -> stringResource(R.string.campus_category_sports)
    "LITERARY" -> stringResource(R.string.campus_category_literary)
    "SOCIAL" -> stringResource(R.string.campus_category_social)
    "OTHER" -> stringResource(R.string.campus_category_other)
    "WORKSHOP" -> stringResource(R.string.campus_category_workshop)
    else -> raw.lowercase().replaceFirstChar { it.uppercase() }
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
        FlagshipSubHeader(title = title, onBack = onBack)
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
    if (options.size in 2..3) {
        PageSwitch(options.map { it.second }, options.indexOfFirst { it.first == selected }) {
            onSelect(options[it].first)
        }
    } else {
        androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            items(options, key = { it.first }) { (key, label) ->
                C1FilterChip(label = label, selected = selected == key, onClick = { onSelect(key) })
            }
        }
    }
}

@Composable
fun FlagshipEventsAndClubsScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    onBack: () -> Unit,
    adminState: AdminViewModel.AdminUiState,
    adminViewModel: AdminViewModel,
    onManageClubs: () -> Unit,
    onManageEvents: () -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("ALL") }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var clubDraft by remember { mutableStateOf<ClubEntity?>(null) }
    var filterClubId by rememberSaveable { mutableStateOf<String?>(null) }
    val loading by viewModel.campusLifeLoading.collectAsStateWithLifecycle()
    val failed by viewModel.campusLifeError.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.profile.uid, uiState.profile.collegeId) {
        if (uiState.profile.uid.isNotBlank()) viewModel.refreshCampusLife()
    }
    val link by viewModel.contentLink.collectAsStateWithLifecycle()
    var targetId by rememberSaveable { mutableStateOf<String?>(null) }
    val canCreate = adminState.identityLoaded && !adminState.sessionExpired && adminState.can(AdminPermission.MANAGE_EVENTS)
    val events = uiState.events.filter { it.isApproved && !it.isFlagged }
        .filter { filterClubId == null || it.clubId == filterClubId }
        .filter { targetId == null || it.id == targetId }
        .filter { category == "ALL" || it.category.equals(category, true) }
        .filter { query.isBlank() || it.title.contains(query, true) || it.clubName.contains(query, true) || it.venue.contains(query, true) }
        .sortedBy { it.eventEpochMillis }
    val clubs = uiState.clubs.filter { it.isApproved && !it.isFlagged }
        .filter { targetId == null || it.id == targetId }
        .filter { category == "ALL" || it.category.equals(category, true) }
        .filter { query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true) }
    val filtered = query.isNotBlank() || category != "ALL" || filterClubId != null || targetId != null
    val clearFilters: () -> Unit = {
        query = ""
        category = "ALL"
        filterClubId = null
        targetId = null
    }
    LaunchedEffect(link) {
        val target = link ?: return@LaunchedEffect
        if (target.kind.uppercase() !in setOf("EVENT", "CLUB") || target.id.isBlank()) return@LaunchedEffect
        clearFilters()
        page = if (target.kind.uppercase() == "CLUB") 1 else 0
        targetId = target.id
        viewModel.consumeLink(target)
    }
    CampusList(
        title = stringResource(R.string.events_clubs),
        subtitle = stringResource(R.string.campus_events_subtitle),
        onBack = onBack,
        actionLabel = if (canCreate) stringResource(if (page == 0) R.string.campus_create_event else R.string.adm_add_club) else null,
        onAction = if (canCreate) ({
            if (page == 0) showCreate = true else clubDraft = ClubEntity(
                id = java.util.UUID.randomUUID().toString(), collegeId = adminState.collegeId,
                name = "", description = "", category = "OTHER", memberCount = 0, contactEmail = "",
                socialLink = "", adminUid = adminState.profile.uid, adminName = adminState.profile.name, isApproved = true)
        }) else null
    ) {
        item("switch") {
            PageSwitch(listOf(stringResource(R.string.river_events), stringResource(R.string.river_clubs)), page) { page = it; clearFilters() }
        }
        item("refresh") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (loading) CircularProgressIndicator(Modifier.size(20.dp))
                TextButton(onClick = { viewModel.refreshCampusLife(force = true) }, enabled = !loading) {
                    Text(stringResource(R.string.campus_refresh_feed))
                }
                if (failed) Text(stringResource(R.string.campus_feed_cached), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error)
            }
        }
        if (canCreate) item("manage") {
            TextButton(onClick = if (page == 0) onManageEvents else onManageClubs) {
                Text(stringResource(if (page == 0) R.string.campus_manage_events else R.string.campus_manage_clubs))
            }
        }
        if (targetId != null) item("linked_item") {
            TextButton(onClick = clearFilters) { Text(stringResource(R.string.campus_show_all)) }
        }
        if (page == 0 && filterClubId != null) item("club_filter") {
            C1FilterChip(label = uiState.clubs.firstOrNull { it.id == filterClubId }?.name ?: stringResource(R.string.river_clubs),
                selected = true, onClick = { filterClubId = null })
        }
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
                    "SOCIAL" to stringResource(R.string.campus_category_social),
                    "WORKSHOP" to stringResource(R.string.campus_category_workshop),
                    "OTHER" to stringResource(R.string.campus_category_other)
                ),
                category
            ) { category = it }
        }
        if (page == 0) {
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
        } else {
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
            FlagshipClubCard(club, onFollow = { viewModel.toggleFollowClub(club.id, !club.isFollowedByMe) },
                onOpenEvents = { clearFilters(); filterClubId = club.id; page = 0 })
        }
        }
    }
    if (showCreate && canCreate) {
        CampusEventEditorDialog(adminState, adminViewModel, initialClubId = filterClubId.orEmpty(), onDismiss = { showCreate = false })
    }
    clubDraft?.takeIf { canCreate }?.let { club ->
        ClubEditorDialog(club, isEditing = false, viewModel = adminViewModel, onDismiss = { clubDraft = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagshipEventCard(event: CampusEventEntity, onRsvp: (EventRsvpStatus) -> Unit, onReport: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
            verticalAlignment = Alignment.CenterVertically) {
            if (event.eventEpochMillis > 0L) {
                val day = java.time.Instant.ofEpochMilli(event.eventEpochMillis).atZone(HOME_CAMPUS_ZONE)
                val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(day.format(java.time.format.DateTimeFormatter.ofPattern("dd", locale)),
                        style = MaterialTheme.typography.headlineMedium, color = CampusPageGreen)
                    Text(day.format(java.time.format.DateTimeFormatter.ofPattern("MMM", locale)),
                        style = MaterialTheme.typography.labelLarge, color = CampusPageMuted)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(event.title, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }, color = CampusPageInk)
                Text(listOf(event.eventDateFormatted, event.venue).filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            val category = categoryName(event.category)
            val organiser = if (event.clubName.isBlank()) "" else stringResource(R.string.campus_organised_by, event.clubName)
            val context = listOf(organiser, category).filter(String::isNotBlank).joinToString(" · ")
            if (context.isNotEmpty()) Text(context, style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
        }
        if (event.description.isNotBlank()) {
            Text(event.description, style = MaterialTheme.typography.bodyMedium, color = CampusPageInk)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            if (event.eventEpochMillis > System.currentTimeMillis()) {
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
            C1LiquidToggleChip(
                label = stringResource(R.string.campus_rsvp_not_going_count, event.notGoingCount),
                selected = event.myRsvpStatus == "NOT_GOING",
                onClick = { onRsvp(if (event.myRsvpStatus == "NOT_GOING") EventRsvpStatus.NONE else EventRsvpStatus.NOT_GOING) }
            )
            }
            TextButton(onClick = onReport, modifier = Modifier.heightIn(min = C1Height.touch)) {
                Text(stringResource(R.string.community_report))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagshipClubCard(club: ClubEntity, onFollow: () -> Unit, onOpenEvents: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(club.name, style = MaterialTheme.typography.titleLarge, color = CampusPageInk,
            modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.campus_club_meta, categoryName(club.category), club.memberCount),
            style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
        if (club.description.isNotBlank()) {
            Text(club.description, style = MaterialTheme.typography.bodyMedium, color = CampusPageInk)
        }
        if (club.contactEmail.isNotBlank()) {
            SelectionContainer { Text(club.contactEmail, style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted) }
        }
        if (club.socialLink.startsWith("https://", ignoreCase = true)) {
            val context = LocalContext.current
            TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(club.socialLink))) } }) {
                Text(stringResource(R.string.campus_club_website))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            C1LiquidToggleChip(label = stringResource(if (club.isFollowedByMe) R.string.following_club else R.string.follow_club),
                selected = club.isFollowedByMe, onClick = onFollow)
            TextButton(onClick = onOpenEvents) { Text(stringResource(R.string.campus_club_events)) }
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
    val link by viewModel.contentLink.collectAsStateWithLifecycle()
    var targetId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(link) {
        val target = link ?: return@LaunchedEffect
        if (target.kind.uppercase() != "LOST_FOUND" || target.id.isBlank()) return@LaunchedEffect
        type = "ALL"
        query = ""
        targetId = target.id
        viewModel.consumeLink(target)
    }
    val visible = uiState.lostFoundItems.filter { !it.isArchived && !it.isHidden && !it.isFlagged }
        .filter { targetId == null || it.id == targetId }
        .filter { type == "ALL" || it.type == type }
        .filter { query.isBlank() || it.itemTitle.contains(query, true) || it.description.contains(query, true) || it.location.contains(query, true) }
        .sortedByDescending { it.createdAtMillis }
    val saving by viewModel.savingCampusAction.collectAsStateWithLifecycle()
    val failed by viewModel.campusActionFailed.collectAsStateWithLifecycle()
    val openIds = uiState.lostFoundItems.asSequence()
        .filter { !it.isResolved && !it.isHidden && !it.isArchived && it.posterUid == uiState.profile.uid }
        .map { it.id }.toHashSet()
    val mine = uiState.contactRequests.filter { it.requesterUid == uiState.profile.uid }.associateBy { it.itemId }
    val pendingClaims = uiState.contactRequests.filter { request ->
        request.status == "PENDING" && request.itemId in openIds
    }
    val filtered = query.isNotBlank() || type != "ALL" || targetId != null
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
        if (targetId != null) item("linked_item") {
            TextButton(onClick = { targetId = null }) { Text(stringResource(R.string.campus_show_all)) }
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
        item { C1SectionHeader(stringResource(R.string.campus_section_reported_items), subtitle = stringResource(R.string.campus_open_reports_count, visible.count { !it.isResolved })) }
        if (visible.isEmpty()) {
            item {
                C1EmptyState(
                    icon = Icons.Default.Key,
                    title = stringResource(R.string.campus_empty_matching_reports_title),
                    message = stringResource(R.string.campus_empty_matching_reports_body),
                    actionLabel = if (filtered) stringResource(R.string.notice_clear_filters) else null,
                    onAction = if (filtered) ({ query = ""; type = "ALL"; targetId = null }) else null,
                    compact = true
                )
            }
        }
        items(visible, key = { it.id }) { item ->
            FlagshipLostFoundCard(item, claim = mine[item.id], isOwner = item.posterUid == uiState.profile.uid, onClaim = { claimItem = item }, onResolve = { viewModel.resolveLostFound(item.id) }, onReport = { viewModel.reportLostFound(item.id) })
        }
    }
    if (showAdd) {
        FlagshipLostFoundReportDialog(saving, failed, onDismiss = { if (!saving) showAdd = false }) { itemType, category, title, description, location, contact ->
            viewModel.addLostFound(itemType, category, title, description, location, contact) { showAdd = false }
        }
    }
    claimItem?.let { item ->
        var message by remember(item.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!saving) claimItem = null },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    C1SectionHeader(stringResource(R.string.campus_verify_claim_title, item.itemTitle))
                    Text(stringResource(R.string.campus_verify_claim_body), style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text(stringResource(R.string.campus_field_verification_message)) }, minLines = 3)
                    CampusSaveFeedback(saving, failed)
                }
            },
            confirmButton = { TextButton(enabled = !saving && message.isNotBlank(), onClick = { viewModel.sendClaimRequest(item, message.trim()) { claimItem = null } }) { Text(stringResource(R.string.campus_send_request)) } },
            dismissButton = { TextButton(onClick = { if (!saving) claimItem = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagshipLostFoundCard(item: LostFoundEntity, claim: `in`.campusone.app.data.local.entity.LostFoundContactRequestEntity?, isOwner: Boolean, onClaim: () -> Unit, onResolve: () -> Unit, onReport: () -> Unit) {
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
                when {
                    isOwner -> FlagshipPrimaryButton(stringResource(R.string.campus_mark_resolved), onResolve)
                    claim?.status == "PENDING" -> FlagshipPill(stringResource(R.string.lf_pending), CampusPageBlue, extendedColors.info)
                    claim?.status == "IGNORED" -> Text(stringResource(R.string.lf_ignored), color = CampusPageMuted)
                    claim?.status == "ACCEPTED" -> Column {
                        Text(stringResource(R.string.lf_approved), style = MaterialTheme.typography.labelLarge, color = CampusPageGreen)
                        SelectionContainer { Text(claim.revealedContactInfo.orEmpty(), color = CampusPageInk) }
                    }
                    else -> FlagshipPrimaryButton(stringResource(R.string.campus_claim_with_verification), onClaim)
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
    saving: Boolean,
    failed: Boolean,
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
                CampusSaveFeedback(saving, failed)
            }
        },
        confirmButton = { TextButton(enabled = !saving && description.isNotBlank() && title.isNotBlank() && location.isNotBlank() && contact.isNotBlank(), onClick = { onSubmit(type, category.uppercase(Locale.ROOT), title.trim(), description.trim(), location.trim(), contact.trim()) }) { Text(stringResource(R.string.campus_submit_report)) } },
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
        val saving by viewModel.savingCampusAction.collectAsStateWithLifecycle()
        val failed by viewModel.campusActionFailed.collectAsStateWithLifecycle()
        var value by remember(contact.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!saving) correction = null },
            title = { Text(stringResource(R.string.campus_suggest_correction_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Text(stringResource(R.string.campus_correction_for, contact.name), style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
                    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(stringResource(R.string.campus_field_proposed_update)) }, minLines = 3)
                    CampusSaveFeedback(saving, failed)
                }
            },
            confirmButton = { TextButton(enabled = !saving && value.isNotBlank(), onClick = { viewModel.submitDirectoryCorrection(contact.id, contact.name, value.trim()) { correction = null } }) { Text(stringResource(R.string.campus_submit)) } },
            dismissButton = { TextButton(onClick = { if (!saving) correction = null }) { Text(stringResource(R.string.action_cancel)) } }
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
    val priority = contact.isEmergencyOrImportant
    Column(
        Modifier.fillMaxWidth()
            .then(if (priority) Modifier.background(extendedColors.warningContainer, C1Radius.card)
                .padding(C1Spacing.lg) else Modifier),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        if (priority) {
            Text(stringResource(R.string.campus_badge_priority_contact),
                style = MaterialTheme.typography.labelLarge, color = extendedColors.warning)
        } else {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(C1Spacing.xs))
        }
        Text(contact.name, style = MaterialTheme.typography.titleMedium,
            color = CampusPageInk, modifier = Modifier.semantics { heading() })
        val role = listOf(contact.designation, contact.department).filter(String::isNotBlank).joinToString(" · ")
        if (role.isNotEmpty()) Text(role, style = MaterialTheme.typography.bodyMedium, color = CampusPageMuted)
        val office = listOf(contact.officeLocation, contact.officeHours).filter(String::isNotBlank).joinToString(" · ")
        if (office.isNotEmpty()) Text(office, style = MaterialTheme.typography.bodyMedium, color = CampusPageInk)
        if (contact.phone.isNotBlank()) {
            ContactAction(contact.phone, stringResource(R.string.campus_cd_call, contact.name), Icons.Default.Call, onCall)
        }
        if (contact.email.isNotBlank()) {
            ContactAction(contact.email, stringResource(R.string.campus_cd_email, contact.name), Icons.Default.Email, onEmail)
        }
        TextButton(onClick = onCorrection, modifier = Modifier.heightIn(min = C1Height.touch)) {
            Text(stringResource(R.string.campus_suggest_correction_action))
        }
    }
}

@Composable
private fun ContactAction(
    value: String,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = C1Height.touch).c1FocusRing(C1Radius.control)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(vertical = C1Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = CampusPageGreen, modifier = Modifier.size(20.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            color = CampusPageGreen, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun CampusSaveFeedback(saving: Boolean, failed: Boolean) {
    if (saving) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
            CircularProgressIndicator(Modifier.size(20.dp))
            Text(stringResource(R.string.lf_saving), style = MaterialTheme.typography.bodyMedium)
        }
    } else if (failed) {
        Text(stringResource(R.string.campus_mutation_failed), color = MaterialTheme.colorScheme.error)
    }
}
