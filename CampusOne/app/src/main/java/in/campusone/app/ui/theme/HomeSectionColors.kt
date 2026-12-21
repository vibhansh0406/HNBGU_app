package `in`.campusone.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

data class HomeSurfaceColors(val surface: Color, val well: Color, val ink: Color, val border: Color)

@Composable
fun homeSurfaceColors(active: Boolean = false): HomeSurfaceColors {
    val scheme = MaterialTheme.colorScheme
    return if (active) {
        HomeSurfaceColors(scheme.primaryContainer, scheme.primaryContainer,
            scheme.onPrimaryContainer, scheme.outlineVariant)
    } else {
        HomeSurfaceColors(scheme.surface, scheme.surfaceContainerLow,
            scheme.onSurfaceVariant, scheme.outlineVariant)
    }
}
