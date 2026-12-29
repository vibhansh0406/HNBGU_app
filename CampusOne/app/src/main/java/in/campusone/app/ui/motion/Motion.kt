package `in`.campusone.app.ui.motion

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * CampusOne motion language, v2.
 *
 * Rules (also in DESIGN.md):
 *  1. Spatial motion (position, size, scale) uses springs with a little overshoot.
 *  2. Effects (alpha, colour) never overshoot.
 *  3. Motion answers a touch, a state change, or one orchestrated moment per session.
 *     No per-card fade-slide cascades, no idle loops except "live" indicators.
 */
object C1Springs {
    /** Things that move or resize. Small overshoot reads as alive, not wobbly. */
    fun <T> spatial(): SpringSpec<T> =
        spring<T>(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)

    /** Indicators and toggles that should land quickly. */
    fun <T> snappy(): SpringSpec<T> =
        spring<T>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)

    /** Alpha and colour. Never overshoots. */
    fun <T> effects(): SpringSpec<T> =
        spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)

    /** Press and release rebound. */
    fun <T> press(): SpringSpec<T> =
        spring<T>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
}

/** True when the user turned system animations off. Gate decorative loops with this. */
val LocalReducedMotion = compositionLocalOf { false }

@Composable
fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun readScale() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    val reduced = remember(resolver) { mutableStateOf(readScale()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced.value = readScale() }
        }
        val setting = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        resolver.registerContentObserver(setting, false, observer)
        reduced.value = readScale()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced.value
}

/** Two haptic levels so screens do not pick raw HapticFeedbackType values. */
class C1Haptics internal constructor(private val feedback: HapticFeedback) {
    /** Light tick: selection changes, steppers, tab switches. */
    fun tick() = feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    /** Firmer: a saved or confirmed action (attendance marked, RSVP sent). */
    fun confirm() = feedback.performHapticFeedback(HapticFeedbackType.LongPress)
}

@Composable
fun rememberC1Haptics(): C1Haptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { C1Haptics(feedback) }
}

/** Remembers which entrances already played in this process so tab returns stay calm. */
internal object EntranceGate {
    private val played = HashSet<String>()
    fun hasPlayed(key: String): Boolean = key in played
    fun markPlayed(key: String) { played += key }
}
