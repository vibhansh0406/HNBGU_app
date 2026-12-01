package `in`.campusone.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Depth tiers for the Evergreen palette. Same colours, more layering.
 *  - Flat:     hairline only (rows inside a card, dividers).
 *  - Raised:   resting cards. Soft, tinted shadow in light; lit top edge in dark.
 *  - Floating: palettes, menus, hero surfaces.
 */
enum class C1Depth { Flat, Raised, Floating }

/**
 * Light theme: shadow tinted with the on-background green-black (never neutral grey),
 * so depth feels part of the palette. Dark theme: shadows vanish on dark canvases, so
 * depth comes from a 1dp light edge that fades out by mid-height.
 * Apply AFTER pressScale so the shadow scales with the card.
 */
fun Modifier.c1Depth(shape: Shape, depth: C1Depth = C1Depth.Raised): Modifier = composed {
    if (depth == C1Depth.Flat) {
        Modifier
    } else if (isCampusOneDarkTheme) {
        val edge = if (depth == C1Depth.Floating) 0.14f else 0.07f
        Modifier.drawWithContent {
            drawContent()
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply {
                when (outline) {
                    is Outline.Rectangle -> addRect(outline.rect)
                    is Outline.Rounded -> addRoundRect(outline.roundRect)
                    is Outline.Generic -> addPath(outline.path)
                }
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = edge), Color.Transparent),
                    endY = size.height * 0.5f
                ),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    } else {
        val tint = MaterialTheme.colorScheme.onBackground
        val floating = depth == C1Depth.Floating
        Modifier.shadow(
            elevation = if (floating) 14.dp else 3.dp,
            shape = shape,
            clip = false,
            ambientColor = tint.copy(alpha = if (floating) 0.10f else 0.05f),
            spotColor = tint.copy(alpha = if (floating) 0.18f else 0.10f)
        )
    }
}
