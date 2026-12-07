package `in`.campusone.app.ui.components

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.semantics.Role

/** One tap per this many milliseconds. Stops double-submits (post twice, pay twice, delete twice). */
const val C1_DEFAULT_DEBOUNCE_MILLIS = 400L

/** Pure rule behind [rememberDebouncedClick], kept separate so it is unit-tested on the JVM. */
internal fun shouldFireClick(now: Long, lastFiredAt: Long, debounceMillis: Long): Boolean =
    lastFiredAt == 0L || (now - lastFiredAt) !in 0L until debounceMillis

/**
 * Returns a click handler that ignores taps arriving within [debounceMillis] of the last accepted one.
 * Always calls the LATEST [onClick], so it never goes stale across recompositions.
 */
@Composable
fun rememberDebouncedClick(
    onClick: () -> Unit,
    debounceMillis: Long = C1_DEFAULT_DEBOUNCE_MILLIS
): () -> Unit {
    val latest = rememberUpdatedState(onClick)
    val lastFiredAt = remember { LongArray(1) }
    return remember(debounceMillis) {
        {
            val now = SystemClock.elapsedRealtime()
            if (shouldFireClick(now, lastFiredAt[0], debounceMillis)) {
                lastFiredAt[0] = now
                latest.value.invoke()
            }
        }
    }
}

/**
 * The one way to make a custom surface tappable: bounded ripple, button role for TalkBack,
 * and tap debounce. Use this instead of a bare `Modifier.clickable`.
 */
fun Modifier.c1Clickable(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    debounceMillis: Long = C1_DEFAULT_DEBOUNCE_MILLIS,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val safeClick = rememberDebouncedClick(onClick, debounceMillis)
    clickable(
        interactionSource = interactionSource,
        indication = ripple(),
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = safeClick
    )
}
