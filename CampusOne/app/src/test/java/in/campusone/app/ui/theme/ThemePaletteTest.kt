package `in`.campusone.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val l1 = a.luminance()
        val l2 = b.luminance()
        return (maxOf(l1, l2) + 0.05f) / (minOf(l1, l2) + 0.05f)
    }

    @Test fun darkTextAndStatusColorsHaveReadableContrast() {
        val scheme = DarkColorScheme
        val semantic = DarkExtendedColors
        val pairs = listOf(
            scheme.background to scheme.onBackground,
            scheme.surface to scheme.onSurface,
            scheme.surfaceVariant to scheme.onSurfaceVariant,
            scheme.primary to scheme.onPrimary,
            scheme.primaryContainer to scheme.onPrimaryContainer,
            scheme.secondary to scheme.onSecondary,
            scheme.secondaryContainer to scheme.onSecondaryContainer,
            scheme.tertiary to scheme.onTertiary,
            scheme.tertiaryContainer to scheme.onTertiaryContainer,
            scheme.error to scheme.onError,
            scheme.errorContainer to scheme.onErrorContainer,
            semantic.successContainer to semantic.onSuccessContainer,
            semantic.warningContainer to semantic.onWarningContainer,
            semantic.infoContainer to semantic.onInfoContainer,
            DarkComponentColors.chipBackgroundSelected to DarkComponentColors.chipContentSelected,
            CampusOneBrandGreen to Color.White
        )
        pairs.forEach { (bg, fg) ->
            assertTrue("Low text contrast: ${contrast(bg, fg)}", contrast(bg, fg) >= 4.5f)
        }
    }

    @Test fun darkInputAndOutlineRemainDistinguishable() {
        assertTrue(contrast(DarkComponentColors.inputBackground, DarkComponentColors.inputBorder) >= 3f)
        assertTrue(contrast(DarkColorScheme.surface, DarkColorScheme.outline) >= 3f)
    }
}
