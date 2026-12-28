package `in`.campusone.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.Place
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.stateDescription
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.CampusOneBrandGreen
import androidx.compose.ui.draw.clip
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
    val ink = if (next != null) Color.White else colors.onSurface
    val day = dayStripSchedule(schedule, uiState.todayClassStatuses)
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
            borderColor = if (next != null) CampusOneBrandGreen else colors.outlineVariant,
            contentPadding = PaddingValues(0.dp)
        ) {
            Column(if (reducedMotion) Modifier else Modifier.animateContentSize(tween(C1Motion.normalMillis))) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(if (next != null) CampusOneBrandGreen else colors.surface)
                        .clickable(role = Role.Button, onClickLabel = timetable, onClick = onOpenTimetable)
                        .heightIn(min = 64.dp)
                        .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(C1Spacing.md)
                ) {
                    val delayed = next?.isToday == true &&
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
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)) {
                        val label = if (next?.isOngoing == true) R.string.timetable_minutes_left else R.string.starts_in_min
                        Text(if (minutes == null) phase else "$phase · " + stringResource(label, minutes),
                            Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = ink)
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = ink, modifier = Modifier.size(20.dp))
                    }
                    AnimatedContent(
                        targetState = next, contentKey = { it?.slot?.id },
                        transitionSpec = {
                            if (reducedMotion) (EnterTransition.None togetherWith ExitTransition.None).using(null)
                            else (fadeIn(tween(C1Motion.normalMillis)) togetherWith
                                fadeOut(tween(C1Motion.fastMillis))).using(null)
                        },
                        label = "homeNextClass"
                    ) { target ->
                        if (target == null) {
                            Text(stringResource(if (uiState.allTimetableSlots.isEmpty()) R.string.day_timetable_missing
                                else R.string.no_more_classes_today),
                                style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                        } else {
                            FeaturedPeriod(target.slot, uiState.todayClassStatuses[target.slot.id]?.takeIf { target.isToday })
                        }
                    }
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
                    val angle by animateFloatAsState(
                        if (showDay) 180f else 0f,
                        animationSpec = if (reducedMotion) androidx.compose.animation.core.snap() else tween(C1Motion.normalMillis),
                        label = "scheduleDisclosure"
                    )
                    Row(
                        Modifier.fillMaxWidth().background(colors.surface)
                            .clickable(role = Role.Button, onClickLabel = toggle) { showDay = !showDay }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = C1Spacing.lg, vertical = C1Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)
                    ) {
                        if (day.isEmpty()) {
                            Text(stringResource(R.string.home_today_schedule), Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
                        } else {
                            DayStrip(day, Modifier.weight(1f), minuteOfDay, compact = true)
                        }
                        Icon(Icons.Default.ExpandMore, null, tint = colors.primary,
                            modifier = Modifier.graphicsLayer { rotationZ = angle })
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
private fun FeaturedPeriod(slot: TimetableSlot, status: ClassStatus?) {
    val start = status?.takeIf { it.kind == ClassStatusKind.DELAYED }?.newStartTime
        ?.takeIf(String::isNotBlank) ?: slot.startTime
    val end = slot.endTime.takeUnless { status?.kind == ClassStatusKind.DELAYED }
    val changedRoom = status?.kind == ClassStatusKind.ROOM_CHANGED
    val room = status?.newRoom?.takeIf { changedRoom && it.isNotBlank() } ?: slot.roomNumber
    val info: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            Text(slot.subjectName, Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
            if (room.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                Icon(Icons.Default.Place, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text(if (changedRoom) stringResource(R.string.class_status_room_changed, room) else room,
                    style = MaterialTheme.typography.bodyMedium, color = Color.White)
            }
            if (status?.pendingSync == true) Text(stringResource(R.string.class_status_pending_sync),
                style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f)
        if (available < 284.dp || start.length > 5 || (end?.length ?: 0) > 5) {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                Text(if (end == null) start else stringResource(R.string.att2_time_range, start, end),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = Color.White)
                info()
            }
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(C1Spacing.md),
                verticalAlignment = Alignment.CenterVertically) {
                PeriodTimes(start, end, Color.White, Color.White.copy(alpha = 0.86f), large = true)
                Box(Modifier.width(1.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.35f)))
                Box(Modifier.weight(1f)) { info() }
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
            val delayed = classStatus?.kind == ClassStatusKind.DELAYED
            val start = TimetableEngine.parseTimeOrNull(entry.slot.startTime)
            val end = TimetableEngine.parseTimeOrNull(entry.slot.endTime)
            val total = if (start != null && end != null)
                (end.hour * 60 + end.minute - start.hour * 60 - start.minute).coerceAtLeast(1)
            else 1
            val progress = if (cancelled || delayed) 0f else if (entry.state == SlotLiveState.ONGOING) {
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
                delayed -> MaterialTheme.colorScheme.onSurfaceVariant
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
                    if (!delayed) Text(entry.slot.endTime, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.width(28.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val track = MaterialTheme.colorScheme.outlineVariant
                    Canvas(Modifier.matchParentSize()) {
                        val x = size.width / 2f
                        if (index > 0) drawLine(track, Offset(x, 0f), Offset(x, size.height / 2f), 1.dp.toPx())
                        if (index < schedule.lastIndex) drawLine(track, Offset(x, size.height / 2f), Offset(x, size.height), 1.dp.toPx())
                        drawCircle(accent, radius = if (!cancelled && !delayed && entry.state == SlotLiveState.ONGOING) 5.dp.toPx() else 3.dp.toPx(),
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
                    if (!cancelled && !delayed && entry.state == SlotLiveState.ONGOING) {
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

@Composable
private fun dayShort(slot: TimetableSlot): String =
    DayOfWeek.of(slot.dayOfWeek.coerceIn(1, 7)).getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0])
