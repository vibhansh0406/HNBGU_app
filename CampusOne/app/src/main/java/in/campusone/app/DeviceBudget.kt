package `in`.campusone.app

import android.app.ActivityManager
import android.content.Context

/** No disk queries on the composition thread. Explicit downloads stay user-controlled. */
internal data class DeviceBudget(val compact: Boolean) {
    val memoryBytes get() = (if (compact) 6 else 16) * 1024 * 1024
    val diskBytes get() = (if (compact) 12L else 36L) * 1024 * 1024

    companion object {
        const val FREE_RESERVE = 256L * 1024 * 1024
        fun from(context: Context): DeviceBudget {
            val activity = context.getSystemService(ActivityManager::class.java)
            return choose(BuildConfig.BUILD_TYPE == "lite", activity?.isLowRamDevice == true, activity?.memoryClass)
        }

        fun choose(lite: Boolean, lowRam: Boolean, heapMb: Int?) =
            DeviceBudget(lite || lowRam || (heapMb != null && heapMb in 1..128))
    }
}
