package `in`.campusone.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Home sections have stable identities in both themes. Status colors remain independent. */
enum class HomeSection { TIMETABLE, ATTENDANCE, NOTICES, AGENDA, EVENTS }

data class HomeSectionColors(val surface: Color, val well: Color, val ink: Color, val border: Color)

private val LightHomeColors = mapOf(
    HomeSection.TIMETABLE to HomeSectionColors(Color(0xFFEAF3EB), Color(0xFFD9EADC), Color(0xFF20583E), Color(0xFFC5DCC9)),
    HomeSection.ATTENDANCE to HomeSectionColors(Color(0xFFEDF5F8), Color(0xFFDCECF2), Color(0xFF28586B), Color(0xFFC6DDE6)),
    HomeSection.NOTICES to HomeSectionColors(Color(0xFFFFF6E8), Color(0xFFF7E6C8), Color(0xFF775018), Color(0xFFE8D5B5)),
    HomeSection.AGENDA to HomeSectionColors(Color(0xFFF3EFFA), Color(0xFFE7DFF4), Color(0xFF5F4385), Color(0xFFD9CDEB)),
    HomeSection.EVENTS to HomeSectionColors(Color(0xFFFBEFF1), Color(0xFFF4DDE3), Color(0xFF873F57), Color(0xFFEACBD4))
)

private val DarkHomeColors = mapOf(
    HomeSection.TIMETABLE to HomeSectionColors(Color(0xFF192B21), Color(0xFF274332), Color(0xFFA9D6BC), Color(0xFF355640)),
    HomeSection.ATTENDANCE to HomeSectionColors(Color(0xFF182B32), Color(0xFF24404B), Color(0xFFA9D8E8), Color(0xFF33525F)),
    HomeSection.NOTICES to HomeSectionColors(Color(0xFF302619), Color(0xFF493820), Color(0xFFF2C77F), Color(0xFF614A2B)),
    HomeSection.AGENDA to HomeSectionColors(Color(0xFF292238), Color(0xFF3B3050), Color(0xFFD2BDF4), Color(0xFF514366)),
    HomeSection.EVENTS to HomeSectionColors(Color(0xFF32212A), Color(0xFF49303C), Color(0xFFF0B8CB), Color(0xFF614051))
)

@Composable
fun homeSectionColors(section: HomeSection): HomeSectionColors =
    (if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkHomeColors else LightHomeColors)
        .getValue(section)
