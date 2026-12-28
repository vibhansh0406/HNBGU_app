package `in`.campusone.app.ui.motion

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.campusone.app.ui.theme.C1Motion
import kotlinx.coroutines.launch

/**
 * Keep one list, one scroll owner and one set of actions during a section change.
 * The sign of the remaining distance encodes direction. Read it only at draw time.
 */
fun Modifier.sectionChange(index: Int): Modifier = composed {
    if (LocalReducedMotion.current) return@composed Modifier
    val remaining = remember { Animatable(0f) }
    var previous by remember { mutableIntStateOf(index) }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    LaunchedEffect(index) {
        val step = index.compareTo(previous)
        previous = index
        if (step != 0) {
            remaining.snapTo(step.toFloat())
            remaining.animateTo(0f, tween(C1Motion.normalMillis, easing = C1Motion.emphasizedEasing))
        }
    }
    Modifier.graphicsLayer {
        translationX = direction * 10.dp.toPx() * remaining.value
        alpha = 1f - .24f * kotlin.math.abs(remaining.value)
    }
}

/** Reveal only the saved part of the glyph. Reversals start at the current fill. */
@Composable
internal fun SavedMark(saved: Boolean, description: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val reduced = LocalReducedMotion.current
    val fill by animateFloatAsState(
        if (saved) 1f else 0f,
        if (reduced) snap() else tween(C1Motion.normalMillis, easing = C1Motion.standardEasing),
        label = "savedMark"
    )
    Box(modifier.size(24.dp).toggleSquash(saved)) {
        Icon(Icons.Filled.BookmarkBorder, description, Modifier.fillMaxSize(),
            tint = if (saved) scheme.primary else scheme.onSurfaceVariant)
        Icon(Icons.Filled.Bookmark, null, Modifier.fillMaxSize().drawWithContent {
            val progress = fill
            if (progress > 0f) {
                clipRect(top = size.height * (1f - progress)) { this@drawWithContent.drawContent() }
            }
        }, tint = scheme.primary)
    }
}

/**
 * One-shot spring squash for toggle-like surfaces: chips, segmented options, filter pills.
 * Never exceeds 4% so labels stay optically stable. Reduced motion skips it entirely.
 */
fun Modifier.toggleSquash(selected: Boolean, maxSquash: Float = 0.04f): Modifier = composed {
    if (LocalReducedMotion.current) {
        Modifier
    } else {
        val scale = remember { Animatable(1f) }
        var first by remember { mutableStateOf(true) }
        LaunchedEffect(selected) {
            if (first) {
                first = false
            } else {
                scale.snapTo(1f - maxSquash.coerceIn(0f, 0.04f))
                scale.animateTo(1f, C1Springs.press())
            }
        }
        Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
    }
}

/**
 * Pointer-only micro pull toward the cursor ([maxOffset] at the edge of the surface).
 * Touch events are ignored; reduced motion keeps the surface still.
 */
fun Modifier.magneticHover(
    maxOffset: Dp = 4.dp,
    strength: Float = 0.12f
): Modifier = composed {
    if (LocalReducedMotion.current) {
        Modifier
    } else {
        val dx = remember { Animatable(0f) }
        val dy = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        Modifier
            .pointerInput(maxOffset, strength) {
                val maxPx = maxOffset.toPx().coerceAtLeast(1f)
                fun reset() {
                    if (dx.value != 0f || dy.value != 0f) {
                        scope.launch {
                            launch { dx.animateTo(0f, C1Springs.effects()) }
                            launch { dy.animateTo(0f, C1Springs.effects()) }
                        }
                    }
                }
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Exit) {
                            reset()
                            continue
                        }
                        val change = event.changes.firstOrNull() ?: continue
                        if (change.type != PointerType.Mouse) {
                            reset()
                            continue
                        }
                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val targetX = ((change.position.x - centerX) * strength).coerceIn(-maxPx, maxPx)
                        val targetY = ((change.position.y - centerY) * strength).coerceIn(-maxPx, maxPx)
                        scope.launch {
                            launch { dx.animateTo(targetX, C1Springs.effects()) }
                            launch { dy.animateTo(targetY, C1Springs.effects()) }
                        }
                    }
                }
            }
            .graphicsLayer {
                translationX = dx.value
                translationY = dy.value
            }
    }
}

/**
 * Pop-in for anchored popups, dropdowns and the command palette: scales from [origin]
 * while fading in on a spring. Applied to freshly composed menu/palette content, so it
 * enters once on open. Reduced motion shows it immediately at rest.
 */
fun Modifier.c1PopupOrigin(
    origin: TransformOrigin = TransformOrigin(0f, 0f),
    startScale: Float = 0.94f
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val scale = remember { Animatable(if (reduced) 1f else startScale) }
    val alpha = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(reduced) {
        if (reduced) {
            scale.snapTo(1f)
            alpha.snapTo(1f)
        } else if (scale.value != 1f || alpha.value != 1f) {
            launch { scale.animateTo(1f, C1Springs.snappy()) }
            launch { alpha.animateTo(1f, C1Springs.effects()) }
        }
    }
    if (reduced) return@composed Modifier
    Modifier.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        this.alpha = alpha.value.coerceIn(0f, 1f)
        transformOrigin = origin
    }
}

/**
 * One-shot liquid swell for an existing binary toggle (RSVP / joined state).
 * Meant to sit inside a clipped pill surface, over its background and under its label.
 * Only runs on an actual state change; no idle loop. Reduced motion snaps.
 */
fun Modifier.liquidFill(
    selected: Boolean,
    color: Color,
    maxScale: Float = 0.9f
): Modifier = composed {
    val target = if (selected) 1f else 0f
    val fill = if (LocalReducedMotion.current) null else {
        val progress = remember { Animatable(target) }
        LaunchedEffect(selected) {
            if (progress.value == target) return@LaunchedEffect
            if (selected) {
                if (progress.value < 0.35f) progress.snapTo(0.35f)
                progress.animateTo(target, C1Springs.snappy())
            } else {
                progress.animateTo(target, C1Springs.effects())
            }
        }
        progress
    }
    Modifier.drawBehind {
        val p = (fill?.value ?: target).coerceIn(0f, 1f)
        if (p > 0.001f) {
            val base = maxOf(size.width, size.height) * maxScale
            drawCircle(color = color, radius = base * p, center = center)
        }
    }
}

/**
 * Small shared gate for skeleton-to-content handoff where geometry is known.
 * Crossfade only; reduced motion swaps instantly.
 */
@Composable
fun C1SkeletonHandoff(
    loading: Boolean,
    modifier: Modifier = Modifier,
    skeleton: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = loading,
        modifier = modifier,
        transitionSpec = {
            val handoff = if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                fadeIn(tween(durationMillis = C1Motion.fastMillis)) togetherWith
                    fadeOut(tween(durationMillis = 120))
            }
            handoff.using(null)
        },
        label = "skeletonHandoff"
    ) { isLoading ->
        if (isLoading) skeleton() else content()
    }
}
