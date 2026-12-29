package `in`.campusone.app.ui.screens

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import `in`.campusone.app.R
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.rememberC1Haptics
import `in`.campusone.app.ui.theme.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** A switch changes the contents below it. A selection never starts an external action. */
@Composable
internal fun PageSwitch(
    labels: List<String>,
    index: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberC1Haptics()
    if (index !in labels.indices) return
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val minimumSlot = remember(measure, density, style, labels) {
        val px = labels.maxOf { measure.measure(it, style = style, softWrap = false).size.width }
        with(density) { maxOf(48.dp, px.toDp() + C1Spacing.md) }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scrollable = labels.size > 3 || minimumSlot * labels.size > maxWidth
        val scroll = rememberScrollState()
        val bounds = remember(labels.size, scrollable) { mutableStateMapOf<Int, IntOffset>() }
        val target = bounds[index]
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        // The pair holds physical pixel edges in the unscrolled row. Intrinsic labels can differ in width.
        val underline = if (target != null) animateIntOffsetAsState(
            target, if (reduced) snap() else tween(C1Motion.normalMillis, easing = C1Motion.emphasizedEasing),
            label = "sectionEdges"
        ) else null

        LaunchedEffect(target, scroll.viewportSize, scroll.maxValue, reduced, rtl) {
            if (!scrollable || target == null || scroll.viewportSize == 0) return@LaunchedEffect
            val goal = sectionScrollTarget(target.x, target.y, scroll.viewportSize, scroll.maxValue, scroll.value, rtl)
            if (reduced) scroll.scrollTo(goal) else scroll.animateScrollTo(goal, tween(C1Motion.normalMillis))
        }

        Row(Modifier.fillMaxWidth().then(if (scrollable) Modifier.horizontalScroll(scroll) else Modifier)
            .heightIn(min = 52.dp).height(IntrinsicSize.Min).selectableGroup()
            .drawBehind {
                val stroke = 1.dp.toPx()
                val baseline = size.height - stroke / 2
                drawLine(colors.outlineVariant, Offset(0f, baseline), Offset(size.width, baseline), stroke)
                underline?.value?.let { edges ->
                    val y = size.height - 1.5.dp.toPx()
                    drawLine(colors.primary, Offset(edges.x.toFloat(), y), Offset(edges.y.toFloat(), y), 3.dp.toPx())
                }
            }) {
            labels.forEachIndexed { i, label ->
                val active = i == index
                Box(
                    Modifier.then(if (scrollable) Modifier.widthIn(min = 48.dp) else Modifier.weight(1f))
                        .fillMaxHeight().onPlaced { coordinates ->
                            val left = coordinates.positionInParent().x.toInt()
                            bounds[i] = IntOffset(left, left + coordinates.size.width)
                        }.selectable(active, role = Role.Tab) {
                            if (!active) { haptics.tick(); onSelect(i) }
                        }.padding(horizontal = if (scrollable) C1Spacing.md else C1Spacing.xs,
                            vertical = C1Spacing.md),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, textAlign = TextAlign.Center, style = style, maxLines = 1,
                        color = if (active) colors.primary else colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun DateRibbon(
    start: LocalDate, selected: LocalDate, today: LocalDate,
    modifier: Modifier = Modifier, onSelect: (LocalDate) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val locale = LocalConfiguration.current.locales[0]
    val weekday = remember(locale) { DateTimeFormatter.ofPattern("EEE", locale) }
    val number = remember(locale) { DateTimeFormatter.ofPattern("d", locale) }
    val full = remember(locale) { DateTimeFormatter.ofPattern("EEEE, d MMMM", locale) }
    val haptic = rememberC1Haptics()
    val duration = if (LocalReducedMotion.current) 0 else C1Motion.fastMillis
    val scroll = rememberScrollState()
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val dayStyle = MaterialTheme.typography.labelSmall
    val dayWidth = remember(start, weekday, dayStyle, density, measurer) {
        val px = (0L..6L).maxOf { measurer.measure(start.plusDays(it).format(weekday),
            style = dayStyle, softWrap = false).size.width }
        with(density) { px.toDp() } + C1Spacing.sm
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxOf(dayWidth, 48.dp, maxWidth / 7, 42.dp * density.fontScale)
        val px = with(LocalDensity.current) { width.roundToPx() }
        val visible = with(LocalDensity.current) { maxWidth.roundToPx() }
        LaunchedEffect(selected, start, visible, px, duration, scroll.maxValue) {
            val cursor = (selected.toEpochDay() - start.toEpochDay()).toInt()
            val target = (cursor * px - (visible - px) / 2).coerceIn(0, scroll.maxValue)
            if (duration == 0) scroll.scrollTo(target) else scroll.animateScrollTo(target, tween(duration))
        }
        val cursor = (selected.toEpochDay() - start.toEpochDay()).toInt()
        val position = key(start) {
            animateFloatAsState(cursor.toFloat(), if (duration == 0) snap() else
                tween(C1Motion.normalMillis, easing = C1Motion.standardEasing), label = "daySelection")
        }
        val mask = remember { Path() }
        val days = remember(start) { List(7) { start.plusDays(it.toLong()) } }
        // One row owns input and accessibility. Clip a second coat of high-contrast
        // lettering to the moving selection, so no number disappears during travel.
        val cells: @Composable (Boolean) -> Unit = { painted ->
            days.forEach { date ->
                val checked = date == selected
                val spoken = if (date == today) stringResource(R.string.river_day_today) + ", " + date.format(full)
                    else date.format(full)
                val interaction = if (painted) Modifier else Modifier.clip(C1Radius.md)
                    .selectable(checked, role = Role.Tab) {
                        if (!checked) {
                            haptic.tick()
                            onSelect(date)
                        }
                    }.semantics(mergeDescendants = true) { contentDescription = spoken }
                Column(Modifier.width(width).then(interaction).padding(horizontal = 2.dp, vertical = C1Spacing.sm)
                    .clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.format(weekday), color = if (painted) colors.onPrimary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    Text(date.format(number), color = if (painted) colors.onPrimary else colors.onSurface,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Box(Modifier.size(4.dp).background(when {
                        date != today -> androidx.compose.ui.graphics.Color.Transparent
                        painted -> colors.onPrimary
                        else -> colors.primary
                    }, C1Radius.circle))
                }
            }
        }
        Box(Modifier.horizontalScroll(scroll)) {
            Row(Modifier.selectableGroup()) { cells(false) }
            if (cursor in days.indices) {
                Row(Modifier.matchParentSize().clearAndSetSemantics {}.drawWithContent {
                    val index = if (layoutDirection == LayoutDirection.Rtl) 6f - position.value else position.value
                    val left = index * px
                    val gap = 2.dp.toPx()
                    mask.reset()
                    mask.addRoundRect(RoundRect(left + gap, 0f, left + px - gap, size.height,
                        CornerRadius(16.dp.toPx())))
                    clipPath(mask) {
                        drawRect(colors.primary)
                        this@drawWithContent.drawContent()
                    }
                }) { cells(true) }
            }
        }
    }
}

/** An optional shortcut over page content. Buttons remain usable with TalkBack or a keyboard. */
@Composable
internal fun Modifier.pageSwipe(page: Int, count: Int, select: (Int) -> Unit): Modifier {
    val change by rememberUpdatedState(select)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return pointerInput(page, count, rtl) {
        val edge = 24.dp.toPx()
        val travel = 56.dp.toPx()
        var dx = 0f
        var inBounds = false
        detectHorizontalDragGestures(
            onDragStart = { point ->
                inBounds = point.x > edge && point.x < size.width - edge
                dx = 0f
            },
            onHorizontalDrag = { _, amount -> dx += amount },
            onDragEnd = {
                val distance = if (rtl) -dx else dx
                val next = when {
                    distance >= travel -> page - 1
                    distance <= -travel -> page + 1
                    else -> page
                }
                if (inBounds && next != page && next in 0 until count) change(next)
            }
        )
    }
}
