package `in`.campusone.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.AppNotification
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1ContentState
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1FilterChip
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1StateHost
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.viewmodel.CommunityViewModel
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private enum class NotificationFilter(val labelRes: Int) {
    ALL(R.string.notifications_filter_all),
    UNREAD(R.string.notifications_unread),
    ACADEMIC(R.string.notifications_filter_academic),
    NOTICES(R.string.notifications_filter_notices),
    DEADLINES(R.string.notifications_filter_deadlines);

    fun matches(item: AppNotification): Boolean = when (this) {
        ALL -> true
        UNREAD -> !item.isRead
        ACADEMIC -> item.targetType.uppercase() in setOf("CLASS", "TIMETABLE", "ASSIGNMENT", "EXAM", "RESOURCE", "STUDY_MATERIAL") || item.type.contains("class", true) || item.type.contains("academic", true) ||
            item.type.contains("assignment", true) || item.type.contains("exam", true)
        NOTICES -> item.targetType.equals("NOTICE", true) || item.type.contains("notice", true) || item.type.contains("circular", true)
        DEADLINES -> item.targetType.equals("ASSIGNMENT", true) || item.type.contains("deadline", true) || item.type.contains("assignment", true)
    }
}

private enum class NotificationGroup(val labelRes: Int) {
    TODAY(R.string.notifications_group_today),
    YESTERDAY(R.string.notifications_group_yesterday),
    THIS_WEEK(R.string.notifications_group_week),
    EARLIER(R.string.notifications_group_earlier)
}

