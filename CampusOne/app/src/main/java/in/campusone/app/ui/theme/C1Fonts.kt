@file:OptIn(ExperimentalTextApi::class)

package `in`.campusone.app.ui.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import `in`.campusone.app.R

// Inter and Noto keep their weight axis across text sizes.
private val weights = listOf(
    FontWeight.Normal,
    FontWeight.Medium,
    FontWeight.Bold,
    FontWeight.SemiBold,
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

// Manrope defaults to 200 when a renderer drops the variable axis. Bundle the two
// display weights from the same OFL face for consistent headings and class times.
val CampusOneDisplayFamily: FontFamily = FontFamily(
    Font(R.font.manrope_600, weight = FontWeight.SemiBold),
    Font(R.font.manrope_700, weight = FontWeight.Bold)
)

val CampusOneTextFamily: FontFamily = variableFamily(R.font.inter_variable)

internal val CampusOneHindiFamily: FontFamily = variableFamily(R.font.noto_sans_devanagari_variable)
