package `in`.campusone.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Depth tiers for the Evergreen palette. Same colours, more layering.
 *  - Flat:     hairline only (rows inside a card, dividers).
 *  - Raised:   resting cards. Soft, tinted shadow.
 *  - Floating: palettes, menus, hero surfaces.
 */
enum class C1Depth { Flat, Raised, Floating }

/**
 * Shadow tinted with the on-background green-black (never neutral grey), so depth feels
 * part of the palette. Apply AFTER pressScale so the shadow scales
 * with the card.
 */
fun Modifier.c1Depth(shape: Shape, depth: C1Depth = C1Depth.Raised): Modifier = composed {
    if (depth == C1Depth.Flat) {
        Modifier
    } else {
        val tint = if (LocalNightMode.current) glassColors.shadow else MaterialTheme.colorScheme.onBackground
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
