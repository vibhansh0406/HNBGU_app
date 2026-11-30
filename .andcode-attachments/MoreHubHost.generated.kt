package `in`.campusone.app.ui.screens

import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.AssignmentEntity
import `in`.campusone.app.data.local.entity.StudyResourceEntity
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.domain.usecase.GradingScaleType
import `in`.campusone.app.domain.usecase.SemesterGpaRecord
import `in`.campusone.app.ui.components.C1Avatar
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1CompactStatCard
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1FeatureCard
import `in`.campusone.app.ui.components.C1SectionHeader
import `in`.campusone.app.ui.components.C1StatTile
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.HubActionCard
import `in`.campusone.app.ui.components.HubListRow
import `in`.campusone.app.ui.motion.sharedAxisX
import `in`.campusone.app.ui.screens.admin.AdminAssignmentsScreen
import `in`.campusone.app.ui.screens.admin.AdminClubsScreen
import `in`.campusone.app.ui.screens.admin.AdminDirectoryScreen
import `in`.campusone.app.ui.screens.admin.AdminEventsScreen
import `in`.campusone.app.ui.screens.admin.AdminExamsScreen
import `in`.campusone.app.ui.screens.admin.AdminLostFoundScreen
import `in`.campusone.app.ui.screens.admin.AdminNoticesScreen
import `in`.campusone.app.ui.screens.admin.AdminSubjectsScreen
import `in`.campusone.app.ui.screens.admin.AdminTimetableScreen
import `in`.campusone.app.ui.screens.admin.ModeratorManagementScreen
import `in`.campusone.app.ui.screens.admin.ModeratorPanelScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminAcademicScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminAnalyticsScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminAuditScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminContentScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminModerationScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminPanelScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminRolesScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminSection
import `in`.campusone.app.ui.screens.admin.SuperAdminSettingsScreen
import `in`.campusone.app.ui.screens.admin.SuperAdminUsersScreen
import `in`.campusone.app.ui.theme.C1MaxContentWidth
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.viewmodel.CommunityViewModel
import `in`.campusone.app.ui.viewmodel.CoreViewModel
import `in`.campusone.app.ui.viewmodel.ModeratorViewModel
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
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
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Navigation host for the "More" tab. GENERATED by phase4/tools/refactor_more_hub.py.
 *
 * It owns [activeScreen], deep links and back handling, and animates between sub-screens with a
 * shared-axis transition. The screens themselves live in [MoreHubBody] (StudyAndCampusScreens.kt),
 * which now receives the current screen and a `navigateTo` callback instead of owning the state.
 *
 * Direction rule: going to the hub, or to a screen's parent, is "back"; everything else is "forward".
 */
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

    LaunchedEffect(deepLink) {
        if (deepLink != null) {
            activeScreen = deepLink
            onDeepLinkConsumed()
        }
    }

    LaunchedEffect(focusPostId) {
        if (focusPostId != null) {
            activeScreen = MoreSubScreen.COMMUNITY
            communityViewModel.openPost(focusPostId)
            onFocusPostConsumed()
        }
    }

    // [BACK-HANDLER:start]
    BackHandler(enabled = activeScreen != MoreSubScreen.HUB) {
        activeScreen = screenParent[activeScreen] ?: MoreSubScreen.HUB
    }
    // [BACK-HANDLER:end]

    AnimatedContent(
        targetState = activeScreen,
        transitionSpec = sharedAxisX { from, to ->
            to != MoreSubScreen.HUB && screenParent[from] != to
        },
        label = "moreHub"
    ) { screen ->
        MoreHubBody(
            activeScreen = screen,
            navigateTo = { activeScreen = it },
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
