package `in`.campusone.app.ui.theme

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

/**
 * Visible focus indicator for keyboard, D-pad, foldable-with-keyboard and
 * switch-access users.
 *
 * Material surfaces are focusable but draw no ring of their own, so without
 * this the only cue is a subtle state layer that is easy to miss. The ring is
 * drawn at the control's own bounds, so it thickens the existing hairline
 * rather than adding a second frame.
 *
 * Apply before the clickable/selectable modifier so it observes the focus
 * target underneath it.
 */
fun Modifier.c1FocusRing(
    shape: Shape,
    color: Color? = null
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val ringColor = color ?: MaterialTheme.colorScheme.primary
    this
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(C1Border.focus, ringColor, shape) else Modifier)
}
