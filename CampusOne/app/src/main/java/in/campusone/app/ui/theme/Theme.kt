package `in`.campusone.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.text.TextStyle
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.campusone.app.R
import `in`.campusone.app.ui.motion.LocalReducedMotion
import `in`.campusone.app.ui.motion.rememberReducedMotion

// ============================================================================
// MATERIAL3 COLOR SCHEME — Evergreen Studio
// ============================================================================

private val LightColorScheme = ColorScheme(
    primary = Color(0xFF1E634B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4F0E7),
    onPrimaryContainer = Color(0xFF163D2E),
    secondary = Color(0xFF476C78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EEF0),
    onSecondaryContainer = Color(0xFF163D2E),
    tertiary = Color(0xFFB97937),
    onTertiary = Color(0xFF3B2615),
    tertiaryContainer = Color(0xFFF5E8D4),
    onTertiaryContainer = Color(0xFF4E341B),
    error = Color(0xFFB42318),
    onError = Color.White,
    errorContainer = Color(0xFFFBE5E2),
    onErrorContainer = Color(0xFF4A0E08),
    background = Color(0xFFF9FAF5),
    onBackground = Color(0xFF1A1C19),
    surface = Color.White,
    onSurface = Color(0xFF1A1C19),
    surfaceVariant = Color(0xFFEAF0E9),
    onSurfaceVariant = Color(0xFF53665A),
    inverseSurface = Color(0xFF17231F),
    inverseOnSurface = Color(0xFFF6F7F2),
    inversePrimary = Color(0xFFA9D6BC),
    surfaceTint = Color(0xFF1E634B),
    outline = Color(0xFFCED7CE),
    outlineVariant = Color(0xFFE2E8E1),
    scrim = Color(0x99000000),
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFD9E2D8),
    surfaceContainer = Color(0xFFEDF1EA),
    surfaceContainerHigh = Color(0xFFD9E2D8),
    surfaceContainerHighest = Color(0xFFDCE4DA),
    surfaceContainerLow = Color(0xFFF2F4EF),
    surfaceContainerLowest = Color.White
)

internal val DarkColorScheme = ColorScheme(
    primary = Color(0xFF9BD3B5),
    onPrimary = Color(0xFF0C2A1D),
    primaryContainer = Color(0xFF22452F),
    onPrimaryContainer = Color(0xFFD6EDE0),
    secondary = Color(0xFFA9CDD6),
    onSecondary = Color(0xFF0E2C34),
    secondaryContainer = Color(0xFF1D3A3F),
    onSecondaryContainer = Color(0xFFD4E8ED),
    tertiary = Color(0xFFE7BD8A),
    onTertiary = Color(0xFF3B2615),
    tertiaryContainer = Color(0xFF3D2C1A),
    onTertiaryContainer = Color(0xFFF3DDC2),
    error = Color(0xFFFF8A7A),
    onError = Color(0xFF3B0A04),
    errorContainer = Color(0xFF4A1E18),
    onErrorContainer = Color(0xFFFFDAD4),
    background = Color(0xFF0B120F),
    onBackground = Color(0xFFEDF4EE),
    surface = Color(0xFF121C16),
    onSurface = Color(0xFFEDF4EE),
    surfaceVariant = Color(0xFF1B2A21),
    onSurfaceVariant = Color(0xFFA8B9AD),
    inverseSurface = Color(0xFFE3EDE5),
    inverseOnSurface = Color(0xFF1A2A21),
    inversePrimary = Color(0xFF1E634B),
    surfaceTint = Color(0xFF9BD3B5),
    outline = Color(0xFF71877A),
    outlineVariant = Color(0xFF2A3A30),
    scrim = Color(0xCC000000),
    surfaceBright = Color(0xFF24382B),
    surfaceDim = Color(0xFF0B120F),
    surfaceContainer = Color(0xFF121C16),
    surfaceContainerHigh = Color(0xFF1A2A20),
    surfaceContainerHighest = Color(0xFF22352A),
    surfaceContainerLow = Color(0xFF0F1913),
    surfaceContainerLowest = Color(0xFF080E0B)
)

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

