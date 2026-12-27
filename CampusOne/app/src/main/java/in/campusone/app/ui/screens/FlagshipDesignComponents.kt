package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.components.C1Avatar
import `in`.campusone.app.ui.components.LocalOpenCommandPalette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import `in`.campusone.app.ui.components.C1Banner
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1ErrorState
import `in`.campusone.app.ui.components.C1SkeletonRows
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.AttendanceStatus
import `in`.campusone.app.domain.model.AppNotification
import `in`.campusone.app.domain.usecase.AttendanceCalculator
import `in`.campusone.app.domain.usecase.AttendanceHealth
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.viewmodel.CoreUiState
import `in`.campusone.app.ui.theme.CampusOneBrandGreen
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.componentColors
import `in`.campusone.app.ui.theme.extendedColors
import `in`.campusone.app.ui.theme.windowSize
import `in`.campusone.app.ui.components.C1Button
import `in`.campusone.app.ui.components.C1FilterChip
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.components.rememberTitleCollapse
import `in`.campusone.app.ui.viewmodel.CommunityViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.style.TextAlign
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.pressScale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val FlagshipBrand: Color
    @Composable get() = MaterialTheme.colorScheme.primary
private val FlagshipGreen: Color
    @Composable get() = extendedColors.success
private val FlagshipGreenSoft: Color
    @Composable get() = extendedColors.successContainer
private val FlagshipMint: Color
    @Composable get() = MaterialTheme.colorScheme.secondaryContainer
private val FlagshipInfo: Color
    @Composable get() = extendedColors.infoContainer
private val FlagshipOchre: Color
    @Composable get() = extendedColors.warningContainer
private val FlagshipRed: Color
    @Composable get() = MaterialTheme.colorScheme.errorContainer
private val FlagshipInk: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface
private val FlagshipMuted: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val FlagshipCanvas: Color
    @Composable get() = Color.Transparent
private val FlagshipLine: Color
    @Composable get() = MaterialTheme.colorScheme.outlineVariant

val LocalUnreadNotificationCount = compositionLocalOf { 0 }

@Composable
fun FlagshipAppHeader(
    campusName: String,
    userName: String = "",
    avatarUrl: String? = null,
    onNotifications: () -> Unit = {},
    onProfile: () -> Unit = {},
    showActions: Boolean = true,
    showNotifications: Boolean = true,
    unreadCount: Int = LocalUnreadNotificationCount.current,
    collapsedTitle: String? = null,
    collapseProgress: () -> Float = { 0f }
) {
    val ws = windowSize
    val campusLabel = if (campusName.isBlank()) stringResource(R.string.campus_default) else campusName
    val notificationsLabel = if (unreadCount > 0) stringResource(R.string.inbox_bell_count, unreadCount)
        else stringResource(R.string.notifications_title)
    val profileLabel = stringResource(R.string.home_open_profile)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = C1Spacing.pagePadding(ws), vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(C1Radius.tile)
                .background(CampusOneBrandGreen)
                .graphicsLayer {
                    scaleX = 1f - 0.4f * collapseProgress()
                    scaleY = 1f - 0.4f * collapseProgress()
                },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.ic_campusone_c_mark),
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                colorFilter = ColorFilter.tint(Color.White)
            )
        }
        Spacer(Modifier.width(C1Spacing.sm))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer { alpha = 1f - collapseProgress() }
                ) {
                    Text(
                        "CampusOne",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = FlagshipBrand
                    )

                }
                collapsedTitle?.let { title ->
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = FlagshipBrand,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .graphicsLayer { alpha = collapseProgress() }
                    )
                }
            }
            Text(
                campusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = FlagshipMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = 1f - collapseProgress() }
            )
        }
        if (showActions) {
            LocalOpenCommandPalette.current?.let { openPalette ->
                IconButton(onClick = openPalette, modifier = Modifier.size(C1Height.touch)) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = stringResource(R.string.cmd_open),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
            if (showNotifications) {
                Box(modifier = Modifier.size(C1Height.touch)) {
                    IconButton(
                        onClick = onNotifications,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            Icons.Default.Notifications,
                            contentDescription = notificationsLabel,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    if (unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 2.dp)
                                .widthIn(min = 18.dp)
                                .heightIn(min = 18.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(1.5.dp, MaterialTheme.colorScheme.background, CircleShape)
                                .padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = onProfile,
                modifier = Modifier
                    .size(C1Height.touch)
                    .semantics { contentDescription = profileLabel }
            ) {
                C1Avatar(
                    name = userName,
                    size = 32.dp,
                    imageUrl = avatarUrl,
                    containerColor = FlagshipBrand,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    fontSize = 13
                )
            }
        }
    }
}

@Composable
fun FlagshipSubHeader(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    actions: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null
) {
    val ws = windowSize
    val backLabel = stringResource(R.string.action_back)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(start = C1Spacing.pagePadding(ws) - 8.dp, end = C1Spacing.pagePadding(ws) - 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(C1Height.touch)) {
                Icon(Icons.Default.ArrowBack, contentDescription = backLabel)
            }
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp, end = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = FlagshipInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = FlagshipMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            actions?.let { it() }
        }
        androidx.compose.material3.HorizontalDivider(color = FlagshipLine)
    }
}

