package `in`.campusone.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import `in`.campusone.app.R
import `in`.campusone.app.ui.motion.EntranceGate
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.ValleyMotion
import `in`.campusone.app.ui.motion.ValleyMotion.beat
import `in`.campusone.app.ui.theme.LocalNightMode
import kotlin.math.sin

/** Keep this above lazy content. Rebinding an item or restoring a tab never rewinds time. */
@Composable
internal fun rememberValleyTime(
    key: String,
    duration: Int,
    seen: Boolean = false,
    replay: Int = 0
): () -> Float {
    val reduced = LocalReducedMotion.current
    val clock = remember(key, replay) {
        val play = ValleyMotion.playIntro(seen || EntranceGate.hasPlayed(key), reduced, replay > 0)
        Animatable(if (play) 0f else 1f)
    }
    LaunchedEffect(clock, reduced) {
        EntranceGate.markPlayed(key)
        if (reduced) clock.snapTo(1f)
        else if (clock.value < 1f) clock.animateTo(1f, tween(duration, easing = LinearEasing))
    }
    return remember(clock, reduced) { if (reduced) ({ 1f }) else ({ clock.value }) }
}

/** The 460 x 200 home illustration gains 140 units of sky and snow on the welcome screen. */
@Composable
internal fun Valley(
    modifier: Modifier = Modifier,
    portrait: Boolean = false,
    time: () -> Float = { 1f },
    scroll: () -> Int = { 0 }
) {
    val night = LocalNightMode.current
    val still = LocalReducedMotion.current
    val height = if (portrait) 340f else 200f
    val wing = remember { Path() }
    val feather = remember { Stroke(width = 1.6f, cap = StrokeCap.Round) }
    fun Modifier.camera(depth: Float) = if (still) this else graphicsLayer {
        val z = ValleyMotion.zoom(time(), depth, portrait)
        transformOrigin = TransformOrigin(.67f, .56f)
        scaleX = z
        scaleY = z
        translationY = if (still) 0f else ValleyMotion.scrollOffset(scroll(), size.height, depth)
    }
    Box(modifier.fillMaxWidth().aspectRatio(460f / height).clipToBounds(),
        contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.matchParentSize().camera(.12f)) {
            scale(size.width / 460f, size.height / height, pivot = Offset.Zero) {
                drawSky(time(), portrait, night, wing, feather)
            }
        }
        if (portrait) {
            Image(painterResource(if (night) R.drawable.garhwal_alpine_night else R.drawable.garhwal_alpine_day),
                null, Modifier.matchParentSize().camera(.28f), contentScale = ContentScale.FillBounds)
        }
        val band = Modifier.fillMaxWidth().aspectRatio(2.3f)
        Image(painterResource(if (night) R.drawable.garhwal_peaks_night else R.drawable.garhwal_peaks_day),
            null, band.camera(.37f), contentScale = ContentScale.FillBounds)
        Image(painterResource(if (night) R.drawable.garhwal_hills_night else R.drawable.garhwal_hills_day),
            null, band.camera(.49f), contentScale = ContentScale.FillBounds)
        Box(band.camera(.7f)) {
            Image(painterResource(if (night) R.drawable.garhwal_night else R.drawable.garhwal_day),
                null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            Canvas(Modifier.matchParentSize()) {
                val t = time()
                if (t > .25f && t < 1f) {
                    scale(size.width / 460f, size.height / 200f, pivot = Offset.Zero) {
                        drawReflections(t, night)
                    }
                }
            }
        }
        Image(painterResource(if (night) R.drawable.garhwal_pines_night else R.drawable.garhwal_pines_day),
            null, band.camera(1f), contentScale = ContentScale.FillBounds)
    }
}

// Illustration pigments are shared with the corresponding vector layers.
private val stars = floatArrayOf(46f, 74f, 112f, 41f, 143f, 77f, 193f, 26f, 225f, 64f,
    258f, 24f, 333f, 38f, 384f, 26f, 405f, 61f, 437f, 15f, 371f, 78f, 362f, 54f)

