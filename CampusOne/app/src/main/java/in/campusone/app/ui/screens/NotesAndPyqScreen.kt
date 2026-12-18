package `in`.campusone.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.StudyResourceEntity
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.HnbguAcademicCatalog
import `in`.campusone.app.domain.model.UserProfile
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1ContentState
import `in`.campusone.app.ui.components.C1Dialog
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1Fab
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1StateHost
import `in`.campusone.app.ui.components.C1SuccessCheck
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1SearchField
import `in`.campusone.app.ui.components.rememberIsScrollingUp
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.viewmodel.StudyAndCampusUiState
import `in`.campusone.app.ui.viewmodel.StudyAndCampusViewModel
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// =========================================================================
// NOTES & PYQ SHARING
// =========================================================================
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NotesAndPyqScreen(
    uiState: StudyAndCampusUiState,
    viewModel: StudyAndCampusViewModel,
    adminViewModel: AdminViewModel,
    moderationState: AdminViewModel.AdminUiState
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("ALL") } // ALL, NOTES, PYQ, ASSIGNMENT, OTHER
    var selectedSemesterFilter by rememberSaveable { mutableIntStateOf(uiState.profile.semester.coerceIn(1, 8)) } // current semester by default
    var sortByUpvotes by rememberSaveable { mutableStateOf(true) } // true = Most Upvoted, false = Newest
    var bookmarkedOnly by rememberSaveable { mutableStateOf(false) }
    var showUploadDialog by rememberSaveable { mutableStateOf(false) }
    var viewingResource by remember { mutableStateOf<StudyResourceEntity?>(null) }

    val isCrOrModerator = uiState.profile.canPublishAcademicContent
    val canModerateContent = moderationState.identity.isSuperAdmin ||
        (moderationState.profile.role == UserRole.ADMIN &&
            moderationState.identity.can(AdminPermission.MODERATE_REPORTS)) ||
        (moderationState.profile.role == UserRole.MODERATOR &&
            moderationState.profile.isModeratorApproved &&
            moderationState.identity.can(AdminPermission.MODERATE_REPORTS))
    val savedOffline = remember(uiState.resources) { uiState.resources.filter { it.isBookmarkedOffline } }

    val filtered = remember(
        uiState.resources,
        selectedCategory,
        selectedSemesterFilter,
        bookmarkedOnly,
        searchQuery,
        sortByUpvotes
    ) {
        uiState.resources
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
            .let { list ->
                if (sortByUpvotes) {
                    list.sortedWith(compareByDescending<StudyResourceEntity> { it.upvotes }.thenByDescending { it.createdAtMillis })
                } else {
                    list.sortedByDescending { it.createdAtMillis }
                }
            }
    }

    val listState = rememberLazyListState()

    val contentState = when {
        uiState.resources.isNotEmpty() -> C1ContentState.Content
        uiState.isLoading -> C1ContentState.Loading
        uiState.dataRefreshError -> C1ContentState.Error
        uiState.resources.isEmpty() -> C1ContentState.Empty
        else -> C1ContentState.Content
    }

    var showUploadSaved by remember { mutableStateOf(false) }
    val haptics = rememberC1Haptics()
    LaunchedEffect(Unit) {
        viewModel.successMessages.collect {
            haptics.confirm()
            showUploadSaved = true
            delay(2400)
            showUploadSaved = false
        }
    }

    C1StateHost(
        state = contentState,
        modifier = Modifier.fillMaxSize(),
        loading = {
            Column(
                modifier = Modifier.fillMaxSize().padding(C1Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
            ) {
                C1SkeletonRows(rows = 6)
            }
        },
        empty = {
            C1EmptyState(
                icon = Icons.Default.Description,
                title = stringResource(R.string.notes_empty_title),
                message = stringResource(if (isCrOrModerator) R.string.notes_empty_hint else R.string.study_wait_upload),
                actionLabel = stringResource(if (isCrOrModerator) R.string.notes_empty_action else R.string.action_refresh),
                onAction = { if (isCrOrModerator) showUploadDialog = true else viewModel.refreshStudyAndCampus() },
                modifier = Modifier.padding(C1Spacing.lg)
            )
        },
        error = {
            C1ErrorState(
                title = stringResource(R.string.notes_error_title),
                message = stringResource(R.string.notes_error_hint),
                retryLabel = stringResource(R.string.action_retry),
                onRetry = viewModel::refreshStudyAndCampus
            )
        },
        content = {
    Scaffold(
        floatingActionButton = {
            if (isCrOrModerator) C1Fab(
                onClick = { showUploadDialog = true },
                icon = Icons.Default.Add,
                contentDescription = stringResource(R.string.notes_upload_fab),
                visible = listState.rememberIsScrollingUp()
            )
        }
    ) { pad ->
        PullToRefreshBox(
            isRefreshing = uiState.isLoading,
            onRefresh = viewModel::refreshStudyAndCampus
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                
                .padding(pad),
            contentPadding = PaddingValues(start = C1Spacing.lg, end = C1Spacing.lg, top = C1Spacing.lg, bottom = C1Spacing.xxxxxx + C1Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
        ) {
            if (uiState.dataRefreshError) item(key = "sync") { SavedContentBanner(viewModel::refreshStudyAndCampus) }
            item {
                AnimatedVisibility(visible = showUploadSaved) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                    ) {
                        C1SuccessCheck(
                            diameter = 28.dp,
                            contentDescription = stringResource(R.string.success_done)
                        )
                        Text(
                            text = stringResource(R.string.notes_upload_saved),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        FlagshipPill(stringResource(R.string.study_file_count, uiState.resources.size))
                        FlagshipPill(stringResource(R.string.study_offline_count, savedOffline.size), background = MaterialTheme.colorScheme.surfaceVariant, foreground = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    C1SearchField(searchQuery, { searchQuery = it }, stringResource(R.string.notes_search_hint))
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        FilterChip(
                            selected = selectedSemesterFilter == uiState.profile.semester,
                            onClick = { selectedSemesterFilter = uiState.profile.semester },
                            label = { Text(stringResource(R.string.notes_current_sem, uiState.profile.semester)) }
                        )
                        FilterChip(
                            selected = selectedSemesterFilter == 0,
                            onClick = { selectedSemesterFilter = 0 },
                            label = { Text(stringResource(R.string.notes_all_semesters)) }
                        )
                    }
                    // Category Filter Chips
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ALL", "NOTES", "PYQ", "ASSIGNMENT", "OTHER").forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                // Sort & Offline Bookmark Filter Row
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = sortByUpvotes,
                        onClick = { sortByUpvotes = true },
                        label = { Text(stringResource(R.string.sort_upvoted)) }
                    )
                    FilterChip(
                        selected = !sortByUpvotes,
                        onClick = { sortByUpvotes = false },
                        label = { Text(stringResource(R.string.sort_newest)) }
                    )
                    FilterChip(
                        selected = bookmarkedOnly,
                        onClick = { bookmarkedOnly = !bookmarkedOnly },
                        label = { Text(stringResource(R.string.notes_saved_offline)) }
                    )
                }
            }
            }

            if (savedOffline.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        FlagshipSectionTitle(
                            title = stringResource(R.string.notes_offline_vault),
                            subtitle = "${savedOffline.size} resources saved on this device"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                            items(savedOffline.take(5), key = { it.id }) { resource ->
                                Surface(
                                    modifier = Modifier.width(232.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(modifier = Modifier.padding(C1Spacing.md), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                        FlagshipPill(resource.category)
                                        Text(resource.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${resource.subjectId} · ${resource.subjectName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(stringResource(R.string.notes_saved_device), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                                        C1Button(
                                            text = stringResource(R.string.notes_open_resource),
                                            onClick = { viewingResource = resource },
                                            intent = C1ButtonIntent.GHOST
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // CR / Teacher Moderation Queue
            if ((isCrOrModerator || canModerateContent) && uiState.moderationQueue.isNotEmpty()) {
                item {
                    C1SurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.notes_mod_queue, uiState.moderationQueue.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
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
                                        text = stringResource(R.string.notes_reports_status, flagged.reportCount, stringResource(if (flagged.isHidden) R.string.notes_status_hidden else R.string.notes_status_flagged)),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        C1Button(
                                            text = if (flagged.isHidden) "Unhide" else "Hide",
                                            onClick = { viewModel.crHideResource(flagged.id, !flagged.isHidden) },
                                            intent = C1ButtonIntent.OUTLINED,
                                            icon = { Icon(if (flagged.isHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        )
                                        C1Button(
                                            text = stringResource(R.string.notes_remove),
                                            onClick = { viewModel.crDeleteResource(flagged.id) },
                                            intent = C1ButtonIntent.DANGER,
                                            icon = { Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        )
                                        C1Button(
                                            text = stringResource(R.string.notes_keep),
                                            onClick = { viewModel.crDismissReport(flagged.id) },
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
                    isCrOrModerator = isCrOrModerator,
                    onOpenViewer = { viewingResource = res },
                    onUpvote = { viewModel.upvoteResource(res.id) },
                    onToggleBookmark = { viewModel.toggleBookmark(res.id, !res.isBookmarkedOffline) },
                    onDownloadOffline = { viewModel.downloadResourceOffline(res) },
                    onReport = { viewModel.reportResource(res.id) },
                    onCrHide = { viewModel.crHideResource(res.id, true) },
                    onRetryUpload = { viewModel.retryUpload(res.id) }
                )
            }
            if (filtered.isEmpty()) {
                item {
                    C1EmptyState(
                        icon = Icons.Default.Description,
                        title = stringResource(R.string.notes_filter_empty_title),
                        message = stringResource(R.string.notes_filter_empty_hint),
                        actionLabel = stringResource(R.string.filter_reset),
                        onAction = { searchQuery = ""; selectedCategory = "ALL"; selectedSemesterFilter = 0; bookmarkedOnly = false },
                        modifier = Modifier.fillMaxWidth().padding(C1Spacing.lg)
                    )
                }
            }
        }
        }
    }
        }
    )

    if (showUploadDialog && isCrOrModerator) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyResourceCard(
    res: StudyResourceEntity,
    isCrOrModerator: Boolean,
    onOpenViewer: () -> Unit,
    onUpvote: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadOffline: () -> Unit,
    onReport: () -> Unit,
    onCrHide: () -> Unit,
    onRetryUpload: () -> Unit
) {
    val displayedUploader = if (res.showUploaderName) {
        res.uploaderName
    } else {
        stringResource(R.string.anonymous_student)
    }
    val sizeKb = (res.fileSizeBytes / 1024L).coerceAtLeast(1L)

    C1SurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenViewer,
                    label = { Text("${res.category} • ${res.examYear} • ${res.fileType} (${sizeKb} KB)") }
                )
                Row {
                    C1IconButton(onClick = onToggleBookmark, contentDescription = stringResource(R.string.bookmark_offline)) {
                        Icon(
                            imageVector = if (res.isBookmarkedOffline) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    C1IconButton(onClick = onDownloadOffline, contentDescription = stringResource(R.string.download_offline)) {
                        Icon(Icons.Default.Download, contentDescription = null)
                    }
                }
            }

            // Resumable Upload Progress Indicator if currently uploading or failed
            if (res.uploadStatus != "COMPLETED") {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                        Text(
                            text = stringResource(R.string.notes_uploading, res.uploadStatus, res.uploadProgressPct),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    if (res.uploadStatus == "FAILED" || res.uploadStatus == "PAUSED") {
                        C1Button(
                            text = stringResource(R.string.action_retry),
                            onClick = onRetryUpload,
                            intent = C1ButtonIntent.GHOST,
                            icon = { Icon(Icons.Default.Refresh, contentDescription = null) }
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { res.uploadProgressPct / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            Text(
                text = res.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.notes_sem_by, res.semester, res.subjectId, res.subjectName, displayedUploader),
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
            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    C1Button(
                        text = "${res.upvotes}",
                        onClick = onUpvote,
                        intent = C1ButtonIntent.TONAL,
                        icon = { Icon(Icons.Default.ThumbUp, contentDescription = "Upvote", modifier = Modifier.size(16.dp)) }
                    )
                    C1Button(
                        text = stringResource(R.string.view_document),
                        onClick = onOpenViewer,
                        intent = C1ButtonIntent.OUTLINED,
                        icon = { Icon(Icons.Default.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                Row {
                    if (isCrOrModerator) {
                        C1IconButton(onClick = onCrHide, contentDescription = "Hide content") {
                            Icon(Icons.Default.VisibilityOff, contentDescription = null)
                        }
                    }
                    C1IconButton(onClick = onReport, contentDescription = "Report Abuse") {
                        Icon(Icons.Default.Flag, contentDescription = null)
                    }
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

    C1Dialog(
        title = stringResource(R.string.notes_upload_title),
        onDismiss = onDismiss,
        confirmLabel = "Start Upload",
        onConfirm = {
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
        confirmEnabled = title.isNotBlank() && hasFile && !isOverLimit && (!isScopedModerator || (selectedSemesters.isNotEmpty() && selectedSections.isNotEmpty() && uploadAudience?.canBePublishedBy(profile) == true)),
        dismissLabel = "Cancel",
        dismissOnClickOutside = false,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isScopedModerator) {
                    Text(stringResource(R.string.notes_publishing_scope), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.notes_publishing_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.profile_campus), style = MaterialTheme.typography.labelLarge)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        C1Button(
                            text = selectedCampus,
                            onClick = { campusMenuExpanded = true },
                            intent = C1ButtonIntent.OUTLINED,
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(
                            expanded = campusMenuExpanded,
                            onDismissRequest = { campusMenuExpanded = false }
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
                    Text(stringResource(R.string.notes_course_subject), style = MaterialTheme.typography.labelLarge)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        C1Button(
                            text = selectedCourseName,
                            onClick = { courseMenuExpanded = true },
                            intent = C1ButtonIntent.OUTLINED,
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(
                            expanded = courseMenuExpanded,
                            onDismissRequest = { courseMenuExpanded = false }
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
                    Text(stringResource(R.string.notes_select_semesters), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..8).forEach { sem ->
                            FilterChip(
                                selected = sem in selectedSemesters,
                                onClick = { selectedSemesters = if (sem in selectedSemesters) selectedSemesters - sem else selectedSemesters + sem },
                                label = { Text(stringResource(R.string.profile_sem_short, sem)) }
                            )
                        }
                    }
                    Text(stringResource(R.string.notes_select_sections), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("A", "B", "C").forEach { section ->
                            FilterChip(
                                selected = section in selectedSections,
                                onClick = { selectedSections = if (section in selectedSections) selectedSections - section else selectedSections + section },
                                label = { Text(stringResource(R.string.onboarding_section_letter, section)) }
                            )
                        }
                    }
                    if (selectedSemesters.isEmpty() || selectedSections.isEmpty()) {
                        Text(stringResource(R.string.notes_scope_required), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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
                        label = stringResource(R.string.exams_field_subject_code),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    C1TextField(
                        value = examYear.toString(),
                        onValueChange = { examYear = it.toIntOrNull() ?: 2025 },
                        label = stringResource(R.string.notes_year),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                C1TextField(
                    value = subjectName,
                    onValueChange = { subjectName = it },
                    label = stringResource(R.string.exams_field_subject_name),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                C1TextField(
                    value = title,
                    onValueChange = { title = it },
                    label = stringResource(R.string.notes_doc_title),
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = fileType == "PDF",
                        onClick = { fileType = "PDF" },
                        label = { Text(stringResource(R.string.notes_pdf_document)) }
                    )
                    FilterChip(
                        selected = fileType == "IMAGE",
                        onClick = { fileType = "IMAGE" },
                        label = { Text(stringResource(R.string.notes_image_document)) }
                    )
                }
                C1Button(
                    text = stringResource(R.string.notes_pick_file),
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
        }
    )
}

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
                                val bmp = Bitmap.createBitmap(
                                    page.width * 2,
                                    page.height * 2,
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

    C1Dialog(
        title = resource.title,
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.download_offline),
        onConfirm = onDownloadOffline,
        dismissLabel = "Close",
        dismissOnClickOutside = false,
        scrollable = false,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${resource.subjectId} • ${resource.category} (${resource.examYear}) • Pinch to Zoom (${String.format(Locale.US, "%.1fx", scale)})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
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
                            text = stringResource(R.string.notes_no_content),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (resource.fileType == "PDF" && totalPages > 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            C1Button(
                                text = stringResource(R.string.notes_prev),
                                onClick = { currentPage-- },
                                intent = C1ButtonIntent.OUTLINED,
                                enabled = currentPage > 1
                            )
                            C1Button(
                                text = stringResource(R.string.notes_next),
                                onClick = { currentPage++ },
                                intent = C1ButtonIntent.OUTLINED,
                                enabled = currentPage < totalPages
                            )
                            Text(
                                text = "$currentPage / $totalPages",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    C1Button(
                        text = stringResource(R.string.notes_reset_zoom),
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
    )
}

