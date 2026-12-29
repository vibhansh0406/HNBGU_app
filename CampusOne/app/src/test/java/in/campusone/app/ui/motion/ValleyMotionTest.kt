package `in`.campusone.app.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValleyMotionTest {
    @Test fun firstVisitAndExplicitReplayOnly() {
        assertTrue(ValleyMotion.playIntro(false, false, false))
        assertFalse(ValleyMotion.playIntro(true, false, false))
        assertTrue(ValleyMotion.playIntro(true, false, true))
        assertFalse(ValleyMotion.playIntro(false, true, false))
        assertFalse(ValleyMotion.playIntro(true, true, true))
    }

    @Test fun cameraStopsOnTheApprovedArtworkWithoutOvershoot() {
        for (portrait in listOf(true, false)) {
            var last = Float.MAX_VALUE
            for (frame in 0..120) {
                val t = frame / 100f
                val front = ValleyMotion.zoom(t, 1f, portrait)
                val far = ValleyMotion.zoom(t, .28f, portrait)
                assertTrue(front <= last && front >= far && far >= 1f)
                last = front
            }
            assertEquals(1f, last, 0f)
        }
        assertEquals(0f, ValleyMotion.beat(0f, .1f, .3f), 0f)
        assertEquals(1f, ValleyMotion.beat(1f, .1f, .3f), 0f)
    }

    @Test fun parallaxIsBoundedAndNeverMovesTheNearBank() {
        assertEquals(0f, ValleyMotion.scrollOffset(-10, 200f, .5f), 0f)
        assertEquals(22f, ValleyMotion.scrollOffset(800, 200f, .5f), .001f)
        assertEquals(0f, ValleyMotion.scrollOffset(180, 200f, 1f), 0f)
    }
}
