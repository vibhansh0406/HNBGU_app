package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Place
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import `in`.campusone.app.ui.theme.C1Depth
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.components.C1SkeletonRows
import `in`.campusone.app.ui.motion.C1SkeletonHandoff
import `in`.campusone.app.ui.motion.c1Tilt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import `in`.campusone.app.domain.usecase.NextClassResult
import `in`.campusone.app.domain.usecase.SlotLiveState
import `in`.campusone.app.domain.usecase.TimetableEngine
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.ClassStatusChips
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NextClassHero(
    uiState: CoreUiState,
    onOpenTimetable: () -> Unit,
    modifier: Modifier = Modifier,
    minuteOfDay: Float? = null,
    cancelledNext: NextClassResult? = null
) {
    val next = uiState.nextClass
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val timetable = stringResource(R.string.timetable_title)
    val schedule = uiState.todaySchedule
    val loading = uiState.isLoading && next == null && uiState.allTimetableSlots.isEmpty()
    val ink = if (next == null) scheme.onSurface else scheme.onPrimary
    val background = if (next == null) scheme.surface else scheme.primary
    C1SkeletonHandoff(
        loading = loading,
        modifier = modifier.c1Tilt(),
        skeleton = {
            C1SurfaceCard(modifier = Modifier.fillMaxWidth()) { C1SkeletonRows(rows = 2) }
        }
    ) {
        C1SurfaceCard(
            onClick = onOpenTimetable,
            modifier = Modifier.semantics { onClick(label = timetable, action = null) },
            depth = if (next == null) C1Depth.Raised else C1Depth.Floating,
            containerColor = background,
            borderColor = if (next == null) scheme.outlineVariant else background,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(Modifier.padding(C1Spacing.lg), verticalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                    if (next == null) {
                        Icon(Icons.Default.Schedule, null, tint = scheme.primary)
                        Text(timetable, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = ink)
                    } else {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)
                        ) {
                            val status = when {
                                next.isOngoing -> stringResource(R.string.ongoing_class_badge)
                                next.isToday -> stringResource(R.string.next_class_badge)
                                else -> stringResource(R.string.day_upcoming, dayShort(next.slot))
                            }
                            Text(
                                status,
                                Modifier.clip(C1Radius.pill).background(scheme.primaryContainer)
                                    .padding(horizontal = C1Spacing.md, vertical = C1Spacing.xs),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold, color = scheme.onPrimaryContainer
                            )
                            if (next.isToday) {
                                val minutes = if (next.isOngoing) {
                                    schedule.firstOrNull { it.slot.id == next.slot.id }?.minutesRemaining
                                } else next.minutesUntilStart
                                val format = if (next.isOngoing) R.string.timetable_minutes_left else R.string.starts_in_min
                                if (minutes != null) {
                                    if (reduced) CountdownText(format, minutes, ink)
                                    else AnimatedContent(
                                        targetState = minutes,
                                        transitionSpec = {
                                            (slideInVertically(tween(C1Motion.normalMillis)) { it } + fadeIn()) togetherWith
                                                (slideOutVertically(tween(C1Motion.normalMillis)) { -it } + fadeOut())
                                        },
                                        label = "classMinutes"
                                    ) { value -> CountdownText(format, value, ink) }
                                }
                            }
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = ink, modifier = Modifier.size(20.dp))
                }
                if (next != null) {
                    Text(next.slot.subjectName, style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, color = ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val nextStatus = uiState.todayClassStatuses[next.slot.id]
                        ?.takeIf { it.kind != ClassStatusKind.CANCELLED }
                    val delayedTime = nextStatus?.takeIf { it.kind == ClassStatusKind.DELAYED }
                        ?.newStartTime?.takeIf { it.isNotBlank() }
                    val effectiveRoom = if (nextStatus?.kind == ClassStatusKind.ROOM_CHANGED) {
                        nextStatus.newRoom?.takeIf { it.isNotBlank() } ?: next.slot.roomNumber
                    } else {
                        next.slot.roomNumber
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(C1Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                            Icon(Icons.Default.Schedule, null, tint = ink, modifier = Modifier.size(18.dp))
                            Text(
                                delayedTime
                                    ?: stringResource(R.string.att2_time_range, next.slot.startTime, next.slot.endTime),
                                style = MaterialTheme.typography.titleMedium, color = ink
                            )
                        }
                        if (effectiveRoom.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                                Icon(Icons.Default.Place, null, tint = ink, modifier = Modifier.size(18.dp))
                                Text(effectiveRoom, style = MaterialTheme.typography.titleMedium, color = ink)
                            }
                        }
                    }
                    if (nextStatus != null) {
                        ClassStatusChips(
                            status = nextStatus,
                            fallbackRoom = next.slot.roomNumber,
                            fallbackTime = next.slot.startTime
                        )
                    }
                } else {
                    Text(stringResource(if (uiState.allTimetableSlots.isEmpty()) R.string.day_timetable_missing
                        else R.string.no_more_classes_today), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = ink)
                    Text(stringResource(R.string.home_view_timetable_hint), color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium)
                }
                if (cancelledNext != null) {
                    Text(
                        text = stringResource(
                            R.string.class_status_next_cancelled,
                            cancelledNext.slot.subjectName,
                            cancelledNext.slot.startTime
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (schedule.isNotEmpty()) {
                DayStrip(schedule, Modifier.fillMaxWidth().background(scheme.primaryContainer)
                    .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm), minuteOfDay = minuteOfDay, compact = true)
            }
        }
    }
}

@Composable
private fun CountdownText(format: Int, minutes: Long, ink: Color) {
    Text(stringResource(format, minutes), Modifier.padding(vertical = C1Spacing.xs),
        style = MaterialTheme.typography.labelLarge, color = ink)
}

private data class Span(
    val start: Float,
    val end: Float,
    val state: SlotLiveState,
    val startLabel: String,
    val endLabel: String
)

/**
 * Today as one line: each class is a segment sized by its duration, finished ones filled,
 * the running one filling live, plus a marker for "now". The count is also available as text.
 */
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
            if (s == null || e == null || e <= s) null else Span(
                start = s.hour * 60f + s.minute,
                end = e.hour * 60f + e.minute,
                state = ev.state,
                startLabel = ev.slot.startTime,
                endLabel = ev.slot.endTime
            )
        }
    }
    if (spans.isEmpty()) return

    val first = spans.minByOrNull { it.start }!!
    val last = spans.maxByOrNull { it.end }!!
    val dayStart = first.start
    val dayEnd = last.end
    val total = (dayEnd - dayStart).coerceAtLeast(1f)

    val nowTarget = minuteOfDay ?: rememberNowMinutes().value
    val now = if (reduced) nowTarget else animateFloatAsState(
        targetValue = nowTarget,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "dayStripNow"
    ).value

    Column(modifier = modifier) {
        Text(
            stringResource(R.string.day_classes_progress,
                schedule.count { it.state == SlotLiveState.COMPLETED }, schedule.size),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = color
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .clearAndSetSemantics { }
        ) {
            val barH = 8.dp.toPx()
            val top = (size.height - barH) / 2f
            val gap = 3.dp.toPx()
            val radius = CornerRadius(barH / 2f)
            val track = color.copy(alpha = 0.20f)

            spans.forEach { s ->
                val x0 = (s.start - dayStart) / total * size.width + gap / 2f
                val x1 = (s.end - dayStart) / total * size.width - gap / 2f
                val segW = (x1 - x0).coerceAtLeast(2f)
                drawRoundRect(track, Offset(x0, top), Size(segW, barH), radius)

                val fill = when (s.state) {
                    SlotLiveState.COMPLETED -> 1f
                    SlotLiveState.ONGOING ->
                        ((now - s.start) / (s.end - s.start).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (fill > 0f) {
                    drawRoundRect(
                        color = color.copy(alpha = if (s.state == SlotLiveState.COMPLETED) 0.55f else 0.95f),
                        topLeft = Offset(x0, top),
                        size = Size(segW * fill, barH),
                        cornerRadius = radius
                    )
                }
            }

            if (now in dayStart..dayEnd) {
                val cx = (now - dayStart) / total * size.width
                val cy = size.height / 2f
                drawCircle(color.copy(alpha = 0.22f), radius = 9.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color, radius = 4.5.dp.toPx(), center = Offset(cx, cy))
            }
        }
        if (!compact) Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(first.startLabel, style = MaterialTheme.typography.labelMedium, color = color)
            Text(last.endLabel, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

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
