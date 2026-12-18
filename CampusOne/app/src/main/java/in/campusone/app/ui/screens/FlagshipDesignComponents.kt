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
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.spring
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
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
import `in`.campusone.app.ui.components.C1ButtonIntent
import `in`.campusone.app.ui.components.C1ContentState
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1StateHost
import kotlinx.coroutines.delay
import `in`.campusone.app.ui.components.C1IconButton
import `in`.campusone.app.ui.components.C1FilterChip
import `in`.campusone.app.ui.components.C1StatusChip
import `in`.campusone.app.ui.components.C1Tone
import `in`.campusone.app.ui.viewmodel.CommunityViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.style.TextAlign
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.components.rememberTitleCollapse
import java.time.LocalDate
import java.time.ZoneId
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

/** One global notification destination, regardless of the screen the bell is on. */
internal val LocalOpenInbox = compositionLocalOf<(() -> Unit)?> { null }
internal val LocalOpenProfile = compositionLocalOf<(() -> Unit)?> { null }

@Composable
fun FlagshipAppHeader(
    campusName: String,
    userName: String = "",
    avatarUrl: String? = null,
    onNotifications: () -> Unit = {},
    onProfile: () -> Unit = {},
    showActions: Boolean = true,
    showNotifications: Boolean = true,
    unreadCount: Int = LocalInboxCount.current,
    collapsedTitle: String? = null,
    collapseProgress: () -> Float = { 0f }
) {
    val ws = windowSize
    val openInbox = LocalOpenInbox.current ?: onNotifications
    val openProfile = LocalOpenProfile.current ?: onProfile
    val reduced = LocalReducedMotion.current
    val collapse: () -> Float = if (reduced || collapsedTitle == null) ({ 0f }) else collapseProgress
    val campusLabel = if (campusName.isBlank()) stringResource(R.string.campus_default) else campusName
    val notificationsLabel = if (unreadCount > 0) stringResource(R.string.header_unread, unreadCount)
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
                .size(36.dp)
                .clip(C1Radius.tile)
                .background(CampusOneBrandGreen)
                .graphicsLayer {
                    scaleX = 1f - 0.4f * collapse()
                    scaleY = 1f - 0.4f * collapse()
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
                    modifier = Modifier.graphicsLayer { alpha = 1f - collapse() }
                ) {
                    Text(
                        stringResource(R.string.app_name),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = FlagshipBrand
                    )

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
                            .graphicsLayer { alpha = collapse() }
                    )
                }
            }
            Text(
                campusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = FlagshipMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = 1f - collapse() }
            )
        }
        if (showActions) {
            LocalOpenCommandPalette.current?.let { openPalette ->
                C1IconButton(onClick = openPalette, contentDescription = stringResource(R.string.cmd_open), modifier = Modifier.size(C1Height.touch)) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
            if (showNotifications) {
                C1IconButton(onClick = openInbox, contentDescription = notificationsLabel) {
                    BadgedBox(
                        badge = {
                            if (unreadCount > 0) {
                                Badge {
                                    Text(
                                        text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clearAndSetSemantics { }
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
            C1IconButton(
                onClick = openProfile,
                contentDescription = profileLabel,
                modifier = Modifier
                    .size(C1Height.touch)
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
            C1IconButton(onClick = onBack, contentDescription = backLabel, modifier = Modifier.size(C1Height.touch)) {
                Icon(Icons.Default.ArrowBack, contentDescription = null)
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
        if (action != null && onAction != null) C1Button(
            text = action,
            onClick = onAction,
            intent = C1ButtonIntent.PRIMARY,
            modifier = Modifier.heightIn(min = C1Height.touch)
        )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlagshipAttendanceScreen(
    uiState: CoreUiState,
    onMarkAttendance: (subjectId: String, status: AttendanceStatus) -> Unit,
    onTargetPctChange: (Int) -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenProfile: () -> Unit = {}
) {
    val haptics = rememberC1Haptics()
    var futureMissed by rememberSaveable { mutableIntStateOf(1) }
    var futureAttended by rememberSaveable { mutableIntStateOf(0) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            val current = LocalDate.now()
            if (current != today) today = current
        }
    }
    val insight = uiState.overallInsight
    val target = uiState.profile.targetAttendancePct
    val projection = remember(insight, futureMissed, futureAttended, target) {
        AttendanceCalculator.calculate(
            attended = insight.attended + futureAttended,
            totalConducted = insight.totalConducted + futureMissed + futureAttended,
            cancelled = insight.cancelled,
            targetPercentage = target
        )
    }
    val names = remember(uiState.subjectInsights) {
        uiState.subjectInsights.associate { it.summary.subjectId to it.summary.subjectName }
    }
    val last28 = remember(uiState.recentAttendanceLogs, today) {
        (27 downTo 0).map { today.minusDays(it.toLong()) }
    }
    val grouped = remember(uiState.recentAttendanceLogs) {
        uiState.recentAttendanceLogs.groupBy { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }
    }
    val listState = rememberLazyListState()
    val collapseProgress = rememberTitleCollapse(listState)

    Column(modifier = Modifier.fillMaxSize().background(FlagshipCanvas)) {
        FlagshipAppHeader(
            campusName = uiState.profile.collegeName,
            userName = uiState.profile.name,
            avatarUrl = uiState.avatarUrl,
            onNotifications = onOpenNotifications,
            onProfile = onOpenProfile,
            collapsedTitle = stringResource(R.string.attendance_page_title),
            collapseProgress = collapseProgress
        )
        val ws = windowSize
        val contentState = when {
            uiState.isLoading -> C1ContentState.Loading
            uiState.subjectInsights.isEmpty() -> C1ContentState.Empty
            else -> C1ContentState.Content
        }
        C1StateHost(
            state = contentState,
            modifier = Modifier.weight(1f),
            loading = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .c1ScreenBackground()
                        .padding(horizontal = C1Spacing.pagePadding(ws), vertical = C1Spacing.lg)
                ) {
                    C1SkeletonRows(rows = 5)
                }
            },
            empty = {
                C1EmptyState(
                    icon = Icons.Default.CheckCircle,
                    title = stringResource(R.string.attendance_empty_title),
                    message = stringResource(R.string.attendance_empty_message),
                    modifier = Modifier.padding(horizontal = C1Spacing.pagePadding(ws))
                )
            }
        ) {
        androidx.compose.foundation.lazy.LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().c1ScreenBackground(),
            contentPadding = PaddingValues(
                start = C1Spacing.pagePadding(ws),
                end = C1Spacing.pagePadding(ws),
                top = C1Spacing.lg,
                bottom = C1Spacing.xxxl
            ),
            verticalArrangement = Arrangement.spacedBy(C1Spacing.lg)
        ) {
            item {
                FlagshipPageTitle(
                    stringResource(R.string.attendance_page_title),
                    stringResource(
                        R.string.attendance_page_subtitle,
                        uiState.profile.courseName.ifBlank { stringResource(R.string.attendance_default_program) },
                        uiState.profile.semester
                    )
                )
            }
            item {
                val statusTone = when {
                    insight.classesCanMissSafely > 0 -> C1Tone.SUCCESS
                    insight.classesMustAttendToRecover > 0 -> C1Tone.WARNING
                    else -> C1Tone.NEUTRAL
                }
                val statusLabel = when {
                    insight.classesCanMissSafely > 0 -> stringResource(R.string.attendance_safe_zone)
                    insight.classesMustAttendToRecover > 0 -> stringResource(R.string.attendance_recovery_needed)
                    else -> stringResource(R.string.attendance_tracking)
                }
                FlagshipCard(contentPadding = PaddingValues(C1Spacing.lg)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                            ) {
                                Text(
                                    stringResource(R.string.attendance_overall_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FlagshipInk
                                )
                                C1StatusChip(text = statusLabel, tone = statusTone)
                            }
                            Text(
                                String.format(Locale.getDefault(), "%.1f%%", insight.currentPercentage),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = FlagshipInk
                            )
                            Text(
                                stringResource(R.string.attendance_classes_attended, insight.attended, insight.totalConducted),
                                style = MaterialTheme.typography.bodySmall,
                                color = FlagshipMuted
                            )
                            Text(
                                stringResource(R.string.attendance_required, target),
                                style = MaterialTheme.typography.labelSmall,
                                color = FlagshipMuted
                            )
                        }
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
                            CircularProgressIndicator(
                                progress = { (insight.currentPercentage / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxSize(),
                                strokeWidth = 8.dp,
                                color = FlagshipBrand,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Text(
                                if (insight.totalConducted > 0) insight.currentPercentage.toInt().toString() else "—",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FlagshipInk
                            )
                        }
                    }
                    androidx.compose.material3.HorizontalDivider(
                        modifier = Modifier.padding(vertical = C1Spacing.md),
                        color = FlagshipLine
                    )
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        Icon(
                            if (insight.classesCanMissSafely > 0) Icons.Default.CheckCircle else Icons.Default.Info,
                            contentDescription = null,
                            tint = if (insight.classesCanMissSafely > 0) FlagshipGreen else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (insight.classesCanMissSafely > 0) "You can miss " + insight.classesCanMissSafely + " classes" else if (insight.classesMustAttendToRecover > 0) "Attendance recovery required" else "Attendance position is being calculated",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FlagshipInk
                            )
                            Text(
                                if (insight.classesCanMissSafely > 0) "Your attendance is above the " + target + "% requirement."
                                else if (insight.classesMustAttendToRecover > 0) "Attend " + insight.classesMustAttendToRecover + " consecutive classes to recover to the target."
                                else "Attendance appears here as classes are recorded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FlagshipMuted
                            )
                        }
                    }
                    Spacer(Modifier.height(C1Spacing.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Target attendance",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FlagshipInk
                        )
                        Text(
                            target.toString() + "%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = FlagshipBrand
                        )
                    }
                    androidx.compose.material3.Slider(
                        value = target.toFloat(),
                        onValueChange = { onTargetPctChange(it.toInt()) },
                        valueRange = 60f..90f,
                        steps = 5,
                        modifier = Modifier.heightIn(min = C1Height.touch)
                    )
                }
            }
            item {
                FlagshipCard {
                    Text(stringResource(R.string.attendance_simulator_title), style = MaterialTheme.typography.titleMedium, color = FlagshipInk, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.attendance_simulator_subtitle), style = MaterialTheme.typography.bodySmall, color = FlagshipMuted)
                    Spacer(Modifier.height(C1Spacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                        ProjectionStepper(stringResource(R.string.attendance_projection_missed), futureMissed, { futureMissed = (futureMissed - 1).coerceAtLeast(0) }, { futureMissed = (futureMissed + 1).coerceAtMost(30) }, Modifier.weight(1f))
                        ProjectionStepper(stringResource(R.string.attendance_projection_attended), futureAttended, { futureAttended = (futureAttended - 1).coerceAtLeast(0) }, { futureAttended = (futureAttended + 1).coerceAtMost(30) }, Modifier.weight(1f))
                    }
                    androidx.compose.material3.HorizontalDivider(
                        modifier = Modifier.padding(vertical = C1Spacing.md),
                        color = FlagshipLine
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.attendance_projected_standing), style = MaterialTheme.typography.labelMedium, color = FlagshipMuted)
                            Text(
                                if (projection.totalConducted == 0) stringResource(R.string.attendance_no_classes) else stringResource(
                                    R.string.attendance_attended_summary,
                                    projection.attended,
                                    projection.totalConducted
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = FlagshipInk
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                String.format(Locale.getDefault(), "%.1f%%", projection.currentPercentage),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (projection.currentPercentage >= target) FlagshipGreen else extendedColors.warning
                            )
                            Text(
                                stringResource(
                                    if (projection.currentPercentage >= target) R.string.attendance_above_target else R.string.attendance_below_target,
                                    target
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = FlagshipMuted
                            )
                        }
                    }
                }
            }
            item {
                FlagshipCard {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.attendance_rhythm_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FlagshipInk)
                        Text(stringResource(R.string.attendance_rhythm_subtitle), style = MaterialTheme.typography.bodySmall, color = FlagshipMuted)
                    }
                    Spacer(Modifier.height(C1Spacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..7).forEach { dayNum ->
                            Text(
                                java.time.DayOfWeek.of(dayNum).getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = FlagshipMuted)
                        }
                    }
                    last28.chunked(7).forEach { week ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            week.forEach { date ->
                                val entries = grouped[date].orEmpty()
                                val dayBackground = when {
                                    entries.isEmpty() || entries.all { it.status == AttendanceStatus.CANCELLED } -> MaterialTheme.colorScheme.surfaceVariant
                                    entries.any { it.status == AttendanceStatus.ABSENT } -> extendedColors.warningContainer
                                    else -> extendedColors.successContainer
                                }
                                val dayForeground = when {
                                    entries.isEmpty() || entries.all { it.status == AttendanceStatus.CANCELLED } -> MaterialTheme.colorScheme.onSurfaceVariant
                                    entries.any { it.status == AttendanceStatus.ABSENT } -> extendedColors.onWarningContainer
                                    else -> extendedColors.onSuccessContainer
                                }
                                Box(
                                    modifier = Modifier.weight(1f).height(36.dp).clip(C1Radius.tile).background(dayBackground),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (entries.isEmpty()) "" else date.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = dayForeground)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Spacer(Modifier.height(C1Spacing.sm))
                    Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                        RhythmLegend(stringResource(R.string.attendance_present), extendedColors.success)
                        RhythmLegend(stringResource(R.string.attendance_absent), extendedColors.warning)
                        RhythmLegend(stringResource(R.string.attendance_no_record), MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
            item {
                FlagshipSectionTitle(
                    stringResource(R.string.attendance_subjects_title),
                    stringResource(
                        R.string.attendance_page_subtitle,
                        uiState.profile.courseName.ifBlank { stringResource(R.string.attendance_default_program) },
                        uiState.profile.semester
                    )
                )
            }
            items(
                uiState.subjectInsights,
                key = { it.summary.subjectId },
                contentType = { "subject" }
            ) { subject ->
                    val summary = subject.summary
                    val percent = subject.insight.currentPercentage
                    val healthy = subject.insight.health == AttendanceHealth.SAFE || subject.insight.health == AttendanceHealth.ON_EDGE
                    FlagshipCard(contentPadding = PaddingValues(C1Spacing.md)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(summary.subjectCode, style = MaterialTheme.typography.labelSmall, color = FlagshipBrand, fontWeight = FontWeight.SemiBold)
                                Text(summary.subjectName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = FlagshipInk)
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    String.format(Locale.getDefault(), "%.0f%%", percent),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (healthy) FlagshipBrand else extendedColors.warning
                                )
                                Text(
                                    stringResource(
                                        R.string.attendance_of_classes,
                                        summary.attendedCount,
                                        summary.totalClasses
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FlagshipMuted
                                )
                            }
                        }
                        Spacer(Modifier.height(C1Spacing.sm))
                        LinearProgressIndicator(
                            progress = { (percent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                            color = if (healthy) FlagshipBrand else extendedColors.warning,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(Modifier.height(C1Spacing.sm))
                        Text(
                            when {
                                subject.insight.classesCanMissSafely > 0 -> stringResource(R.string.attendance_can_miss, subject.insight.classesCanMissSafely)
                                subject.insight.classesMustAttendToRecover > 0 -> stringResource(R.string.attendance_must_attend, subject.insight.classesMustAttendToRecover)
                                else -> stringResource(R.string.attendance_on_target)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (healthy) FlagshipGreen else extendedColors.warning,
                            fontWeight = FontWeight.Medium
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                            C1Button(
                                text = stringResource(R.string.attendance_present),
                                onClick = { haptics.confirm(); onMarkAttendance(summary.subjectId, AttendanceStatus.PRESENT) },
                                intent = C1ButtonIntent.PRIMARY,
                                modifier = Modifier.heightIn(min = C1Height.touch)
                            )
                            C1Button(
                                text = stringResource(R.string.attendance_absent),
                                onClick = { haptics.confirm(); onMarkAttendance(summary.subjectId, AttendanceStatus.ABSENT) },
                                intent = C1ButtonIntent.GHOST,
                                modifier = Modifier.heightIn(min = C1Height.touch)
                            )
                            C1Button(
                                text = stringResource(R.string.attendance_cancelled),
                                onClick = { onMarkAttendance(summary.subjectId, AttendanceStatus.CANCELLED) },
                                intent = C1ButtonIntent.GHOST,
                                modifier = Modifier.heightIn(min = C1Height.touch)
                            )
                        }
                    }
                }
            item {
                FlagshipCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.attendance_history), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FlagshipInk)
                        C1Button(
                            text = stringResource(if (showHistory) R.string.attendance_hide else R.string.attendance_view_all),
                            onClick = { showHistory = !showHistory },
                            intent = C1ButtonIntent.GHOST,
                            modifier = Modifier.heightIn(min = C1Height.touch)
                        )
                    }
                    if (showHistory) {
                        val logs = uiState.recentAttendanceLogs.take(20)
                        if (logs.isEmpty()) {
                            Text(stringResource(R.string.attendance_no_activity), style = MaterialTheme.typography.bodySmall, color = FlagshipMuted)
                        }
                        logs.forEachIndexed { index, log ->
                            if (index > 0) {
                                androidx.compose.material3.HorizontalDivider(color = FlagshipLine)
                            }
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = C1Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(names[log.subjectId] ?: log.subjectId, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = FlagshipInk, maxLines = 1)
                                    Text(log.dateIso, style = MaterialTheme.typography.labelSmall, color = FlagshipMuted)
                                }
                                C1StatusChip(
                                    text = when (log.status) {
                                        AttendanceStatus.PRESENT -> stringResource(R.string.attendance_present)
                                        AttendanceStatus.ABSENT -> stringResource(R.string.attendance_absent)
                                        AttendanceStatus.CANCELLED -> stringResource(R.string.attendance_cancelled)
                                    },
                                    tone = when (log.status) {
                                        AttendanceStatus.PRESENT -> C1Tone.SUCCESS
                                        AttendanceStatus.ABSENT -> C1Tone.WARNING
                                        AttendanceStatus.CANCELLED -> C1Tone.NEUTRAL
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

@Composable
private fun ProjectionStepper(label: String, value: Int, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberC1Haptics()
    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainer, C1Radius.control).padding(C1Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = FlagshipMuted, minLines = 2, maxLines = 2, textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically) {
            C1IconButton(
                onClick = { haptics.tick(); onMinus() },
                contentDescription = stringResource(R.string.attendance_decrease, label),
                modifier = Modifier.size(C1Height.touch).background(MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Icon(Icons.Default.Remove, contentDescription = null, tint = FlagshipBrand, modifier = Modifier.size(18.dp))
            }
            Text(value.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = FlagshipInk, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            C1IconButton(
                onClick = { haptics.tick(); onPlus() },
                contentDescription = stringResource(R.string.attendance_increase, label),
                modifier = Modifier.size(C1Height.touch).background(MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = FlagshipBrand, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun RhythmLegend(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = FlagshipMuted)
    }
}

