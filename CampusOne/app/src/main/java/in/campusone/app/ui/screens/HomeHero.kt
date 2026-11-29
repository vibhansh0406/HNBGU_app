package `in`.campusone.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import `in`.campusone.app.domain.usecase.EvaluatedSlot
import `in`.campusone.app.domain.usecase.SlotLiveState
import `in`.campusone.app.domain.usecase.TimetableEngine
import `in`.campusone.app.domain.model.TimetableSlot
import `in`.campusone.app.ui.components.C1SurfaceCard
import `in`.campusone.app.ui.components.ridgeBackdrop
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.viewmodel.CoreUiState
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Home hero, replacing the private NextClassCard in HomeScreen.kt.
 *
 * What changed and why:
 *  - The "Later today" list is gone from the hero: TodaySchedulePreview right below it
 *    already shows the same classes. The hero now answers one question: what is happening now?
 *  - A day strip shows today's classes as segments with a live "now" marker, so the day's
 *    shape is readable at a glance.
 *  - Ongoing class gets a pulsing live dot; the countdown rolls when the minute changes.
 *  - Ridge backdrop gives the card the app's identity instead of a flat tinted rectangle.
 */
@Composable
fun NextClassHero(
    uiState: CoreUiState,
    onOpenTimetable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val next = uiState.nextClass
    val onColor = MaterialTheme.colorScheme.onPrimaryContainer

    C1SurfaceCard(
        onClick = onOpenTimetable,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentPadding = PaddingValues(0.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .ridgeBackdrop(color = onColor.copy(alpha = 0.10f))
            )
            Column(
                modifier = Modifier
                    .padding(C1Spacing.xxl)
                    .animateContentSize(
                        animationSpec = tween(C1Motion.normalMillis, easing = C1Motion.emphasizedEasing)
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(C1Spacing.sm)
                    ) {
                        if (next?.isOngoing == true) {
                            LiveDot(color = onColor)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = onColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = stringResource(
                                if (next?.isOngoing == true) R.string.ongoing_class_badge
                                else R.string.next_class_badge
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = onColor
                        )
                    }
                    when {
                        next == null -> Unit
                        !next.isToday -> Text(
                            text = "${dayShort(next.slot)} ${next.slot.startTime}",
                            style = MaterialTheme.typography.labelLarge,
                            color = onColor
                        )
                        next.isOngoing -> Text(
                            text = stringResource(R.string.now_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = onColor
                        )
                        else -> AnimatedContent(
                            targetState = next.minutesUntilStart,
                            transitionSpec = {
                                val counting = targetState < initialState
                                (slideInVertically(tween(220)) { if (counting) it else -it } +
                                    fadeIn(tween(220))) togetherWith
                                    (slideOutVertically(tween(220)) { if (counting) -it else it } +
                                        fadeOut(tween(120))) using SizeTransform(clip = true)
                            },
                            label = "heroCountdown"
                        ) { minutes ->
                            Text(
                                text = stringResource(R.string.starts_in_min, minutes),
                                style = MaterialTheme.typography.labelLarge,
                                color = onColor
                            )
                        }
                    }
                }

                Spacer(Modifier.height(C1Spacing.md))
                if (next != null) {
                    Text(
                        text = next.slot.subjectName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = onColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(C1Spacing.xs))
                    Text(
                        text = "${next.slot.startTime} – ${next.slot.endTime} • ${next.slot.roomNumber}",
                        style = MaterialTheme.typography.titleSmall,
                        color = onColor.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = stringResource(R.string.no_more_classes_today),
                        style = MaterialTheme.typography.titleMedium,
                        color = onColor
                    )
                    Spacer(Modifier.height(C1Spacing.xs))
                    Text(
                        text = stringResource(R.string.home_view_timetable_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = onColor.copy(alpha = 0.8f)
                    )
                }

                if (uiState.todaySchedule.isNotEmpty()) {
                    Spacer(Modifier.height(C1Spacing.xl))
                    DayStrip(schedule = uiState.todaySchedule, color = onColor)
                }
            }
        }
    }
}

/** Pulsing dot for "happening now". The only idle loop on Home, and it means something. */
@Composable
private fun LiveDot(color: Color) {
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "liveDot")
    val ring by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "liveRing"
    )
    Canvas(modifier = Modifier.size(18.dp)) {
        val core = 4.dp.toPx()
        if (!reduced) {
            drawCircle(
                color = color.copy(alpha = 0.35f * (1f - ring)),
                radius = core + ring * 7.dp.toPx(),
                center = center
            )
        }
        drawCircle(color = color, radius = core, center = center)
    }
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
 * the running one filling live, plus a marker for "now". Decorative for TalkBack, because
 * the schedule list below carries the same information in text.
 */
@Composable
private fun DayStrip(
    schedule: List<EvaluatedSlot>,
    color: Color,
    modifier: Modifier = Modifier
) {
    val spans = remember(schedule) {
        schedule.mapNotNull { ev ->
            runCatching {
                val s = TimetableEngine.parseTime(ev.slot.startTime)
                val e = TimetableEngine.parseTime(ev.slot.endTime)
                Span(
                    start = s.hour * 60f + s.minute,
                    end = e.hour * 60f + e.minute,
                    state = ev.state,
                    startLabel = ev.slot.startTime,
                    endLabel = ev.slot.endTime
                )
            }.getOrNull()
        }
    }
    if (spans.isEmpty()) return

    val first = spans.minByOrNull { it.start }!!
    val last = spans.maxByOrNull { it.end }!!
    val dayStart = first.start
    val dayEnd = last.end
    val total = (dayEnd - dayStart).coerceAtLeast(1f)

    val nowTarget by rememberNowMinutes()
    val now by animateFloatAsState(
        targetValue = nowTarget,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "dayStripNow"
    )

    Column(modifier = modifier) {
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(first.startLabel, style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.75f))
            Text(last.endLabel, style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.75f))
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