@Composable
internal fun CampusOneSystemBars(darkTheme: Boolean = LocalDarkTheme.current) {
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: LocalContext.current.findActivity()?.window
    if (window != null && !view.isInEditMode) {
        SideEffect {
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
        }
    }
}

// ============================================================================
// SHAPES
// ============================================================================

val CampusOneShapes = Shapes(
    extraSmall = C1Radius.xs,
    small = C1Radius.sm,
    medium = C1Radius.md,
    large = C1Radius.lg,
    extraLarge = C1Radius.xxl
)

// ============================================================================
// TYPOGRAPHY — Adaptive based on window size
// ============================================================================

/**
 * Create Material3 Typography from adaptive C1Typography.
 */
fun campusTypography(windowSize: C1WindowSize): Typography {
    val c1 = c1Typography(windowSize)
    return Typography(
        displayLarge = c1.displayLarge,
        displayMedium = c1.displayMedium,
        displaySmall = c1.displaySmall,
        headlineLarge = c1.headlineLarge,
        headlineMedium = c1.headlineMedium,
        headlineSmall = c1.headlineSmall,
        titleLarge = c1.titleLarge,
        titleMedium = c1.titleMedium,
        titleSmall = c1.titleSmall,
        bodyLarge = c1.bodyLarge,
        bodyMedium = c1.bodyMedium,
        bodySmall = c1.bodySmall,
        labelLarge = c1.labelLarge,
        labelMedium = c1.labelMedium,
        labelSmall = c1.labelSmall
    )
}

// ============================================================================
// THEME COMPOSABLE
// ============================================================================

@Composable
fun CampusOneTheme(
    windowSize: C1WindowSize = C1WindowSize.COMPACT,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalExtendedColors provides (if (darkTheme) DarkExtendedColors else LightExtendedColors),
        LocalComponentColors provides (if (darkTheme) DarkComponentColors else LightComponentColors),
        LocalGlassColors provides (if (darkTheme) DarkGlassColors else LightGlassColors),
        LocalReducedMotion provides reducedMotion,
        LocalWindowSize provides windowSize,
        LocalSpacing provides spacingFor(windowSize)
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = campusTypography(windowSize),
            shapes = CampusOneShapes
        ) {
            CampusOneSystemBars(darkTheme)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                content()
            }
        }
    }
}

// ============================================================================
// COMPOSITION LOCALS
// ============================================================================

/** Explicit app preference; never follows system dark mode by default. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** Theme-aware semantic colors: success/warning/info pairs and the hairline. */
val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }

/** Convenience accessor for semantic colors inside composables. */
val extendedColors: C1ExtendedColors
    @Composable get() = LocalExtendedColors.current

/** Component-specific colors for consistent theming. */
val LocalComponentColors = staticCompositionLocalOf { LightComponentColors }

/** Convenience accessor for component colors inside composables. */
val componentColors: C1ComponentColors
    @Composable get() = LocalComponentColors.current

/** True when the system asks for reduced motion. */
val LocalReducedMotion = `in`.campusone.app.ui.motion.LocalReducedMotion

/** Window size class for responsive layout decisions. */
val LocalWindowSize = staticCompositionLocalOf { C1WindowSize.COMPACT }

/** Convenience accessor for window size inside composables. */
val windowSize: C1WindowSize
    @Composable get() = LocalWindowSize.current

/** Adaptive spacing for the current window size class. */
val LocalSpacing = staticCompositionLocalOf { spacingFor(C1WindowSize.COMPACT) }

/** Convenience accessor for adaptive spacing inside composables. */
val spacing: C1SpacingValues
    @Composable get() = LocalSpacing.current
