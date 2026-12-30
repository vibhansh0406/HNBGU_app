package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.motion.sectionChange
import `in`.campusone.app.ui.motion.SavedMark
import androidx.compose.material3.IconToggleButton
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.WindowInsets
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.stateDescription
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.theme.windowSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import `in`.campusone.app.ui.viewmodel.NoticeSubmission
import `in`.campusone.app.service.notificationLine
import `in`.campusone.app.DeviceBudget
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.campusone.app.data.repository.AdminPermission
import `in`.campusone.app.ui.viewmodel.AdminViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.AttachmentType
import `in`.campusone.app.domain.model.AudienceTarget
import `in`.campusone.app.domain.model.NoticeItem
import `in`.campusone.app.domain.model.UserRole
import `in`.campusone.app.ui.components.AudienceTargetingSelector
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1FreshnessNote
import `in`.campusone.app.ui.components.C1SearchBar
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.rememberTitleCollapse
import `in`.campusone.app.ui.components.C1TextField
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.motion.c1PopupOrigin
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.viewmodel.CoreUiState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private enum class NoticeFilter { ALL, UNREAD, SAVED }

private enum class NoticeDateGroup { TODAY, THIS_WEEK, EARLIER }

private fun noticeDateGroup(createdAtMillis: Long, today: LocalDate, zone: ZoneId): NoticeDateGroup {
    val date = Instant.ofEpochMilli(createdAtMillis).atZone(zone).toLocalDate()
    return when {
        !date.isBefore(today) -> NoticeDateGroup.TODAY
        !date.isBefore(today.minusDays(6)) -> NoticeDateGroup.THIS_WEEK
        else -> NoticeDateGroup.EARLIER
    }
}

