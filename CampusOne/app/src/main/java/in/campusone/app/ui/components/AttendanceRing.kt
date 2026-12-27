package `in`.campusone.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import `in`.campusone.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.campusone.app.domain.usecase.AttendanceHealth
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.extendedColors
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Show the current value immediately and animate only subsequent changes. */
@Composable
fun AnimatedAttendanceRing(
    percentage: Double,
    health: AttendanceHealth,
    size: Dp = 84.dp,
    strokeWidth: Dp = 9.dp,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    label: String? = null,
    targetPercentage: Int? = null
) {
    RingGraphic(
        percentage = percentage,
        health = health,
        diameter = size,
        strokeWidth = strokeWidth,
        modifier = modifier,
        targetPercentage = targetPercentage,
        semanticsText = attendanceDescription(percentage, health, targetPercentage)
    ) { shown ->
        if (showLabel) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = formatPct(shown.toDouble(), health),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                label?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Compact attendance ring for list items and smaller spaces. */
@Composable
fun CompactAttendanceRing(
    percentage: Double,
    health: AttendanceHealth,
    size: Dp = 48.dp,
    strokeWidth: Dp = 5.dp,
    modifier: Modifier = Modifier
) {
    RingGraphic(
        percentage = percentage,
        health = health,
        diameter = size,
        strokeWidth = strokeWidth,
        modifier = modifier,
        targetPercentage = null,
        semanticsText = attendanceDescription(percentage, health)
    ) { shown ->
        Text(
            text = formatPct(shown.toDouble(), health),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun attendanceDescription(
    value: Double,
    health: AttendanceHealth,
    targetPercentage: Int? = null
): String = if (health == AttendanceHealth.NO_DATA) {
    stringResource(R.string.no_classes_recorded)
} else if (targetPercentage != null) {
    stringResource(
        R.string.attendance_ring_readout_with_target,
        formatPct(value, health),
        targetPercentage
    )
} else {
    stringResource(R.string.day_attendance_readout, formatPct(value, health))
}

private fun formatPct(value: Double, health: AttendanceHealth): String =
    if (health == AttendanceHealth.NO_DATA) "--" else String.format(Locale.US, "%.0f%%", value)

@Composable
private fun RingGraphic(
    percentage: Double,
    health: AttendanceHealth,
    diameter: Dp,
    strokeWidth: Dp,
    modifier: Modifier,
    targetPercentage: Int?,
    semanticsText: String,
    label: @Composable BoxScope.(shown: Float) -> Unit
) {
    val reduced = LocalReducedMotion.current
    val target = percentage.toFloat().coerceIn(0f, 100f)
    val sweep = remember { Animatable(target) }
    val shown = remember { Animatable(target) }

    LaunchedEffect(target, reduced) {
        if (reduced || (shown.value == target && sweep.value == target)) {
            sweep.snapTo(target)
            shown.snapTo(target)
        } else {
            launch { sweep.animateTo(target, tween(300, easing = FastOutSlowInEasing)) }
            launch { shown.animateTo(target, tween(300, easing = FastOutSlowInEasing)) }
        }
    }

    val extended = extendedColors
    val ringTarget = when (health) {
        AttendanceHealth.SAFE -> extended.success
        AttendanceHealth.ON_EDGE, AttendanceHealth.WARNING -> extended.warning
        AttendanceHealth.CRITICAL -> MaterialTheme.colorScheme.error
        AttendanceHealth.NO_DATA -> MaterialTheme.colorScheme.outline
    }
    val ringColor = if (reduced) ringTarget else animateColorAsState(ringTarget, tween(400), label = "ringColor").value
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val notchColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(diameter)
            .clearAndSetSemantics { contentDescription = semanticsText }
    ) {
        Canvas(modifier = Modifier.size(diameter)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            val sweepAngle = (sweep.value / 100f * 360f).coerceIn(0f, 360f)
            if (sweepAngle > 0.5f && health != AttendanceHealth.NO_DATA) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke
                )
            }
            if (targetPercentage != null) {
                val angle = Math.toRadians((-90f + 360f * targetPercentage / 100f).toDouble())
                val centre = Offset(this.size.width / 2f, this.size.height / 2f)
                val radius = arcSize.width / 2f
                val inner = radius - strokePx * 0.75f
                val outer = radius + strokePx * 0.75f
                drawLine(
                    color = notchColor,
                    start = Offset(
                        centre.x + inner * cos(angle).toFloat(),
                        centre.y + inner * sin(angle).toFloat()
                    ),
                    end = Offset(
                        centre.x + outer * cos(angle).toFloat(),
                        centre.y + outer * sin(angle).toFloat()
                    ),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        label(shown.value)
    }
}
