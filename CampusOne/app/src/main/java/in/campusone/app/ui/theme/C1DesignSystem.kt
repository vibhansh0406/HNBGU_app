package `in`.campusone.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.campusone.app.R

/** Fixed CampusOne identity green used behind the white C mark in every theme. */
val CampusOneBrandGreen = Color(0xFF1E634B)

/**
 * CampusOne Design System — "Evergreen Studio"
 *
 * A complete, production-grade design language with:
 * - Responsive typography that scales with viewport
 * - Adaptive spacing based on window size class
 * - Semantic color roles with light/dark pairs
 * - Motion standards for transitions and micro-interactions
 * - Breakpoint-driven layout behavior
 */

// ============================================================================
// WINDOW SIZE CLASSES — Responsive breakpoints
// ============================================================================

/**
 * Window size class for responsive layout decisions.
 * Based on actual available width dp, not device assumptions.
 */
enum class C1WindowSize {
    /** Phones in portrait, small foldables. < 600dp width */
    COMPACT,
    /** Large phones portrait, foldables portrait, small tablets. 600-840dp */
    MEDIUM,
    /** Tablets portrait, foldables landscape. 840-1200dp */
    LARGE,
    /** Tablets landscape, desktop, large foldables. > 1200dp */
    EXPANDED
}

object C1Breakpoint {
    val compact = 600.dp
    val medium = 840.dp
    val expanded = 1200.dp
}

/**
 * Convert width dp to window size class.
 */
fun C1WindowSize.fromWidthDp(widthDp: Dp): C1WindowSize {
    val w = widthDp.value
    return when {
        w < 600f -> C1WindowSize.COMPACT
        w < 840f -> C1WindowSize.MEDIUM
        w < 1200f -> C1WindowSize.LARGE
        else -> C1WindowSize.EXPANDED
    }
}

// ============================================================================
// SPACING SYSTEM — 4dp base, adaptive multipliers
// ============================================================================

object C1Spacing {
    val none = 0.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val xxxxl = 40.dp
    val xxxxxl = 48.dp
    val xxxxxx = 64.dp

    /** Adaptive horizontal padding based on window size. */
    fun pagePadding(windowSize: C1WindowSize): Dp = when (windowSize) {
        C1WindowSize.COMPACT -> 16.dp
        C1WindowSize.MEDIUM -> 20.dp
        C1WindowSize.LARGE -> 28.dp
        C1WindowSize.EXPANDED -> 40.dp
    }

    /** Adaptive section gap based on window size. */
    fun sectionGap(windowSize: C1WindowSize): Dp = when (windowSize) {
        C1WindowSize.COMPACT -> 16.dp
        C1WindowSize.MEDIUM -> 20.dp
        C1WindowSize.LARGE -> 28.dp
        C1WindowSize.EXPANDED -> 36.dp
    }

    /** Adaptive card gap based on window size. */
    fun cardGap(windowSize: C1WindowSize): Dp = when (windowSize) {
        C1WindowSize.COMPACT -> 12.dp
        C1WindowSize.MEDIUM -> 16.dp
        C1WindowSize.LARGE -> 20.dp
        C1WindowSize.EXPANDED -> 24.dp
    }

    /** Number of grid columns based on window size. */
    fun gridColumns(windowSize: C1WindowSize): Int = when (windowSize) {
        C1WindowSize.COMPACT -> 1
        C1WindowSize.MEDIUM -> 2
        C1WindowSize.LARGE -> 3
        C1WindowSize.EXPANDED -> 4
    }

    /** Grid item width based on window size and column count. */
    fun gridItemWidth(windowSize: C1WindowSize, totalWidth: Dp): Dp {
        val cols = gridColumns(windowSize)
        val gap = cardGap(windowSize) * (cols - 1)
        val padding = pagePadding(windowSize) * 2
        return (totalWidth - padding - gap) / cols
    }
}

@Immutable
data class C1SpacingValues(
    val halfStep: Dp,
    val component: Dp,
    val screenHorizontal: Dp,
    val section: Dp,
    val card: Dp,
    val maxContentWidth: Dp
)