private val noticeCategories = listOf("GENERAL", "ACADEMIC", "EXAM", "EVENT", "URGENT", "PLACEMENT")
private val noticePriorities = listOf("LOW", "NORMAL", "HIGH", "URGENT")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoticeBoardScreen(
    uiState: CoreUiState,
    onMarkNoticeRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onPostNotice: (
        title: String,
        body: String,
        attachmentUrl: String?,
        attachmentType: AttachmentType,
        isPinned: Boolean,
        category: String,
        priority: String,
        isOfficial: Boolean,
        audienceTarget: AudienceTarget
    ) -> Unit,
    onUploadNoticeAttachment: suspend (contentUri: String, mimeType: String) -> Result<String>,
    onDownloadNoticeAttachment: suspend (url: String) -> Result<ByteArray>,
    dataRefreshError: Boolean = false,
    onRetryRefresh: () -> Unit = {},
    focusNoticeId: String? = null,
    onFocusConsumed: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onMarkNoticeUnread: (String) -> Unit = {},
    savedNoticeIds: Set<String> = emptySet(),
    onToggleSavedNotice: (String) -> Unit = {},
    lastSyncedAtMillis: Long = 0L,
    submission: NoticeSubmission = NoticeSubmission.IDLE,
    onResetSubmission: () -> Unit = {}
) {
    val moderationViewModel: AdminViewModel = hiltViewModel()
    val moderationState by moderationViewModel.uiState.collectAsStateWithLifecycle()
    val canModerateContent = moderationState.identity.isSuperAdmin ||
        (moderationState.profile.role == UserRole.ADMIN &&
            moderationState.identity.can(AdminPermission.MODERATE_REPORTS)) ||
        (moderationState.profile.role == UserRole.MODERATOR &&
            moderationState.profile.isModeratorApproved &&
            moderationState.identity.can(AdminPermission.MODERATE_REPORTS))

    NoticeBoardContent(
        uiState = uiState,
        onMarkNoticeRead = onMarkNoticeRead,
        onMarkAllRead = onMarkAllRead,
        onPostNotice = onPostNotice,
        submission = submission,
        onResetSubmission = onResetSubmission,
        onUploadNoticeAttachment = onUploadNoticeAttachment,
        onDownloadNoticeAttachment = onDownloadNoticeAttachment,
        dataRefreshError = dataRefreshError,
        onRetryRefresh = onRetryRefresh,
        focusNoticeId = focusNoticeId,
        onFocusConsumed = onFocusConsumed,
        onOpenNotifications = onOpenNotifications,
        onOpenProfile = onOpenProfile,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        onMarkNoticeUnread = onMarkNoticeUnread,
        savedNoticeIds = savedNoticeIds,
        onToggleSavedNotice = onToggleSavedNotice,
        lastSyncedAtMillis = lastSyncedAtMillis,
        onModerateNotice = if (canModerateContent) { id, action ->
            moderationViewModel.moderateSharedContent("NOTICE", id, action)
        } else null
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun NoticeBoardContent(
    uiState: CoreUiState,
    onMarkNoticeRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onPostNotice: (
        title: String,
        body: String,
        attachmentUrl: String?,
        attachmentType: AttachmentType,
        isPinned: Boolean,
        category: String,
        priority: String,
        isOfficial: Boolean,
        audienceTarget: AudienceTarget
    ) -> Unit,
    onUploadNoticeAttachment: suspend (contentUri: String, mimeType: String) -> Result<String>,
    onDownloadNoticeAttachment: suspend (url: String) -> Result<ByteArray>,
    dataRefreshError: Boolean = false,
    onRetryRefresh: () -> Unit = {},
    focusNoticeId: String? = null,
    onFocusConsumed: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onMarkNoticeUnread: (String) -> Unit = {},
    savedNoticeIds: Set<String> = emptySet(),
    onToggleSavedNotice: (String) -> Unit = {},
    lastSyncedAtMillis: Long = 0L,
    onModerateNotice: ((String, String) -> Unit)? = null,
    submission: NoticeSubmission = NoticeSubmission.IDLE,
    onResetSubmission: () -> Unit = {}
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filterIndex by rememberSaveable { mutableIntStateOf(0) }
    var showComposer by rememberSaveable(uiState.profile.uid, uiState.profile.role) { mutableStateOf(false) }
    var posted by remember { mutableStateOf(false) }
    LaunchedEffect(submission) {
        if (submission == NoticeSubmission.PUBLISHED) {
            showComposer = false
            posted = true
            onResetSubmission()
        }
    }
    LaunchedEffect(posted) {
        if (posted) {
            kotlinx.coroutines.delay(3200)
            posted = false
        }
    }
    var selectedNoticeId by rememberSaveable { mutableStateOf<String?>(null) }
    var documentRequest by rememberSaveable { mutableStateOf<String?>(null) }
    fun openNotice(id: String, openFile: Boolean = false) {
        documentRequest = if (openFile) id else null
        selectedNoticeId = id
    }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    val filter = NoticeFilter.entries.getOrNull(filterIndex) ?: NoticeFilter.ALL
    val pagePadding = C1Spacing.pagePadding(windowSize)
    val listState = rememberLazyListState()
    var pinnedOnly by rememberSaveable { mutableStateOf(false) }
    var officialOnly by rememberSaveable { mutableStateOf(false) }
    val filters = listOf(NoticeFilter.ALL, NoticeFilter.UNREAD, NoticeFilter.SAVED)
    val zone = HOME_CAMPUS_ZONE

    val selectedNotice = uiState.notices.firstOrNull { it.id == selectedNoticeId }

    // Room may still be restoring the feed after rotation or process recreation.
    LaunchedEffect(selectedNoticeId, selectedNotice?.id, uiState.isLoading) {
        if (selectedNoticeId != null && selectedNotice == null && !uiState.isLoading) {
            documentRequest = null
            selectedNoticeId = null
        }
    }
    LaunchedEffect(selectedNotice?.id) {
        val openedNotice = selectedNotice
        if (openedNotice != null && !openedNotice.isRead) onMarkNoticeRead(openedNotice.id)
    }

    LaunchedEffect(focusNoticeId, uiState.notices) {
        if (focusNoticeId != null && uiState.notices.any { it.id == focusNoticeId }) {
            openNotice(focusNoticeId)
            onFocusConsumed()
        }
    }

    val canPost = canComposeNotice(uiState.profile.role, uiState.profile.isModeratorApproved)

    val searched = remember(uiState.notices, query, selectedCategory, pinnedOnly, officialOnly) { uiState.notices.filter { notice ->
        if ((pinnedOnly && !notice.isPinned) || (officialOnly && !notice.isOfficial)) return@filter false
        query.isBlank() ||
            notice.title.contains(query, ignoreCase = true) ||
            notice.readerBody().contains(query, ignoreCase = true) ||
            notice.authorName.contains(query, ignoreCase = true)
    }.filter { selectedCategory == null || it.category == selectedCategory } }
    val displayedNotices = remember(searched, filter, savedNoticeIds) { when (filter) {
        NoticeFilter.ALL -> searched
        NoticeFilter.UNREAD -> searched.filter { !it.isRead }
        NoticeFilter.SAVED -> searched.filter { it.id in savedNoticeIds }
    }.sortedByDescending { it.createdAtMillis } }
    val pinnedNotices = remember(displayedNotices) { displayedNotices.filter { it.isPinned } }
    val today = LocalDate.now(zone)
    val groupedNotices = remember(displayedNotices, zone, today) {
        displayedNotices
            .filterNot { it.isPinned }
            .groupBy { noticeDateGroup(it.createdAtMillis, today, zone) }
    }
    val feedContent: @Composable () -> Unit = {
        Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background) { innerPadding ->
            Column(Modifier.fillMaxSize().padding(innerPadding)) {
                FlagshipAppHeader(
                    campusName = uiState.profile.collegeName,
                    userName = uiState.profile.name,
                    avatarUrl = uiState.avatarUrl,
                    onNotifications = onOpenNotifications,
                    onProfile = onOpenProfile,
                    collapsedTitle = stringResource(R.string.river_board),
                    showSearch = false
                )
                if (posted) C1Banner(text = stringResource(R.string.river_published),
                    tone = C1Tone.SUCCESS, modifier = Modifier.padding(horizontal = pagePadding))
                PageSwitch(
                    labels = listOf(stringResource(R.string.river_inbox),
                        stringResource(R.string.notices_filter_unread) + if (uiState.unreadNoticeCount > 0)
                            " · " + uiState.unreadNoticeCount else "",
                        stringResource(R.string.notices_filter_saved)),
                    index = filters.indexOf(filter),
                    modifier = Modifier.padding(horizontal = pagePadding)
                ) {
                    listState.requestScrollToItem(0)
                    filterIndex = filters[it].ordinal
                }
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.weight(1f)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().sectionChange(filterIndex)
                            .pageSwipe(filters.indexOf(filter), filters.size) {
                                listState.requestScrollToItem(0)
                                filterIndex = filters[it].ordinal
                            },
                        contentPadding = PaddingValues(
                            start = pagePadding,
                            end = pagePadding,
                            top = C1Spacing.lg,
                            bottom = C1Spacing.xxl
                        ),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
                    ) {
                        item("tools") {
                            val colors = MaterialTheme.colorScheme
                            val filtered = selectedCategory != null || pinnedOnly || officialOnly
                            var menu by remember { mutableStateOf(false) }
                            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                    Box(Modifier.weight(1f)) {
                                        C1SearchBar(value = query, onValueChange = { query = it },
                                            hint = stringResource(R.string.river_search), onClear = { query = "" })
                                    }
                                    Box {
                                        IconButton(onClick = { menu = true },
                                            modifier = Modifier.size(48.dp).clip(C1Radius.control)
                                                .background(if (filtered) colors.primary else colors.surfaceVariant)) {
                                            Icon(Icons.Default.Tune, stringResource(R.string.river_filter),
                                                tint = if (filtered) colors.onPrimary else colors.onSurfaceVariant)
                                        }
                                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false },
                                            modifier = Modifier.c1PopupOrigin()) {
                                            DropdownMenuItem(text = { Text(stringResource(R.string.home_pinned)) },
                                                onClick = { pinnedOnly = !pinnedOnly; menu = false })
                                            DropdownMenuItem(text = { Text(stringResource(R.string.notice_official)) },
                                                onClick = { officialOnly = !officialOnly; menu = false })
                                            HorizontalDivider()
                                            DropdownMenuItem(text = { Text(stringResource(R.string.notices_filter_all)) },
                                                onClick = { selectedCategory = null; officialOnly = false; pinnedOnly = false; menu = false })
                                            noticeCategories.forEach { category ->
                                                DropdownMenuItem(text = { Text(noticeCategoryLabel(category)) },
                                                    onClick = { selectedCategory = category; menu = false })
                                            }
                                        }
                                    }
                                }
                                if (filtered) FlowRow(Modifier.fillMaxWidth()) {
                                    if (officialOnly) BoardFilter(stringResource(R.string.notice_official)) { officialOnly = false }
                                    if (pinnedOnly) BoardFilter(stringResource(R.string.home_pinned)) { pinnedOnly = false }
                                    selectedCategory?.let { category ->
                                        BoardFilter(noticeCategoryLabel(category)) { selectedCategory = null }
                                    }
                                }
                                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    if (canPost) {
                                        C1Button(
                                            text = stringResource(if (submission == NoticeSubmission.POSTING)
                                                R.string.river_sending else R.string.river_add_notice),
                                            icon = { Icon(Icons.Default.Add, null, Modifier.size(18.dp)) },
                                            onClick = { posted = false; showComposer = true },
                                            loading = submission == NoticeSubmission.POSTING
                                        )
                                    } else C1FreshnessNote(updatedAtMillis = lastSyncedAtMillis,
                                        modifier = Modifier.align(Alignment.CenterVertically))
                                    if (uiState.unreadNoticeCount > 0 && filter != NoticeFilter.SAVED) {
                                        TextButton(onClick = onMarkAllRead) {
                                            Icon(Icons.Default.DoneAll, null, Modifier.size(17.dp))
                                            Spacer(Modifier.width(C1Spacing.xs))
                                            Text(stringResource(R.string.mark_all_read))
                                        }
                                    }
                                }
                                if (canPost) C1FreshnessNote(updatedAtMillis = lastSyncedAtMillis)
                            }
                        }
                        if (uiState.isLoading && uiState.notices.isEmpty()) {
                            item { C1SkeletonRows(rows = 4) }
                        } else if (dataRefreshError && uiState.notices.isEmpty()) {
                            item {
                                C1ErrorState(
                                    title = stringResource(R.string.home_announcements_error),
                                    message = stringResource(R.string.home_announcements_error_hint),
                                    retryLabel = stringResource(R.string.home_retry),
                                    onRetry = onRetryRefresh
                                )
                            }
                        } else {
                            if (dataRefreshError) item {
                                C1Banner(
                                    text = stringResource(R.string.notices_sync_failed),
                                    tone = C1Tone.WARNING,
                                    icon = Icons.Default.Info,
                                    actionLabel = stringResource(R.string.home_retry),
                                    onAction = onRetryRefresh
                                )
                            }
                            if (displayedNotices.isEmpty()) item {
                                val filtered = uiState.notices.isNotEmpty()
                                val noMatchMessage = if (filter == NoticeFilter.SAVED && query.isBlank() && selectedCategory == null && !officialOnly && !pinnedOnly) {
                                    R.string.notices_saved_empty_hint
                                } else {
                                    R.string.notices_none_match_hint
                                }
                                C1EmptyState(
                                    icon = if (filtered) Icons.Default.Search else Icons.Default.Campaign,
                                    title = stringResource(if (filtered) R.string.notices_none_match else R.string.empty_notices),
                                    message = stringResource(if (filtered) noMatchMessage else R.string.empty_notices_hint),
                                    actionLabel = stringResource(if (filtered) R.string.notice_clear_filters else R.string.home_retry),
                                    onAction = if (filtered) { { query = ""; filterIndex = 0; selectedCategory = null; pinnedOnly = false; officialOnly = false } } else onRefresh
                                )
                            }
                            if (pinnedNotices.isNotEmpty()) {
                                item(key = "notice_group_pinned") {
                                    NoticeGroupHeader(stringResource(R.string.home_pinned))
                                }
                                items(pinnedNotices, key = { it.id }) { notice ->
                                    NoticeListCard(
                                        notice = notice,
                                        onClick = { openNotice(notice.id) },
                                        onOpenPdf = { openNotice(notice.id, openFile = true) },
                                        isSelected = notice.id == selectedNoticeId,
                                        canModerateContent = onModerateNotice != null,
                                        isSaved = notice.id in savedNoticeIds,
                                        onToggleSaved = { onToggleSavedNotice(notice.id) },
                                        onModerateContent = { action ->
                                            onModerateNotice?.invoke(notice.id, action)
                                        }
                                    )
                                }
                            }
                            NoticeDateGroup.entries.forEach { group ->
                                val entries = groupedNotices[group] ?: return@forEach
                                if (entries.isNotEmpty()) {
                                    item(key = "notice_group_${group.name}") {
                                        val label = stringResource(when (group) {
                                            NoticeDateGroup.TODAY -> R.string.notice_group_today
                                            NoticeDateGroup.THIS_WEEK -> R.string.notice_group_this_week
                                            NoticeDateGroup.EARLIER -> R.string.notice_group_earlier
                                        })
                                        NoticeGroupHeader(label)
                                    }
                                    items(entries, key = { it.id }) { notice ->
                                        NoticeListCard(
                                            notice = notice,
                                            onClick = { openNotice(notice.id) },
                                            onOpenPdf = { openNotice(notice.id, openFile = true) },
                                            isSelected = notice.id == selectedNoticeId,
                                            canModerateContent = onModerateNotice != null,
                                            isSaved = notice.id in savedNoticeIds,
                                            onToggleSaved = { onToggleSavedNotice(notice.id) },
                                            onModerateContent = { action ->
                                                onModerateNotice?.invoke(notice.id, action)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    val detail: @Composable (NoticeItem) -> Unit = { notice ->
        androidx.compose.runtime.key(notice.id) {
            Box(
                modifier = Modifier.fillMaxSize().noticeBounds(notice.id),
                contentAlignment = Alignment.TopCenter
            ) {
                NoticeDetail(
                    notice = notice,
                    onBack = { documentRequest = null; selectedNoticeId = null },
                    requestPdf = documentRequest == notice.id,
                    onPdfHandled = { if (documentRequest == notice.id) documentRequest = null },
                    onMarkUnread = onMarkNoticeUnread,
                    isSaved = notice.id in savedNoticeIds,
                    onToggleSaved = { onToggleSavedNotice(notice.id) },
                    onDownloadAttachment = onDownloadNoticeAttachment
                )
            }
        }
    }
    val currentWindow = windowSize
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = showNoticePanes(currentWindow, maxWidth.value, LocalDensity.current.fontScale)
        if (split) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(0.46f).fillMaxHeight()) { feedContent() }
                androidx.compose.material3.VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(Modifier.weight(0.54f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    if (selectedNotice != null) {
                        detail(selectedNotice)
                    } else {
                        C1EmptyState(
                            icon = Icons.Default.Campaign,
                            title = stringResource(R.string.notice_pane_select_title),
                            message = stringResource(R.string.notice_pane_select_body)
                        )
                    }
                }
            }
        } else {
            NoticeSharedHost(targetId = selectedNotice?.id) { openId ->
                val notice = openId?.let { id -> uiState.notices.firstOrNull { it.id == id } }
                if (openId == null) feedContent() else if (notice != null) detail(notice)
            }
        }
    }

    if (showComposer && canPost) {
        PostNoticeDialog(
            canChooseAudience = uiState.profile.role != UserRole.CR,
            submission = submission,
            isAdmin = uiState.profile.role == UserRole.ADMIN,
            initialAudienceTarget = AudienceTarget.initialFor(uiState.profile),
            onDismiss = { showComposer = false; onResetSubmission() },
            onUploadAttachment = onUploadNoticeAttachment,
            onSubmit = { title, body, url, type, pinned, category, priority, official, audience ->
                onPostNotice(title, body, url, type, pinned, category, priority, official, audience)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NoticeLabels(notice: NoticeItem, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        if (!notice.isRead) {
            Row(Modifier.padding(vertical = C1Spacing.xs), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                Box(Modifier.size(7.dp).background(scheme.primary, C1Radius.circle))
                Text(stringResource(R.string.notifications_unread), style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold, color = scheme.primary)
            }
        }
        Row(Modifier.padding(vertical = C1Spacing.xs), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            if (notice.isPinned) Icon(Icons.Default.PushPin, stringResource(R.string.home_pinned),
                modifier = Modifier.size(16.dp), tint = scheme.primary)
            Text(noticeCategoryLabel(notice.category), style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold, color = scheme.primary)
        }
        if (notice.priority == "HIGH" || notice.priority == "URGENT") {
            Text(noticePriorityLabel(notice.priority), Modifier.padding(vertical = C1Spacing.xs),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                color = if (notice.priority == "URGENT") scheme.error else extendedColors.warning)
        }
    }
}

@Composable
private fun BoardFilter(label: String, clear: () -> Unit) {
    TextButton(onClick = clear) {
        Text(label)
        Spacer(Modifier.width(C1Spacing.xs))
        Icon(Icons.Default.Close, stringResource(R.string.day_clear_category), Modifier.size(18.dp))
    }
}

@Composable
private fun NoticeGroupHeader(label: String) {
    Row(Modifier.fillMaxWidth().padding(top = C1Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
        Text(label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outline)
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun NoticeListCard(
    notice: NoticeItem,
    onClick: () -> Unit,
    onOpenPdf: () -> Unit,
    isSelected: Boolean = false,
    canModerateContent: Boolean = false,
    isSaved: Boolean = false,
    onToggleSaved: (() -> Unit)? = null,
    onModerateContent: ((String) -> Unit)? = null
) {
    var showContentActions by remember(notice.id) { mutableStateOf(false) }
    var confirmDelete by remember(notice.id) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val readLabel = stringResource(R.string.inbox_read)
    val saveLabel = stringResource(if (isSaved) R.string.notice_remove_saved else R.string.notice_save)
    val moderate = canModerateContent && onModerateContent != null
    val attachment = notice.attachmentUrl.orEmpty().trim().ifBlank {
        if (notice.isOfficial && notice.authorUid == "hnbgu-official-source")
            officialNoticePdfFallback(notice.body).orEmpty() else ""
    }
    val pdf = (officialPdfUrl(attachment) != null || isNoticePdf(attachment, notice.attachmentType))
    val image = notice.attachmentType == AttachmentType.IMAGE
    val interaction = if (moderate) Modifier.combinedClickable(
        onClick = onClick, onLongClick = { showContentActions = true }, role = Role.Button
    ) else Modifier.clickable(role = Role.Button, onClick = onClick)
    val lead = notice.isPinned || notice.priority == "URGENT"
    val tint = when {
        isSelected -> scheme.primaryContainer
        notice.priority == "URGENT" -> scheme.errorContainer
        lead -> scheme.surfaceVariant
        else -> Color.Transparent
    }
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val date = remember(notice.createdAtMillis) { Instant.ofEpochMilli(notice.createdAtMillis).atZone(HOME_CAMPUS_ZONE) }
    val title = MaterialTheme.typography
    val actions: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
                if (onToggleSaved != null) {
                    IconToggleButton(checked = isSaved, onCheckedChange = { onToggleSaved() }) {
                        SavedMark(isSaved, saveLabel)
                    }
                }
                if (moderate) Box {
                    IconButton(onClick = { showContentActions = true }) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.notice_actions))
                    }
                    DropdownMenu(
                        expanded = showContentActions,
                        onDismissRequest = { showContentActions = false },
                        modifier = Modifier.c1PopupOrigin()
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(if (notice.isHidden) R.string.notice_restore else R.string.notice_hold)) },
                            onClick = { showContentActions = false; onModerateContent?.invoke(if (notice.isHidden) "RESTORE" else "HIDE") }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(if (notice.isPinned) R.string.notice_unpin else R.string.notice_pin)) },
                            onClick = { showContentActions = false; onModerateContent?.invoke(if (notice.isPinned) "UNPIN" else "PIN") }
                        )
                        DropdownMenuItem(text = { Text(stringResource(R.string.notice_delete)) },
                            onClick = { showContentActions = false; confirmDelete = true })
                    }
                }
            }
    }
    Column(Modifier.fillMaxWidth().noticeBounds(notice.id)) {
        Column(Modifier.fillMaxWidth().clip(C1Radius.md).background(tint)
            .semantics {
                selected = isSelected
                if (notice.isRead) stateDescription = readLabel
            }.then(interaction)
            .padding(horizontal = if (lead || isSelected) C1Spacing.md else 0.dp, vertical = C1Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NoticeLabels(notice, Modifier.weight(1f))
                actions()
            }
            Text(notificationLine(notice.title), style = title.titleMedium,
                fontWeight = if (notice.isRead && !lead) FontWeight.Medium else FontWeight.Bold,
                color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val excerpt = remember(notice) { notificationLine(notice.readerBody()) }
            if (excerpt.isNotBlank() && excerpt != notificationLine(notice.title)) {
                Text(excerpt, style = title.bodyMedium, color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val byline = listOfNotNull(
                date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM · HH:mm", locale)),
                if (notice.isOfficial) stringResource(R.string.notice_official) else null,
                notice.authorName.takeIf { it.isNotBlank() }
            ).joinToString(" · ")
            Text(byline, style = title.bodySmall, color = scheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (attachment.isNotBlank()) {
                if (pdf) {
                    NoticePdfButton(onOpenPdf)
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = C1Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                    ) {
                        Icon(if (image) Icons.Default.Image else Icons.Default.Link,
                            null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        Text(stringResource(if (image) R.string.notice_image_description else R.string.notice_source),
                            style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                    }
                }
            }
        }
        if (!lead) HorizontalDivider(color = scheme.outlineVariant)
    }
    if (confirmDelete && onModerateContent != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.notice_delete_title)) },
            text = { Text(stringResource(R.string.notice_delete_message)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onModerateContent("DELETE") }) {
                Text(stringResource(R.string.notice_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoticeDetail(
    notice: NoticeItem,
    onBack: () -> Unit,
    requestPdf: Boolean,
    onPdfHandled: () -> Unit,
    onMarkUnread: (String) -> Unit,
    isSaved: Boolean,
    onToggleSaved: () -> Unit,
    onDownloadAttachment: suspend (String) -> Result<ByteArray>
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val unavailableMessage = stringResource(R.string.attachment_unavailable)
    val saveLabel = stringResource(if (isSaved) R.string.notice_remove_saved else R.string.notice_save)
    val shareLabel = stringResource(R.string.action_share)
    val excerpt = remember(notice) { notice.readerBody() }
    val attachment = notice.attachmentUrl.orEmpty().trim().ifBlank {
        if (notice.isOfficial && notice.authorUid == "hnbgu-official-source")
            officialNoticePdfFallback(notice.body).orEmpty() else ""
    }
    val original = remember(notice) {
        if (notice.isOfficial && notice.authorUid == "hnbgu-official-source") {
            val stored = context.getSharedPreferences("official_sources", Context.MODE_PRIVATE)
                .getString(attachment, null)
            (stored ?: notice.body.replace(Regex("""\\+n"""), "\n").substringAfterLast("\nOfficial source: ", "")).trim()
                .takeIf {
                    val uri = Uri.parse(it)
                    uri.scheme == "https" && (uri.host == "hnbgu.ac.in" || uri.host?.endsWith(".hnbgu.ac.in") == true)
                }
        } else null
    }
    val isPdf = (officialPdfUrl(attachment) != null || isNoticePdf(attachment, notice.attachmentType))
    var pdfRequested by rememberSaveable(notice.id, attachment) { mutableStateOf(false) }
    var pdfBytes by remember(notice.id, attachment) { mutableStateOf<ByteArray?>(null) }
    var pdfFailed by remember(notice.id, attachment) { mutableStateOf(false) }
    val pdfLoading = pdfRequested && pdfBytes == null
    LaunchedEffect(requestPdf, notice.id, attachment) {
        if (requestPdf) {
            if (isPdf) pdfRequested = true
            onPdfHandled()
        }
    }

    // Keep the original key for verified university downloads and private Storage fallback.
    LaunchedEffect(notice.id, attachment, pdfRequested) {
        if (!pdfRequested || !isPdf) return@LaunchedEffect
        pdfFailed = false
        try {
            pdfBytes = onDownloadAttachment(attachment).getOrThrow()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            pdfRequested = false
            pdfFailed = true
        }
    }

    BackHandler(enabled = pdfBytes == null, onBack = onBack)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = C1Spacing.lg,
                end = C1Spacing.lg,
                top = C1Spacing.sm,
                bottom = C1Spacing.xxxl
            ),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onBack) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(stringResource(R.string.action_back))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconToggleButton(checked = isSaved, onCheckedChange = { onToggleSaved() }) {
                        SavedMark(isSaved, saveLabel)
                    }
                    IconButton(onClick = { shareNotice(context, notice) }) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = shareLabel,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    Text(stringResource(R.string.notice_posted_on, formatNoticeDate(notice.createdAtMillis)),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NoticeLabels(notice)
                    val author = listOfNotNull(
                        if (notice.isOfficial) stringResource(R.string.notice_official) else null,
                        notice.authorName.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    if (author.isNotBlank()) Text(author, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(C1Spacing.sm))
                    NoticeLocalizedContent(
                        title = notice.title,
                        body = excerpt,
                        sourceExcerpt = notice.isOfficial && notice.authorUid == "hnbgu-official-source"
                    ) {
                        if (isPdf && attachment.isNotBlank()) {
                            NoticePdfAction(pdfLoading, pdfFailed, onOpen = { pdfRequested = true })
                        }
                    }
                    if (notice.isRead) {
                        TextButton(
                            onClick = {
                                onMarkUnread(notice.id)
                                onBack()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.MarkEmailUnread,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(C1Spacing.xs))
                            Text(stringResource(R.string.notice_mark_unread))
                        }
                    }
                }
            }

            if (!isPdf && attachment.isNotBlank()) {
                if (notice.attachmentType == AttachmentType.IMAGE) {
                    item {
                        NoticeImagePreview(url = attachment, onDownloadAttachment = onDownloadAttachment)
                    }
                } else item {
                    C1SurfaceCard(
                        onClick = {
                            if (!openUrl(context, attachment)) {
                                scope.launch { snackbarHostState.showSnackbar(unavailableMessage) }
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                        ) {
                            Icon(Icons.Default.Link, null, tint = MaterialTheme.colorScheme.secondary)
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.notice_source), style = MaterialTheme.typography.titleSmall)
                                Text(Uri.parse(attachment).host.orEmpty(), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                modifier = Modifier.weight(1f),
                                text = stringResource(R.string.notice_open_website),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
            val source = original ?: attachment.takeIf { isPdf && notice.isOfficial &&
                !it.contains("/storage/v1/") && Uri.parse(it).scheme == "https" }
            if (!source.isNullOrBlank() && (isPdf || attachment.isBlank() || source != attachment)) item {
                TextButton(onClick = {
                    if (!openUrl(context, source)) scope.launch { snackbarHostState.showSnackbar(unavailableMessage) }
                }) { Text(stringResource(R.string.owner_source_page)) }
            }
        }
    }

    pdfBytes?.let { bytes ->
        NoticePdfViewerDialog(
            bytes = bytes,
            title = notice.title,
            onDismiss = { pdfRequested = false; pdfBytes = null }
        )
    }
}

@Composable
private fun NoticePdfAction(loading: Boolean, failed: Boolean, onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = C1Spacing.md).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        when {
            loading -> {
                Text(stringResource(R.string.notice_loading_pdf),
                    style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            failed -> C1Banner(
                text = stringResource(R.string.notice_pdf_download_failed),
                tone = C1Tone.WARNING,
                actionLabel = stringResource(R.string.home_retry),
                onAction = onOpen
            )
            else -> NoticePdfButton(onOpen)
        }
    }
}

@Composable
private fun NoticePdfButton(onOpen: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(C1Radius.control).background(scheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 48.dp).padding(horizontal = C1Spacing.md, vertical = C1Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
    ) {
        Icon(Icons.Default.Description, null, Modifier.size(18.dp), tint = scheme.primary)
        Text(stringResource(R.string.notice_view_pdf), Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge, color = scheme.primary)
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp), tint = scheme.primary)
    }
}

@Composable
private fun NoticeImagePreview(
    url: String,
    onDownloadAttachment: suspend (String) -> Result<ByteArray>
) {
    val context = LocalContext.current
    val compact = remember(context) { DeviceBudget.from(context).compact }
    var requested by remember(url) { mutableStateOf(!compact) }
    if (!requested) {
        TextButton(onClick = { requested = true }) { Text(stringResource(R.string.river_view_image)) }
        return
    }
    var bitmap by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        val loaded = runCatching {
            val bytes = onDownloadAttachment(url).getOrThrow()
            withContext(Dispatchers.Default) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    throw IllegalStateException("The attachment is not a readable image")
                }
                var sampleSize = 1
                val limit = if (compact) 1024 else 1600
                while (bounds.outWidth / sampleSize > limit || bounds.outHeight / sampleSize > limit) {
                    sampleSize *= 2
                }
                BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sampleSize }
                ) ?: throw IllegalStateException("The image could not be decoded")
            }
        }
        bitmap = loaded.getOrNull()
        failed = bitmap == null
    }

    val localBitmap = bitmap

    when {
        localBitmap != null -> Image(
            bitmap = localBitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.notice_image_description),
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            contentScale = ContentScale.Fit
        )
        failed -> Text(
            text = stringResource(R.string.notice_image_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
        else -> Text(
            text = stringResource(R.string.notice_image_loading),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PostNoticeDialog(
    isAdmin: Boolean,
    canChooseAudience: Boolean,
    submission: NoticeSubmission,
    initialAudienceTarget: AudienceTarget,
    onDismiss: () -> Unit,
    onUploadAttachment: suspend (contentUri: String, mimeType: String) -> Result<String>,
    onSubmit: (
        title: String,
        body: String,
        attachmentUrl: String?,
        attachmentType: AttachmentType,
        isPinned: Boolean,
        category: String,
        priority: String,
        isOfficial: Boolean,
        audienceTarget: AudienceTarget
    ) -> Unit
) {
    val audienceSaver = remember {
        androidx.compose.runtime.saveable.Saver<AudienceTarget, String>(
            save = { it.toJson() }, restore = { AudienceTarget.fromJson(it) })
    }
    var audienceTarget by rememberSaveable(initialAudienceTarget, stateSaver = audienceSaver) {
        mutableStateOf(initialAudienceTarget)
    }
    val busy = submission == NoticeSubmission.POSTING
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var attachmentUrl by rememberSaveable { mutableStateOf("") }
    var isPinned by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("GENERAL") }
    var priority by rememberSaveable { mutableStateOf("NORMAL") }
    var isOfficial by rememberSaveable { mutableStateOf(false) }
    var uploadedAttachmentType by rememberSaveable { mutableStateOf(AttachmentType.NONE.name) }
    var isUploadingAttachment by remember { mutableStateOf(false) }
    var attachmentUploadError by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uploadFailedMessage = stringResource(R.string.notice_upload_failed)
    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { selectedUri ->
        if (selectedUri != null) {
            val mimeType = context.contentResolver.getType(selectedUri).orEmpty()
            scope.launch {
                isUploadingAttachment = true
                attachmentUploadError = null
                val result = onUploadAttachment(selectedUri.toString(), mimeType)
                if (result.isSuccess) {
                    attachmentUrl = result.getOrNull().orEmpty()
                    uploadedAttachmentType = if (
                        mimeType.equals("application/pdf", ignoreCase = true) ||
                        selectedUri.lastPathSegment?.endsWith(".pdf", ignoreCase = true) == true
                    ) AttachmentType.PDF.name else AttachmentType.IMAGE.name
                } else {
                    attachmentUploadError = result.exceptionOrNull()?.message
                        ?: uploadFailedMessage
                }
                isUploadingAttachment = false
            }
        }
    }

    var step by rememberSaveable { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    val previous: () -> Unit = { if (!busy) { if (step == 0) onDismiss() else step = 0 } }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = previous,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        androidx.compose.material3.Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 700.dp).fillMaxSize()) {
                    FlagshipSubHeader(title = stringResource(R.string.post_notice), onBack = previous)
                    // Keep controls in the same scroll container on a short screen or with the IME up.
                    if (busy) {
                        Column(Modifier.fillMaxWidth().padding(C1Spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                            Text(stringResource(R.string.river_sending), style = MaterialTheme.typography.titleMedium)
                            androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    } else androidx.compose.runtime.key(step) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                            Text(stringResource(R.string.onboarding_step_of, step + 1, 2),
                                style = MaterialTheme.typography.labelLarge, color = colors.primary)
                            Text(stringResource(if (step == 0) R.string.river_write else R.string.river_publish_options),
                                modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold)
                            if (step == 0) {
                                C1TextField(
                                    value = title,
                                    onValueChange = { title = it },
                                    label = stringResource(R.string.notice_composer_title)
                                )
                                C1TextField(
                                    value = body,
                                    onValueChange = { body = it },
                                    label = stringResource(R.string.notice_composer_body),
                                    singleLine = false
                                )
                                C1TextField(
                                    value = attachmentUrl,
                                    onValueChange = {
                                        attachmentUrl = it
                                        uploadedAttachmentType = AttachmentType.NONE.name
                                    },
                                    label = stringResource(R.string.notice_composer_attachment)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                                ) {
                                    C1Button(
                                        text = if (isUploadingAttachment) stringResource(R.string.notice_upload_uploading) else stringResource(R.string.notice_upload_pdf),
                                        onClick = { attachmentPicker.launch(arrayOf("application/pdf")) },
                                        modifier = Modifier.weight(1f),
                                        intent = C1ButtonIntent.OUTLINED,
                                        enabled = !isUploadingAttachment,
                                        loading = isUploadingAttachment,
                                        icon = { Icon(Icons.Default.Attachment, contentDescription = null) }
                                    )
                                    C1Button(
                                        text = stringResource(R.string.notice_upload_image),
                                        onClick = { attachmentPicker.launch(arrayOf("image/*")) },
                                        modifier = Modifier.weight(1f),
                                        intent = C1ButtonIntent.OUTLINED,
                                        enabled = !isUploadingAttachment
                                    )
                                }
                                if (attachmentUrl.isNotBlank() && uploadedAttachmentType != AttachmentType.NONE.name) {
                                    Text(
                                        text = stringResource(R.string.notice_upload_done, uploadedAttachmentType),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                if (!attachmentUploadError.isNullOrBlank()) {
                                    Text(
                                        text = attachmentUploadError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                C1Button(text = stringResource(R.string.river_check_audience), onClick = { step = 1 },
                                    enabled = title.isNotBlank() && body.isNotBlank() && !isUploadingAttachment, fullWidth = true)
                            } else {
                                Column(Modifier.fillMaxWidth().background(colors.surfaceVariant, C1Radius.md).padding(C1Spacing.lg),
                                    verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                                    Text(notificationLine(title), style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(notificationLine(body), style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (attachmentUrl.isNotBlank()) {
                                        Text(attachmentUrl, style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    TextButton(onClick = { step = 0 }) { Text(stringResource(R.string.river_edit_notice)) }
                                }
                                if (canChooseAudience) {
                                    AudienceTargetingSelector(
                                        value = audienceTarget,
                                        onValueChange = { audienceTarget = it },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Text(stringResource(R.string.notice_composer_audience_section), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    text = stringResource(R.string.notice_composer_category),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                    items(noticeCategories) { option ->
                                        FilterChip(
                                            selected = category == option,
                                            onClick = { category = option },
                                            label = { Text(noticeCategoryLabel(option)) }
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.notice_composer_priority),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                    items(noticePriorities) { option ->
                                        FilterChip(
                                            selected = priority == option,
                                            onClick = { priority = option },
                                            label = { Text(noticePriorityLabel(option)) }
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = isPinned, onCheckedChange = { isPinned = it })
                                    Spacer(modifier = Modifier.width(C1Spacing.xs))
                                    Text(stringResource(R.string.notice_composer_pin))
                                }
                                if (isAdmin) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = isOfficial, onCheckedChange = { isOfficial = it })
                                        Spacer(modifier = Modifier.width(C1Spacing.xs))
                                        Text(stringResource(R.string.notice_composer_official))
                                    }
                                }
                                AudienceReceipt(audienceTarget)
                                if (submission == NoticeSubmission.FAILED) {
                                    Text(stringResource(R.string.river_post_failed), style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error)
                                }
                                C1Button(
                                    text = stringResource(R.string.notice_publish), fullWidth = true,
                                    onClick = {
                                        val cleanAttachment = attachmentUrl.substringBefore('?').substringBefore('#')
                                        val attType = when {
                                            attachmentUrl.isBlank() -> AttachmentType.NONE
                                            uploadedAttachmentType != AttachmentType.NONE.name ->
                                                AttachmentType.valueOf(uploadedAttachmentType)
                                            cleanAttachment.endsWith(".pdf", ignoreCase = true) -> AttachmentType.PDF
                                            cleanAttachment.endsWith(".png", true) ||
                                                cleanAttachment.endsWith(".jpg", true) ||
                                                cleanAttachment.endsWith(".jpeg", true) ||
                                                cleanAttachment.endsWith(".webp", true) -> AttachmentType.IMAGE
                                            else -> AttachmentType.LINK
                                        }
                                        onSubmit(
                                            title,
                                            body,
                                            attachmentUrl.ifBlank { null },
                                            attType,
                                            isPinned,
                                            category,
                                            priority,
                                            isOfficial,
                                            audienceTarget
                                        )
                                    },
                                    enabled = title.isNotBlank() && body.isNotBlank() && !isUploadingAttachment &&
                                        audienceTarget.isValid() && !busy
                                )
                            }
                            TextButton(onClick = previous, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Text(stringResource(if (step == 0) R.string.action_cancel else R.string.action_back))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun NoticeItem.readerBody(): String {
    if (!isOfficial || authorUid != "hnbgu-official-source") return body
    return cleanOfficialNoticeBody(body)
}

private fun shareNotice(context: Context, notice: NoticeItem) {
    val text = buildString {
        append(notice.title.trim())
        append("\n\n")
        append(notice.readerBody().trim())
        notice.attachmentUrl?.takeIf { it.isNotBlank() }?.let { url ->
            append("\n\n")
            append(url)
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, notice.title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_notice)))
    }
}

private fun openUrl(context: Context, url: String): Boolean = runCatching {
    val uri = Uri.parse(url)
    require(uri.scheme == "https" && !uri.host.isNullOrBlank())
    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    true
}.getOrDefault(false)

private fun formatNoticeDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(HOME_CAMPUS_ZONE)
        .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.getDefault()))

@Composable
private fun noticeCategoryLabel(category: String): String = when (category) {
    "ACADEMIC" -> stringResource(R.string.notice_category_academic)
    "EXAM" -> stringResource(R.string.notice_category_exam)
    "EVENT" -> stringResource(R.string.notice_category_event)
    "URGENT" -> stringResource(R.string.notice_category_urgent)
    "PLACEMENT" -> stringResource(R.string.notice_category_placement)
    else -> stringResource(R.string.notice_category_general)
}

@Composable
private fun noticePriorityLabel(priority: String): String = when (priority) {
    "LOW" -> stringResource(R.string.notice_priority_low)
    "HIGH" -> stringResource(R.string.notice_priority_high)
    "URGENT" -> stringResource(R.string.notice_priority_urgent)
    else -> stringResource(R.string.notice_priority_normal)
}

internal fun canComposeNotice(role: UserRole, approved: Boolean): Boolean = when (role) {
    UserRole.ADMIN, UserRole.CR -> true
    UserRole.MODERATOR -> approved
    UserRole.STUDENT -> false
}

/** Show the actual destination alongside Publish. Never infer recipients from the role label. */
@Composable
private fun AudienceReceipt(value: AudienceTarget) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.surfaceVariant, C1Radius.md)
        .padding(C1Spacing.md), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
        Text(stringResource(R.string.river_send_to), style = MaterialTheme.typography.labelLarge,
            color = colors.primary)
        val lines = when {
            !value.isValid() -> listOf(stringResource(R.string.river_complete_scope))
            value.isEntireUniversity -> listOf(stringResource(R.string.audience_entire_university))
            else -> listOf(
                if (value.allCampuses) stringResource(R.string.audience_all_campuses) else value.campuses.joinToString(),
                if (value.allCourses) stringResource(R.string.audience_all_courses) else value.courseIds.joinToString { id ->
                    `in`.campusone.app.domain.model.HnbguAcademicCatalog.courses.firstOrNull { it.first == id }?.second ?: id
                },
                if (value.allSemesters) stringResource(R.string.audience_all_semesters)
                else stringResource(R.string.audience_semester) + " " + value.semesters.joinToString(),
                if (value.allSections) stringResource(R.string.audience_all_sections)
                else stringResource(R.string.audience_section) + " " + value.sections.joinToString()
            )
        }
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
    }
}
