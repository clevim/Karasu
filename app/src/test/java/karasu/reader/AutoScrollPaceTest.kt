package karasu.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AutoScrollPaceTest {
    @Test
    fun `a page without text keeps the chosen pace`() {
        assertEquals(20_000L, pageDelayMillis(chars = 0, balloons = 0, language = "pt-BR", paceSeconds = 20))
    }

    @Test
    fun `text and balloons add time, scaled by the pace and bounded`() {
        assertEquals(10_500L, pageDelayMillis(chars = 100, balloons = 2, language = "pt-BR", paceSeconds = 12))
        assertEquals(5_250L, pageDelayMillis(chars = 100, balloons = 2, language = "pt-BR", paceSeconds = 6))
        assertEquals(4_000L, pageDelayMillis(chars = 2, balloons = 1, language = "pt-BR", paceSeconds = 6))
        assertEquals(45_000L, pageDelayMillis(chars = 5_000, balloons = 30, language = "ja", paceSeconds = 12))
    }

    @Test
    fun `each script has its own cost per character`() {
        assertEquals(18_500L, pageDelayMillis(chars = 100, balloons = 1, language = "zh", paceSeconds = 12))
        assertEquals(12_500L, pageDelayMillis(chars = 100, balloons = 1, language = "ko", paceSeconds = 12))
        assertEquals(10_000L, pageDelayMillis(chars = 100, balloons = 1, language = "en", paceSeconds = 12))
    }

    @Test
    fun `the learned factor moves with the reader and stays bounded`() {
        assertEquals(0.95f, learnedPace(1f, tooSlow = true))
        assertEquals(1.1f, learnedPace(1f, tooSlow = false))
        assertEquals(0.6f, learnedPace(0.6f, tooSlow = true))
        assertEquals(1.8f, learnedPace(1.8f, tooSlow = false))
    }
}
