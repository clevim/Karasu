package eu.kanade.tachiyomi.util.view.ink

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.min

/**
 * The ink's shapes, frame by frame, without a device: every opening keeps the final shape's
 * rounded form from its first frame, and the join to the bar stays smooth until it pinches off.
 */
class InkGeometryTest {

    private val density = 2.75f
    private fun dp(v: Float) = v * density

    /** Collects the points a shape passes through and checks the pen never jumps. */
    private class Recorder : InkPathSink {
        val points = mutableListOf<FloatArray>()
        val cubics = mutableListOf<FloatArray>()
        var jumps = 0
        private var x = Float.NaN
        private var y = Float.NaN
        override fun moveTo(x: Float, y: Float) {
            if (!this.x.isNaN()) jumps++
            this.x = x
            this.y = y
            points += floatArrayOf(x, y)
        }
        override fun lineTo(x: Float, y: Float) {
            this.x = x
            this.y = y
            points += floatArrayOf(x, y)
        }
        override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) {
            cubics += floatArrayOf(this.x, this.y, x1, y1, x2, y2, x, y)
            this.x = x
            this.y = y
            points += floatArrayOf(x, y)
        }
        override fun close() = Unit
    }

    private val times = (0..60).map { it / 60f * 0.8f }

    private fun assertRoundedWithin(frame: InkRect, bounds: InkRect, maxRadius: Float, what: String) {
        if (frame.isEmpty) return
        val slack = 0.5f
        assertTrue(frame.left >= bounds.left - slack, "$what: left $frame outside $bounds")
        assertTrue(frame.top >= bounds.top - slack, "$what: top $frame outside $bounds")
        assertTrue(frame.right <= bounds.right + slack, "$what: right $frame outside $bounds")
        assertTrue(frame.bottom <= bounds.bottom + slack, "$what: bottom $frame outside $bounds")
        assertTrue(frame.radius <= maxRadius + 0.01f, "$what: radius ${frame.radius} over $maxRadius")
        assertTrue(
            frame.radius <= min(frame.width, frame.height) / 2f + 0.01f,
            "$what: radius ${frame.radius} over half of $frame",
        )
    }

    @Test
    fun `settle never overshoots and ends at one`() {
        var last = 0f
        for (t in times) {
            val v = InkMotion.settle(t, InkMotion.DEFAULT)
            assertTrue(v in 0f..1f, "settle($t) = $v")
            assertTrue(v >= last - 1e-6f, "settle goes back at $t")
            last = v
        }
        assertEquals(1f, InkMotion.settle(InkMotion.duration(InkMotion.DEFAULT), InkMotion.DEFAULT), 0.01f)
    }

    @Test
    fun `card grows inside the card with its own corners`() {
        val card = InkRect().set(dp(24f), 200f, 1135f, 200f + dp(220f), dp(24f))
        val out = InkRect()
        for (t in times) {
            InkReveals.card(t, card, dp(56f), out)
            assertRoundedWithin(out, card, card.radius, "card t=$t")
        }
        InkReveals.card(2f, card, dp(56f), out)
        assertEquals(card.width, out.width, 1f)
        assertEquals(card.height, out.height, 1f)
        assertEquals(card.radius, out.radius, 0.01f)
    }

    @Test
    fun `menu grows from its corner with round corners from the first frame`() {
        val w = dp(200f)
        val h = dp(180f)
        val bounds = InkRect().set(0f, 0f, w, h, dp(20f))
        val out = InkRect()
        for (atRight in listOf(true, false)) {
            for (fromBottom in listOf(true, false)) {
                for (t in times) {
                    InkReveals.menu(t, w, h, atRight, fromBottom, dp(40f), dp(20f), out)
                    assertRoundedWithin(out, bounds, dp(20f), "menu t=$t")
                    if (!out.isEmpty) {
                        if (atRight) assertEquals(w, out.right, 0.5f) else assertEquals(0f, out.left, 0.5f)
                        if (fromBottom) assertEquals(h, out.bottom, 0.5f) else assertEquals(0f, out.top, 0.5f)
                    }
                }
            }
        }
    }

    @Test
    fun `sheet rises with round top corners and a square bottom below the screen`() {
        val w = 1159f
        val h = dp(400f)
        val r = dp(28f)
        val out = InkRect()
        for (t in times) {
            InkReveals.sheet(t, w, h, h, r, out)
            if (out.isEmpty) continue
            assertTrue(out.bottom >= h - 0.5f, "sheet bottom must stay below the view at t=$t")
            assertRoundedWithin(out, InkRect().set(0f, 0f, w, h + r, r), r, "sheet t=$t")
        }
        for (t in times) {
            InkReveals.sheetFrom(t, w, h, dp(300f), 0f, dp(36f), r, out)
            assertRoundedWithin(out, InkRect().set(0f, 0f, w, h + r, r), r, "sheetFrom t=$t")
        }
    }

    private val barTop = 300f
    private val base = InkBase(barTop, dp(16f) + dp(32f), 1159f - dp(16f) - dp(32f))

    private fun drop(lift: Float) =
        InkRect().set(dp(140f), barTop - dp(50f) - lift, dp(196f), barTop - dp(2f) - lift, dp(24f))

    private fun draw(body: InkRect, join: InkJoin, closed: Boolean = true): Recorder {
        val rec = Recorder()
        val gap = base.y - body.bottom
        InkBlend.outline(
            body, base, InkBlend.stretch(dp(10f), gap), closed, dp(1.5f), rec, join,
            InkBlend.drain(gap, 0.75f * min(body.width, body.height)),
        )
        return rec
    }

    @Test
    fun `a drop on the bar joins it with feet on the straight top and flat feet`() {
        val join = InkJoin()
        val rec = draw(drop(0f), join)
        assertTrue(join.joined)
        assertTrue(join.footLeft >= base.straightLeft - 0.01f && join.footRight <= base.straightRight + 0.01f)
        assertEquals(0, rec.jumps, "one outline, no second piece")
        // The first curve leaves the left foot flat along the base, and the last one lands flat.
        val first = rec.cubics.first()
        assertEquals(base.y, first[1], 0.01f)
        assertEquals(base.y, first[3], 0.5f)
        val last = rec.cubics.last()
        assertEquals(base.y, last[7], 0.01f)
        assertEquals(base.y, last[5], 0.5f)
    }

    @Test
    fun `the neck thins as the drop lifts and pinches off on its own`() {
        val join = InkJoin()
        var lastWaist = Float.MAX_VALUE
        var pinchedAt = Float.NaN
        var lift = 0f
        while (lift <= dp(60f)) {
            draw(drop(lift), join)
            if (!join.joined) {
                pinchedAt = lift
                break
            }
            assertTrue(join.waist <= lastWaist + 0.5f, "waist grew at lift $lift: ${join.waist} > $lastWaist")
            assertTrue(join.footLeft >= base.straightLeft - 0.01f && join.footRight <= base.straightRight + 0.01f)
            lastWaist = join.waist
            lift += 0.5f
        }
        assertFalse(pinchedAt.isNaN(), "never pinched")
        // It parts when it has thinned to a thread, not while still thick.
        assertTrue(lastWaist < dp(3f), "parted while ${lastWaist}px thick")
        // And not before the drop has left the bar.
        assertTrue(pinchedAt > dp(10f), "parted too early, at $pinchedAt")
    }

    @Test
    fun `a body sunk into the bar is joined by fillets with no hook`() {
        val join = InkJoin()
        for (sink in listOf(0f, dp(6f), dp(14f), dp(20f))) {
            val body = InkRect().set(dp(48f), barTop - dp(50f) + sink, 1159f - dp(48f), barTop - dp(2f) + sink, dp(24f))
            val rec = draw(body, join)
            assertTrue(join.joined, "sunk $sink not joined")
            assertEquals(0, rec.jumps)
            // Nothing of the ink dips under the base between the feet except the closing strip.
            for (c in rec.cubics) {
                assertTrue(c[7] <= base.y + 0.01f, "outline runs under the base at sink $sink")
            }
        }
    }

    @Test
    fun `a body far above the bar is its own rounded shape`() {
        val join = InkJoin()
        val rec = draw(drop(dp(80f)), join)
        assertFalse(join.joined)
        assertEquals(0, rec.jumps)
        val ys = rec.points.map { it[1] }
        assertTrue(ys.max() < base.y)
        assertTrue(abs(ys.min() - drop(dp(80f)).top) < 0.5f)
    }
}