@Composable
fun FlagshipPageTitle(
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null
) {
    val headingBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold, color = FlagshipInk)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = FlagshipMuted)
        }
    }
    if (trailing == null) {
        headingBlock()
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 360.dp || LocalDensity.current.fontScale > 1.15f) {
            Column(Modifier.fillMaxWidth()) {
                headingBlock()
                trailing()
            }
        } else {
            val actionWidth = maxWidth * 0.45f
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Box(Modifier.weight(1f)) { headingBlock() }
                Box(Modifier.widthIn(max = actionWidth)) { trailing() }
            }
        }
    }
}

@Composable
fun FlagshipCard(
    modifier: Modifier = Modifier,
    containerColor: Color = componentColors.cardBackground,
    contentPadding: PaddingValues = PaddingValues(C1Spacing.lg),
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) = C1SurfaceCard(
    modifier = modifier,
    onClick = onClick,
    contentPadding = contentPadding,
    containerColor = containerColor,
    content = content
)

@Composable
fun FlagshipPill(
    text: String,
    background: Color = MaterialTheme.colorScheme.primaryContainer,
    foreground: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    Surface(shape = C1Radius.pill, color = background) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = foreground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun FlagshipSectionTitle(
    title: String,
    subtitle: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = FlagshipInk, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FlagshipMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (action != null && onAction != null) TextButton(onClick = onAction, modifier = Modifier.heightIn(min = C1Height.touch)) {
            Text(action, color = FlagshipBrand, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun FlagshipPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    C1Button(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlagshipNotificationsScreen(
    viewModel: CommunityViewModel,
    onBack: () -> Unit,
    onNavigate: (targetType: String, targetId: String) -> Unit,
    onOpenProfile: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ws = windowSize
    var filter by rememberSaveable { mutableStateOf("ALL") }
    LaunchedEffect(Unit) { viewModel.refreshNotifications() }
    val visible = remember(uiState.notifications, filter) {
        uiState.notifications.filter { item ->
            val kind = (item.targetType + " " + item.type).uppercase()
            when (filter) {
                "UNREAD" -> !item.isRead
                "ACADEMIC" -> listOf("CLASS", "ACADEMIC", "ASSIGNMENT", "EXAM", "STUDY", "SYLLABUS").any { it in kind }
                "NOTICES" -> "NOTICE" in kind || "CIRCULAR" in kind || "ANNOUNCEMENT" in kind
                "DEADLINES" -> "DEADLINE" in kind || "ASSIGNMENT" in kind
                else -> true
            }
        }.sortedByDescending { it.createdAtMillis }
    }
    val unread = uiState.notifications.count { !it.isRead }
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val grouped = remember(visible, today, zone) {
        visible.groupBy { notification ->
            val date = Instant.ofEpochMilli(notification.createdAtMillis).atZone(zone).toLocalDate()
            when (ChronoUnit.DAYS.between(date, today)) {
                0L -> R.string.inbox_today
                1L -> R.string.inbox_yesterday
                in 2L..6L -> R.string.inbox_week
                else -> R.string.inbox_earlier
            }
        }
    }
    val order = listOf(R.string.inbox_today, R.string.inbox_yesterday, R.string.inbox_week, R.string.inbox_earlier)
    val filters = listOf("ALL" to R.string.inbox_all, "UNREAD" to R.string.notifications_unread,
        "ACADEMIC" to R.string.inbox_academic, "NOTICES" to R.string.nav_notices, "DEADLINES" to R.string.inbox_deadlines)
    val scroll = rememberLazyListState()
    val selectFilter: (String) -> Unit = { next ->
        if (next != filter) {
            scroll.requestScrollToItem(0)
            filter = next
        }
    }

    Column(modifier = Modifier.fillMaxSize().c1ScreenBackground()) {
        FlagshipSubHeader(
            title = stringResource(R.string.notifications_title),
            onBack = onBack
        )
        PullToRefreshBox(isRefreshing = uiState.notificationsRefreshing,
            onRefresh = viewModel::refreshNotifications, modifier = Modifier.weight(1f)) {
            androidx.compose.foundation.lazy.LazyColumn(
                state = scroll, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = C1Spacing.pagePadding(ws), vertical = C1Spacing.sm)
            ) {
                item(key = "inbox_controls") {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        if (uiState.notificationsLoaded || uiState.notifications.isNotEmpty()) {
                            Text(
                                stringResource(R.string.inbox_recent_summary, unread),
                                style = MaterialTheme.typography.bodyMedium, color = FlagshipMuted
                            )
                        }
                        if (unread > 0) TextButton(onClick = viewModel::markAllNotificationsRead) {
                            Text(stringResource(R.string.notifications_mark_all))
                        }
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                            items(filters, key = { it.first }) { (key, res) ->
                                C1FilterChip(label = stringResource(res), selected = filter == key, onClick = { selectFilter(key) })
                            }
                        }
                    }
                }
                if (uiState.notificationsError && uiState.notifications.isNotEmpty()) item {
                    C1Banner(text = stringResource(R.string.inbox_cached), tone = C1Tone.WARNING,
                        actionLabel = stringResource(R.string.home_retry), onAction = viewModel::refreshNotifications)
                }
                if (visible.isEmpty()) {
                    item {
                        when {
                            uiState.notifications.isEmpty() && !uiState.notificationsLoaded && !uiState.notificationsError -> C1SkeletonRows(rows = 4)
                            uiState.notificationsError && uiState.notifications.isEmpty() -> C1ErrorState(
                                title = stringResource(R.string.inbox_load_error),
                                message = stringResource(R.string.inbox_load_error_hint),
                                retryLabel = stringResource(R.string.home_retry), onRetry = viewModel::refreshNotifications
                            )
                            else -> C1EmptyState(
                                icon = Icons.Default.Notifications,
                                title = stringResource(if (filter == "UNREAD") R.string.notifications_empty_title else R.string.inbox_empty),
                                message = stringResource(if (filter != "ALL") R.string.inbox_filter_empty else R.string.inbox_empty_hint),
                                actionLabel = stringResource(if (filter != "ALL") R.string.inbox_all else R.string.home_retry),
                                onAction = if (filter != "ALL") { { selectFilter("ALL") } } else viewModel::refreshNotifications
                            )
                        }
                    }
                }
                order.forEach { group ->
                    val entries = grouped[group].orEmpty()
                    if (entries.isNotEmpty()) {
                        item(key = "group_$group") {
                            Text(stringResource(group), style = MaterialTheme.typography.titleSmall,
                                color = FlagshipMuted, modifier = Modifier.padding(top = C1Spacing.lg, bottom = C1Spacing.sm)
                                    .semantics { heading() })
                        }
                        items(entries.size, key = { entries[it].id }) { index ->
                            val notification = entries[index]
                            FlagshipNotificationCard(notification) {
                                viewModel.markNotificationRead(notification.id)
                                onNavigate(notification.targetType.ifBlank { notification.type }, notification.targetId)
                            }
                            if (index < entries.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagshipNotificationCard(notification: AppNotification, onClick: () -> Unit) {
    val type = notification.targetType.ifBlank { notification.type }.uppercase(Locale.ROOT)
    val (icon, labelRes) = when (type) {
        "ASSIGNMENT", "DEADLINE" -> Icons.Default.Assignment to R.string.inbox_deadlines
        "NOTICE", "ANNOUNCEMENT", "CIRCULAR" -> Icons.Default.Campaign to R.string.nav_notices
        "STUDY_MATERIAL", "STUDY_RESOURCE", "NOTES" -> Icons.Default.MenuBook to R.string.inbox_study
        "EXAM", "SYLLABUS" -> Icons.Default.School to R.string.inbox_exams
        "EVENT", "CLUB" -> Icons.Default.Schedule to R.string.inbox_events
        "CLASS", "TIMETABLE" -> Icons.Default.Schedule to R.string.nav_timetable
        else -> Icons.Default.Notifications to R.string.inbox_update
    }
    val scheme = MaterialTheme.colorScheme
    val readLabel = stringResource(if (notification.isRead) R.string.inbox_read else R.string.notifications_unread)
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(C1Radius.tile)
            .background(if (notification.isRead) scheme.surface else scheme.primaryContainer.copy(alpha = .48f))
            .semantics(mergeDescendants = true) { stateDescription = readLabel }
            .then(if (LocalReducedMotion.current) Modifier else Modifier.pressScale(interaction))
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = C1Height.touch)
            .padding(C1Spacing.md),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
    ) {
        Box(Modifier.size(40.dp).clip(C1Radius.tile).background(
            if (notification.isRead) scheme.surfaceVariant else scheme.primaryContainer),
            contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = if (notification.isRead) scheme.onSurfaceVariant else scheme.onPrimaryContainer,
                modifier = Modifier.size(21.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(stringResource(labelRes), style = MaterialTheme.typography.labelMedium,
                color = scheme.primary, fontWeight = FontWeight.SemiBold)
            Text(notification.title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface,
                fontWeight = if (notification.isRead) FontWeight.Medium else FontWeight.Bold)
            if (notification.body.isNotBlank() && notification.body.trim() != notification.title.trim())
                Text(notification.body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Text(Instant.ofEpochMilli(notification.createdAtMillis).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("dd MMM · hh:mm a", Locale.getDefault())),
                    style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                if (!notification.isRead) Text(readLabel, style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary, fontWeight = FontWeight.SemiBold)
            }
        }
        if (!notification.isRead) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(scheme.primary)
                    .align(Alignment.CenterVertically)
            )
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null,
            tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp).align(Alignment.CenterVertically))
    }
}
