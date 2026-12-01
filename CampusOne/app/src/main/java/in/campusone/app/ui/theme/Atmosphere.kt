package `in`.campusone.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

/**
 * Flat screen background. Every full screen root draws the solid theme background
 * so no gradient, wash or translucent layer sits behind content.
 */
fun Modifier.c1ScreenBackground(): Modifier = composed {
    background(MaterialTheme.colorScheme.background)
}
