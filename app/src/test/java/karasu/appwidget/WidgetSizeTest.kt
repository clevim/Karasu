package karasu.appwidget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.appwidget.util.ContinueLayout
import eu.kanade.tachiyomi.appwidget.util.MaxCovers
import eu.kanade.tachiyomi.appwidget.util.continueLayoutFor
import eu.kanade.tachiyomi.appwidget.util.coverGrid
import eu.kanade.tachiyomi.appwidget.util.weekBuckets
import eu.kanade.tachiyomi.appwidget.util.weekColumns
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WidgetSizeTest {
    @Test
    fun `continue reading picks its layout from the cell size`() {
        assertEquals(ContinueLayout.COVER, continueLayoutFor(DpSize(100.dp, 100.dp)))
        assertEquals(ContinueLayout.COMPACT, continueLayoutFor(DpSize(180.dp, 180.dp)))
        assertEquals(ContinueLayout.ROW, continueLayoutFor(DpSize(330.dp, 100.dp)))
        assertEquals(ContinueLayout.WIDE, continueLayoutFor(DpSize(330.dp, 200.dp)))
        assertEquals(ContinueLayout.TABLET, continueLayoutFor(DpSize(620.dp, 360.dp)))
    }

    @Test
    fun `a phone grid fills the width with whole covers`() {
        val grid = coverGrid(306.dp, 160.dp)
        assertEquals(5, grid.columns)
        assertEquals(1, grid.rows)
        assertTrue(grid.coverWidth * 5 + 6.dp * 4 <= 306.5.dp)
    }

    @Test
    fun `a short widget shrinks its covers instead of clipping them`() {
        val grid = coverGrid(306.dp, 40.dp)
        assertEquals(1, grid.rows)
        assertTrue(grid.coverHeight <= 40.dp)
    }

    @Test
    fun `a tablet widget stays within the cover and child limits`() {
        val grid = coverGrid(900.dp, 1200.dp)
        assertTrue(grid.count <= MaxCovers)
        assertTrue(grid.columns <= 10)
        assertTrue(grid.rows <= 10)

        val week = weekColumns(DpSize(900.dp, 1200.dp))
        assertEquals(7, week.columns)
        assertTrue(week.count <= MaxCovers)
    }

    @Test
    fun `reads are counted on the day they happened, today last`() {
        val today = LocalDate.of(2026, 12, 5)
        val day = 86_400_000L
        val noonToday = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val reads = listOf(noonToday, noonToday - 1, noonToday - day, noonToday - 6 * day, noonToday - 7 * day, noonToday + day)
        assertArrayEquals(intArrayOf(1, 0, 0, 0, 0, 1, 2), weekBuckets(reads, today, ZoneOffset.UTC))
    }
}
