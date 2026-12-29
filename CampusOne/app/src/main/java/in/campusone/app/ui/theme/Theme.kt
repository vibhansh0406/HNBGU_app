package `in`.campusone.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import `in`.campusone.app.DeviceBudget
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
        surfaceBright = Color(0xFF384554),
        surfaceDim = palette.background,
        surfaceContainerLowest = Color(0xFF0B0F15),
        surfaceContainerLow = palette.surface,
        surfaceContainer = Color(0xFF1E2631),
        surfaceContainerHigh = Color(0xFF252F3D),
        surfaceContainerHighest = Color(0xFF303C4C)
    )
}

val LocalNightMode = staticCompositionLocalOf { false }

private val NightExtended = C1ExtendedColors(
    success = Color(0xFF82E0C0),
    onSuccess = Color(0xFF062D28),
    successContainer = Color(0xFF19413C),
    onSuccessContainer = Color(0xFFD4F7EB),
    warning = Color(0xFFF6C887),
    onWarning = Color(0xFF3E2B12),
    warningContainer = Color(0xFF47341E),
    onWarningContainer = Color(0xFFFFE4BC),
    info = Color(0xFFA7CDEF),
    onInfo = Color(0xFF0B2B43),
    infoContainer = Color(0xFF203951),
    onInfoContainer = Color(0xFFD7EBFF),
    hairline = Color(0xFF333E4C),
    divider = Color(0xFF495667),
    scrim = Color(0xCC000000),
    overlay = Color(0xCC000000),
    surfaceTint = Color(0xFF82E0C0),
    brandForeground = Color(0xFF82E0C0)
)

private val NightComponent = C1ComponentColors(
    cardBackground = Color(0xFF191F28),
    cardBorder = Color(0xFF333E4C),
    cardHover = Color(0xFF252F3D),
    cardPressed = Color(0xFF303C4C),
    surfaceElevated = Color(0xFF252F3D),
    surfaceElevatedBorder = Color(0xFF495667),
    inputBackground = Color(0xFF1E2631),
    inputBorder = Color(0xFF7F8EA1),
    inputBorderFocused = Color(0xFF82E0C0),
    inputBorderError = Color(0xFFFFACA6),
    chipBackground = Color(0xFF232C38),
    chipBackgroundSelected = Color(0xFF82E0C0),
    chipContentSelected = Color(0xFF062D28),
    chipBorder = Color(0xFF495667),
    chipBorderSelected = Color(0xFF82E0C0),
    dividerColor = Color(0xFF333E4C),
    skeletonBase = Color(0xFF252F3D),
    skeletonHighlight = Color(0xFF384554),
    badgeBackground = Color(0xFF82E0C0),
    badgeContent = Color(0xFF062D28)
)

private val NightGlass = C1GlassColors(
    auraPrimary = Color(0x2082E0C0),
    auraSecondary = Color(0x16A7CDEF),
    auraWarm = Color(0x12F6C887),
    cardTop = Color(0xF5202936),
    cardBottom = Color(0xF2191F28),
    raisedTop = Color(0xFA293440),
    raisedBottom = Color(0xFA202833),
    subtleTop = Color(0xDE232C38),
    subtleBottom = Color(0xDE181F28),
    navTop = Color(0xFC242D39),
    navBottom = Color(0xFB181F28),
    sheetTop = Color(0xFF232D3A),
    sheetBottom = Color(0xFF191F28),
    fieldFill = Color(0xE6202A38),
    borderTop = Color(0x608596A9),
    borderBottom = Color(0x40425467),
    borderStrong = Color(0x90ACB9C9),
    sheen = Color(0x0DFFFFFF),
    ripple = Color(0x3382E0C0),
    shadow = Color(0x99000000),
    topBar = Color(0xF2191F28),
    pillFill = Color(0xF525493F)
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
    val context = LocalContext.current
    val compact = remember(context) { DeviceBudget.from(context).compact }
    val reducedMotion = rememberReducedMotion() || compact
    // One composition. Change palette under a brief canvas wipe without a bitmap snapshot.
    var visibleNight by remember { mutableStateOf(dark) }
    val cover = remember { Animatable(0f) }
    LaunchedEffect(dark, reducedMotion) {
        if (reducedMotion) {
            visibleNight = dark
            cover.snapTo(0f)
        } else {
            if (visibleNight != dark) {
                cover.animateTo(1f, tween(155))
                visibleNight = dark
            }
            if (cover.value > 0f) cover.animateTo(0f, tween(125))
        }
    }
    val night = if (reducedMotion) dark else visibleNight
    val curtain = if (dark) NightScheme.background else LightColorScheme.background
    val hindi = LocalConfiguration.current.locales[0].language == "hi"
    val typography = remember(windowSize, hindi) { campusTypography(windowSize, hindi) }
    CompositionLocalProvider(
        LocalNightMode provides night,
        LocalExtendedColors provides if (night) NightExtended else LightExtendedColors,
        LocalComponentColors provides if (night) NightComponent else LightComponentColors,
        LocalGlassColors provides if (night) NightGlass else LightGlassColors,
        LocalReducedMotion provides reducedMotion,
        LocalWindowSize provides windowSize
    ) {
        MaterialTheme(
            colorScheme = if (night) NightScheme else LightColorScheme,
            typography = typography,
            shapes = CampusOneShapes
        ) {
            CampusOneSystemBars(night)
            val colors = MaterialTheme.colorScheme
            CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
                Box(Modifier.fillMaxSize().background(colors.background).drawWithContent {
                    drawContent()
                    val fraction = cover.value
                    if (fraction > 0f && !reducedMotion) {
                        val origin = Offset(size.width * .69f, size.height * .14f)
                        val reach = Offset(origin.x, size.height - origin.y).getDistance() + 1f
                        drawCircle(curtain, reach * fraction, origin)
                    }
                }) {
                    content()
                }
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
