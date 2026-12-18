package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.theme.C1MaxContentWidth
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.StudyResourceEntity
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.GradingScaleType
import `in`.campusone.app.domain.usecase.SemesterGpaRecord
import `in`.campusone.app.ui.components.C1Avatar
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1CompactStatCard
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1Fab
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1FeatureCard
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1ContentState
import `in`.campusone.app.ui.components.C1StateHost
import `in`.campusone.app.ui.components.C1StatTile
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.rememberIsScrollingUp
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1ErrorState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import `in`.campusone.app.ui.components.LocalOpenCommandPalette
import `in`.campusone.app.ui.components.HubActionCard
import `in`.campusone.app.ui.components.HubGroupCard
import `in`.campusone.app.ui.components.HubListRow
import `in`.campusone.app.ui.components.HubProfileStrip
import `in`.campusone.app.ui.components.HubRowItem
import `in`.campusone.app.ui.components.HubSearchEntry
import `in`.campusone.app.ui.components.HubTileGrid
import `in`.campusone.app.ui.components.HubTileItem
import `in`.campusone.app.ui.motion.sharedAxisX
import `in`.campusone.app.ui.viewmodel.CommunityViewModel
import `in`.campusone.app.ui.viewmodel.CoreViewModel
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import `in`.campusone.app.ui.screens.admin.AdminAssignmentsScreen
import `in`.campusone.app.ui.screens.admin.AdminClubsScreen
import `in`.campusone.app.ui.screens.admin.AdminDirectoryScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import `in`.campusone.app.ui.screens.admin.AdminEventsScreen
import `in`.campusone.app.ui.screens.admin.AdminExamsScreen
import `in`.campusone.app.ui.screens.admin.AdminHubScreen
import `in`.campusone.app.ui.screens.admin.AdminLostFoundScreen
import `in`.campusone.app.ui.screens.admin.AdminNoticesScreen
import `in`.campusone.app.ui.screens.admin.AdminSubjectsScreen
import `in`.campusone.app.ui.screens.admin.AdminTimetableScreen
import `in`.campusone.app.ui.screens.admin.ModeratorManagementScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminAcademicScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminMonitorTerminalScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminAuditScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminContentScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminModerationScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminAnalyticsScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminPanelScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminRolesScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminSection
import `in`.campusone.app.ui.screens.admin.SuperAdminSettingsScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminUsersScreen
import `in`.campusone.app.ui.viewmodel.ModeratorViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoreHubScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    onSignOut: () -> Unit = {},
    onOpenTimetable: () -> Unit = {},
    onOpenAttendance: () -> Unit = {},
    onOpenNotices: () -> Unit = {},
    deepLink: MoreSubScreen? = null,
    onDeepLinkConsumed: () -> Unit = {},
    adminViewModel: `in`.campusone.app.ui.viewmodel.AdminViewModel = hiltViewModel(),
    moderatorViewModel: `in`.campusone.app.ui.viewmodel.ModeratorViewModel = hiltViewModel(),
    communityViewModel: CommunityViewModel = hiltViewModel(),
    coreViewModel: CoreViewModel = hiltViewModel(),
    onNotificationNavigate: (targetType: String, targetId: String) -> Unit = { _, _ -> },
    focusPostId: String? = null,
    onFocusPostConsumed: () -> Unit = {},
    focusAssignmentId: String? = null,
    onFocusAssignmentConsumed: () -> Unit = {}
) {
    var activeScreen by rememberSaveable { mutableStateOf(MoreSubScreen.HUB) }
    val onNavigate = { screen: MoreSubScreen -> activeScreen = screen }
    LaunchedEffect(deepLink) {
        if (deepLink != null) {
            activeScreen = deepLink
            onDeepLinkConsumed()
        }
    }
    LaunchedEffect(focusPostId) {
        if (focusPostId != null) {
            onFocusPostConsumed()
        }
    }
    BackHandler(enabled = activeScreen != MoreSubScreen.HUB) {
        onNavigate(screenParent[activeScreen] ?: MoreSubScreen.HUB)
    }
    AnimatedContent(
        targetState = activeScreen,
        transitionSpec = sharedAxisX { from, to ->
            to != MoreSubScreen.HUB && screenParent[from] != to
        },
        label = "moreHub"
    ) { screen ->
        MoreHubBody(
            activeScreen = screen,
            onNavigate = onNavigate,
            uiState = uiState,
            viewModel = viewModel,
            onSignOut = onSignOut,
            onOpenTimetable = onOpenTimetable,
            onOpenAttendance = onOpenAttendance,
            onOpenNotices = onOpenNotices,
            adminViewModel = adminViewModel,
            moderatorViewModel = moderatorViewModel,
            communityViewModel = communityViewModel,
            coreViewModel = coreViewModel,
            onNotificationNavigate = onNotificationNavigate,
            focusPostId = focusPostId,
            onFocusPostConsumed = onFocusPostConsumed,
            focusAssignmentId = focusAssignmentId,
            onFocusAssignmentConsumed = onFocusAssignmentConsumed
        )
    }
}

