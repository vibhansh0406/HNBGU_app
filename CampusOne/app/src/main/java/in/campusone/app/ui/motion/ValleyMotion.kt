package `in`.campusone.app.ui.motion

/** Normalised time, shared by the camera, title masks and hand-drawn sky. */
internal object ValleyMotion {
    fun beat(time: Float, start: Float, end: Float): Float {
        val x = ((time - start) / (end - start)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    /** A single pull-back. Distant ridges cover less ground than the near bank. */
    fun zoom(time: Float, depth: Float, portrait: Boolean): Float {
        val left = 1f - beat(time, 0f, .9f)
        return 1f + depth * left * left * if (portrait) .88f else .075f
    }

    fun scrollOffset(pixels: Int, height: Float, depth: Float): Float =
        pixels.toFloat().coerceIn(0f, height) * (1f - depth) * .22f

    fun playIntro(seen: Boolean, reduced: Boolean, replay: Boolean) =
        !reduced && (!seen || replay)
}
