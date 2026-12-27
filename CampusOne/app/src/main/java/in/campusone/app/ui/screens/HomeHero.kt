package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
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
import `in`.campusone.app.ui.components.C1EmptyState
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.ClassStatusChips
import `in`.campusone.app.ui.motion.C1SkeletonHandoff
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Border
import `in`.campusone.app.ui.theme.C1Depth
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.extendedColors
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

    C1SkeletonHandoff(
        loading = loading,
        modifier = modifier,
        skeleton = {
            C1SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                C1SkeletonRows(rows = 4)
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
                        .clickable(role = Role.Button, onClick = onOpenTimetable)
                        .heightIn(min = 64.dp)
                        .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        val phase = when {
                            next == null -> timetable
                            next.isOngoing -> stringResource(R.string.ongoing_class_badge)
                            next.isToday -> stringResource(R.string.next_class_badge)
                            else -> stringResource(R.string.day_upcoming, dayShort(next.slot))
                        }
                        Text(
                            phase,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        AnimatedContent(
                            targetState = next,
                            transitionSpec = {
                                if (reducedMotion) fadeIn(tween(100)) togetherWith fadeOut(tween(100))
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
                                    color = MaterialTheme.colorScheme.onSurface,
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
                                        color = MaterialTheme.colorScheme.onSurface,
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
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (room.isNotBlank()) Text(room, style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        contentDescription = timetable,
                        tint = MaterialTheme.colorScheme.primary,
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
                            start = C1Spacing.lg, end = C1Spacing.lg, bottom = C1Spacing.sm
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                if (schedule.isEmpty()) {
                    C1EmptyState(
                        icon = Icons.Default.Schedule,
                        title = stringResource(
                            if (uiState.allTimetableSlots.isEmpty()) R.string.day_timetable_missing
                            else R.string.no_more_classes_today
                        ),
                        message = stringResource(R.string.home_view_timetable_hint),
                        actionLabel = timetable,
                        onAction = onOpenTimetable
                    )
                } else {
                    AcademicDayRail(schedule, uiState.todayClassStatuses, minuteOfDay, reducedMotion)
                }
            }
        }
    }
}

@Composable
private fun AcademicDayRail(
    schedule: List<EvaluatedSlot>,
    statuses: Map<String, ClassStatus>,
    minuteOfDay: Float?,
    reducedMotion: Boolean
) {
    val done = schedule.count { it.state == SlotLiveState.COMPLETED }
    val count = stringResource(R.string.day_classes_progress, done, schedule.size)
    Column(Modifier.fillMaxWidth().padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm)) {
        Text(count, style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(C1Spacing.xs))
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
                modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp)
                    .padding(vertical = C1Spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.width(50.dp),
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Text(
                            entry.slot.subjectName,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (entry.state == SlotLiveState.ONGOING || entry.state == SlotLiveState.UP_NEXT)
                                FontWeight.SemiBold else FontWeight.Medium,
                            color = if (cancelled) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        when {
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
                    if (entry.state == SlotLiveState.ONGOING) {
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
                modifier = Modifier.padding(start = 78.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
        }
        if (minuteOfDay != null && schedule.none { it.state == SlotLiveState.ONGOING }) {
            val latest = schedule.lastOrNull { slot ->
                val end = TimetableEngine.parseTimeOrNull(slot.slot.endTime) ?: return@lastOrNull false
                minuteOfDay >= end.hour * 60f + end.minute
            }
            if (latest != null && latest == schedule.last()) {
                Text(
                    stringResource(R.string.no_more_classes_today),
                    modifier = Modifier.padding(start = 78.dp, top = C1Spacing.xs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// The compact strip remains available to the timetable screen; Home uses the richer
// record-by-record rail above so the live marker stays attached to real class details.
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
        targetValue = nowTarget, animationSpec = tween(900, easing = FastOutSlowInEasing), label = "dayStripNow"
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
        delay(15_000)
        value = nowMinutes()
    }
}

private fun nowMinutes(): Float {
    val t = LocalTime.now()
    return t.hour * 60f + t.minute + t.second / 60f
}

private fun dayShort(slot: TimetableSlot): String =
    DayOfWeek.of(slot.dayOfWeek.coerceIn(1, 7)).getDisplayName(TextStyle.SHORT, Locale.getDefault())
