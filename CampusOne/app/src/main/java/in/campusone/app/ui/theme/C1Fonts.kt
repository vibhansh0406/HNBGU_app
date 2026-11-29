@file:OptIn(ExperimentalTextApi::class)

package `in`.campusone.app.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import `in`.campusone.app.R

/**
 * Variable fonts with the weight axis pinned per entry. Pinning is harmless if the
 * default already works and guarantees real 500/600/700/800 instances if it does not.
 * ExtraBold was missing before; AttendanceRing and headline numbers already ask for it.
 *
 * DELETE the old CampusOneDisplayFamily / CampusOneTextFamily from C1DesignSystem.kt
 * (the two `FontFamily(...)` blocks around line 499-511) so names do not clash.
 */
private val weights = listOf(
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.SemiBold,
    FontWeight.Bold,
    FontWeight.ExtraBold
)

private fun variableFamily(resId: Int): FontFamily = FontFamily(
    weights.map { w ->
        Font(
            resId = resId,
            weight = w,
            variationSettings = FontVariation.Settings(FontVariation.weight(w.weight))
        )
    }
)

val CampusOneDisplayFamily: FontFamily = variableFamily(R.font.manrope_variable)
val CampusOneTextFamily: FontFamily = variableFamily(R.font.inter_variable)
