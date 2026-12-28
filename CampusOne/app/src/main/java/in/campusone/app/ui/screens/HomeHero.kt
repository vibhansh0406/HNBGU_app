package `in`.campusone.app.ui.screens

import `in`.campusone.app.ui.motion.ValleyMotion.beat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.domain.model.ClassStatus
import `in`.campusone.app.domain.model.ClassStatusKind
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import `in`.campusone.app.domain.usecase.NextClassResult
import `in`.campusone.app.domain.usecase.SlotLiveState
import `in`.campusone.app.domain.usecase.TimetableEngine
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Spacing
import java.time.LocalTime
import kotlinx.coroutines.delay

/** Every row represents one scheduled occurrence. Status updates apply only to today's instances. */
@Composable
internal fun DayItinerary(
    periods: List<EvaluatedSlot>,
    isToday: Boolean,
    next: NextClassResult?,
    statuses: Map<String, ClassStatus>,
    arrival: () -> Float = { 1f },
    onOpen: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val completed = if (isToday) periods.takeWhile {
        it.state == SlotLiveState.COMPLETED && statuses[it.slot.id] == null
    }.size else 0
    val canFold = completed in 1 until periods.size
    var expanded by rememberSaveable(periods.firstOrNull()?.slot?.id) { mutableStateOf(false) }
    val rows = if (canFold && !expanded) periods.drop(completed) else periods
    Column(Modifier.fillMaxWidth()) {
        if (canFold) {
            val turn = animateFloatAsState(if (expanded) 180f else 0f,
                tween(if (LocalReducedMotion.current) 0 else C1Motion.normalMillis, easing = C1Motion.standardEasing),
                label = "earlierClasses")
            androidx.compose.material3.TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(if (expanded) R.string.river_fold else R.string.river_earlier, completed))
                Icon(Icons.Default.ExpandMore, null, Modifier.graphicsLayer { rotationZ = turn.value })
            }
        }
        rows.forEachIndexed { index, evaluated ->
            val slot = evaluated.slot
            val update = if (isToday) statuses[slot.id] else null
            val cancelled = update?.kind == ClassStatusKind.CANCELLED
            val delayed = update?.kind == ClassStatusKind.DELAYED
            val roomChanged = update?.kind == ClassStatusKind.ROOM_CHANGED
            val start = update?.newStartTime?.takeIf { delayed && it.isNotBlank() } ?: slot.startTime
            val room = update?.newRoom?.takeIf { roomChanged && it.isNotBlank() } ?: slot.roomNumber
            val current = isToday && !cancelled && !delayed && evaluated.state == SlotLiveState.ONGOING
            val upcoming = isToday && !cancelled && !delayed && next?.isToday == true && next.slot.id == slot.id
            val completedRow = isToday && !delayed && evaluated.state == SlotLiveState.COMPLETED
            val highlight = current || upcoming
            val ink = when {
                cancelled -> scheme.error
                highlight || delayed -> scheme.primary
                completedRow -> scheme.onSurfaceVariant
                else -> scheme.onSurface
            }
            val label = when {
                cancelled -> stringResource(R.string.river_cancelled)
                delayed -> stringResource(R.string.class_status_delayed_option)
                current -> stringResource(R.string.ongoing_class_badge)
                upcoming -> stringResource(R.string.next_class_badge)
                else -> null
            }
            val minutes = if (current) evaluated.minutesRemaining else if (upcoming) next?.minutesUntilStart else null
            val countdown = if (minutes != null && minutes.toLong() > 0L)
                stringResource(if (current) R.string.timetable_minutes_left else R.string.starts_in_min, minutes.toInt())
                else null
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                .clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                Column(Modifier.weight(.29f).padding(vertical = C1Spacing.md)) {
                    Text(start, color = ink, style = type.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold)
                    if (!delayed) Text(slot.endTime, style = type.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant)
                }
                Canvas(Modifier.width(16.dp).fillMaxHeight()) {
                    val y = 23.dp.toPx().coerceAtMost(size.height)
                    val x = size.width / 2
                    val at = arrival()
                    val line = (beat(at, .08f, .94f) * rows.size - index).coerceIn(0f, 1f)
                    val from = if (index == 0) y else 0f
                    val to = if (index == rows.lastIndex) y else size.height
                    drawLine(scheme.outlineVariant, Offset(x, from),
                        Offset(x, from + (to - from) * line), 1.5.dp.toPx())
                    val dot = Offset(x, y)
                    drawCircle(scheme.background, 7.dp.toPx(), dot)
                    if (highlight) {
                        val settle = beat(at, .32f, .86f)
                        drawCircle(ink.copy(alpha = .16f), (4f + 4f * settle).dp.toPx(), dot)
                    }
                    drawCircle(if (highlight || cancelled || delayed) ink else scheme.outline, 4.dp.toPx(), dot)
                    if (!highlight && !cancelled && !delayed) drawCircle(scheme.background, 2.5.dp.toPx(), dot)
                }
                Column(Modifier.weight(.71f).padding(vertical = C1Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (label != null) Text(listOfNotNull(label, countdown).joinToString(" · "),
                        color = ink, style = type.labelLarge, fontWeight = FontWeight.Bold)
                    Text(slot.subjectName, color = if (completedRow || cancelled) scheme.onSurfaceVariant else scheme.onSurface,
                        style = if (highlight) type.titleLarge else type.titleMedium,
                        textDecoration = if (cancelled) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                        fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold)
                    val where = if (roomChanged) stringResource(R.string.class_status_room_changed, room) else room
                    val meta = listOf(slot.subjectCode, where).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, color = if (roomChanged) scheme.primary else scheme.onSurfaceVariant,
                        style = type.bodyMedium)
                    if (update?.pendingSync == true) Text(stringResource(R.string.class_status_pending_sync),
                        style = type.labelMedium, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Start and finish occupy a single column across the home page and the timetable. */
@Composable
internal fun PeriodTimes(start: String, end: String?, ink: Color, secondary: Color, large: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge
        Text(start, style = style.copy(fontFeatureSettings = "tnum"), color = ink, fontWeight = FontWeight.Bold)
        if (!end.isNullOrBlank()) Text(end,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = secondary)
    }
}

@Composable
internal fun DayStrip(
    schedule: List<EvaluatedSlot>,
    modifier: Modifier = Modifier,
    minuteOfDay: Float? = null,
    compact: Boolean = false
) {
    val color = if (compact) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer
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
    val first = spans.minBy { it.start }
    val last = spans.maxBy { it.end }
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
            val barH = 6.dp.toPx()
            val gap = 2.dp.toPx()
            val top = (size.height - barH) / 2f
            val radius = androidx.compose.ui.geometry.CornerRadius(barH / 2f)
            spans.forEach { s ->
                val x0 = (s.start - dayStart) / total * size.width
                val x1 = (s.end - dayStart) / total * size.width
                val w = (x1 - x0 - gap).coerceAtLeast(1f)
                drawRoundRect(color.copy(alpha = 0.18f), Offset(x0, top), Size(w, barH), radius)
                val fill = when (s.state) {
                    SlotLiveState.COMPLETED -> 1f
                    SlotLiveState.ONGOING -> ((now - s.start) / (s.end - s.start).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    else -> 0f
                }
                if (fill > 0f) drawRoundRect(color, Offset(x0, top), Size(w * fill, barH), radius)
            }
            if (now in dayStart..dayEnd) {
                val pad = minOf(5.dp.toPx(), size.width / 2f)
                val x = ((now - dayStart) / total * size.width).coerceIn(pad, size.width - pad)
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