fun spacingFor(windowSize: C1WindowSize): C1SpacingValues = when (windowSize) {
    C1WindowSize.COMPACT -> C1SpacingValues(
        halfStep = 4.dp, component = 8.dp, screenHorizontal = 16.dp, section = 16.dp, card = 16.dp, maxContentWidth = 1120.dp
    )
    C1WindowSize.MEDIUM -> C1SpacingValues(
        halfStep = 4.dp, component = 8.dp, screenHorizontal = 24.dp, section = 24.dp, card = 16.dp, maxContentWidth = 1120.dp
    )
    C1WindowSize.LARGE -> C1SpacingValues(
        halfStep = 4.dp, component = 8.dp, screenHorizontal = 32.dp, section = 32.dp, card = 24.dp, maxContentWidth = 1120.dp
    )
    C1WindowSize.EXPANDED -> C1SpacingValues(
        halfStep = 4.dp, component = 8.dp, screenHorizontal = 32.dp, section = 32.dp, card = 24.dp, maxContentWidth = 1120.dp
    )
}

// ============================================================================
// RADIUS — Component-specific corner radii
// ============================================================================

object C1Radius {
    val none = RoundedCornerShape(0.dp)
    val xs = RoundedCornerShape(8.dp)
    val sm = RoundedCornerShape(12.dp)
    val md = RoundedCornerShape(16.dp)
    val lg = RoundedCornerShape(20.dp)
    val xl = RoundedCornerShape(24.dp)
    val xxl = RoundedCornerShape(24.dp)
    val pill = RoundedCornerShape(50)
    val circle = RoundedCornerShape(50)

    /** Grouping surfaces: cards, sheets and list containers. */
    val card = RoundedCornerShape(16.dp)

    /** Interactive controls: buttons, inputs and dropdown surfaces. */
    val control = RoundedCornerShape(12.dp)

    /** Small icon/monogram tiles inside list rows. */
    val tile = RoundedCornerShape(10.dp)
}

// ============================================================================
// ELEVATION — Flat-first, shadows only for floating elements
// ============================================================================

object C1Elevation {
    val flat = 0.dp
    val level1 = 1.dp
    val level2 = 4.dp
    val level3 = 8.dp
    val level4 = 16.dp
    val floating = 24.dp
}

// ============================================================================
// ICON SIZES
// ============================================================================

object C1IconSize {
    val inline = 16.dp
    val small = 20.dp
    val standard = 24.dp
    val large = 32.dp
    val xl = 40.dp
    val xxl = 48.dp
}

// ============================================================================
// MOTION — Spring and ease curves
// ============================================================================

object C1Motion {
    val instantMillis = 80
    val fastMillis = 150
    val normalMillis = 250
    val slowMillis = 400
    val slowerMillis = 600
    val emphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val standardEasing = CubicBezierEasing(0.2f, 0f, 0.2f, 1f)
    val decelerateEasing = CubicBezierEasing(0f, 0f, 0.2f, 1f)
    val accelerateEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val bounceEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1.0f)
    val gentleEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f)
    val premiumEasing = CubicBezierEasing(0.23f, 1.0f, 0.32f, 1.0f)

    val pressScale = 0.97f
    val pressScaleStrong = 0.94f

    // Spring animations for premium feel
    val springDampingRatio = Spring.DampingRatioNoBouncy
    val springStiffness = Spring.StiffnessMedium
    val springFastStiffness = Spring.StiffnessHigh
    val springSlowStiffness = Spring.StiffnessLow
    val pressSpringDamping = 0.72f
    val pressSpringStiffness = 720f
    val settleSpringDamping = 0.82f
    val settleSpringStiffness = 420f
}

// ============================================================================
// BORDER
// ============================================================================

object C1Border {
    val hairline = 0.5.dp
    val thin = 1.dp
    val emphasis = 1.5.dp
    val focus = 2.dp
}

// ============================================================================
// HEIGHTS — Touch targets and component heights
// ============================================================================

object C1Height {
    val touch = 48.dp
    val button = 48.dp
    val buttonSmall = 40.dp
    val buttonLarge = 56.dp
    val field = 56.dp
    val chip = 32.dp
    val listRow = 56.dp
    val listRowCompact = 48.dp
    val navBar = 80.dp
    val topBar = 64.dp
    val bottomSheetHandle = 4.dp
}

val C1TouchTarget: Dp = 48.dp

/**
 * Button height based on size variant.
 */
