package karasu.presentation.component

import android.app.Application
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * The ink pill's action runs on every tap, whatever the press does to the ink meanwhile. Round
 * 12's pill filled and did nothing on the phone ("Tentar novamente" and "Abrir no WebView" on a
 * source's error page): the press, delivered after the click in a scrolling screen, started its
 * own fill and cancelled the coroutine that was going to run the action.
 */
// Robolectric only so the Android build of Compose's animation classes has a platform under it.
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [34], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class InkFillTest {

    /** A 60Hz frame clock on the test's virtual time. */
    private class Frames(private val scope: TestScope) : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            delay(16)
            return onFrame(scope.testScheduler.currentTime * 1_000_000L)
        }
    }

    private fun TestScope.fill() = InkFill(backgroundScope + Frames(this))

    @Test
    fun `a press that lands after the click still runs the action`() = runTest {
        val fill = fill()
        var ran = 0
        fill.click { ran++ }
        runCurrent()
        fill.press()
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(1, ran)
        assertEquals(0f, fill.level.value, 0.01f)
    }

    @Test
    fun `a press then a click runs the action once the pill is full`() = runTest {
        val fill = fill()
        var ran = 0
        var levelAtAction = -1f
        fill.press()
        advanceTimeBy(100)
        fill.click {
            ran++
            levelAtAction = fill.level.value
        }
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(1, ran)
        assertEquals(1f, levelAtAction, 0.02f)
        assertEquals(0f, fill.level.value, 0.01f)
    }

    @Test
    fun `presses that keep restarting the fill cannot hold the action back`() = runTest {
        val fill = fill()
        var ran = 0
        fill.click { ran++ }
        repeat(10) {
            advanceTimeBy(40)
            fill.press()
        }
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(1, ran)
    }

    @Test
    fun `a second tap while the first waits does not run it twice`() = runTest {
        val fill = fill()
        var ran = 0
        fill.press()
        fill.click { ran++ }
        advanceTimeBy(50)
        fill.click { ran++ }
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(1, ran)
    }

    @Test
    fun `a finger that slides off drains the ink and runs nothing`() = runTest {
        val fill = fill()
        var ran = 0
        fill.press()
        advanceTimeBy(100)
        fill.cancel()
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(0, ran)
        assertEquals(0f, fill.level.value, 0.01f)
    }
}
