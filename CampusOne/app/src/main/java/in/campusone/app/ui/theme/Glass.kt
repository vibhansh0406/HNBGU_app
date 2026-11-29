package `in`.campusone.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Material variants used by the CampusOne glass language. */
enum class C1GlassVariant {
    /** Default content panel: quiet glass with a hairline edge. */
    PANEL,
    /** Hero and featured surfaces: brighter glass with a soft shadow. */
    RAISED,
    /** Secondary rows and nested surfaces: minimal fill, no shadow. */
    SUBTLE,
    /** Tinted glass for selected, featured or semantic surfaces. */
    TINTED,
    /** Floating navigation material. */
    NAVIGATION,
    /** Dialog and sheet material. */
    SHEET
}

/**
 * Surface, light and aura tokens for the liquid glass language.
 * Alpha values are intentional: every glass layer composites over the
 * static ambient backdrop, so no real-time blur is required.
 */
@Immutable
data class C1GlassColors(
    val auraPrimary: Color,
    val auraSecondary: Color,
    val auraWarm: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val raisedTop: Color,
    val raisedBottom: Color,
    val subtleTop: Color,
    val subtleBottom: Color,
    val navTop: Color,
    val navBottom: Color,
    val sheetTop: Color,
    val sheetBottom: Color,
    val fieldFill: Color,
    val borderTop: Color,
    val borderBottom: Color,
    val borderStrong: Color,
    val sheen: Color,
    val ripple: Color,
    val shadow: Color,
    val topBar: Color,
    val pillFill: Color
)

val LightGlassColors = C1GlassColors(
    auraPrimary = Color(0x1F1E634B),
    auraSecondary = Color(0x14476C78),
    auraWarm = Color(0x16B97937),
    cardTop = Color(0xF2FFFFFF),
    cardBottom = Color(0xE3F3F8F0),
    raisedTop = Color(0xFAFFFFFF),
    raisedBottom = Color(0xEAF0F7EC),
    subtleTop = Color(0xCCFFFFFF),
    subtleBottom = Color(0xB8F4F8F0),
    navTop = Color(0xF7FFFFFF),
    navBottom = Color(0xE8F7FAF3),
    sheetTop = Color(0xFDFFFFFF),
    sheetBottom = Color(0xF4F5FAF4),
    fieldFill = Color(0xD9FFFFFF),
    borderTop = Color(0xFFFFFFFF),
    borderBottom = Color(0x8CC6D7C9),
    borderStrong = Color(0xE6FFFFFF),
    sheen = Color(0x1FFFFFFF),
    ripple = Color(0x331E634B),
    shadow = Color(0x24142F21),
    topBar = Color(0xE8FAFCF6),
    pillFill = Color(0xE6FFFFFF)
)

val DarkGlassColors = C1GlassColors(
    auraPrimary = Color(0x334E9C78),
    auraSecondary = Color(0x262E6A78),
    auraWarm = Color(0x1F8A5A2A),
    cardTop = Color(0xCC1B2B21),
    cardBottom = Color(0xB3111C16),
    raisedTop = Color(0xE622352A),
    raisedBottom = Color(0xC7182720),
    subtleTop = Color(0x991A2A20),
    subtleBottom = Color(0x80111C16),
    navTop = Color(0xF20E1913),
    navBottom = Color(0xE60B140F),
    sheetTop = Color(0xFA16241C),
    sheetBottom = Color(0xF2111D16),
    fieldFill = Color(0xCC0D1711),
    borderTop = Color(0x29FFFFFF),
    borderBottom = Color(0x0DFFFFFF),
    borderStrong = Color(0x33FFFFFF),
    sheen = Color(0x14FFFFFF),
    ripple = Color(0x33A9D6BC),
    shadow = Color(0x66000000),
    topBar = Color(0xE60F1A14),
    pillFill = Color(0xCC1A2A20)
)

val LocalGlassColors = staticCompositionLocalOf { LightGlassColors }

/** Current glass material tokens. */
val glassColors: C1GlassColors
    @Composable get() = LocalGlassColors.current

private fun C1GlassColors.fillFor(variant: C1GlassVariant): Pair<Color, Color> = when (variant) {
    C1GlassVariant.PANEL -> cardTop to cardBottom
    C1GlassVariant.RAISED -> raisedTop to raisedBottom
    C1GlassVariant.SUBTLE -> subtleTop to subtleBottom
    C1GlassVariant.TINTED -> cardTop to cardBottom
    C1GlassVariant.NAVIGATION -> navTop to navBottom
    C1GlassVariant.SHEET -> sheetTop to sheetBottom
}