fun C1ButtonHeight(size: C1ButtonSize): Dp = when (size) {
    C1ButtonSize.SMALL -> 40.dp
    C1ButtonSize.MEDIUM -> 48.dp
    C1ButtonSize.LARGE -> 56.dp
}

/**
 * Button horizontal padding based on size variant.
 */
fun C1ButtonPadding(size: C1ButtonSize): Dp = when (size) {
    C1ButtonSize.SMALL -> 16.dp
    C1ButtonSize.MEDIUM -> 24.dp
    C1ButtonSize.LARGE -> 32.dp
}

// ============================================================================
// STATE OPACITIES
// ============================================================================

object C1State {
    const val pressedAlpha = 0.08f
    const val selectedAlpha = 0.10f
    const val disabledAlpha = 0.38f
    const val hoverAlpha = 0.04f
    const val focusAlpha = 0.12f
}

// ============================================================================
// SEMANTIC COLORS — Light & Dark
// ============================================================================

@Immutable
data class C1SemanticColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val background: Color,
    val onBackground: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val inverseSurface: Color,
    val inverseOnSurface: Color,
    val inversePrimary: Color,
    val surfaceTint: Color,
    val scrim: Color
)

val LightSemanticColors = C1SemanticColors(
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
    outline = Color(0xFFCED7CE),
    outlineVariant = Color(0xFFE2E8E1),
    inverseSurface = Color(0xFF17231F),
    inverseOnSurface = Color(0xFFF6F7F2),
    inversePrimary = Color(0xFFA9D6BC),
    surfaceTint = Color(0xFF1E634B),
    scrim = Color(0x99000000)
)

val DarkSemanticColors = C1SemanticColors(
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
    outline = Color(0xFF71877A),
    outlineVariant = Color(0xFF2A3A30),
    inverseSurface = Color(0xFFE3EDE5),
    inverseOnSurface = Color(0xFF1A2A21),
    inversePrimary = Color(0xFF1E634B),
    surfaceTint = Color(0xFF9BD3B5),
    scrim = Color(0xCC000000)
)

// ============================================================================
// EXTENDED COLORS — Semantic roles beyond Material3 ColorScheme
// ============================================================================

@Immutable
data class C1ExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val hairline: Color,
    val divider: Color,
    val scrim: Color,
    val overlay: Color,
    val surfaceTint: Color,
    val brandForeground: Color
)

val LightExtendedColors = C1ExtendedColors(
    success = Color(0xFF286B4E),
    onSuccess = Color.White,
    successContainer = Color(0xFFDCECE1),
    onSuccessContainer = Color(0xFF173D2D),
    warning = Color(0xFF9C641F),
    onWarning = Color.White,
    warningContainer = Color(0xFFF5EAD5),
    onWarningContainer = Color(0xFF513516),
    info = Color(0xFF367F8D),
    onInfo = Color.White,
    infoContainer = Color(0xFFDDEEF0),
    onInfoContainer = Color(0xFF1B4046),
    hairline = Color(0xFFE2E8E1),
    divider = Color(0xFFCED7CE),
    scrim = Color(0x99000000),
    overlay = Color(0xCC000000),
    surfaceTint = Color(0xFF1E634B),
    brandForeground = Color(0xFF1E634B)
)

val DarkExtendedColors = C1ExtendedColors(
    success = Color(0xFF8FD3AE),
    onSuccess = Color(0xFF0E2A1D),
    successContainer = Color(0xFF1B3B2B),
    onSuccessContainer = Color(0xFFC9E8D6),
    warning = Color(0xFFE2B277),
    onWarning = Color(0xFF3A2410),
    warningContainer = Color(0xFF3B2C18),
    onWarningContainer = Color(0xFFF2D9B4),
    info = Color(0xFF9CCBD4),
    onInfo = Color(0xFF0F3037),
    infoContainer = Color(0xFF18343A),
    onInfoContainer = Color(0xFFCDE9EE),
    hairline = Color(0xFF263A2E),
    divider = Color(0xFF2E4638),
    scrim = Color(0xCC000000),
    overlay = Color(0xE6000000),
    surfaceTint = Color(0xFF9BD3B5),
    brandForeground = Color(0xFF6FCF97)
)

