package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.viewmodel.CoreUiState
import `in`.campusone.app.ui.theme.c1ScreenBackground
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.ui.res.pluralStringResource
import `in`.campusone.app.ui.components.HubGroupCard
import `in`.campusone.app.ui.components.HubProfileStrip
import `in`.campusone.app.ui.components.HubRowItem
import `in`.campusone.app.ui.components.HubSearchEntry
import `in`.campusone.app.ui.components.HubFeatureGroup
import `in`.campusone.app.ui.components.HubTileItem
import `in`.campusone.app.ui.components.LocalOpenCommandPalette
import `in`.campusone.app.ui.navigation.MoreSubScreen
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import `in`.campusone.app.ui.components.C1SearchBar
import `in`.campusone.app.ui.components.C1SegmentedButton
import `in`.campusone.app.ui.components.C1SegmentedButtonColors
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PrivacyTip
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import `in`.campusone.app.domain.usecase.GradingScaleType
import `in`.campusone.app.domain.usecase.SemesterGpaRecord
import `in`.campusone.app.ui.components.C1Avatar
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1CompactStatCard
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1FeatureCard
import `in`.campusone.app.ui.components.C1FilterChip
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1StatTile
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.HubActionCard
import `in`.campusone.app.ui.components.HubListRow
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.c1FocusRing
import `in`.campusone.app.ui.theme.C1MaxContentWidth
import `in`.campusone.app.ui.motion.c1PopupOrigin
import `in`.campusone.app.ui.motion.sharedAxisX
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize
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
import `in`.campusone.app.ui.screens.admin.SuperAdminAuditScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminContentScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminModerationScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminAnalyticsScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminPanelScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminRolesScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminSection
import `in`.campusone.app.ui.screens.admin.SuperAdminSettingsScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminUsersScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminMonitorTerminalScreen
import `in`.campusone.app.ui.viewmodel.ModeratorViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The route owns identity, permission checks and dialogs. Keep the index independent of Hilt.
@Composable
internal fun MoreIndex(
    uiState: StudyAndCampusUiState,
    coreState: CoreUiState,
    isSuperAdmin: Boolean,
    isAdminOrStaff: Boolean,
    onNavigate: (MoreSubScreen) -> Unit,
    onEnterPortal: (MoreSubScreen) -> Unit,
    onRequestRole: () -> Unit,
    onRequestSignOut: () -> Unit
) {
    val ws = windowSize
    val profile = coreState.profile
    val pending = uiState.assignments.count { !it.isCompleted && it.isAddedToPersonalList }
    val pageInset = C1Spacing.pagePadding(ws)
    Column(Modifier.fillMaxSize().c1ScreenBackground(), horizontalAlignment = Alignment.CenterHorizontally) {
        FlagshipAppHeader(
            campusName = profile.collegeName,
            userName = profile.name,
            avatarUrl = coreState.avatarUrl,
            onNotifications = { onNavigate(MoreSubScreen.NOTIFICATIONS) },
            onProfile = { onNavigate(MoreSubScreen.PROFILE) },
            showSearch = false,
            showProfile = false
        )
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = C1MaxContentWidth(ws)).fillMaxWidth()
                .padding(horizontal = pageInset),
            contentPadding = PaddingValues(top = C1Spacing.lg, bottom = C1Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            // ===== Identity =====
            item {
                HubProfileStrip(
                    name = profile.name.ifBlank { stringResource(R.string.hub_greeting_default) },
                    detail = listOfNotNull(
                        profile.courseName.takeIf(String::isNotBlank),
                        profile.semester.takeIf { it > 0 }?.let { stringResource(R.string.cal_semester, it) },
                        profile.section.takeIf(String::isNotBlank)?.let { stringResource(R.string.home_profile_section, it) }
                    ).joinToString(" · "),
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

            item(key = "study-campus") {
                // Logical order and item identity stay the same across a window resize.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val study: @Composable () -> Unit = {
                        C1SectionHeader(title = stringResource(R.string.cmd_group_study))
                        HubFeatureGroup(
                            tint = extendedColors.brandForeground,
                            items = listOf(
                                HubTileItem(
                                    title = stringResource(R.string.notes_pyq),
                                    subtitle = pluralStringResource(R.plurals.hub_tile_files, uiState.resources.size, uiState.resources.size),
                                    icon = Icons.Default.Description
                                ) { onNavigate(MoreSubScreen.NOTES_PYQ) },
                                HubTileItem(
                                    title = stringResource(R.string.assignments_title),
                                    subtitle = pluralStringResource(R.plurals.hub_tile_pending, pending, pending),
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
                    val campus: @Composable () -> Unit = {
                        C1SectionHeader(title = stringResource(R.string.cmd_group_campus))
                        HubFeatureGroup(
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
                    val rhythm = Arrangement.spacedBy(C1Spacing.xs)
                    if (maxWidth >= 612.dp && LocalDensity.current.fontScale <= 1.3f) {
                        Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xl)) {
                            Column(Modifier.weight(1f), verticalArrangement = rhythm) { study() }
                            Column(Modifier.weight(1f), verticalArrangement = rhythm) { campus() }
                        }
                    } else {
                        Column(verticalArrangement = rhythm) {
                            study()
                            Spacer(Modifier.height(C1Spacing.lg))
                            campus()
                        }
                    }
                }
            }

            // ===== Account =====
            item { C1SectionHeader(title = stringResource(R.string.hub_account)) }
            item {
                HubGroupCard(
                    rows = listOf(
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
                            onClick = onRequestSignOut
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
                                title = stringResource(R.string.owner_title),
                                subtitle = stringResource(R.string.hub_superadmin_sub),
                                icon = Icons.Default.Shield,
                                iconColor = MaterialTheme.colorScheme.error,
                                onClick = {
                                    onEnterPortal(MoreSubScreen.SUPER_ADMIN)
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
                                    onEnterPortal(MoreSubScreen.ADMIN_PANEL)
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
                        onClick = onRequestRole
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(C1Spacing.md)) }
        }
    }
}

private val requestableRoles = listOf(UserRole.CR)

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
    focusAssignmentId: String? = null,
    onFocusAssignmentConsumed: () -> Unit = {}
) {
    var showModeratorsFirst by rememberSaveable { mutableStateOf(false) }
    var showRoleRequest by rememberSaveable { mutableStateOf(false) }
    var requestedRole by rememberSaveable { mutableStateOf(UserRole.CR.name) }
    var roleRequestNote by rememberSaveable { mutableStateOf("") }
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }

    // Super Admin uses the owner portal; Admins and approved Moderators use the normal Admin Portal.
    val isAdminOrStaff = uiState.profile.role == UserRole.ADMIN ||
        (uiState.profile.role == UserRole.MODERATOR && uiState.profile.isModeratorApproved)
    val adminState by adminViewModel.uiState.collectAsStateWithLifecycle()
    val coreState by coreViewModel.uiState.collectAsStateWithLifecycle()
    val isSuperAdmin = adminState.identity.isOwner

    androidx.compose.runtime.LaunchedEffect(
        activeScreen,
        adminState.identityLoaded,
        adminState.identity.isOwner,
        uiState.profile.role,
        uiState.profile.isModeratorApproved
    ) {
        if ((activeScreen == MoreSubScreen.ACADEMIC_REVIEW_TASKS || activeScreen.isSuperAdminSection) && !adminState.identityLoaded) {
            return@LaunchedEffect
        }
        if (activeScreen == MoreSubScreen.ACADEMIC_REVIEW_TASKS) {
            when {
                adminState.identity.isOwner -> onNavigate(MoreSubScreen.SUPER_ADMIN_MONITOR)
                uiState.profile.role == UserRole.MODERATOR && uiState.profile.isModeratorApproved ->
                    onNavigate(MoreSubScreen.ADMIN_MODERATION)
                else -> onNavigate(MoreSubScreen.HUB)
            }
        }
        if (!adminState.identity.isOwner && activeScreen.isSuperAdminSection) {
            onNavigate(MoreSubScreen.HUB)
        }
        if (
            activeScreen.isAdminSection &&
            !adminState.identity.isOwner &&
            uiState.profile.role != UserRole.ADMIN &&
            !(uiState.profile.role == UserRole.MODERATOR && uiState.profile.isModeratorApproved)
        ) {
            onNavigate(MoreSubScreen.HUB)
        }
    }

    androidx.compose.runtime.LaunchedEffect(uiState.profile) {
        adminViewModel.init(uiState.profile)
        moderatorViewModel.init()
    }

    // Effects redirect after composition. Keep restricted content out of the transition
    // until the same role checks used above allow it to be drawn.
    if (!activeScreen.canDrawPortal(adminState.identityLoaded, isSuperAdmin, isAdminOrStaff)) {
        `in`.campusone.app.ui.components.C1SkeletonRows(
            modifier = Modifier.padding(C1Spacing.lg),
            rows = 3
        )
        return
    }

    if (activeScreen == MoreSubScreen.COMMUNITY) {
        // Keep the legacy enum value for restored navigation state, but do not
        // reopen the discontinued community feed.
        onNavigate(MoreSubScreen.HUB)
        return
    }
    if (activeScreen == MoreSubScreen.NOTIFICATIONS) {
        FlagshipNotificationsScreen(
            viewModel = communityViewModel,
            onBack = { onNavigate(MoreSubScreen.HUB) },
            onNavigate = { targetType, targetId ->
                if (targetType.uppercase() in setOf("NOTICE", "ANNOUNCEMENT", "CLASS", "TIMETABLE")) {
                    onNavigate(MoreSubScreen.HUB)
                }
                onNotificationNavigate(targetType, targetId)
            },
            onOpenProfile = { onNavigate(MoreSubScreen.PROFILE) }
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

    if (activeScreen == MoreSubScreen.HUB) {
        MoreIndex(
            uiState = uiState,
            coreState = coreState,
            isSuperAdmin = isSuperAdmin,
            isAdminOrStaff = isAdminOrStaff,
            onNavigate = onNavigate,
            onEnterPortal = { destination ->
                adminViewModel.init(uiState.profile)
                onNavigate(destination)
            },
            onRequestRole = { showRoleRequest = true },
            onRequestSignOut = { showLogoutConfirm = true }
        )

        if (showRoleRequest) {
            AlertDialog(
                onDismissRequest = { showRoleRequest = false },
                title = { Text(stringResource(R.string.hub_request_role_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.hub_request_sent),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            requestableRoles.forEach { role ->
                                C1FilterChip(
                                    label = role.name,
                                    selected = requestedRole == role.name,
                                    onClick = { requestedRole = role.name }
                                )
                            }
                        }
                        C1TextField(
                            value = roleRequestNote,
                            onValueChange = { roleRequestNote = it },
                            label = stringResource(R.string.study_note_optional),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    C1Button(
                        text = stringResource(R.string.campus_send_request),
                        onClick = {
                            viewModel.requestRole(
                                UserRole.entries.firstOrNull { it.name == requestedRole } ?: UserRole.CR,
                                roleRequestNote.trim()
                            )
                            showRoleRequest = false
                        }
                    )
                },
                dismissButton = {
                    C1Button(
                        text = stringResource(R.string.action_cancel),
                        onClick = { showRoleRequest = false },
                        intent = C1ButtonIntent.GHOST
                    )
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
                confirmHoldMillis = 700,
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
            MoreSubScreen.NOTES_PYQ -> stringResource(R.string.notes_pyq)
            MoreSubScreen.ASSIGNMENTS -> stringResource(R.string.assignments_title)
            MoreSubScreen.EXAMS_SYLLABUS -> stringResource(R.string.cmd_exams)
            MoreSubScreen.SETTINGS -> stringResource(R.string.cmd_settings)
            MoreSubScreen.PRIVACY_POLICY -> stringResource(R.string.privacy_screen_title)
            MoreSubScreen.ADMIN_PANEL -> stringResource(R.string.owner_administration)
            MoreSubScreen.ADMIN_MODERATORS -> stringResource(R.string.daybook_study_moderators)
            MoreSubScreen.ADMIN_SUBJECTS -> stringResource(R.string.daybook_study_subjects)
            MoreSubScreen.ADMIN_TIMETABLE -> stringResource(R.string.daybook_study_timetable)
            MoreSubScreen.ADMIN_NOTICES -> stringResource(R.string.daybook_study_notices)
            MoreSubScreen.ADMIN_ASSIGNMENTS -> stringResource(R.string.daybook_study_assignments)
            MoreSubScreen.ADMIN_EXAMS -> stringResource(R.string.daybook_study_exams)
            MoreSubScreen.ADMIN_CLUBS -> stringResource(R.string.daybook_study_clubs)
            MoreSubScreen.ADMIN_EVENTS -> stringResource(R.string.daybook_study_events)
            MoreSubScreen.ADMIN_LOST_FOUND -> stringResource(R.string.daybook_study_lost)
            MoreSubScreen.ADMIN_DIRECTORY -> stringResource(R.string.daybook_study_directory)
            MoreSubScreen.ADMIN_MODERATION -> stringResource(R.string.daybook_study_moderation)
            MoreSubScreen.SUPER_ADMIN -> stringResource(R.string.owner_title)
            MoreSubScreen.SUPER_ADMIN_USERS -> stringResource(R.string.admin_manage_users)
            MoreSubScreen.SUPER_ADMIN_ROLES -> stringResource(R.string.daybook_study_roles)
            MoreSubScreen.SUPER_ADMIN_CONTENT -> stringResource(R.string.daybook_study_content)
            MoreSubScreen.SUPER_ADMIN_MODERATION -> stringResource(R.string.daybook_study_platform)
            MoreSubScreen.SUPER_ADMIN_SETTINGS -> stringResource(R.string.daybook_study_settings)
            MoreSubScreen.SUPER_ADMIN_AUDIT -> stringResource(R.string.daybook_study_audit)
            MoreSubScreen.SUPER_ADMIN_ANALYTICS -> stringResource(R.string.owner_analytics)
            MoreSubScreen.SUPER_ADMIN_ACADEMIC -> stringResource(R.string.daybook_study_academic)
            MoreSubScreen.SUPER_ADMIN_PUSH_TEST -> stringResource(R.string.push_test_title)
            MoreSubScreen.SUPER_ADMIN_SECURITY -> stringResource(R.string.owner_security_inbox)
            MoreSubScreen.SUPER_ADMIN_MONITOR -> stringResource(R.string.daybook_study_monitor)
            else -> activeScreen.name.replace("_", " ")
        }
        Scaffold(
            topBar = {
                Column(modifier = Modifier.semantics(mergeDescendants = true) { heading() }) {
                    FlagshipSubHeader(
                        title = moduleTitle,
                        onBack = { onNavigate(activeScreen.parent) }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    
                    .padding(innerPadding)
                    .c1ScreenBackground()
            ) {
                when (activeScreen) {
                    MoreSubScreen.CAMPUS_COMMUNITY,
                    MoreSubScreen.COMMUNITY,
                    MoreSubScreen.NOTIFICATIONS,
                    MoreSubScreen.PROFILE -> Unit
                    MoreSubScreen.NOTES_PYQ -> NotesAndPyqScreen(
                        uiState = uiState,
                        viewModel = viewModel,
                        adminViewModel = adminViewModel,
                        moderationState = adminState
                    )
                    MoreSubScreen.ASSIGNMENTS -> AssignmentsScreen(
                        uiState,
                        viewModel,
                        focusAssignmentId = focusAssignmentId,
                        onFocusConsumed = onFocusAssignmentConsumed
                    )
                    MoreSubScreen.EXAMS_SYLLABUS -> ExamsAndSyllabusScreen(uiState, viewModel)
                    MoreSubScreen.EVENTS_CLUBS -> EventsAndClubsScreen(uiState, viewModel)
                    MoreSubScreen.LOST_FOUND -> LostAndFoundScreen(uiState, viewModel)
                    MoreSubScreen.DIRECTORY -> CampusDirectoryScreen(uiState, viewModel)
                    MoreSubScreen.SETTINGS -> SettingsScreen(
                        profile = coreState.profile,
                        onSignOut = onSignOut,
                        onOpenPrivacy = { onNavigate(MoreSubScreen.PRIVACY_POLICY) },
                        onSaveProfile = coreViewModel::updateAcademicProfile
                    )
                    MoreSubScreen.PRIVACY_POLICY -> PrivacyPolicyScreen()
                    MoreSubScreen.ADMIN_PANEL -> AdminHubScreen(
                        uiState = adminState,
                        viewModel = adminViewModel,
                        onBack = {
                            onNavigate(if (isSuperAdmin) MoreSubScreen.SUPER_ADMIN else MoreSubScreen.HUB)
                        },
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
                                "USERS" -> if (adminState.identity.isOwner) {
                                    showModeratorsFirst = false
                                    MoreSubScreen.SUPER_ADMIN_USERS
                                } else MoreSubScreen.ADMIN_PANEL
                                "REVIEW" -> MoreSubScreen.ADMIN_MODERATION
                                else -> MoreSubScreen.ADMIN_PANEL
                            })
                        }
                    )
                    MoreSubScreen.ADMIN_MODERATORS -> ModeratorManagementScreen(
                        uiState = moderatorViewModel.uiState.collectAsStateWithLifecycle().value,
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
                            showModeratorsFirst = section == SuperAdminSection.MODERATORS
                            onNavigate(when (section) {
                                SuperAdminSection.NOTICES -> MoreSubScreen.ADMIN_NOTICES
                                SuperAdminSection.MODERATORS -> MoreSubScreen.SUPER_ADMIN_USERS
                                SuperAdminSection.USERS -> MoreSubScreen.SUPER_ADMIN_USERS
                                SuperAdminSection.ROLES -> MoreSubScreen.SUPER_ADMIN_ROLES
                                SuperAdminSection.CONTENT -> MoreSubScreen.SUPER_ADMIN_CONTENT
                                SuperAdminSection.MODERATION -> MoreSubScreen.SUPER_ADMIN_MODERATION
                                SuperAdminSection.SETTINGS -> MoreSubScreen.SUPER_ADMIN_SETTINGS
                                SuperAdminSection.AUDIT -> MoreSubScreen.SUPER_ADMIN_AUDIT
                                SuperAdminSection.ANALYTICS -> MoreSubScreen.SUPER_ADMIN_ANALYTICS
                                SuperAdminSection.ACADEMIC -> MoreSubScreen.SUPER_ADMIN_ACADEMIC
                                SuperAdminSection.PUSH_TEST -> MoreSubScreen.SUPER_ADMIN_PUSH_TEST
                                SuperAdminSection.SECURITY -> MoreSubScreen.SUPER_ADMIN_SECURITY
                                SuperAdminSection.MONITOR -> MoreSubScreen.SUPER_ADMIN_MONITOR
                                SuperAdminSection.OPERATIONS -> MoreSubScreen.ADMIN_PANEL
                                SuperAdminSection.OVERVIEW -> MoreSubScreen.SUPER_ADMIN
                            })
                        }
                    )
                    MoreSubScreen.SUPER_ADMIN_USERS -> SuperAdminUsersScreen(
                        adminState, adminViewModel, onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) },
                        moderatorsFirst = showModeratorsFirst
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
                    MoreSubScreen.SUPER_ADMIN_PUSH_TEST -> `in`.campusone.app.ui.screens.admin.SuperAdminPushTestScreen(
                        adminState = adminState,
                        onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    MoreSubScreen.SUPER_ADMIN_SECURITY -> `in`.campusone.app.ui.screens.admin.OwnerSecurityInboxScreen(
                        adminState, adminViewModel
                    )
                    MoreSubScreen.SUPER_ADMIN_MONITOR -> SuperAdminMonitorTerminalScreen(
                        state = adminState,
                        viewModel = adminViewModel,
                        onBack = { onNavigate(MoreSubScreen.SUPER_ADMIN) }
                    )
                    // The deep-link guard above immediately redirects this placeholder
                    // to the owner monitor or the approved Moderator review portal.
                    MoreSubScreen.ACADEMIC_REVIEW_TASKS -> Unit
                    MoreSubScreen.HUB -> Unit
                }
            }
        }
    }
}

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
    BackHandler(enabled = activeScreen != MoreSubScreen.HUB) {
        onNavigate(activeScreen.parent)
    }
    AnimatedContent(
        targetState = activeScreen,
        transitionSpec = sharedAxisX<MoreSubScreen>(LocalReducedMotion.current) { from, to ->
            to != MoreSubScreen.HUB && from.parent != to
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

// =========================================================================
// PHASE 2.1 — NOTES & PYQ SHARING
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotesAndPyqScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    adminViewModel: AdminViewModel,
    moderationState: AdminViewModel.AdminUiState
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") } // ALL, NOTES, PYQ, ASSIGNMENT, OTHER
    var selectedSemesterFilter by rememberSaveable { mutableIntStateOf(uiState.profile.semester.coerceIn(1, 8)) }
    var bookmarkedOnly by rememberSaveable { mutableStateOf(false) }
    val canPublish = uiState.profile.role in setOf(UserRole.ADMIN, UserRole.CR) || uiState.profile.isActiveModerator
    var showUploadDialog by rememberSaveable { mutableStateOf(false) }
    var viewingResource by remember { mutableStateOf<StudyResourceEntity?>(null) }
    val link by viewModel.contentLink.collectAsStateWithLifecycle()
    LaunchedEffect(link, uiState.resources) {
        val target = link ?: return@LaunchedEffect
        if (target.kind !in setOf("STUDY_MATERIAL", "STUDY_RESOURCE", "NOTES")) return@LaunchedEffect
        val resource = uiState.resources.firstOrNull {
            it.id == target.id && !it.isHidden && !it.isFlagged &&
                it.uploadStatus in setOf("COMPLETED", "PUBLISHED")
        } ?: return@LaunchedEffect
        viewingResource = resource
        viewModel.consumeLink(target)
    }
    var deletingResource by remember { mutableStateOf<StudyResourceEntity?>(null) }

    val canModerateContent = moderationState.identity.isSuperAdmin ||
        (moderationState.profile.role == UserRole.ADMIN &&
            moderationState.identity.can(AdminPermission.MODERATE_REPORTS)) ||
        (moderationState.profile.role == UserRole.MODERATOR &&
            moderationState.profile.isModeratorApproved &&
            moderationState.identity.can(AdminPermission.MODERATE_REPORTS))
    val savedOffline = uiState.resources.filter { it.isBookmarkedOffline }

    val filtered = uiState.resources
        .filter { res ->
            (selectedCategory == "ALL" || res.category == selectedCategory) &&
                (selectedSemesterFilter == 0 || res.semester == selectedSemesterFilter) &&
                (!bookmarkedOnly || res.isBookmarkedOffline) &&
                (searchQuery.isBlank() ||
                    res.title.contains(searchQuery, ignoreCase = true) ||
                    res.subjectName.contains(searchQuery, ignoreCase = true) ||
                    res.subjectId.contains(searchQuery, ignoreCase = true) ||
                    res.examYear.toString().contains(searchQuery))
        }
        .sortedByDescending { it.createdAtMillis }

    Scaffold(
        floatingActionButton = {
            if (canPublish) FloatingActionButton(onClick = { showUploadDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.study_upload_cd))
            }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                
                .padding(pad),
            contentPadding = PaddingValues(start = C1Spacing.lg, end = C1Spacing.lg, top = C1Spacing.md, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    C1SearchBar(
                        value = searchQuery, onValueChange = { searchQuery = it },
                        hint = stringResource(R.string.study_search_hint), onClear = { searchQuery = "" }
                    )
                    C1SegmentedButton(
                        selected = when (selectedSemesterFilter) {
                            uiState.profile.semester -> 0
                            0 -> 1
                            else -> -1
                        },
                        labels = listOf(
                            stringResource(R.string.daybook_study_semester, uiState.profile.semester),
                            stringResource(R.string.daybook_study_semesters)
                        ),
                        onSelectionChange = { selectedSemesterFilter = if (it == 0) uiState.profile.semester else 0 },
                        colors = C1SegmentedButtonColors(
                            MaterialTheme.colorScheme.surface, extendedColors.brandForeground,
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                    // Category Filter Chips
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "NOTES", "PYQ", "ASSIGNMENT", "OTHER").forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(studyCategory(cat)) }
                        )
                    }
                }

                // Resource feeds always remain chronological. Offline bookmark is an independent filter.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    Column {
                        Text(
                            stringResource(R.string.daybook_study_files, uiState.resources.size),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(stringResource(R.string.study_sort_newest), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilterChip(
                        selected = bookmarkedOnly,
                        onClick = { bookmarkedOnly = !bookmarkedOnly },
                        label = { Text(stringResource(R.string.daybook_study_local, savedOffline.size)) }
                    )
                }
            }
            }

            if (savedOffline.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        FlagshipSectionTitle(title = stringResource(R.string.study_offline_vault))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            items(savedOffline.take(5), key = { it.id }) { resource ->
                                Surface(
                                    modifier = Modifier.width(232.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(C1Spacing.md), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                        FlagshipPill(studyCategory(resource.category))
                                        Text(resource.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${resource.subjectId} · ${resource.subjectName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(stringResource(R.string.daybook_study_saved), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                                        TextButton(onClick = { viewingResource = resource }) { Text(stringResource(R.string.daybook_study_open)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // CR / Teacher Moderation Queue
            if (canModerateContent && uiState.moderationQueue.isNotEmpty()) {
                item {
                    C1SurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.study_review_queue, uiState.moderationQueue.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            uiState.moderationQueue.forEach { flagged ->
                                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                    Text(
                                        text = "${flagged.title} (${flagged.subjectId})",
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.study_review_status,
                                            flagged.reportCount,
                                            stringResource(
                                                if (flagged.isHidden) R.string.study_review_hidden
                                                else R.string.study_review_flagged
                                            )
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                                    ) {
                                        C1Button(
                                            text = if (flagged.isHidden) "Unhide" else "Hide",
                                            onClick = {
                                                adminViewModel.moderateSharedContent(
                                                    "RESOURCE", flagged.id, if (flagged.isHidden) "RESTORE" else "HIDE"
                                                )
                                            },
                                            intent = C1ButtonIntent.OUTLINED,
                                            icon = { Icon(if (flagged.isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        )
                                        C1Button(
                                            text = stringResource(R.string.study_review_remove),
                                            onClick = {
                                                deletingResource = flagged
                                            },
                                            intent = C1ButtonIntent.DANGER,
                                            icon = { Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        )
                                        C1Button(
                                            text = stringResource(R.string.study_review_keep),
                                            onClick = {
                                                adminViewModel.moderateSharedContent("RESOURCE", flagged.id, "DISMISS")
                                            },
                                            intent = C1ButtonIntent.GHOST
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(filtered, key = { it.id }) { res ->
                StudyResourceCard(
                    res = res,
                    canModerateContent = canModerateContent,
                    onOpenViewer = { viewingResource = res },
                    onUpvote = { viewModel.upvoteResource(res.id) },
                    onToggleBookmark = { viewModel.toggleBookmark(res.id, !res.isBookmarkedOffline) },
                    onDownloadOffline = { viewModel.downloadResourceOffline(res) },
                    onReport = { viewModel.reportResource(res.id) },
                    onModerateContent = { action ->
                        if (action == "DELETE") deletingResource = res
                        else adminViewModel.moderateSharedContent("RESOURCE", res.id, action)
                    },
                    onRetryUpload = { viewModel.retryUpload(res.id) }
                )
            }
            if (filtered.isEmpty()) {
                item {
                    C1EmptyState(
                        icon = Icons.Default.Description,
                        title = stringResource(R.string.assignments_empty_title),
                        message = stringResource(R.string.assignments_empty_hint),
                        modifier = Modifier.fillMaxWidth().padding(C1Spacing.lg)
                    )
                }
            }
        }
    }

    deletingResource?.let { resource ->
        AlertDialog(
            onDismissRequest = { deletingResource = null },
            title = { Text(stringResource(R.string.daybook_study_deletequestion)) },
            text = { Text(stringResource(R.string.daybook_study_deletetext)) },
            confirmButton = {
                TextButton(onClick = {
                    adminViewModel.moderateSharedContent("RESOURCE", resource.id, "DELETE")
                    deletingResource = null
                }) { Text(stringResource(R.string.daybook_study_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deletingResource = null }) { Text(stringResource(R.string.daybook_study_cancel)) }
            }
        )
    }

    if (canPublish && showUploadDialog) {
        UploadStudyResourceDialog(
            profile = uiState.profile,
            defaultSemester = uiState.profile.semester,
            onDismiss = { showUploadDialog = false },
            onUpload = { subjId, subjName, sem, title, cat, year, uri, type, showName, audience ->
                viewModel.uploadResource(
                    subjectId = subjId,
                    subjectName = subjName,
                    semester = sem,
                    title = title,
                    category = cat,
                    examYear = year,
                    contentUri = uri,
                    fileType = type,
                    showUploaderName = showName,
                    audience = audience
                )
                showUploadDialog = false
            }
        )
    }

    viewingResource?.let { resource ->
        InAppZoomableDocumentViewerDialog(
            resource = resource,
            fileLoader = viewModel::obtainViewerFile,
            onDismiss = { viewingResource = null },
            onDownloadOffline = { viewModel.downloadResourceOffline(resource) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun StudyResourceCard(
    res: StudyResourceEntity,
    canModerateContent: Boolean,
    onOpenViewer: () -> Unit,
    onUpvote: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadOffline: () -> Unit,
    onReport: () -> Unit,
    onModerateContent: (String) -> Unit,
    onRetryUpload: () -> Unit
) {
    var showModerationMenu by remember(res.id) { mutableStateOf(false) }
    val displayedUploader = if (res.showUploaderName) {
        res.uploaderName
    } else {
        stringResource(R.string.anonymous_student)
    }
    val sizeKb = (res.fileSizeBytes / 1024L).coerceAtLeast(1L)

    C1SurfaceCard(
        onClick = null,
        modifier = Modifier.fillMaxWidth().c1FocusRing(C1Radius.card).combinedClickable(
            onClick = onOpenViewer,
            onLongClick = if (canModerateContent) ({ showModerationMenu = true }) else null,
            role = Role.Button
        ),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AssistChip(
                    onClick = onOpenViewer,
                    label = { Text("${studyCategory(res.category)} • ${res.examYear} • ${res.fileType} (${sizeKb} KB)") }
                )
                Row {
                    IconToggleButton(
                        checked = res.isBookmarkedOffline,
                        onCheckedChange = { onToggleBookmark() }
                    ) {
                        Icon(
                            imageVector = if (res.isBookmarkedOffline) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = stringResource(R.string.bookmark_offline),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(onClick = onDownloadOffline) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = stringResource(R.string.download_offline)
                        )
                    }
                    if (canModerateContent) {
                        DropdownMenu(
                            expanded = showModerationMenu,
                            onDismissRequest = { showModerationMenu = false },
                            modifier = Modifier.c1PopupOrigin()
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (res.isHidden) "Restore resource" else "Hold resource") },
                                onClick = {
                                    showModerationMenu = false
                                    onModerateContent(if (res.isHidden) "RESTORE" else "HIDE")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (res.isPinned) "Unpin resource" else "Pin resource") },
                                onClick = {
                                    showModerationMenu = false
                                    onModerateContent(if (res.isPinned) "UNPIN" else "PIN")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.daybook_study_remove)) },
                                onClick = {
                                    showModerationMenu = false
                                    onModerateContent("DELETE")
                                }
                            )
                        }
                    }
                }
            }

            // Resumable Upload Progress Indicator if currently uploading or failed
            if (res.uploadStatus != "COMPLETED") {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.study_upload_progress, res.uploadStatus, res.uploadProgressPct),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    if (res.uploadStatus == "FAILED" || res.uploadStatus == "PAUSED") {
                        TextButton(onClick = onRetryUpload) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Text(stringResource(R.string.daybook_study_retry))
                            }
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { res.uploadProgressPct / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = res.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (res.isPinned) {
                    Icon(Icons.Default.PushPin, contentDescription = stringResource(R.string.study_pinned_cd), tint = MaterialTheme.colorScheme.secondary)
                }
            }
            Text(
                text = stringResource(R.string.study_resource_meta, res.semester, res.subjectId, res.subjectName, displayedUploader),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (res.localFilePath != null) {
                    Text(
                        text = stringResource(R.string.resource_downloaded),
                        style = MaterialTheme.typography.labelLarge,
                        color = extendedColors.success
                    )
            }

            Spacer(modifier = Modifier.height(C1Spacing.md))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
            ) {
                C1Button(
                    text = "${res.upvotes}",
                    onClick = onUpvote,
                    intent = C1ButtonIntent.TONAL,
                    icon = { Icon(Icons.Default.ThumbUp, contentDescription = stringResource(R.string.study_upvote_cd), modifier = Modifier.size(16.dp)) }
                )
                C1Button(
                    text = stringResource(R.string.view_document),
                    onClick = onOpenViewer,
                    intent = C1ButtonIntent.OUTLINED,
                    icon = { Icon(Icons.Default.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                IconButton(onClick = onReport) {
                    Icon(Icons.Default.Flag, contentDescription = stringResource(R.string.study_report_abuse_cd))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UploadStudyResourceDialog(
    profile: UserProfile,
    defaultSemester: Int,
    onDismiss: () -> Unit,
    onUpload: (
        subjectId: String,
        subjectName: String,
        semester: Int,
        title: String,
        category: String,
        examYear: Int,
        fileUri: String,
        fileType: String,
        showUploaderName: Boolean,
        audience: AudienceTarget?
    ) -> Unit
) {
    var subjectId by rememberSaveable { mutableStateOf("CS301") }
    var subjectName by rememberSaveable { mutableStateOf("Data Structures & Algorithms") }
    var semester by rememberSaveable { mutableIntStateOf(defaultSemester) }
    var title by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("NOTES") }
    var examYear by rememberSaveable { mutableIntStateOf(2025) }
    var fileType by rememberSaveable { mutableStateOf("PDF") }
    var selectedUriString by rememberSaveable { mutableStateOf("") }
    var pickedSizeMb by rememberSaveable { mutableFloatStateOf(0f) }
    var showUploaderName by rememberSaveable { mutableStateOf(true) }
    var selectedSemesters by rememberSaveable { mutableStateOf(setOf(defaultSemester.coerceIn(1, 8))) }
    var selectedSections by rememberSaveable { mutableStateOf(setOf(profile.section.uppercase().ifBlank { "A" })) }
    var selectedCampus by rememberSaveable { mutableStateOf(profile.collegeName) }
    var selectedCourseId by rememberSaveable { mutableStateOf(profile.courseId) }
    var campusMenuExpanded by rememberSaveable { mutableStateOf(false) }
    var courseMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val campusOptions = (HnbguAcademicCatalog.campuses + profile.collegeName).distinct()
    val courseOptions = (HnbguAcademicCatalog.courses + (profile.courseId to profile.courseName))
        .distinctBy { it.first }
    val selectedCourseName = courseOptions.firstOrNull { it.first == selectedCourseId }?.second
        ?: selectedCourseId
    val isScopedModerator = profile.role == UserRole.MODERATOR && profile.isModeratorApproved
    val uploadAudience = if (isScopedModerator) AudienceTarget(
        campuses = listOf(selectedCampus),
        courseIds = listOf(selectedCourseId),
        semesters = selectedSemesters.sorted(),
        sections = selectedSections.sorted()
    ) else null
    val context = LocalContext.current

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            selectedUriString = uri.toString()
            pickedSizeMb = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
            }.getOrDefault(0L) / (1024f * 1024f)
            fileType = if (context.contentResolver.getType(uri)?.contains("pdf") == true) "PDF" else "IMAGE"
        }
    }

    val isOverLimit = pickedSizeMb > 10.0f
    val hasFile = selectedUriString.isNotBlank() && pickedSizeMb > 0f

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.daybook_study_upload)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isScopedModerator) {
                    Text(stringResource(R.string.daybook_study_audience), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.daybook_study_audience_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.daybook_study_campus), style = MaterialTheme.typography.labelLarge)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { campusMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(selectedCampus, maxLines = 2, modifier = Modifier.weight(1f))
                                Text(stringResource(R.string.daybook_study_change))
                            }
                        }
                        DropdownMenu(
                            expanded = campusMenuExpanded,
                            onDismissRequest = { campusMenuExpanded = false },
                            modifier = Modifier.c1PopupOrigin()
                        ) {
                            campusOptions.forEach { campus ->
                                DropdownMenuItem(
                                    text = { Text(campus) },
                                    onClick = {
                                        selectedCampus = campus
                                        campusMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Text(stringResource(R.string.daybook_study_course), style = MaterialTheme.typography.labelLarge)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { courseMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(selectedCourseName, maxLines = 2, modifier = Modifier.weight(1f))
                                Text(stringResource(R.string.daybook_study_change))
                            }
                        }
                        DropdownMenu(
                            expanded = courseMenuExpanded,
                            onDismissRequest = { courseMenuExpanded = false },
                            modifier = Modifier.c1PopupOrigin()
                        ) {
                            courseOptions.forEach { (courseId, courseName) ->
                                DropdownMenuItem(
                                    text = { Text(courseName) },
                                    onClick = {
                                        selectedCourseId = courseId
                                        courseMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Text(stringResource(R.string.daybook_study_select_semesters), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..8).forEach { sem ->
                            FilterChip(
                                selected = sem in selectedSemesters,
                                onClick = { selectedSemesters = if (sem in selectedSemesters) selectedSemesters - sem else selectedSemesters + sem },
                                label = { Text(stringResource(R.string.daybook_study_semester, sem)) }
                            )
                        }
                    }
                    Text(stringResource(R.string.daybook_study_sections), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("A", "B", "C").forEach { section ->
                            FilterChip(
                                selected = section in selectedSections,
                                onClick = { selectedSections = if (section in selectedSections) selectedSections - section else selectedSections + section },
                                label = { Text(stringResource(R.string.daybook_study_section, section)) }
                            )
                        }
                    }
                    if (selectedSemesters.isEmpty() || selectedSections.isEmpty()) {
                        Text(stringResource(R.string.daybook_study_missingselection), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(
                    text = stringResource(R.string.file_limit_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isOverLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    C1TextField(
                        value = subjectId,
                        onValueChange = { subjectId = it },
                        label = stringResource(R.string.study_field_subject_code),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    C1TextField(
                        value = examYear.toString(),
                        onValueChange = { examYear = it.toIntOrNull() ?: 2025 },
                        label = stringResource(R.string.study_field_year),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                C1TextField(
                    value = subjectName,
                    onValueChange = { subjectName = it },
                    label = stringResource(R.string.study_field_subject_name),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                C1TextField(
                    value = title,
                    onValueChange = { title = it },
                    label = stringResource(R.string.study_field_document_title),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("NOTES", "PYQ", "ASSIGNMENT", "OTHER").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    FilterChip(
                        selected = fileType == "PDF",
                        onClick = { fileType = "PDF" },
                        label = { Text(stringResource(R.string.daybook_study_pdf)) }
                    )
                    FilterChip(
                        selected = fileType == "IMAGE",
                        onClick = { fileType = "IMAGE" },
                        label = { Text(stringResource(R.string.daybook_study_photo)) }
                    )
                }
                C1Button(
                    text = stringResource(R.string.study_pick_file),
                    onClick = {
                        val mime = if (fileType == "PDF") "application/pdf" else "image/*"
                        runCatching { filePickerLauncher.launch(mime) }
                    },
                    intent = C1ButtonIntent.OUTLINED,
                    modifier = Modifier.fillMaxWidth()
                )
                if (hasFile) {
                    Text(
                        text = if (pickedSizeMb >= 1f) "Selected: %.1f MB".format(pickedSizeMb)
                        else "Selected: %.0f KB".format(pickedSizeMb * 1024f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = showUploaderName,
                        onCheckedChange = { showUploaderName = it }
                    )
                    Text(stringResource(R.string.show_my_name))
                }
            }
        },
        confirmButton = {
            C1Button(
                text = stringResource(R.string.study_start_upload),
                onClick = {
                    onUpload(
                        subjectId,
                        subjectName,
                        semester,
                        title,
                        category,
                        examYear,
                        selectedUriString,
                        fileType,
                        showUploaderName,
                        uploadAudience
                    )
                },
                enabled = title.isNotBlank() && hasFile && !isOverLimit && (!isScopedModerator || (selectedSemesters.isNotEmpty() && selectedSections.isNotEmpty() && uploadAudience?.canBePublishedBy(profile) == true))
            )
        },
        dismissButton = {
            C1Button(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                intent = C1ButtonIntent.GHOST
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InAppZoomableDocumentViewerDialog(
    resource: StudyResourceEntity,
    fileLoader: suspend (StudyResourceEntity) -> Pair<Int, File>?,
    onDismiss: () -> Unit,
    onDownloadOffline: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var currentPage by rememberSaveable { mutableIntStateOf(1) }
    var totalPages by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourceFile by remember { mutableStateOf<File?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { pageBitmap?.recycle() }
    }

    LaunchedEffect(resource.id) {
        val loaded = fileLoader(resource)
        if (loaded == null) {
            loading = false
            loadError = "Document could not be downloaded for viewing"
        } else {
            totalPages = loaded.first
            sourceFile = loaded.second
            currentPage = 1
        }
    }

    LaunchedEffect(sourceFile, currentPage, resource.fileType) {
        val file = sourceFile ?: return@LaunchedEffect
        loading = true
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                if (resource.fileType == "PDF") {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            renderer.openPage((currentPage - 1).coerceIn(0, renderer.pageCount - 1)).use { page ->
                                val scale = minOf(2f, 2400f / maxOf(page.width, page.height).toFloat())
                                val bmp = Bitmap.createBitmap(
                                    (page.width * scale).toInt().coerceAtLeast(1),
                                    (page.height * scale).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        }
                    }
                } else {
                    BitmapFactory.decodeFile(file.absolutePath)
                }
            }.getOrNull()
        }
        pageBitmap = bitmap
        if (bitmap == null) loadError = "Page could not be rendered"
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Leave space outside the pan/zoom gesture area to scroll to page controls.
                val previewHeight = (maxHeight * 0.72f).coerceAtMost(420.dp)
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    Text(resource.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() })
                    Text(
                        text = stringResource(R.string.study_pdf_meta, resource.subjectId, resource.category, resource.examYear, String.format(Locale.US, "%.1fx", scale)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewHeight)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    scale = (scale * zoom).coerceIn(1f, 4f)
                                    if (scale > 1f) {
                                        offsetX = (offsetX + pan.x).coerceIn(-300f, 300f)
                                        offsetY = (offsetY + pan.y).coerceIn(-300f, 300f)
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = pageBitmap
                        when {
                            loading -> CircularProgressIndicator()
                            bmp != null -> Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = resource.title,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = scale,
                                        scaleY = scale,
                                        translationX = offsetX,
                                        translationY = offsetY
                                    ),
                                contentScale = ContentScale.Fit
                            )
                            loadError != null -> Text(
                                text = loadError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            else -> Text(
                                text = stringResource(R.string.study_pdf_no_content),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                    ) {
                        if (resource.fileType == "PDF" && totalPages > 0) {
                            C1Button(
                                text = stringResource(R.string.study_pdf_prev),
                                onClick = { currentPage-- },
                                intent = C1ButtonIntent.OUTLINED,
                                enabled = currentPage > 1
                            )
                            C1Button(
                                text = stringResource(R.string.action_next),
                                onClick = { currentPage++ },
                                intent = C1ButtonIntent.OUTLINED,
                                enabled = currentPage < totalPages
                            )
                            Text(
                                text = "$currentPage / $totalPages",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                        C1Button(
                            text = stringResource(R.string.study_pdf_reset_zoom),
                            onClick = {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            },
                            intent = C1ButtonIntent.GHOST
                        )
                    }
                }
            }
        },
        confirmButton = {
            C1Button(
                text = stringResource(R.string.download_offline),
                onClick = onDownloadOffline,
                icon = { Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        },
        dismissButton = {
            C1Button(
                text = stringResource(R.string.cal_close),
                onClick = onDismiss,
                intent = C1ButtonIntent.GHOST
            )
        }
    )
}

// =========================================================================
// PHASE 2.2 — ASSIGNMENTS & DEADLINES
// =========================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssignmentsScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    focusAssignmentId: String? = null,
    onFocusConsumed: () -> Unit = {}
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var groupBySubject by rememberSaveable { mutableStateOf(false) }
    var assignmentQuery by rememberSaveable { mutableStateOf("") }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val endOfToday = now + 24 * 3_600_000L
    val isCrOrModerator = uiState.profile.role == UserRole.CR || uiState.profile.role == UserRole.MODERATOR

    LaunchedEffect(focusAssignmentId, uiState.assignments) {
        val target = focusAssignmentId?.let { id -> uiState.assignments.firstOrNull { it.id == id } }
        if (target != null) {
            selectedTab = when {
                target.isCompleted -> 3
                target.dueDateEpochMillis < now -> 2
                target.dueDateEpochMillis <= endOfToday -> 0
                else -> 1
            }
            groupBySubject = false
            assignmentQuery = if (target.isAddedToPersonalList) target.title else ""
            onFocusConsumed()
        }
    }

    val sharedNotAdded = uiState.assignments.filter { it.isSharedByCrOrTeacher && !it.isAddedToPersonalList }
    val personalTasks = uiState.assignments.filter { it.isAddedToPersonalList }
    val pendingCount = personalTasks.count { !it.isCompleted }
    val overdueCount = personalTasks.count { !it.isCompleted && it.dueDateEpochMillis < now }
    val completedCount = personalTasks.count { it.isCompleted }

    val filteredTasks = (when (selectedTab) {
        0 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis in now..endOfToday }
        1 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis > endOfToday }
        2 -> personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis < now }
        else -> personalTasks.filter { it.isCompleted }
    }).filter { task ->
        assignmentQuery.isBlank() || task.title.contains(assignmentQuery, ignoreCase = true) || task.subjectTag.contains(assignmentQuery, ignoreCase = true)
    }
    val nextDeadline = personalTasks.filter { !it.isCompleted && it.dueDateEpochMillis >= now }.minByOrNull { it.dueDateEpochMillis }
    val completionRate = if (personalTasks.isEmpty()) "—" else "${(completedCount * 100) / personalTasks.size}%"

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_assignment))
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                
                .padding(pad)
        ) {
            // Keep all four views one tap away; labels wrap when space is limited.
            val tabLabels = listOf(
                stringResource(R.string.tab_today), stringResource(R.string.tab_upcoming),
                stringResource(R.string.tab_overdue), stringResource(R.string.tab_completed)
            )
            if (LocalDensity.current.fontScale > 1.2f || windowSize == `in`.campusone.app.ui.theme.C1WindowSize.COMPACT) {
                Column(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = C1Spacing.lg)) {
                    tabLabels.chunked(2).forEachIndexed { group, labels ->
                        Row(Modifier.fillMaxWidth()) {
                            labels.forEachIndexed { offset, label ->
                                val index = group * 2 + offset
                                Tab(
                                    selected = selectedTab == index, onClick = { selectedTab = index },
                                    modifier = Modifier.weight(1f).heightIn(min = C1Height.touch)
                                        .c1FocusRing(C1Radius.md)
                                        .background(if (selectedTab == index) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, C1Radius.md),
                                    selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ) { Text(label, Modifier.padding(vertical = C1Spacing.md), style = MaterialTheme.typography.labelLarge) }
                            }
                        }
                    }
                }
            } else {
                TabRow(selectedTabIndex = selectedTab) {
                    tabLabels.forEachIndexed { index, label ->
                        Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(label) })
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = C1Spacing.lg, end = C1Spacing.lg, top = C1Spacing.md, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                if (selectedTab != 3 && nextDeadline != null) {
                    item(key = "next-deadline") {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                            Text(
                                stringResource(R.string.daybook_study_deadline),
                                style = MaterialTheme.typography.labelLarge,
                                color = extendedColors.brandForeground, modifier = Modifier.semantics { heading() }
                            )
                            Text(nextDeadline.dueDateFormatted, style = MaterialTheme.typography.titleLarge)
                            Text(nextDeadline.title, style = MaterialTheme.typography.bodyLarge)
                            Text(nextDeadline.subjectTag, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item(key = "task-filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        C1SearchBar(
                            value = assignmentQuery, onValueChange = { assignmentQuery = it },
                            hint = stringResource(R.string.study_task_search_hint), onClear = { assignmentQuery = "" }
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                            Text(stringResource(R.string.assignment_pending) + " · " + pendingCount,
                                style = MaterialTheme.typography.labelMedium)
                            Text(stringResource(R.string.tab_overdue) + " · " + overdueCount,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (overdueCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(R.string.study_task_completion) + " · " + completionRate,
                                style = MaterialTheme.typography.labelMedium)
                        }
                        FilterChip(
                            selected = groupBySubject,
                            onClick = { groupBySubject = !groupBySubject },
                            label = { Text(stringResource(R.string.group_by_subject)) }
                        )
                        Text(
                            stringResource(R.string.assignment_reminders_note),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (sharedNotAdded.isNotEmpty()) {
                    item {
                        SharedAssignmentsCard(
                            shared = sharedNotAdded,
                            onAdd = { id -> viewModel.addSharedAssignmentToMyList(id) }
                        )
                    }
                }

                if (filteredTasks.isEmpty()) {
                    item { AssignmentsEmptyState() }
                } else if (groupBySubject) {
                    filteredTasks.groupBy { it.subjectTag }.forEach { (subjectHeader, tasksInSubject) ->
                        item {
                            C1SectionHeader(title = subjectHeader)
                        }
                        items(tasksInSubject, key = { it.id }) { task ->
                            AssignmentItemCard(
                                task = task,
                                now = now,
                                onToggleComplete = { viewModel.toggleAssignment(task.id, it) },
                                onDelete = { viewModel.deleteAssignment(task.id) }
                            )
                        }
                    }
                } else {
                    items(filteredTasks, key = { it.id }) { task ->
                        AssignmentItemCard(
                            task = task,
                            now = now,
                            onToggleComplete = { viewModel.toggleAssignment(task.id, it) },
                            onDelete = { viewModel.deleteAssignment(task.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddAssignmentDialog(
            isCrOrModerator = isCrOrModerator,
            onDismiss = { showAddDialog = false },
            onSave = { subjectId, subjectTag, title, description, priority, dueOffsetDays, dueDateFormatted, remind1Day, remind2Hours, postToSection ->
                viewModel.saveAssignment(
                    subjectId = subjectId,
                    subjectTag = subjectTag,
                    title = title,
                    description = description,
                    priority = priority,
                    dueOffsetDays = dueOffsetDays,
                    dueDateFormatted = dueDateFormatted,
                    remind1Day = remind1Day,
                    remind2Hours = remind2Hours,
                    postToSection = postToSection
                )
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AssignmentsEmptyState() {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        C1EmptyState(
            icon = Icons.Default.Assignment,
            title = stringResource(R.string.assignments_empty_title),
            message = stringResource(R.string.assignments_empty_hint)
        )
    }
}

@Composable
private fun SharedAssignmentsCard(
    shared: List<AssignmentEntity>,
    onAdd: (String) -> Unit
) {
    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Column(modifier = Modifier.padding(C1Spacing.lg)) {
            Text(
                text = stringResource(R.string.shared_by_section),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            shared.forEach { task ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = C1Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${task.subjectTag} • ${task.dueDateFormatted} • ${task.authorName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    C1Button(
                        text = stringResource(R.string.add_to_my_list),
                        onClick = { onAdd(task.id) },
                        intent = C1ButtonIntent.PRIMARY
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignmentItemCard(
    task: AssignmentEntity,
    now: Long,
    onToggleComplete: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val overdue = !task.isCompleted && task.dueDateEpochMillis < now
    val dueSoon = !task.isCompleted && !overdue && task.dueDateEpochMillis - now <= 86_400_000L

    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentPadding = PaddingValues(C1Spacing.xs),
        borderColor = if (overdue) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = C1Spacing.sm),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(
                checked = task.isCompleted,
                modifier = Modifier.semantics { contentDescription = task.title },
                onCheckedChange = onToggleComplete
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.subjectTag,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                    color = if (task.isCompleted) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                    if (task.isCompleted) {
                        C1StatusChip(
                            text = stringResource(R.string.tab_completed),
                            tone = C1Tone.SUCCESS
                        )
                    } else {
                        if (overdue) {
                            C1StatusChip(
                                text = stringResource(R.string.tab_overdue),
                                tone = C1Tone.DANGER
                            )
                        } else if (task.priority == "HIGH") {
                            C1StatusChip(
                                text = stringResource(R.string.assignment_urgent),
                                tone = C1Tone.DANGER
                            )
                        } else {
                            C1StatusChip(
                                text = stringResource(priorityLabelRes(task.priority)),
                                tone = priorityTone(task.priority)
                            )
                        }
                        if (dueSoon) {
                            C1StatusChip(
                                text = stringResource(R.string.assignment_due),
                                tone = C1Tone.WARNING
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(C1Spacing.xs))
                Text(
                    text = stringResource(R.string.assignment_due_date) + ": " + task.dueDateFormatted,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.delete_assignment) + " · " + task.title
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAssignmentDialog(
    isCrOrModerator: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        subjectId: String,
        subjectTag: String,
        title: String,
        description: String,
        priority: String,
        dueOffsetDays: Int,
        dueDateFormatted: String,
        remind1Day: Boolean,
        remind2Hours: Boolean,
        postToSection: Boolean
    ) -> Unit
) {
    var subjectTag by rememberSaveable { mutableStateOf("OS • CS302") }
    var title by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var priority by rememberSaveable { mutableStateOf("HIGH") }
    var dueOffsetDays by rememberSaveable { mutableIntStateOf(2) }
    var remind1Day by rememberSaveable { mutableStateOf(true) }
    var remind2Hours by rememberSaveable { mutableStateOf(true) }
    var postToWholeSection by rememberSaveable { mutableStateOf(false) }

    val dueMillis = remember(dueOffsetDays) { System.currentTimeMillis() + dueOffsetDays * 86_400_000L }
    val dueFormatted = remember(dueMillis) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(dueMillis))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_assignment)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
            ) {
                C1TextField(
                    value = subjectTag,
                    onValueChange = { subjectTag = it },
                    label = stringResource(R.string.assignment_subject_tag)
                )
                C1TextField(
                    value = title,
                    onValueChange = { title = it },
                    label = stringResource(R.string.assignment_title)
                )
                C1TextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = stringResource(R.string.assignment_notes),
                    singleLine = false
                )
                Text(
                    text = stringResource(R.string.assignment_due_date),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    listOf(0, 1, 2, 7).forEach { offset ->
                        FilterChip(
                            selected = dueOffsetDays == offset,
                            onClick = { dueOffsetDays = offset },
                            label = {
                                Text(
                                    when (offset) {
                                        0 -> stringResource(R.string.tab_today)
                                        1 -> stringResource(R.string.assignment_tomorrow)
                                        7 -> stringResource(R.string.assignment_next_week)
                                        else -> stringResource(R.string.assignment_due_in_days, offset)
                                    }
                                )
                            }
                        )
                    }
                }
                Text(
                    text = dueFormatted,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    listOf("HIGH", "MEDIUM", "LOW").forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(stringResource(priorityLabelRes(p))) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = remind1Day, onCheckedChange = { remind1Day = it })
                    Spacer(modifier = Modifier.width(C1Spacing.xs))
                    Text(stringResource(R.string.assignment_remind_1d))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = remind2Hours, onCheckedChange = { remind2Hours = it })
                    Spacer(modifier = Modifier.width(C1Spacing.xs))
                    Text(stringResource(R.string.assignment_remind_2h))
                }
                if (isCrOrModerator) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = postToWholeSection, onCheckedChange = { postToWholeSection = it })
                        Spacer(modifier = Modifier.width(C1Spacing.xs))
                        Text(stringResource(R.string.assignment_share))
                    }
                }
            }
        },
        confirmButton = {
            C1Button(
                text = if (postToWholeSection) "Publish to section" else "Save assignment",
                onClick = {
                    onSave(
                        subjectTag.substringAfterLast("•").trim(),
                        subjectTag,
                        title,
                        desc,
                        priority,
                        dueOffsetDays,
                        dueFormatted,
                        remind1Day,
                        remind2Hours,
                        postToWholeSection
                    )
                },
                enabled = title.isNotBlank() && subjectTag.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )
        },
        dismissButton = {
            C1Button(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                intent = C1ButtonIntent.GHOST
            )
        }
    )
}

@Composable
private fun studyCategory(id: String): String = when (id) {
    "ALL" -> stringResource(R.string.daybook_study_all)
    "NOTES" -> stringResource(R.string.daybook_study_notes)
    "PYQ" -> stringResource(R.string.daybook_study_past_papers)
    "ASSIGNMENT" -> stringResource(R.string.daybook_study_task)
    "OTHER" -> stringResource(R.string.daybook_study_other)
    else -> id
}

private fun priorityLabelRes(priority: String): Int = when (priority) {
    "HIGH" -> R.string.priority_high
    "LOW" -> R.string.priority_low
    else -> R.string.priority_medium
}

private fun priorityTone(priority: String): C1Tone = when (priority) {
    "HIGH" -> C1Tone.DANGER
    "LOW" -> C1Tone.NEUTRAL
    else -> C1Tone.WARNING
}

// =========================================================================
// PHASE 2.3 — EXAM CALENDAR & SYLLABUS TRACKER
// =========================================================================
@Composable
fun ExamsAndSyllabusScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel
) {
    val canPublish = uiState.profile.role in setOf(UserRole.ADMIN, UserRole.CR) || uiState.profile.isActiveModerator
    var showAddExamDialog by rememberSaveable { mutableStateOf(false) }
    var showAddTopicDialog by rememberSaveable { mutableStateOf(false) }
    var selectedExamTab by rememberSaveable { mutableIntStateOf(0) }
    val examList = androidx.compose.foundation.lazy.rememberLazyListState()
    val syllabusList = androidx.compose.foundation.lazy.rememberLazyListState()
    val link by viewModel.contentLink.collectAsStateWithLifecycle()
    var focusedExam by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(link, uiState.exams) {
        val target = link ?: return@LaunchedEffect
        if (target.kind !in setOf("EXAM", "SYLLABUS")) return@LaunchedEffect
        selectedExamTab = if (target.kind == "SYLLABUS") 1 else 0
        val index = uiState.exams.indexOfFirst { it.id == target.id }
        if (selectedExamTab == 0 && target.id.isNotBlank() && index < 0) return@LaunchedEffect
        // Only the schedule heading precedes the keyed exam rows.
        if (selectedExamTab == 0) examList.scrollToItem(if (index >= 0) index + 1 else 0)
        else syllabusList.scrollToItem(0)
        focusedExam = target.id
        viewModel.consumeLink(target)
    }
    LaunchedEffect(focusedExam) {
        if (focusedExam != null) {
            kotlinx.coroutines.delay(2400)
            focusedExam = null
        }
    }
    val now = System.currentTimeMillis()
    val totalTopics = uiState.syllabusTopics.size
    val completedTopics = uiState.syllabusTopics.count { it.isCompleted }
    val overallProgress = if (totalTopics > 0) completedTopics.toFloat() / totalTopics.toFloat() else 0f

    Scaffold(
        floatingActionButton = {
            if (canPublish) FloatingActionButton(onClick = {
                if (selectedExamTab == 0) showAddExamDialog = true else showAddTopicDialog = true
            }) {
                Icon(Icons.Default.Add, contentDescription = if (selectedExamTab == 0) stringResource(R.string.publish_exam) else stringResource(R.string.publish_syllabus_topic))
            }
        }
    ) { pad ->
        Column(modifier = Modifier.fillMaxSize().padding(pad)) {
            C1SegmentedButton(
                selected = selectedExamTab,
                onSelectionChange = { selectedExamTab = it },
                labels = listOf(stringResource(R.string.daybook_study_exam_tab), stringResource(R.string.daybook_study_syllabus_tab)),
                modifier = Modifier.padding(horizontal = C1Spacing.lg),
                colors = C1SegmentedButtonColors(
                    MaterialTheme.colorScheme.surface, extendedColors.brandForeground,
                    MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
            LazyColumn(
                state = if (selectedExamTab == 0) examList else syllabusList,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = C1Spacing.lg, end = C1Spacing.lg, top = C1Spacing.lg, bottom = if (canPublish) 96.dp else C1Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                if (selectedExamTab == 0) {
                    item { C1SectionHeader(stringResource(R.string.daybook_study_schedule)) }
                    if (uiState.exams.isEmpty()) {
                        item {
                            C1EmptyState(
                                icon = Icons.Default.EventNote,
                                title = stringResource(R.string.exams_empty_title),
                                message = stringResource(R.string.exams_empty_hint),
                                modifier = Modifier.fillMaxWidth(),
                                compact = true
                            )
                        }
                    } else {
                        items(uiState.exams, key = { it.id }) { exam ->
                            val daysLeft = (exam.examDateEpochMillis - now) / 86_400_000L
                            val dueLabel = when {
                                daysLeft < 0 -> stringResource(R.string.daybook_study_past)
                                daysLeft == 0L -> stringResource(R.string.tab_today)
                                daysLeft == 1L -> stringResource(R.string.daybook_study_one_day)
                                else -> stringResource(R.string.daybook_study_days, daysLeft)
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth()
                                    .background(if (exam.id == focusedExam) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, C1Radius.md)
                                    .padding(vertical = C1Spacing.sm, horizontal = C1Spacing.md),
                                verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                            ) {
                                Text(
                                    exam.examDateFormatted + "  ·  " + dueLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (daysLeft in 0L..3L) extendedColors.brandForeground else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(exam.examTitle, style = MaterialTheme.typography.titleMedium)
                                Text(listOf(exam.subjectCode, exam.subjectName, exam.roomOrCenter)
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                } else {
                    if (totalTopics > 0) item {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            C1SectionHeader(
                                title = stringResource(R.string.daybook_study_progress) + " · " + (overallProgress * 100).toInt() + "%",
                                subtitle = stringResource(R.string.daybook_study_topics, completedTopics, totalTopics)
                            )
                            LinearProgressIndicator(progress = { overallProgress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    item {
                        C1SectionHeader(
                            title = stringResource(R.string.study_syllabus_subject_wise),
                            actionLabel = if (canPublish) stringResource(R.string.daybook_study_topic_add) else null,
                            onAction = if (canPublish) ({ showAddTopicDialog = true }) else null
                        )
                    }
                    val bySubject = uiState.syllabusTopics.groupBy { it.subjectName }
                    if (bySubject.isEmpty()) {
                        item {
                            C1EmptyState(
                                icon = Icons.Default.MenuBook,
                                title = stringResource(R.string.syllabus_empty_title),
                                message = stringResource(R.string.syllabus_empty_hint),
                                modifier = Modifier.fillMaxWidth(),
                                compact = true
                            )
                        }
                    } else {
                        bySubject.forEach { (subjectName, topics) ->
                            val doneSubj = topics.count { it.isCompleted }
                            val subjPct = if (topics.isNotEmpty()) (doneSubj * 100) / topics.size else 0
                            item {
                                FlagshipCard {
                                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(subjectName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                            FlagshipPill("$doneSubj/${topics.size} · $subjPct%")
                                        }
                                        LinearProgressIndicator(progress = { subjPct / 100f }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                            }
                            items(topics, key = { it.id }) { topic ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().heightIn(min = C1Height.touch)
                                            .c1FocusRing(C1Radius.md)
                                            .toggleable(value = topic.isCompleted, role = Role.Checkbox) {
                                                viewModel.toggleSyllabusTopic(topic.id, it)
                                            }
                                            .padding(C1Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(checked = topic.isCompleted, onCheckedChange = null, modifier = Modifier.padding(C1Spacing.sm))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(topic.unitTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                                            Text(topic.topicTitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(C1Spacing.xl)) }
            }
        }
    }

    if (canPublish && showAddExamDialog) {
        var code by rememberSaveable { mutableStateOf("") }
        var name by rememberSaveable { mutableStateOf("") }
        var dateIso by rememberSaveable { mutableStateOf("") }
        var time by rememberSaveable { mutableStateOf("") }
        var venue by rememberSaveable { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddExamDialog = false },
            title = { Text(stringResource(R.string.publish_exam)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    C1TextField(value = code, onValueChange = { code = it }, label = stringResource(R.string.study_field_subject_code))
                    C1TextField(value = name, onValueChange = { name = it }, label = stringResource(R.string.study_field_subject_name))
                    C1TextField(value = dateIso, onValueChange = { dateIso = it }, label = stringResource(R.string.study_field_exam_date))
                    C1TextField(value = time, onValueChange = { time = it }, label = stringResource(R.string.study_field_time_slot))
                    C1TextField(value = venue, onValueChange = { venue = it }, label = stringResource(R.string.study_field_exam_venue))
                }
            },
            confirmButton = {
                C1Button(
                    text = stringResource(R.string.study_save_exam),
                    onClick = {
                        viewModel.addExam(code, name, "End-Semester Exam", dateIso, time, venue, 27)
                        showAddExamDialog = false
                    }
                )
            },
            dismissButton = {
                C1Button(
                    text = stringResource(R.string.action_cancel),
                    onClick = { showAddExamDialog = false },
                    intent = C1ButtonIntent.GHOST
                )
            }
        )
    }

    if (canPublish && showAddTopicDialog) {
        var subjId by rememberSaveable { mutableStateOf(uiState.profile.courseId) }
        var subjName by rememberSaveable { mutableStateOf(uiState.profile.courseName) }
        var unitTitle by rememberSaveable { mutableStateOf("") }
        var topicTitle by rememberSaveable { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddTopicDialog = false },
            title = { Text(stringResource(R.string.publish_syllabus_topic)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    C1TextField(value = subjName, onValueChange = { subjName = it }, label = stringResource(R.string.study_field_subject_name))
                    C1TextField(value = unitTitle, onValueChange = { unitTitle = it }, label = stringResource(R.string.study_field_unit_header))
                    C1TextField(value = topicTitle, onValueChange = { topicTitle = it }, label = stringResource(R.string.study_field_syllabus_topics))
                }
            },
            confirmButton = {
                C1Button(
                    text = stringResource(R.string.study_add_topic),
                    onClick = {
                        viewModel.addSyllabusTopic(subjId, subjName, uiState.profile.semester, unitTitle, topicTitle)
                        showAddTopicDialog = false
                    }
                )
            },
            dismissButton = {
                C1Button(
                    text = stringResource(R.string.action_cancel),
                    onClick = { showAddTopicDialog = false },
                    intent = C1ButtonIntent.GHOST
                )
            }
        )
    }
}

@Composable
fun PrivacyPolicyScreen() {
    val uriHandler = LocalUriHandler.current
    val supportEmail = stringResource(R.string.support_email)
    val sourceUrl = stringResource(R.string.privacy_screen_source_url)
    val pagePadding = C1Spacing.pagePadding(windowSize)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .c1ScreenBackground()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = pagePadding, vertical = C1Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)
    ) {
        Text(
            text = stringResource(R.string.privacy_screen_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xl)) {
                PrivacySection(
                    title = stringResource(R.string.privacy_screen_device_title),
                    body = stringResource(R.string.privacy_screen_device_body)
                )
                PrivacySection(
                    title = stringResource(R.string.privacy_screen_cloud_title),
                    body = stringResource(R.string.privacy_screen_cloud_body)
                )
                PrivacySection(
                    title = stringResource(R.string.privacy_screen_controls_title),
                    body = stringResource(R.string.privacy_screen_controls_body, supportEmail)
                )
                PrivacySection(
                    title = stringResource(R.string.privacy_screen_open_source_title),
                    body = stringResource(R.string.privacy_screen_open_source_body)
                )
                TextButton(
                    onClick = { runCatching { uriHandler.openUri(sourceUrl) } }
                ) {
                    Text(
                        text = sourceUrl,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = TextDecoration.Underline
                    )
                }
            }
        }
        Spacer(Modifier.height(C1Spacing.sm))
    }
}

@Composable
private fun PrivacySection(
    title: String,
    body: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