/**
 * A layered glass surface. The material is built from a translucent vertical
 * gradient, a one-pixel edge highlight and a static sheen. Nothing animates
 * except the optional press response, keeping the cost close to a normal
 * Compose Surface.
 */
@Composable
fun C1GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = C1Radius.card,
    variant: C1GlassVariant = C1GlassVariant.PANEL,
    tint: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = glassColors
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null && enabled && !reducedMotion) {
            C1Motion.pressScale
        } else {
            1f
        },
        animationSpec = spring(
            dampingRatio = C1Motion.pressSpringDamping,
            stiffness = C1Motion.pressSpringStiffness
        ),
        label = "glassPress"
    )

    val (baseTop, baseBottom) = glass.fillFor(variant)
    val tintWeight = when {
        tint == Color.Unspecified -> 0f
        variant == C1GlassVariant.TINTED -> 0.55f
        variant == C1GlassVariant.SUBTLE -> 0.30f
        else -> 0.38f
    }
    val top = if (tintWeight == 0f) baseTop else lerp(baseTop, tint, tintWeight)
    val bottom = if (tintWeight == 0f) baseBottom else lerp(baseBottom, tint, tintWeight)
    val elevation = when (variant) {
        C1GlassVariant.RAISED -> 4.dp
        C1GlassVariant.NAVIGATION -> 10.dp
        C1GlassVariant.SHEET -> 12.dp
        else -> 0.dp
    }
    val borderWidth = when (variant) {
        C1GlassVariant.SUBTLE -> C1Border.hairline
        C1GlassVariant.NAVIGATION, C1GlassVariant.SHEET -> C1Border.thin
        else -> C1Border.thin
    }

    val base = modifier
        .then(
            if (onClick != null) {
                Modifier.semantics(mergeDescendants = true) {}
            } else {
                Modifier
            }
        )
    val clickable = if (onClick != null) {
        base.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            enabled = enabled,
            onClick = onClick
        )
    } else {
        base
    }

    Box(
        modifier = clickable
            .then(
                if (elevation > 0.dp) {
                    Modifier.shadow(
                        elevation = elevation,
                        shape = shape,
                        clip = false,
                        ambientColor = glass.shadow,
                        spotColor = glass.shadow
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(
                width = borderWidth,
                brush = Brush.verticalGradient(
                    listOf(glass.borderTop, glass.borderBottom)
                ),
                shape = shape
            )
            .drawWithCache {
                val sheen = Brush.linearGradient(
                    colors = listOf(glass.sheen, Color.Transparent),
                    start = Offset(0f, 0f),
                    end = Offset(size.width * 0.9f, size.height * 1.2f)
                )
                onDrawWithContent {
                    drawRect(sheen)
                    drawContent()
                }
            },
        content = content
    )
}

/**
 * Static ambient canvas behind every screen. Four large, low-opacity radial
 * washes give the glass surfaces something to refract without any blur or
 * per-frame work.
 */
@Composable
fun LiquidBackdrop(modifier: Modifier = Modifier) {
    val glass = glassColors
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val primary = Brush.radialGradient(
                    colors = listOf(glass.auraPrimary, Color.Transparent),
                    center = Offset(size.width * 0.94f, size.height * 0.02f),
                    radius = size.maxDimension * 0.82f
                )
                val secondary = Brush.radialGradient(
                    colors = listOf(glass.auraSecondary, Color.Transparent),
                    center = Offset(size.width * 0.04f, size.height * 0.58f),
                    radius = size.maxDimension * 0.78f
                )
                val warm = Brush.radialGradient(
                    colors = listOf(glass.auraWarm, Color.Transparent),
                    center = Offset(size.width * 0.72f, size.height * 0.98f),
                    radius = size.maxDimension * 0.72f
                )
                val topSheen = Brush.linearGradient(
                    colors = listOf(glass.sheen, Color.Transparent),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height * 0.45f)
                )
                onDrawBehind {
                    drawRect(primary)
                    drawRect(secondary)
                    drawRect(warm)
                    drawRect(topSheen)
                }
            }
    )
}