// ============================================================================
// COMPONENT COLORS
// ============================================================================

@Immutable
data class C1ComponentColors(
    val cardBackground: Color,
    val cardBorder: Color,
    val cardHover: Color,
    val cardPressed: Color,
    val surfaceElevated: Color,
    val surfaceElevatedBorder: Color,
    val inputBackground: Color,
    val inputBorder: Color,
    val inputBorderFocused: Color,
    val inputBorderError: Color,
    val chipBackground: Color,
    val chipBackgroundSelected: Color,
    val chipContentSelected: Color,
    val chipBorder: Color,
    val chipBorderSelected: Color,
    val dividerColor: Color,
    val skeletonBase: Color,
    val skeletonHighlight: Color,
    val badgeBackground: Color,
    val badgeContent: Color
)

val LightComponentColors = C1ComponentColors(
    cardBackground = Color.White,
    cardBorder = Color(0xFFE2E8E1),
    cardHover = Color(0xFFF2F4EF),
    cardPressed = Color(0xFFEDF1EA),
    surfaceElevated = Color.White,
    surfaceElevatedBorder = Color(0xFFCED7CE),
    inputBackground = Color.White,
    inputBorder = Color(0xFFCED7CE),
    inputBorderFocused = Color(0xFF1E634B),
    inputBorderError = Color(0xFFB42318),
    chipBackground = Color(0xFFEAF0E9),
    chipBackgroundSelected = Color(0xFF1E634B),
    chipContentSelected = Color.White,
    chipBorder = Color(0xFFCED7CE),
    chipBorderSelected = Color(0xFF1E634B),
    dividerColor = Color(0xFFE2E8E1),
    skeletonBase = Color(0xFFEDF1EA),
    skeletonHighlight = Color(0xFFF6F7F2),
    badgeBackground = Color(0xFF1E634B),
    badgeContent = Color.White
)

val DarkComponentColors = C1ComponentColors(
    cardBackground = Color(0xFF16241C),
    cardBorder = Color(0x33FFFFFF),
    cardHover = Color(0xFF1E3025),
    cardPressed = Color(0xFF22362A),
    surfaceElevated = Color(0xFF1B2A21),
    surfaceElevatedBorder = Color(0x3DFFFFFF),
    inputBackground = Color(0xFF0D1711),
    inputBorder = Color(0xFF71877A),
    inputBorderFocused = Color(0xFF9BD3B5),
    inputBorderError = Color(0xFFFF8A7A),
    chipBackground = Color(0xFF1B2B21),
    chipBackgroundSelected = Color(0xFF2E6B52),
    chipContentSelected = Color.White,
    chipBorder = Color(0x33FFFFFF),
    chipBorderSelected = Color(0x804E9C78),
    dividerColor = Color(0xFF263A2E),
    skeletonBase = Color(0xFF1B2A21),
    skeletonHighlight = Color(0xFF24382B),
    badgeBackground = Color(0xFF2E6B52),
    badgeContent = Color.White
)

// ============================================================================
// TYPOGRAPHY — Fluid, adaptive scale
// ============================================================================

@Immutable
data class C1Typography(
    val displayLarge: androidx.compose.ui.text.TextStyle,
    val displayMedium: androidx.compose.ui.text.TextStyle,
    val displaySmall: androidx.compose.ui.text.TextStyle,
    val headlineLarge: androidx.compose.ui.text.TextStyle,
    val headlineMedium: androidx.compose.ui.text.TextStyle,
    val headlineSmall: androidx.compose.ui.text.TextStyle,
    val titleLarge: androidx.compose.ui.text.TextStyle,
    val titleMedium: androidx.compose.ui.text.TextStyle,
    val titleSmall: androidx.compose.ui.text.TextStyle,
    val bodyLarge: androidx.compose.ui.text.TextStyle,
    val bodyMedium: androidx.compose.ui.text.TextStyle,
    val bodySmall: androidx.compose.ui.text.TextStyle,
    val labelLarge: androidx.compose.ui.text.TextStyle,
    val labelMedium: androidx.compose.ui.text.TextStyle,
    val labelSmall: androidx.compose.ui.text.TextStyle
)

private fun c1Type(
    family: FontFamily,
    weight: FontWeight,
    size: Int,
    lineHeight: Int,
    tracking: Double = 0.0
): TextStyle = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.sp
)

