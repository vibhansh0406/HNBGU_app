package `in`.campusone.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.data.local.entity.ExamEntity
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.theme.C1Motion
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** One segment per task while there is room. Spoken progress always reports the saved value. */
@Composable
internal fun StudyProgress(done: Int, total: Int) {
    if (total < 1) return
    val ratio = done.coerceIn(0, total).toFloat() / total
    val painted by animateFloatAsState(
        ratio, if (LocalReducedMotion.current) snap() else tween(C1Motion.slowMillis, easing = C1Motion.emphasizedEasing),
        label = "courseProgress"
    )
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(6.dp).progressSemantics(ratio)) {
        val count = if (total <= 16 && size.width / total >= 12.dp.toPx()) total else 1
        val gap = if (count == 1) 0f else 3.dp.toPx()
        val width = (size.width - gap * (count - 1)) / count
        val radius = CornerRadius(size.height / 2)
        val rtl = layoutDirection == LayoutDirection.Rtl
        for (index in 0 until count) {
            val start = (if (rtl) count - index - 1 else index) * (width + gap)
            val anchor = Offset(start, 0f)
            val segment = Size(width, size.height)
            drawRoundRect(colors.surfaceContainerHighest, anchor, segment, radius)
            val fraction = (painted * count - index).coerceIn(0f, 1f)
            if (fraction > 0f) {
                val left = if (rtl) start + width * (1f - fraction) else start
                clipRect(left = left, right = left + width * fraction) {
                    drawRoundRect(colors.primary, anchor, segment, radius)
                }
            }
        }
    }
}

@Composable
internal fun ExamAgendaRow(exam: ExamEntity, today: LocalDate, focused: Boolean) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val day = remember(exam.examDateIso, exam.examDateEpochMillis) {
        examDay(exam.examDateIso, exam.examDateEpochMillis)
    }
    val distance = day?.let { it.toEpochDay() - today.toEpochDay() }
    val due = when {
        distance == null -> null
        distance < 0 -> stringResource(R.string.daybook_study_past)
        distance == 0L -> stringResource(R.string.tab_today)
        distance == 1L -> stringResource(R.string.daybook_study_one_day)
        else -> stringResource(R.string.daybook_study_days, distance)
    }
    val near = distance != null && distance in 0L..3L
    val accent = if (near) colors.primary else colors.onSurfaceVariant
    val background by animateColorAsState(
        if (focused) colors.secondaryContainer else colors.background,
        if (LocalReducedMotion.current) snap() else tween(C1Motion.normalMillis),
        label = "linkedExam"
    )
    val time = exam.examTimeFormatted.ifBlank { exam.examDateFormatted }
    val subject = listOf(exam.subjectCode, exam.subjectName).filter(String::isNotBlank).distinct().joinToString(" · ")
    val detail: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
            if (due != null) Text(due, style = type.labelLarge, color = accent)
            Text(exam.examTitle.ifBlank { subject }, style = type.titleLarge, fontWeight = FontWeight.SemiBold)
            if (exam.examTitle.isNotBlank() && subject.isNotBlank()) {
                Text(subject, style = type.bodyMedium, color = colors.onSurfaceVariant)
            }
            val place = listOf(time, exam.roomOrCenter).filter(String::isNotBlank).joinToString(" · ")
            if (place.isNotBlank()) Text(place, style = type.bodyMedium.copy(fontFeatureSettings = "tnum"))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().background(background, C1Radius.md)
        .padding(horizontal = C1Spacing.xs, vertical = C1Spacing.md).semantics(mergeDescendants = true) {}) {
        if (day == null || maxWidth / LocalDensity.current.fontScale < 260.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(C1Spacing.xs)) {
                if (day != null) Text(day.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale)),
                    style = type.titleMedium, color = accent)
                detail()
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(C1Spacing.md)) {
                Column(Modifier.widthIn(min = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(day.format(DateTimeFormatter.ofPattern("dd", locale)),
                        style = type.headlineMedium, color = if (near) colors.primary else colors.onSurface)
                    Text(day.format(DateTimeFormatter.ofPattern("MMM", locale)), style = type.labelLarge, color = accent)
                    if (day.year != today.year) Text(day.year.toString(), style = type.labelMedium, color = accent)
                }
                Box(Modifier.weight(1f)) { detail() }
            }
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}
