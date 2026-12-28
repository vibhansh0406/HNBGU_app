package `in`.campusone.app.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import `in`.campusone.app.ui.motion.toggleSquash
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
    val scrollable = labels.size > 3 || LocalDensity.current.fontScale > 1.3f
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

    Row(modifier.fillMaxWidth().then(if (scrollable) Modifier.horizontalScroll(scroll) else Modifier)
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
                Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) colors.primary else colors.onSurfaceVariant)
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
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxOf(48.dp, maxWidth / 7, 42.dp * LocalDensity.current.fontScale)
        val px = with(LocalDensity.current) { width.roundToPx() }
        val visible = with(LocalDensity.current) { maxWidth.roundToPx() }
        LaunchedEffect(selected, start, visible, px, duration, scroll.maxValue) {
            val cursor = (selected.toEpochDay() - start.toEpochDay()).toInt()
            val target = (cursor * px - (visible - px) / 2).coerceIn(0, scroll.maxValue)
            if (duration == 0) scroll.scrollTo(target) else scroll.animateScrollTo(target, tween(duration))
        }
        Row(Modifier.horizontalScroll(scroll).selectableGroup()) {
            repeat(7) { offset ->
                val date = start.plusDays(offset.toLong())
                val checked = date == selected
                val ink = if (checked) colors.onPrimary else colors.onSurface
                val spoken = if (date == today) stringResource(R.string.river_day_today) + ", " + date.format(full)
                    else date.format(full)
                Box(Modifier.width(width).clip(C1Radius.md).selectable(checked, role = Role.Tab) {
                    if (!checked) { haptic.tick(); onSelect(date) }
                }.semantics(mergeDescendants = true) { contentDescription = spoken },
                    contentAlignment = Alignment.Center) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp).toggleSquash(checked)
                        .background(if (checked) colors.primary else colors.background, C1Radius.md)
                        .padding(vertical = C1Spacing.sm).clearAndSetSemantics {},
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(date.format(weekday), color = if (checked) ink else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        Text(date.format(number), color = ink, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold)
                        Box(Modifier.size(4.dp).background(if (date == today) {
                            if (checked) ink else colors.primary
                        } else androidx.compose.ui.graphics.Color.Transparent, C1Radius.circle))
                    }
                }
            }
        }
    }
}