/**
 * Adaptive typography based on window size.
 * On larger screens, headings scale up slightly; body text stays readable.
 */
fun c1Typography(windowSize: C1WindowSize): C1Typography {
    val scale = when (windowSize) {
        C1WindowSize.COMPACT -> 1.0f
        C1WindowSize.MEDIUM -> 1.05f
        C1WindowSize.LARGE -> 1.1f
        C1WindowSize.EXPANDED -> 1.15f
    }

    fun scaled(size: Int): Int = (size * scale).toInt().coerceAtLeast(12)

    return C1Typography(
        displayLarge = c1Type(CampusOneDisplayFamily, FontWeight.Bold, scaled(48), scaled(54), -1.4),
        displayMedium = c1Type(CampusOneDisplayFamily, FontWeight.Bold, scaled(39), scaled(46), -1.0),
        displaySmall = c1Type(CampusOneDisplayFamily, FontWeight.Bold, scaled(33), scaled(40), -0.8),
        headlineLarge = c1Type(CampusOneDisplayFamily, FontWeight.Bold, scaled(28), scaled(36), -0.6),
        headlineMedium = c1Type(CampusOneDisplayFamily, FontWeight.SemiBold, scaled(25), scaled(32), -0.4),
        headlineSmall = c1Type(CampusOneDisplayFamily, FontWeight.SemiBold, scaled(22), scaled(29), -0.3),
        titleLarge = c1Type(CampusOneDisplayFamily, FontWeight.SemiBold, scaled(20), scaled(26), -0.2),
        titleMedium = c1Type(CampusOneTextFamily, FontWeight.SemiBold, scaled(15), scaled(22), -0.1),
        titleSmall = c1Type(CampusOneTextFamily, FontWeight.SemiBold, scaled(13), scaled(19), -0.1),
        bodyLarge = c1Type(CampusOneTextFamily, FontWeight.Normal, scaled(15), scaled(23), -0.1),
        bodyMedium = c1Type(CampusOneTextFamily, FontWeight.Normal, scaled(13), scaled(20), 0.0),
        bodySmall = c1Type(CampusOneTextFamily, FontWeight.Normal, scaled(12), scaled(18), 0.0),
        labelLarge = c1Type(CampusOneTextFamily, FontWeight.SemiBold, scaled(14), scaled(20), 0.0),
        labelMedium = c1Type(CampusOneTextFamily, FontWeight.Medium, scaled(12), scaled(16), 0.1),
        labelSmall = c1Type(CampusOneTextFamily, FontWeight.Medium, scaled(11), scaled(14), 0.2)
    )
}

// ============================================================================
// COMPONENT STYLE VARIANTS
// ============================================================================

enum class C1ButtonIntent {
    PRIMARY, TONAL, OUTLINED, DANGER, GHOST
}

enum class C1ButtonSize {
    SMALL, MEDIUM, LARGE
}

enum class C1CardVariant {
    FLAT, ELEVATED, BORDERED, FILLED
}

@Immutable
data class C1ZIndex(
    val base: Int = 0,
    val content: Int = 10,
    val dropdown: Int = 100,
    val sticky: Int = 200,
    val modal: Int = 1000,
    val toast: Int = 1100,
    val tooltip: Int = 1200
)

// ============================================================================
// ADAPTIVE HELPERS
// ============================================================================

/**
 * Adaptive content width based on window size.
 * Prevents content from stretching too wide on large screens.
 */
fun C1MaxContentWidth(windowSize: C1WindowSize): Dp = when (windowSize) {
    C1WindowSize.COMPACT -> Dp(Float.MAX_VALUE)
    C1WindowSize.MEDIUM -> Dp(Float.MAX_VALUE)
    C1WindowSize.LARGE -> 900.dp
    C1WindowSize.EXPANDED -> 1200.dp
}

/**
 * Adaptive horizontal padding for content that should be constrained.
 */
fun C1ContentPadding(windowSize: C1WindowSize): Dp = when (windowSize) {
    C1WindowSize.COMPACT -> 16.dp
    C1WindowSize.MEDIUM -> 20.dp
    C1WindowSize.LARGE -> 32.dp
    C1WindowSize.EXPANDED -> 48.dp
}