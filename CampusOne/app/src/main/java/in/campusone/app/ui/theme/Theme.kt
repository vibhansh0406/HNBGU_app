package `in`.campusone.app.ui.theme

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.remember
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
    background = Color(0xFFF6F7F2),
    onBackground = Color(0xFF17231F),
    surface = Color.White,
    onSurface = Color(0xFF17231F),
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

private val NightScheme = DarkSemanticColors.let { palette ->
    LightColorScheme.copy(
        primary = palette.primary,
        onPrimary = palette.onPrimary,
        primaryContainer = palette.primaryContainer,
        onPrimaryContainer = palette.onPrimaryContainer,
        secondary = palette.secondary,
        onSecondary = palette.onSecondary,
        secondaryContainer = palette.secondaryContainer,
        onSecondaryContainer = palette.onSecondaryContainer,
        tertiary = palette.tertiary,
        onTertiary = palette.onTertiary,
        tertiaryContainer = palette.tertiaryContainer,
        onTertiaryContainer = palette.onTertiaryContainer,
        error = palette.error,
        onError = palette.onError,
        errorContainer = palette.errorContainer,
        onErrorContainer = palette.onErrorContainer,
        background = palette.background,
        onBackground = palette.onBackground,
        surface = palette.surface,
        onSurface = palette.onSurface,
        surfaceVariant = palette.surfaceVariant,
        onSurfaceVariant = palette.onSurfaceVariant,
        outline = palette.outline,
        outlineVariant = palette.outlineVariant,
        inverseSurface = palette.inverseSurface,
        inverseOnSurface = palette.inverseOnSurface,
        inversePrimary = palette.inversePrimary,
        surfaceTint = palette.surfaceTint,
        scrim = palette.scrim,
        surfaceBright = Color(0xFF34463D),
        surfaceDim = palette.background,
        surfaceContainerLowest = Color(0xFF080F0C),
        surfaceContainerLow = palette.surface,
        surfaceContainer = Color(0xFF17241D),
        surfaceContainerHigh = Color(0xFF203128),
        surfaceContainerHighest = Color(0xFF2B3E34)
    )
}

val LocalNightMode = staticCompositionLocalOf { false }

private val NightExtended = C1ExtendedColors(
    success = Color(0xFF9BD3B5),
    onSuccess = Color(0xFF0C2A1D),
    successContainer = Color(0xFF22452F),
    onSuccessContainer = Color(0xFFD6EDE0),
    warning = Color(0xFFF3C980),
    onWarning = Color(0xFF382300),
    warningContainer = Color(0xFF4B3315),
    onWarningContainer = Color(0xFFFFE4B6),
    info = Color(0xFFA9D7E4),
    onInfo = Color(0xFF0E2C34),
    infoContainer = Color(0xFF1D3A3F),
    onInfoContainer = Color(0xFFD4E8ED),
    hairline = Color(0xFF304239),
    divider = Color(0xFF42564B),
    scrim = Color(0xCC000000),
    overlay = Color(0xCC000000),
    surfaceTint = Color(0xFF9BD3B5),
    brandForeground = Color(0xFF9BD3B5)
)

private val NightComponent = C1ComponentColors(
    cardBackground = Color(0xFF121C16),
    cardBorder = Color(0xFF304239),
    cardHover = Color(0xFF203128),
    cardPressed = Color(0xFF2B3E34),
    surfaceElevated = Color(0xFF203128),
    surfaceElevatedBorder = Color(0xFF42564B),
    inputBackground = Color(0xFF17241D),
    inputBorder = Color(0xFF71887B),
    inputBorderFocused = Color(0xFF9BD3B5),
    inputBorderError = Color(0xFFFF8A7A),
    chipBackground = Color(0xFF1B2A21),
    chipBackgroundSelected = Color(0xFF9BD3B5),
    chipContentSelected = Color(0xFF0C2A1D),
    chipBorder = Color(0xFF42564B),
    chipBorderSelected = Color(0xFF9BD3B5),
    dividerColor = Color(0xFF304239),
    skeletonBase = Color(0xFF203128),
    skeletonHighlight = Color(0xFF34463D),
    badgeBackground = Color(0xFF9BD3B5),
    badgeContent = Color(0xFF0C2A1D)
)

private val NightGlass = C1GlassColors(
    auraPrimary = Color(0x209BD3B5),
    auraSecondary = Color(0x16A9CDD6),
    auraWarm = Color(0x12E7BD8A),
    cardTop = Color(0xF51C2C24),
    cardBottom = Color(0xF213201A),
    raisedTop = Color(0xFA25392F),
    raisedBottom = Color(0xFA192A21),
    subtleTop = Color(0xDE1B2A21),
    subtleBottom = Color(0xDE132119),
    navTop = Color(0xFC20342B),
    navBottom = Color(0xFB132119),
    sheetTop = Color(0xFF21352B),
    sheetBottom = Color(0xFF14231C),
    fieldFill = Color(0xE61C2F25),
    borderTop = Color(0x60688373),
    borderBottom = Color(0x40394F43),
    borderStrong = Color(0x908CA698),
    sheen = Color(0x0DFFFFFF),
    ripple = Color(0x339BD3B5),
    shadow = Color(0x99000000),
    topBar = Color(0xF2121C16),
    pillFill = Color(0xF52B4436)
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
private fun CampusOneSystemBars(dark: Boolean) {
    val view = LocalView.current
    val window = LocalContext.current.findActivity()?.window
    if (window != null && !view.isInEditMode) {
        SideEffect {
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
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
fun campusTypography(windowSize: C1WindowSize, hindi: Boolean = false): Typography {
    val c1 = c1Typography(windowSize)
    fun script(style: androidx.compose.ui.text.TextStyle) =
        if (hindi) style.copy(fontFamily = CampusOneHindiFamily, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified)
        else style
    return Typography(
        displayLarge = script(c1.displayLarge),
        displayMedium = script(c1.displayMedium),
        displaySmall = script(c1.displaySmall),
        headlineLarge = script(c1.headlineLarge),
        headlineMedium = script(c1.headlineMedium),
        headlineSmall = script(c1.headlineSmall),
        titleLarge = script(c1.titleLarge),
        titleMedium = script(c1.titleMedium),
        titleSmall = script(c1.titleSmall),
        bodyLarge = script(c1.bodyLarge),
        bodyMedium = script(c1.bodyMedium),
        bodySmall = script(c1.bodySmall),
        labelLarge = script(c1.labelLarge),
        labelMedium = script(c1.labelMedium),
        labelSmall = script(c1.labelSmall)
    )
}

// ============================================================================
// THEME COMPOSABLE
// ============================================================================

@Composable
fun CampusOneTheme(
    windowSize: C1WindowSize = C1WindowSize.COMPACT,
    dark: Boolean = false,
    content: @Composable () -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val hindi = LocalConfiguration.current.locales[0].language == "hi"
    val typography = remember(windowSize, hindi) { campusTypography(windowSize, hindi) }
    CompositionLocalProvider(
        LocalNightMode provides dark,
        LocalExtendedColors provides if (dark) NightExtended else LightExtendedColors,
        LocalComponentColors provides if (dark) NightComponent else LightComponentColors,
        LocalGlassColors provides if (dark) NightGlass else LightGlassColors,
        LocalReducedMotion provides reducedMotion,
        LocalWindowSize provides windowSize
    ) {
        MaterialTheme(
            colorScheme = if (dark) NightScheme else LightColorScheme,
            typography = typography,
            shapes = CampusOneShapes
        ) {
            CampusOneSystemBars(dark)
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
