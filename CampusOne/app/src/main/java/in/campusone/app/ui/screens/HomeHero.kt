package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import `in`.campusone.app.domain.usecase.NextClassResult
import `in`.campusone.app.domain.usecase.SlotLiveState
import `in`.campusone.app.domain.usecase.TimetableEngine
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.ClassStatusChips
import `in`.campusone.app.ui.motion.C1SkeletonHandoff
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Depth
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun NextClassHero(
    uiState: CoreUiState,
    onOpenTimetable: () -> Unit,
    modifier: Modifier = Modifier,
    minuteOfDay: Float? = null,
    cancelledNext: NextClassResult? = null
) {
    val next = uiState.nextClass
    val schedule = uiState.todaySchedule
    val loading = uiState.isLoading && next == null && uiState.allTimetableSlots.isEmpty()
    val reducedMotion = LocalReducedMotion.current
    val timetable = stringResource(R.string.timetable_title)
    val colors = MaterialTheme.colorScheme
    val ink = if (next != null) colors.onPrimary else colors.onSurface
    var showDay by rememberSaveable(uiState.profile.uid, uiState.profile.sectionKey) { mutableStateOf(false) }

    C1SkeletonHandoff(
        loading = loading,
        modifier = modifier,
        skeleton = {
            C1SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                C1SkeletonRows(rows = 2)
            }
        }
    ) {
        C1SurfaceCard(
            modifier = Modifier.fillMaxWidth(),
            depth = C1Depth.Raised,
            borderColor = MaterialTheme.colorScheme.outlineVariant,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(if (next != null) colors.primary else colors.surface)
                        .clickable(role = Role.Button, onClickLabel = timetable, onClick = onOpenTimetable)
                        .heightIn(min = 64.dp)
                        .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        val delayed = next != null && next.isToday &&
                            uiState.todayClassStatuses[next.slot.id]?.kind == ClassStatusKind.DELAYED
                        val phase = when {
                            next == null -> timetable
                            !next.isToday -> stringResource(R.string.day_upcoming, dayShort(next.slot))
                            delayed -> stringResource(R.string.class_status_delayed_option)
                            next.isOngoing -> stringResource(R.string.ongoing_class_badge)
                            else -> stringResource(R.string.next_class_badge)
                        }
                        val minutes = when {
                            next == null || !next.isToday || delayed -> null
                            next.isOngoing -> schedule.firstOrNull { it.slot.id == next.slot.id }?.minutesRemaining
                            else -> next.minutesUntilStart
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                            Text(phase, style = MaterialTheme.typography.labelLarge, color = ink)
                            if (minutes != null) {
                                val label = if (next?.isOngoing == true) R.string.timetable_minutes_left else R.string.starts_in_min
                                Text(stringResource(label, minutes), style = MaterialTheme.typography.labelLarge, color = ink)
                            }
                        }
                        AnimatedContent(
                            targetState = next,
                            contentKey = { it?.slot?.id },
                            transitionSpec = {
                                if (reducedMotion) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                                else fadeIn(tween(C1Motion.normalMillis)) togetherWith
                                    fadeOut(tween(C1Motion.fastMillis))
                            },
                            label = "homeNextClass"
                        ) { target ->
                            if (target == null) {
                                Text(
                                    stringResource(
                                        if (uiState.allTimetableSlots.isEmpty()) R.string.day_timetable_missing
                                        else R.string.no_more_classes_today
                                    ),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        target.slot.subjectName,
                                        modifier = Modifier.semantics { heading() },
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val status = uiState.todayClassStatuses[target.slot.id]
                                        ?.takeIf { target.isToday }
                                        ?.takeIf { it.kind != ClassStatusKind.CANCELLED }
                                    val time = status?.takeIf { it.kind == ClassStatusKind.DELAYED }
                                        ?.newStartTime?.takeIf(String::isNotBlank)
                                        ?: stringResource(
                                            R.string.att2_time_range,
                                            target.slot.startTime,
                                            target.slot.endTime
                                        )
                                    val room = if (status?.kind == ClassStatusKind.ROOM_CHANGED) {
                                        status.newRoom?.takeIf(String::isNotBlank) ?: target.slot.roomNumber
                                    } else target.slot.roomNumber
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
                                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                                    ) {
                                        Text(time, style = MaterialTheme.typography.bodyMedium,
                                            color = ink)
                                        if (room.isNotBlank()) Text(room, style = MaterialTheme.typography.bodyMedium,
                                            color = ink,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (status != null) ClassStatusChips(
                                        status = status,
                                        fallbackRoom = target.slot.roomNumber,
                                        fallbackTime = target.slot.startTime
                                    )
                                }
                            }
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (cancelledNext != null) {
                    Text(
                        stringResource(
                            R.string.class_status_next_cancelled,
                            cancelledNext.slot.subjectName,
                            cancelledNext.slot.startTime
                        ),
                        modifier = Modifier.fillMaxWidth().padding(
                            horizontal = C1Spacing.lg, vertical = C1Spacing.sm
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (schedule.isNotEmpty()) {
                    val toggle = if (showDay) stringResource(R.string.home_agenda_less)
                        else stringResource(R.string.home_agenda_all, schedule.size)
                    Row(
                        Modifier.fillMaxWidth().background(colors.primaryContainer)
                            .clickable(role = Role.Button, onClickLabel = toggle) { showDay = !showDay }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                    ) {
                        DayStrip(schedule, Modifier.weight(1f), minuteOfDay, compact = true)
                        Icon(
                            if (showDay) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer
                        )
                    }
                    if (showDay) AcademicDayRail(schedule, uiState.todayClassStatuses, reducedMotion)
                } else if (next == null) {
                    Text(
                        stringResource(R.string.home_view_timetable_hint),
                        Modifier.padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AcademicDayRail(
    schedule: List<EvaluatedSlot>,
    statuses: Map<String, ClassStatus>,
    reducedMotion: Boolean
) {
    val timeWidth = 52.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(Modifier.fillMaxWidth().padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm)) {
        schedule.forEachIndexed { index, entry ->
            val classStatus = statuses[entry.slot.id]
            val cancelled = classStatus?.kind == ClassStatusKind.CANCELLED
            val start = TimetableEngine.parseTimeOrNull(entry.slot.startTime)
            val end = TimetableEngine.parseTimeOrNull(entry.slot.endTime)
            val total = if (start != null && end != null)
                (end.hour * 60 + end.minute - start.hour * 60 - start.minute).coerceAtLeast(1)
            else 1
            val progress = if (cancelled) 0f else if (entry.state == SlotLiveState.ONGOING) {
                (1f - (entry.minutesRemaining ?: total.toLong()).toFloat() / total).coerceIn(0f, 1f)
            } else if (entry.state == SlotLiveState.COMPLETED) 1f else 0f
            val animatedProgress by animateFloatAsState(
                targetValue = progress,
                animationSpec = if (reducedMotion) androidx.compose.animation.core.snap()
                    else tween(C1Motion.normalMillis, easing = FastOutSlowInEasing),
                label = "daybookProgress"
            )
            val accent = when {
                cancelled -> MaterialTheme.colorScheme.error
                entry.state == SlotLiveState.ONGOING || entry.state == SlotLiveState.UP_NEXT ->
                    MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).height(IntrinsicSize.Min)
                    .padding(vertical = C1Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.width(timeWidth),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        classStatus?.takeIf { it.kind == ClassStatusKind.DELAYED }
                            ?.newStartTime?.takeIf(String::isNotBlank) ?: entry.slot.startTime,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Text(entry.slot.endTime, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val track = MaterialTheme.colorScheme.outlineVariant
                    Canvas(Modifier.matchParentSize()) {
                        val x = size.width / 2f
                        if (index > 0) drawLine(track, Offset(x, 0f), Offset(x, size.height / 2f), 1.dp.toPx())
                        if (index < schedule.lastIndex) drawLine(track, Offset(x, size.height / 2f), Offset(x, size.height), 1.dp.toPx())
                        drawCircle(accent, radius = if (entry.state == SlotLiveState.ONGOING) 5.dp.toPx() else 3.dp.toPx(),
                            center = Offset(x, size.height / 2f))
                    }
                }
                Column(
                    Modifier.weight(1f).padding(vertical = C1Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Text(
                            entry.slot.subjectName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (entry.state == SlotLiveState.ONGOING || entry.state == SlotLiveState.UP_NEXT)
                                FontWeight.SemiBold else FontWeight.Medium,
                            color = if (cancelled) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        when {
                            classStatus?.kind == ClassStatusKind.DELAYED -> Text(
                                stringResource(R.string.class_status_delayed_option),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            cancelled -> Text(stringResource(R.string.class_status_cancelled),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            entry.state == SlotLiveState.ONGOING -> Text(
                                stringResource(R.string.ongoing_class_badge),
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            entry.state == SlotLiveState.UP_NEXT -> Text(
                                stringResource(R.string.next_class_badge),
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    val room = if (classStatus?.kind == ClassStatusKind.ROOM_CHANGED) {
                        classStatus.newRoom?.takeIf(String::isNotBlank) ?: entry.slot.roomNumber
                    } else entry.slot.roomNumber
                    if (room.isNotBlank()) {
                        Text(room, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!cancelled && classStatus?.kind != ClassStatusKind.DELAYED && entry.state == SlotLiveState.ONGOING) {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = accent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
            if (index < schedule.lastIndex) HorizontalDivider(
                modifier = Modifier.padding(start = timeWidth + 28.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
internal fun DayStrip(
    schedule: List<EvaluatedSlot>,
    modifier: Modifier = Modifier,
    minuteOfDay: Float? = null,
    compact: Boolean = false
) {
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    val reduced = LocalReducedMotion.current
    val spans = remember(schedule) {
        schedule.mapNotNull { ev ->
            val s = TimetableEngine.parseTimeOrNull(ev.slot.startTime)
            val e = TimetableEngine.parseTimeOrNull(ev.slot.endTime)
            if (s == null || e == null || e <= s) null else DaySpan(
                s.hour * 60f + s.minute, e.hour * 60f + e.minute, ev.state,
                ev.slot.startTime, ev.slot.endTime
            )
        }
    }
    if (spans.isEmpty()) return
    val first = spans.first()
    val last = spans.last()
    val dayStart = first.start
    val dayEnd = last.end
    val total = (dayEnd - dayStart).coerceAtLeast(1f)
    val nowTarget = minuteOfDay ?: rememberNowMinutes().value
    val now = if (reduced) nowTarget else animateFloatAsState(
        targetValue = nowTarget, animationSpec = tween(C1Motion.normalMillis, easing = FastOutSlowInEasing), label = "dayStripNow"
    ).value
    Column(modifier = modifier) {
        Text(
            stringResource(R.string.day_classes_progress, schedule.count { it.state == SlotLiveState.COMPLETED }, schedule.size),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = color
        )
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val barH = 8.dp.toPx()
            val top = (size.height - barH) / 2f
            val radius = androidx.compose.ui.geometry.CornerRadius(barH / 2f)
            spans.forEach { s ->
                val x0 = (s.start - dayStart) / total * size.width
                val x1 = (s.end - dayStart) / total * size.width
                val w = (x1 - x0).coerceAtLeast(2f)
                drawRoundRect(color.copy(alpha = 0.18f), Offset(x0, top), Size(w, barH), radius)
                val fill = when (s.state) {
                    SlotLiveState.COMPLETED -> 1f
                    SlotLiveState.ONGOING -> ((now - s.start) / (s.end - s.start).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (fill > 0f) drawRoundRect(color, Offset(x0, top), Size(w * fill, barH), radius)
            }
            if (now in dayStart..dayEnd) {
                val x = (now - dayStart) / total * size.width
                drawCircle(color.copy(alpha = 0.24f), 8.dp.toPx(), Offset(x, size.height / 2f))
                drawCircle(color, 4.dp.toPx(), Offset(x, size.height / 2f))
            }
        }
        if (!compact) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(first.startLabel, style = MaterialTheme.typography.labelMedium, color = color)
            Text(last.endLabel, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

private data class DaySpan(
    val start: Float, val end: Float, val state: SlotLiveState, val startLabel: String, val endLabel: String
)

@Composable
private fun rememberNowMinutes(): State<Float> = produceState(initialValue = nowMinutes()) {
    while (true) {
        delay(60_000L - System.currentTimeMillis() % 60_000L)
        value = nowMinutes()
    }
}

private fun nowMinutes(): Float {
    val t = LocalTime.now(HOME_CAMPUS_ZONE)
    return t.hour * 60f + t.minute
}

private fun dayShort(slot: TimetableSlot): String =
    DayOfWeek.of(slot.dayOfWeek.coerceIn(1, 7)).getDisplayName(TextStyle.SHORT, Locale.getDefault())