private fun notificationGroup(item: AppNotification, today: LocalDate): NotificationGroup {
    val date = Instant.ofEpochMilli(item.createdAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    return when (ChronoUnit.DAYS.between(date, today)) {
        0L -> NotificationGroup.TODAY
        1L -> NotificationGroup.YESTERDAY
        in 2L..6L -> NotificationGroup.THIS_WEEK
        else -> NotificationGroup.EARLIER
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    viewModel: CommunityViewModel,
    onBack: () -> Unit,
    onNavigate: (targetType: String, targetId: String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ws = windowSize
    val snackbarHostState = remember { SnackbarHostState() }
    var filter by rememberSaveable { mutableStateOf(NotificationFilter.ALL) }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(Unit) { viewModel.refreshNotifications() }

    val notifications = uiState.notifications
    val unread = remember(notifications) { notifications.count { !it.isRead } }
    val visible = remember(notifications, filter) {
        notifications.filter { filter.matches(it) }.sortedByDescending { it.createdAtMillis }
    }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            val current = LocalDate.now()
            if (current != today) today = current
        }
    }
    val grouped = remember(visible, today) { visible.groupBy { notificationGroup(it, today) } }
    val contentState = when {
        uiState.inboxRefreshing && notifications.isEmpty() -> C1ContentState.Loading
        uiState.inboxError && notifications.isEmpty() -> C1ContentState.Error
        notifications.isEmpty() -> C1ContentState.Empty
        else -> C1ContentState.Content
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = C1Spacing.pagePadding(ws), vertical = C1Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
            ) {
                C1IconButton(onClick = onBack, contentDescription = stringResource(R.string.action_back)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.notifications_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (notifications.isEmpty()) {
                            stringResource(R.string.notifications_subtitle)
                        } else {
                            stringResource(R.string.notifications_summary, unread, notifications.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                C1IconButton(
                    onClick = viewModel::markAllNotificationsRead,
                    enabled = unread > 0,
                    contentDescription = stringResource(R.string.notifications_mark_all)
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null)
                }
            }
            if (notifications.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = C1Spacing.pagePadding(ws)),
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                ) {
                    items(NotificationFilter.entries, key = { it.name }) { entry ->
                        val label = when (entry) {
                            NotificationFilter.ALL -> stringResource(entry.labelRes) + " (" + notifications.size + ")"
                            NotificationFilter.UNREAD -> stringResource(entry.labelRes) + " (" + unread + ")"
                            else -> stringResource(entry.labelRes)
                        }
                        C1FilterChip(
                            label = label,
                            selected = filter == entry,
                            onClick = { filter = entry }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(C1Spacing.md))
            }
            C1StateHost(
                state = contentState,
                modifier = Modifier.weight(1f),
                loading = {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = C1Spacing.pagePadding(ws), vertical = C1Spacing.md)
                    ) {
                        C1SkeletonRows(rows = 6)
                    }
                },
                error = {
                    C1ErrorState(
                        title = stringResource(R.string.inbox_refresh_error),
                        message = stringResource(R.string.campus_refresh_error_hint),
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        retryLabel = stringResource(R.string.action_retry),
                        onRetry = viewModel::refreshNotifications
                    )
                },
                empty = {
                    C1EmptyState(
                        icon = Icons.Default.Notifications,
                        title = stringResource(R.string.notifications_empty_title),
                        message = stringResource(R.string.notifications_empty_message),
                        actionLabel = stringResource(R.string.action_refresh),
                        onAction = viewModel::refreshNotifications,
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = C1Spacing.pagePadding(ws))
                    )
                }
            ) {
                PullToRefreshBox(
                    isRefreshing = uiState.inboxRefreshing,
                    onRefresh = viewModel::refreshNotifications,
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = C1Spacing.pagePadding(ws),
                            end = C1Spacing.pagePadding(ws),
                            bottom = C1Spacing.xxxl
                        ),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                    ) {
                        if (uiState.inboxError) {
                            item(key = "inbox_sync") {
                                C1Banner(
                                    text = stringResource(R.string.inbox_refresh_error),
                                    tone = C1Tone.WARNING,
                                    actionLabel = stringResource(R.string.action_retry),
                                    onAction = viewModel::refreshNotifications
                                )
                            }
                        }
                        if (visible.isEmpty()) {
                            item(key = "filter_empty") {
                                Text(
                                    text = stringResource(R.string.notifications_filter_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = C1Spacing.lg)
                                )
                            }
                        } else {
                            NotificationGroup.entries.forEach { group ->
                                val entries = grouped[group].orEmpty()
                                if (entries.isNotEmpty()) {
                                    item(key = "group_" + group.name) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = C1Spacing.sm),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(group.labelRes),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = pluralStringResource(
                                                    R.plurals.notifications_count,
                                                    entries.size,
                                                    entries.size
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    items(entries, key = { it.id }, contentType = { "notification" }) { notification ->
                                        NotificationRow(
                                            notification = notification,
                                            today = today,
                                            onClick = {
                                                viewModel.markNotificationRead(notification.id)
                                                onNavigate(notification.targetType, notification.targetId)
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
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(C1Spacing.lg)
        )
    }
}

@Composable
private fun NotificationRow(notification: AppNotification, today: LocalDate, onClick: () -> Unit) {
    val extended = extendedColors
    val target = notification.targetType.trim().uppercase(Locale.ROOT)
    val (categoryIcon, categoryLabel) = when (target) {
        "NOTICE" -> Icons.Default.Campaign to R.string.nav_notices
        "ASSIGNMENT" -> Icons.Default.Assignment to R.string.assignments_title
        "CLASS", "TIMETABLE" -> Icons.Default.Schedule to R.string.nav_timetable
        "EXAM" -> Icons.Default.EventNote to R.string.cmd_exams
        "EVENT", "CLUB" -> Icons.Default.Event to R.string.events_clubs
        "RESOURCE", "STUDY_MATERIAL" -> Icons.Default.Description to R.string.notes_pyq
        else -> Icons.Default.Notifications to R.string.notifications_default_type
    }
    val iconBg = when (target) {
        "ASSIGNMENT", "EXAM" -> extended.warningContainer
        "NOTICE" -> extended.infoContainer
        "CLASS", "TIMETABLE" -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val timeLabel = remember(notification.createdAtMillis, today) {
        val dateTime = Instant.ofEpochMilli(notification.createdAtMillis).atZone(ZoneId.systemDefault())
        val pattern = if (dateTime.toLocalDate() >= today.minusDays(1)) "hh:mm a" else "d MMM · hh:mm a"
        dateTime.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
    }
    C1SurfaceCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (notification.isRead) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        }
    ) {
        Row(
            modifier = Modifier.padding(C1Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(C1Height.touch)
                    .clip(C1Radius.tile)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(C1Spacing.xl)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(categoryLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = notification.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                if (notification.body.isNotBlank()) {
                    Text(
                        text = notification.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!notification.attachmentUrl.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Attachment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(C1Spacing.lg)
                        )
                        Text(
                            text = notification.attachmentType ?: stringResource(R.string.notifications_default_type),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                ) {
                    Text(
                        text = stringResource(
                            if (notification.isRead) R.string.notifications_read else R.string.notifications_new_open
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (notification.isRead) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(C1Spacing.xl)
                    )
                }
            }
        }
    }
}