private fun DrawScope.drawSky(t: Float, portrait: Boolean, night: Boolean, wing: Path, feather: Stroke) {
    val rise = beat(t, .02f, .74f)
    val x = if (portrait) 281f else 317f
    val y = if (portrait) 86f + (1f - rise) * 94f else 47f + (1f - rise) * 33f
    val r = if (portrait) 54f else 30f
    val light = if (night) Color(0xFFFFF0C9) else Color(0xFFF2AE58)
    val center = Offset(x, y)
    if (portrait) {
        drawCircle(light.copy(alpha = if (night) .025f else .085f), r * 1.55f, center)
        drawCircle(light.copy(alpha = if (night) .045f else .12f), r * 1.25f, center)
    }
    drawCircle(light, r, center)
    if (night) {
        drawCircle(Color(0xFF10141B), r * .88f, Offset(x - r * .38f, y - r * .25f))
        for (i in stars.indices step 2) {
            if (!portrait && stars[i] < 240f) continue
            val position = Offset(stars[i], stars[i + 1] * if (portrait) 1f else .58f)
            if ((position - center).getDistance() > r + 2f) {
                drawCircle(Color(0xFFB7D6F2), if (i % 6 == 0) 1.2f else .75f, position)
            }
        }
    }
    val mist = if (night) Color(0xFF344862) else Color(0xFFDEE6DA)
    val wind = (1f - beat(t, 0f, .95f)) * if (portrait) 50f else 12f
    if (portrait) {
        drawLine(mist, Offset(32f - wind, 93f), Offset(98f - wind, 93f), 2f)
        drawLine(mist, Offset(50f - wind, 88f), Offset(79f - wind, 88f), 2f)
        drawLine(mist, Offset(361f + wind, 64f), Offset(429f + wind, 64f), 2f)
        drawLine(mist, Offset(348f + wind, 69f), Offset(393f + wind, 69f), 2f)
    } else {
        drawLine(mist, Offset(244f - wind, 71f), Offset(287f - wind, 71f), 1.5f)
        drawLine(mist, Offset(355f + wind, 22f), Offset(382f + wind, 22f), 1.5f)
    }

    val flight = 1f - beat(t, .04f, .99f)
    val cx = if (portrait) 137f - flight * 155f else 247f - flight * 20f
    val cy = if (portrait) 53f + flight * 43f else 47f + flight * 14f
    val ink = if (night) Color(0xFF91AAC4) else Color(0xFF264F46)
    for (i in 0..2) {
        val bx = cx + when (i) { 1 -> 21f; 2 -> -23f; else -> 0f }
        val by = cy + when (i) { 1 -> -15f; 2 -> 10f; else -> 0f }
        val span = (if (i == 0) 10f else 7f) * (if (portrait) 1.22f else .84f)
        val flap = sin(t * (if (portrait) 22f else 9f) + i * 1.4f) * (1f - beat(t, .62f, 1f))
        val lift = span * (.41f + flap * .5f)
        wing.reset()
        wing.moveTo(bx - span, by - lift)
        wing.quadraticTo(bx - span * .3f, by - lift - 1f, bx, by)
        wing.quadraticTo(bx + span * .4f, by - lift - 2f, bx + span, by - lift - 1f)
        drawPath(wing, ink, style = feather)
    }
}

private fun DrawScope.drawReflections(t: Float, night: Boolean) {
    val light = if (night) Color(0xFFFFDBAB) else Color(0xFFFFFADC)
    for (i in 0..7) {
        val phase = beat(t, .25f + .043f * i, .69f + .043f * i)
        val intensity = 4f * phase * (1f - phase)
        val x = 239f + (i * 23 % 39) - 25f * phase
        val y = 155f + i * 5f
        drawLine(light.copy(alpha = intensity * .86f), Offset(x, y),
            Offset(x + (14f + i * 2f) * intensity, y), 1.7f, cap = StrokeCap.Round)
    }
}