@Composable
private fun FeatureHubCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconColor: Color = MaterialTheme.colorScheme.secondary,
    onClick: () -> Unit
) {
    C1FeatureCard(
        modifier = Modifier.fillMaxWidth(),
        icon = icon,
        title = title,
        description = subtitle,
        iconColor = iconColor,
        onClick = onClick
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MoreHubBody(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    onSignOut: () -> Unit = {},
    onOpenTimetable: () -> Unit = {},
    onOpenAttendance: () -> Unit = {},
    onOpenNotices: () -> Unit = {},
    activeScreen: MoreSubScreen,
    onNavigate: (MoreSubScreen) -> Unit,
    adminViewModel: `in`.campusone.app.ui.viewmodel.AdminViewModel = hiltViewModel(),
    moderatorViewModel: `in`.campusone.app.ui.viewmodel.ModeratorViewModel = hiltViewModel(),
    communityViewModel: CommunityViewModel = hiltViewModel(),
    coreViewModel: CoreViewModel = hiltViewModel(),
    onNotificationNavigate: (targetType: String, targetId: String) -> Unit = { _, _ -> },
    focusPostId: String? = null,
    onFocusPostConsumed: () -> Unit = {},
    focusAssignmentId: String? = null,
    onFocusAssignmentConsumed: () -> Unit = {}
) {
    var showRoleRequest by rememberSaveable { mutableStateOf(false) }
    var requestedRole by rememberSaveable { mutableStateOf(UserRole.CR.name) }
    var roleRequestNote by rememberSaveable { mutableStateOf("") }
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }

    // Owner/Admin uses only the Super Admin portal. Moderators use the normal Admin Portal.
    val isAdminOrStaff = uiState.profile.role == UserRole.ADMIN ||
        (uiState.profile.role == UserRole.MODERATOR && uiState.profile.isModeratorApproved)
    val adminState by adminViewModel.uiState.collectAsStateWithLifecycle()
    val coreState by coreViewModel.uiState.collectAsStateWithLifecycle()
    val isSuperAdmin = adminState.identity.isOwner
    val adminFeedbackHost = remember { SnackbarHostState() }
    LaunchedEffect(adminViewModel) {
        adminViewModel.messages.collect { adminFeedbackHost.showSnackbar(it) }
    }

    LaunchedEffect(uiState.profile.uid, uiState.profile.sectionKey, uiState.profile.role, uiState.profile.isModeratorApproved) {
        if (uiState.profile.uid.isNotBlank()) {
            adminViewModel.init(uiState.profile)
            moderatorViewModel.init()
        }
    }

    // A redirect effect alone can compose the restricted screen for one frame.
    val privileged = activeScreen == MoreSubScreen.ACADEMIC_REVIEW_TASKS ||
        activeScreen.name.startsWith("SUPER_ADMIN") || activeScreen.name.startsWith("ADMIN_")
    if (privileged) {
        if (!adminState.identityLoaded || uiState.profile.uid.isBlank() ||
            uiState.profile.uid != coreState.profile.uid
        ) {
            `in`.campusone.app.ui.components.C1LoadingState()
            return
        }
        val destination = when {
            adminState.sessionExpired -> MoreSubScreen.HUB
            activeScreen == MoreSubScreen.ACADEMIC_REVIEW_TASKS -> when {
                isSuperAdmin -> MoreSubScreen.SUPER_ADMIN_MONITOR
                uiState.profile.isActiveModerator -> MoreSubScreen.ADMIN_MODERATION
                else -> MoreSubScreen.HUB
            }
            activeScreen.name.startsWith("SUPER_ADMIN") && !isSuperAdmin -> MoreSubScreen.HUB
            !isSuperAdmin && !isAdminOrStaff -> MoreSubScreen.HUB
            else -> activeScreen
        }
        if (destination != activeScreen) {
            LaunchedEffect(destination) { onNavigate(destination) }
            return
        }
    }

    if (activeScreen == MoreSubScreen.NOTIFICATIONS) {
        NotificationsScreen(
            viewModel = communityViewModel,
            onBack = { onNavigate(MoreSubScreen.HUB) },
            onNavigate = { targetType, targetId ->
                onNotificationNavigate(targetType, targetId)
            }
        )
        return
    }
    if (activeScreen == MoreSubScreen.PROFILE) {
        Column(modifier = Modifier.fillMaxSize().c1ScreenBackground()) {
            Box(modifier = Modifier.weight(1f)) {
                StudentProfileScreen(
                    uiState = coreState,
                    avatarUrl = coreState.avatarUrl,
                    onBack = { onNavigate(MoreSubScreen.HUB) },
                    onSaveProfile = coreViewModel::updateAcademicProfile
                )
            }
        }
        return
    }

    if (activeScreen == MoreSubScreen.CAMPUS_COMMUNITY) {
        FlagshipCampusCommunityOverview(
            uiState = uiState,
            onBack = { onNavigate(MoreSubScreen.HUB) },
            onOpenEvents = { onNavigate(MoreSubScreen.EVENTS_CLUBS) },
            onOpenLostFound = { onNavigate(MoreSubScreen.LOST_FOUND) },
            onOpenDirectory = { onNavigate(MoreSubScreen.DIRECTORY) },
            onOpenNotifications = { onNavigate(MoreSubScreen.NOTIFICATIONS) },
            onOpenProfile = { onNavigate(MoreSubScreen.PROFILE) }
        )
        return
    }
    if (activeScreen == MoreSubScreen.EVENTS_CLUBS) {
        FlagshipEventsAndClubsScreen(
            uiState = uiState,
            viewModel = viewModel,
            onBack = { onNavigate(MoreSubScreen.HUB) },
            onOpenNotifications = { onNavigate(MoreSubScreen.NOTIFICATIONS) },
            onOpenProfile = { onNavigate(MoreSubScreen.PROFILE) }
        )
        return
    }
    if (activeScreen == MoreSubScreen.LOST_FOUND) {
        FlagshipLostAndFoundScreen(
            uiState = uiState,
            viewModel = viewModel,
            onBack = { onNavigate(MoreSubScreen.HUB) },
            onOpenNotifications = { onNavigate(MoreSubScreen.NOTIFICATIONS) },
            onOpenProfile = { onNavigate(MoreSubScreen.PROFILE) }
        )
        return
    }
    if (activeScreen == MoreSubScreen.DIRECTORY) {
        FlagshipCampusDirectoryScreen(
            uiState = uiState,
            viewModel = viewModel,
            onBack = { onNavigate(MoreSubScreen.HUB) },
            onOpenNotifications = { onNavigate(MoreSubScreen.NOTIFICATIONS) },
            onOpenProfile = { onNavigate(MoreSubScreen.PROFILE) }
        )
        return
    }

    if (activeScreen == MoreSubScreen.HUB || activeScreen == MoreSubScreen.COMMUNITY) {
        val ws = windowSize
        val profile = coreState.profile
        val greeting = when {
            profile.name.isNotBlank() -> stringResource(R.string.home_greeting, profile.name)
            else -> stringResource(R.string.hub_greeting_default)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                
        ) {
            FlagshipAppHeader(
                campusName = profile.collegeName,
                userName = profile.name,
                avatarUrl = coreState.avatarUrl,
                onNotifications = { onNavigate(MoreSubScreen.NOTIFICATIONS) },
                onProfile = { onNavigate(MoreSubScreen.PROFILE) }
            )
            PullToRefreshBox(isRefreshing = uiState.isLoading, onRefresh = viewModel::refreshStudyAndCampus, modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = C1Spacing.pagePadding(ws))
                    .widthIn(max = C1MaxContentWidth(ws)),
                contentPadding = PaddingValues(top = C1Spacing.lg, bottom = C1Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.xl)
            ) {
            if (uiState.dataRefreshError) item(key = "sync") { SavedContentBanner(viewModel::refreshStudyAndCampus) }
            // ===== Identity =====
            item {
                HubProfileStrip(
                    name = profile.name.ifBlank { stringResource(R.string.hub_greeting_default) },
                    detail = stringResource(R.string.hub_profile_detail, profile.semester, profile.section, profile.courseName),
                    avatar = {
                        C1Avatar(
                            name = profile.name,
                            size = 48.dp,
                            imageUrl = coreState.avatarUrl,
                            fontSize = 20
                        )
                    },
                    onClick = { onNavigate(MoreSubScreen.PROFILE) }
                )
            }

            // ===== One search entry for everything =====
            item {
                val openPalette = LocalOpenCommandPalette.current
                if (openPalette != null) {
                    HubSearchEntry(hint = stringResource(R.string.hub_search_hint), onClick = openPalette)
                }
            }

            // ===== Study =====
            item { C1SectionHeader(title = stringResource(R.string.cmd_group_study)) }
            item {
                HubTileGrid(
                    tint = extendedColors.brandForeground,
                    items = listOf(
                        HubTileItem(
                            title = stringResource(R.string.notes_pyq),
                            subtitle = pluralStringResource(R.plurals.hub_tile_files, uiState.resources.size, uiState.resources.size),
                            icon = Icons.Default.Description
                        ) { onNavigate(MoreSubScreen.NOTES_PYQ) },
                        HubTileItem(
                            title = stringResource(R.string.assignments_title),
                            subtitle = pluralStringResource(
                                R.plurals.hub_tile_pending,
                                uiState.assignments.count { !it.isCompleted && it.isAddedToPersonalList },
                                uiState.assignments.count { !it.isCompleted && it.isAddedToPersonalList }
                            ),
                            icon = Icons.Default.Assignment
                        ) { onNavigate(MoreSubScreen.ASSIGNMENTS) },
                        HubTileItem(
                            title = stringResource(R.string.cmd_exams),
                            subtitle = pluralStringResource(R.plurals.hub_tile_exams, uiState.exams.size, uiState.exams.size),
                            icon = Icons.Default.Quiz
                        ) { onNavigate(MoreSubScreen.EXAMS_SYLLABUS) }
                    )
                )
            }

            // ===== Campus =====
            item { C1SectionHeader(title = stringResource(R.string.cmd_group_campus)) }
            item {
                HubTileGrid(
                    tint = MaterialTheme.colorScheme.secondary,
                    items = listOf(
                        HubTileItem(
                            title = stringResource(R.string.events_clubs),
                            subtitle = pluralStringResource(R.plurals.hub_tile_events, uiState.events.size, uiState.events.size),
                            icon = Icons.Default.Event
                        ) { onNavigate(MoreSubScreen.EVENTS_CLUBS) },
                        HubTileItem(
                            title = stringResource(R.string.cmd_lostfound),
                            subtitle = pluralStringResource(R.plurals.hub_tile_active, uiState.lostFoundItems.size, uiState.lostFoundItems.size),
                            icon = Icons.Default.Search
                        ) { onNavigate(MoreSubScreen.LOST_FOUND) },
                        HubTileItem(
                            title = stringResource(R.string.cmd_directory),
                            subtitle = pluralStringResource(R.plurals.hub_tile_contacts, uiState.directoryContacts.size, uiState.directoryContacts.size),
                            icon = Icons.Default.Contacts
                        ) { onNavigate(MoreSubScreen.DIRECTORY) }
                    )
                )
            }

            // ===== Account =====
            item { C1SectionHeader(title = stringResource(R.string.hub_account)) }
            item {
                HubGroupCard(
                    rows = listOf(
                        HubRowItem(
                            title = stringResource(R.string.profile_title),
                            subtitle = stringResource(R.string.profile_subtitle),
                            icon = Icons.Default.Person,
                            onClick = { onNavigate(MoreSubScreen.PROFILE) }
                        ),
                        HubRowItem(
                            title = stringResource(R.string.hub_settings_title),
                            subtitle = stringResource(R.string.hub_settings_subtitle),
                            icon = Icons.Default.Settings,
                            onClick = { onNavigate(MoreSubScreen.SETTINGS) }
                        ),
                        HubRowItem(
                            title = stringResource(R.string.privacy_policy),
                            icon = Icons.Default.PrivacyTip,
                            onClick = { onNavigate(MoreSubScreen.PRIVACY_POLICY) }
                        ),
                        HubRowItem(
                            title = stringResource(R.string.hub_sign_out_title),
                            icon = Icons.Default.Logout,
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { showLogoutConfirm = true }
                        )
                    )
                )
            }

            // ===== Administration (authorized users only) =====
            if (isSuperAdmin || isAdminOrStaff) {
                item {
                    C1SectionHeader(
                        title = stringResource(R.string.hub_administration_title),
                        actionLabel = null,
                        onAction = null
                    )
                }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                    ) {
                        if (isSuperAdmin) {
                            HubListRow(
                                title = stringResource(R.string.more_module_super_admin),
                                subtitle = stringResource(R.string.hub_superadmin_sub),
                                icon = Icons.Default.Shield,
                                iconColor = MaterialTheme.colorScheme.error,
                                onClick = {
                                    adminViewModel.init(uiState.profile)
                                    onNavigate(MoreSubScreen.SUPER_ADMIN)
                                }
                            )
                        }
                        if (isAdminOrStaff) {
                            HubListRow(
                                title = stringResource(R.string.admin_panel),
                                subtitle = stringResource(R.string.hub_admin_sub),
                                icon = Icons.Default.School,
                                iconColor = MaterialTheme.colorScheme.secondary,
                                onClick = {
                                    adminViewModel.init(uiState.profile)
                                    onNavigate(MoreSubScreen.ADMIN_PANEL)
                                }
                            )
                        }
                    }
                }
            }

            // ===== Role Request (students only) =====
            if (uiState.profile.role == UserRole.STUDENT) {
                item {
                    C1SectionHeader(
                        title = stringResource(R.string.hub_role_requests_title),
                        actionLabel = null,
                        onAction = null
                    )
                }
                item {
                    HubListRow(
                        title = stringResource(R.string.hub_request_role_title),
                        subtitle = stringResource(R.string.hub_role_sub),
                        icon = Icons.Default.AccountCircle,
                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { showRoleRequest = true }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(C1Spacing.md)) }
        }
        }
        }

        if (showRoleRequest) {
            C1Dialog(
                title = stringResource(R.string.hub_request_role_title),
                onDismiss = { showRoleRequest = false },
                confirmLabel = stringResource(R.string.more_request_role_send),
                onConfirm = {
                    viewModel.requestRole(
                        UserRole.entries.firstOrNull { it.name == requestedRole } ?: UserRole.CR,
                        roleRequestNote.trim()
                    )
                    showRoleRequest = false
                },
                dismissLabel = stringResource(R.string.action_cancel),
                dismissOnClickOutside = false,
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.more_request_role_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            requestableRoles.forEach { role ->
                                FilterChip(
                                    selected = requestedRole == role.name,
                                    onClick = { requestedRole = role.name },
                                    label = { Text(role.name) }
                                )
                            }
                        }
                        C1TextField(
                            value = roleRequestNote,
                            onValueChange = { roleRequestNote = it },
                            label = stringResource(R.string.more_request_note_label),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            )
        }

        if (showLogoutConfirm) {
            C1Dialog(
                title = stringResource(R.string.hub_sign_out_dialog_title),
                onDismiss = { showLogoutConfirm = false },
                confirmLabel = stringResource(R.string.hub_sign_out_dialog_confirm),
                onConfirm = {
                    onSignOut()
                    showLogoutConfirm = false
                },
                confirmIntent = C1ButtonIntent.DANGER,
                dismissLabel = stringResource(R.string.action_cancel),
                content = {
                    Text(
                        text = stringResource(R.string.hub_sign_out_dialog_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
    } else {
        val moduleTitle = when (activeScreen) {
            MoreSubScreen.NOTES_PYQ -> stringResource(R.string.more_module_notes_pyq)
            MoreSubScreen.ASSIGNMENTS -> stringResource(R.string.more_module_assignments)
            MoreSubScreen.EXAMS_SYLLABUS -> stringResource(R.string.more_module_exams)
            MoreSubScreen.SETTINGS -> stringResource(R.string.hub_settings_title)
            MoreSubScreen.PRIVACY_POLICY -> stringResource(R.string.more_module_privacy)
            MoreSubScreen.ADMIN_PANEL -> stringResource(R.string.hub_administration_title)
            MoreSubScreen.ADMIN_MODERATORS -> stringResource(R.string.more_module_moderators)
            MoreSubScreen.ADMIN_SUBJECTS -> stringResource(R.string.more_module_subjects)
            MoreSubScreen.ADMIN_TIMETABLE -> stringResource(R.string.more_module_timetable)
            MoreSubScreen.ADMIN_NOTICES -> stringResource(R.string.more_module_notices)
            MoreSubScreen.ADMIN_ASSIGNMENTS -> stringResource(R.string.more_module_assignments_admin)
            MoreSubScreen.ADMIN_EXAMS -> stringResource(R.string.more_module_exams_admin)
            MoreSubScreen.ADMIN_CLUBS -> stringResource(R.string.more_module_clubs)
            MoreSubScreen.ADMIN_EVENTS -> stringResource(R.string.more_module_events_admin)
            MoreSubScreen.ADMIN_LOST_FOUND -> stringResource(R.string.more_module_lost_found_admin)
            MoreSubScreen.ADMIN_DIRECTORY -> stringResource(R.string.more_module_directory_admin)
            MoreSubScreen.ADMIN_MODERATION -> stringResource(R.string.more_module_moderation)
            MoreSubScreen.SUPER_ADMIN -> stringResource(R.string.more_module_super_admin)
            MoreSubScreen.SUPER_ADMIN_USERS -> stringResource(R.string.more_module_users)
            MoreSubScreen.SUPER_ADMIN_ROLES -> stringResource(R.string.more_module_roles)
            MoreSubScreen.SUPER_ADMIN_CONTENT -> stringResource(R.string.more_module_content)
            MoreSubScreen.SUPER_ADMIN_MODERATION -> stringResource(R.string.more_module_platform_moderation)
            MoreSubScreen.SUPER_ADMIN_SETTINGS -> stringResource(R.string.more_module_platform_settings)
            MoreSubScreen.SUPER_ADMIN_AUDIT -> stringResource(R.string.more_module_audit)
            MoreSubScreen.SUPER_ADMIN_ANALYTICS -> stringResource(R.string.more_module_analytics)
            MoreSubScreen.SUPER_ADMIN_ACADEMIC -> stringResource(R.string.more_module_academic)
            MoreSubScreen.SUPER_ADMIN_MONITOR -> stringResource(R.string.more_module_monitor)
            else -> activeScreen.name.replace("_", " ")
        }
        val moduleSubtitle = when (activeScreen) {
            MoreSubScreen.NOTES_PYQ, MoreSubScreen.ASSIGNMENTS, MoreSubScreen.EXAMS_SYLLABUS -> stringResource(R.string.more_subtitle_academic)
            MoreSubScreen.SETTINGS, MoreSubScreen.PRIVACY_POLICY -> stringResource(R.string.more_subtitle_account)
            else -> stringResource(R.string.more_subtitle_admin)
        }
        Scaffold(
            topBar = {
                Column(modifier = Modifier) {
                    FlagshipSubHeader(
                        title = moduleTitle,
                        onBack = { onNavigate(screenParent[activeScreen] ?: MoreSubScreen.HUB) },
                        subtitle = moduleSubtitle
                    )
                }
            },
            snackbarHost = { SnackbarHost(adminFeedbackHost) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    
                    .padding(innerPadding)
            ) {
                when (activeScreen) {
                    MoreSubScreen.CAMPUS_COMMUNITY,
                    MoreSubScreen.NOTIFICATIONS,
                    MoreSubScreen.PROFILE -> Unit
                    MoreSubScreen.NOTES_PYQ -> NotesAndPyqScreen(uiState = uiState, viewModel = viewModel, adminViewModel = adminViewModel, moderationState = adminState)
                    MoreSubScreen.ASSIGNMENTS -> AssignmentsScreen(
                        uiState,
                        viewModel,
                        focusAssignmentId = focusAssignmentId,
                        onFocusConsumed = onFocusAssignmentConsumed
                    )
                    MoreSubScreen.EXAMS_SYLLABUS -> ExamsAndSyllabusScreen(uiState, viewModel)
                    MoreSubScreen.SETTINGS -> SettingsScreen(
                        profile = coreState.profile,
                        onSignOut = onSignOut,
                        onOpenPrivacy = { onNavigate(MoreSubScreen.PRIVACY_POLICY) },
                        onSaveProfile = coreViewModel::updateAcademicProfile
                    )
                    MoreSubScreen.PRIVACY_POLICY -> PrivacyPolicyScreen()
MoreSubScreen.ADMIN_PANEL -> AdminHubScreen(
                        uiState = adminViewModel.uiState.value,
                        viewModel = adminViewModel,
                        title = stringResource(R.string.hub_administration_title),
                        onBack = { onNavigate(MoreSubScreen.HUB) },
                        onManageModerators = { onNavigate(MoreSubScreen.ADMIN_MODERATORS) },
                        onNavigate = { route ->
                            onNavigate(when (route) {
                                "SUBJECTS" -> MoreSubScreen.ADMIN_SUBJECTS
                                "TIMETABLE" -> MoreSubScreen.ADMIN_TIMETABLE
                                "NOTICES" -> MoreSubScreen.ADMIN_NOTICES
                                "ASSIGNMENTS" -> MoreSubScreen.ADMIN_ASSIGNMENTS
                                "EXAMS" -> MoreSubScreen.ADMIN_EXAMS
                                "CLUBS" -> MoreSubScreen.ADMIN_CLUBS
                                "EVENTS" -> MoreSubScreen.ADMIN_EVENTS
                                "LOST_FOUND" -> MoreSubScreen.ADMIN_LOST_FOUND
                                "DIRECTORY" -> MoreSubScreen.ADMIN_DIRECTORY
                                "USERS" -> if (adminState.identity.isOwner) MoreSubScreen.SUPER_ADMIN_USERS else MoreSubScreen.ADMIN_PANEL
                                "REVIEW" -> MoreSubScreen.ADMIN_MODERATION
                                else -> MoreSubScreen.ADMIN_PANEL
                            })
                        }
                    )
                    MoreSubScreen.ADMIN_MODERATORS -> ModeratorManagementScreen(
                        uiState = moderatorViewModel.uiState.value,
                        viewModel = moderatorViewModel,
                        onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_SUBJECTS -> AdminSubjectsScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_TIMETABLE -> AdminTimetableScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_NOTICES -> AdminNoticesScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_ASSIGNMENTS -> AdminAssignmentsScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_EXAMS -> AdminExamsScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_CLUBS -> AdminClubsScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_EVENTS -> AdminEventsScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_LOST_FOUND -> AdminLostFoundScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_DIRECTORY -> AdminDirectoryScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.ADMIN_MODERATION -> SuperAdminModerationScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.ADMIN_PANEL) }
                    )
                    MoreSubScreen.SUPER_ADMIN -> SuperAdminPanelScreen(
                        uiState = adminViewModel.uiState,
                        viewModel = adminViewModel,
                        onBack = { onNavigate(MoreSubScreen.HUB) },
                        onOpenSection = { section ->
                            onNavigate(when (section) {
                                SuperAdminSection.USERS -> MoreSubScreen.SUPER_ADMIN_USERS
                                SuperAdminSection.ROLES -> MoreSubScreen.SUPER_ADMIN_ROLES
                                SuperAdminSection.CONTENT -> MoreSubScreen.SUPER_ADMIN_CONTENT
                                SuperAdminSection.MODERATION -> MoreSubScreen.SUPER_ADMIN_MODERATION
                                SuperAdminSection.SETTINGS -> MoreSubScreen.SUPER_ADMIN_SETTINGS
                                SuperAdminSection.AUDIT -> MoreSubScreen.SUPER_ADMIN_AUDIT
                                SuperAdminSection.ANALYTICS -> MoreSubScreen.SUPER_ADMIN_ANALYTICS
                                SuperAdminSection.ACADEMIC -> MoreSubScreen.SUPER_ADMIN_ACADEMIC
                                SuperAdminSection.MONITOR -> MoreSubScreen.SUPER_ADMIN_MONITOR
                                SuperAdminSection.OPERATIONS -> MoreSubScreen.ADMIN_PANEL
                                SuperAdminSection.OVERVIEW -> MoreSubScreen.SUPER_ADMIN
                            })
                        }
                    )
                    MoreSubScreen.SUPER_ADMIN_USERS -> SuperAdminUsersScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_ROLES -> SuperAdminRolesScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_CONTENT -> SuperAdminContentScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_MODERATION -> SuperAdminModerationScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_SETTINGS -> SuperAdminSettingsScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_AUDIT -> SuperAdminAuditScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_ANALYTICS -> SuperAdminAnalyticsScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_ACADEMIC -> SuperAdminAcademicScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_MONITOR -> SuperAdminMonitorTerminalScreen(
                        state = adminState,
                        viewModel = adminViewModel,
                        onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.ACADEMIC_REVIEW_TASKS -> Unit
                    MoreSubScreen.HUB -> Unit
                    else -> Unit
                }
            }
        }
    }
}
