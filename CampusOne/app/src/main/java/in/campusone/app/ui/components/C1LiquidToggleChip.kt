package `in`.campusone.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import `in`.campusone.app.ui.motion.liquidFill
import `in`.campusone.app.ui.motion.pressScale
import `in`.campusone.app.ui.motion.toggleSquash
import `in`.campusone.app.ui.theme.C1Border
import `in`.campusone.app.ui.theme.C1Height
import `in`.campusone.app.ui.theme.C1Radius
import `in`.campusone.app.ui.theme.C1Spacing
import `in`.campusone.app.ui.theme.componentColors

/**
 * Binary pill toggle (Going / Interested) whose selected fill arrives as a clipped
 * liquid swell on state change. Resting selected state is static; no idle loop.
 * Reduced motion snaps the fill through [liquidFill]'s own guard.
 */
@Composable
fun C1LiquidToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val compColors = componentColors
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .heightIn(min = C1Height.touch)
            .pressScale(interaction, pressedScale = 0.96f)
            .toggleSquash(selected)
            .clip(C1Radius.pill)
            .background(compColors.chipBackground)
            .liquidFill(selected = selected, color = compColors.chipBackgroundSelected)
            .border(
                BorderStroke(
                    C1Border.hairline,
                    if (selected) compColors.chipBorderSelected else compColors.chipBorder
                ),
                C1Radius.pill
            )
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Checkbox,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(horizontal = C1Spacing.md, vertical = C1Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(C1Spacing.xs)
        ) {
            leadingIcon?.invoke()
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) compColors.chipContentSelected
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
