package `in`.campusone.app.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class C1InteractionTest {
    @Test fun firstTapAlwaysFires() {
        assertTrue(shouldFireClick(now = 5_000L, lastFiredAt = 0L, debounceMillis = 400L))
    }

    @Test fun secondTapInsideWindowIsIgnored() {
        assertFalse(shouldFireClick(now = 5_300L, lastFiredAt = 5_000L, debounceMillis = 400L))
    }

    @Test fun tapAfterWindowFires() {
        assertTrue(shouldFireClick(now = 5_400L, lastFiredAt = 5_000L, debounceMillis = 400L))
        assertTrue(shouldFireClick(now = 9_000L, lastFiredAt = 5_000L, debounceMillis = 400L))
    }

    @Test fun clockGoingBackwardsDoesNotBlockForever() {
        assertTrue(shouldFireClick(now = 4_000L, lastFiredAt = 5_000L, debounceMillis = 400L))
    }

    @Test fun spareWidthIsSplitByWeight() {
        val columns = listOf(
            C1Column("A", weight = 1f, minWidth = 100.dp),
            C1Column("B", weight = 3f, minWidth = 100.dp)
        )
        val widths = c1ColumnWidths(available = 400.dp, columns = columns)
        assertEquals(150f, widths[0].value, 0.01f)
        assertEquals(250f, widths[1].value, 0.01f)
    }

    @Test fun tooNarrowFallsBackToMinimumWidths() {
        val columns = listOf(
            C1Column("A", minWidth = 100.dp),
            C1Column("B", minWidth = 120.dp)
        )
        val widths = c1ColumnWidths(available = 180.dp, columns = columns)
        assertEquals(100f, widths[0].value, 0.01f)
        assertEquals(120f, widths[1].value, 0.01f)
    }

    @Test fun zeroWeightsDoNotDivideByZero() {
        val columns = listOf(
            C1Column("A", weight = 0f, minWidth = 50.dp),
            C1Column("B", weight = 0f, minWidth = 50.dp)
        )
        val widths = c1ColumnWidths(available = 300.dp, columns = columns)
        assertEquals(2, widths.size)
        assertTrue(widths.all { it.value >= 50f })
    }

    @Test fun emptyColumnsGiveEmptyWidths() {
        assertTrue(c1ColumnWidths(available = 300.dp, columns = emptyList()).isEmpty())
    }
}
