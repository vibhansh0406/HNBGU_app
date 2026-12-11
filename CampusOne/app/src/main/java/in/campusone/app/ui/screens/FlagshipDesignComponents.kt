package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.theme.c1ScreenBackground
import `in`.campusone.app.ui.components.C1Avatar
import `in`.campusone.app.ui.components.LocalOpenCommandPalette
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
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

@Composable
fun FlagshipAppHeader(
    campusName: String,
    userName: String = "",
    avatarUrl: String? = null,
    onNotifications: () -> Unit = {},
    onProfile: () -> Unit = {},
    showActions: Boolean = true,
    showNotifications: Boolean = true,
    unreadCount: Int = 0,
    collapsedTitle: String? = null,
    collapseProgress: () -> Float = { 0f }
) {
    val ws = windowSize
    val campusLabel = if (campusName.isBlank()) stringResource(R.string.campus_default) else campusName
    val notificationsLabel = stringResource(R.string.notifications_title)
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
                .size(36.dp)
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
                modifier = Modifier.size(23.dp),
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
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = FlagshipBrand
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = C1Radius.pill) {
                        Text(
                            "HNBGU",
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                collapsedTitle?.let { title ->
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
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
                AnimatedVisibility(
                    visible = unreadCount > 0,
                    enter = scaleIn(spring(dampingRatio = 0.45f)) + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .widthIn(min = 16.dp).heightIn(min = 16.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onError,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                IconButton(onClick = onNotifications, modifier = Modifier.size(C1Height.touch)) {
                    Icon(
                        Icons.Default.Notifications,
                        contentDescription = notificationsLabel,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(23.dp)
                    )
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
                    fontWeight = FontWeight.Bold,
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = FlagshipInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FlagshipMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing?.let { Box(modifier = Modifier.padding(start = 8.dp), contentAlignment = Alignment.CenterEnd) { it() } }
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
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = FlagshipInk, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
    val visible = uiState.notifications.filter { item ->
        when (filter) {
            "ACADEMIC" -> item.type.contains("class", true) || item.type.contains("academic", true) || item.type.contains("assignment", true) || item.type.contains("exam", true)
            "NOTICES" -> item.type.contains("notice", true) || item.type.contains("circular", true)
            "DEADLINES" -> item.type.contains("deadline", true) || item.type.contains("assignment", true)
            else -> true
        }
    }.sortedByDescending { it.createdAtMillis }
    val unread = uiState.notifications.count { !it.isRead }
    val grouped = visible.groupBy { notification ->
        val date = Instant.ofEpochMilli(notification.createdAtMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        when (ChronoUnit.DAYS.between(date, LocalDate.now())) {
            0L -> "Today"
            1L -> "Yesterday"
            in 2L..6L -> "Earlier this week"
            else -> "Earlier"
        }
    }
    val order = listOf("Today", "Yesterday", "Earlier this week", "Earlier")

    Column(modifier = Modifier.fillMaxSize().background(FlagshipCanvas)) {
        FlagshipSubHeader(
            title = "Notifications",
            onBack = onBack,
            subtitle = unread.toString() + " unread · " + uiState.notifications.size + " total",
            actions = {
                if (unread > 0) {
                    TextButton(
                        onClick = viewModel::markAllNotificationsRead,
                        modifier = Modifier.heightIn(min = C1Height.touch)
                    ) {
                        Text("Mark all read", style = MaterialTheme.typography.labelLarge, color = FlagshipBrand, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }
        )
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = C1Spacing.pagePadding(ws), vertical = C1Spacing.md), verticalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                items(listOf("ALL", "ACADEMIC", "NOTICES", "DEADLINES").size) { idx ->
                    val key = listOf("ALL", "ACADEMIC", "NOTICES", "DEADLINES")[idx]
                    val label = listOf("All (" + uiState.notifications.size + ")", "Academic & Classes", "Notices & Circulars", "Deadlines")[idx]
                    C1FilterChip(label = label, selected = filter == key, onClick = { filter = key })
                }
            }
        }
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = C1Spacing.pagePadding(ws), vertical = C1Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)
        ) {
            if (visible.isEmpty()) {
                item {
                    FlagshipCard {
                        Text("You're all caught up", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = FlagshipInk)
                        Spacer(Modifier.height(2.dp))
                        Text("New academic updates, notices and deadlines will appear here.", style = MaterialTheme.typography.bodySmall, color = FlagshipMuted)
                    }
                }
            }
            order.forEach { group ->
                val entries = grouped[group].orEmpty()
                if (entries.isNotEmpty()) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth().padding(top = C1Spacing.xs), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(group, style = MaterialTheme.typography.labelSmall, color = FlagshipMuted, fontWeight = FontWeight.Bold)
                            Text(pluralStringResource(R.plurals.notifications_count, entries.size, entries.size), style = MaterialTheme.typography.labelSmall, color = FlagshipMuted)
                        }
                    }
                    items(entries.size, key = { entries[it].id }) { index ->
                        val notification = entries[index]
                        FlagshipNotificationCard(notification) {
                            viewModel.markNotificationRead(notification.id)
                            onNavigate(notification.targetType, notification.targetId)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlagshipNotificationCard(notification: AppNotification, onClick: () -> Unit) {
    val type = notification.type.lowercase()
    val iconBg = when {
        type.contains("assignment") || type.contains("deadline") -> FlagshipOchre
        type.contains("notice") || type.contains("exam") -> FlagshipInfo
        type.contains("attendance") -> FlagshipGreenSoft
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    FlagshipCard(
        modifier = Modifier.clickable(onClick = onClick),
        contentPadding = PaddingValues(C1Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
            Box(Modifier.size(C1Height.touch).clip(C1Radius.tile).background(iconBg), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(notification.type.replace('_', ' ').ifBlank { "Campus update" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(
                        Instant.ofEpochMilli(notification.createdAtMillis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("hh:mm a", Locale.getDefault())),
                        style = MaterialTheme.typography.labelSmall, color = FlagshipMuted
                    )
                }
                Text(notification.title, style = MaterialTheme.typography.titleSmall, color = FlagshipInk, fontWeight = FontWeight.SemiBold)
                if (notification.body.isNotBlank()) Text(notification.body, style = MaterialTheme.typography.bodySmall, color = FlagshipMuted, lineHeight = 18.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (notification.isRead) "Read" else "New · Tap to open", style = MaterialTheme.typography.labelSmall, color = if (notification.isRead) FlagshipMuted else MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.ArrowForward, contentDescription = "Open notification", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
