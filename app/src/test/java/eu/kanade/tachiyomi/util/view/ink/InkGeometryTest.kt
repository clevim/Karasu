package eu.kanade.tachiyomi.util.view.ink

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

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

    @Test
    fun `a sheet from a button lands in its own shape with no notch and no jump`() {
        val w = 1159f
        val h = dp(560f)
        val r = dp(24f)
        val out = InkRect()
        var lastBottom = Float.NaN
        var t = 0f
        while (t <= 0.6f) {
            InkReveals.sheetFrom(t, w, h, w - dp(40f), dp(30f), dp(36f), r, out)
            // Spanning the whole width while the bottom still pours left the round bottom
            // corners against the screen edges, two notches over the page.
            if (out.left <= 0.5f && out.right >= w - 0.5f) {
                // How far in the bottom corner's arc stands at the sheet's bottom edge.
                val below = h - (out.bottom - out.radius)
                val arc = below.coerceIn(0f, out.radius)
                val notch = out.radius - sqrt(out.radius * out.radius - arc * arc)
                assertTrue(notch < 1f, "full width with a ${notch}px notch at t=$t")
            }
            // Landing, the bottom edge turned square in one frame: a jump of the corner's size.
            if (!lastBottom.isNaN() && lastBottom >= h - 2f * r) {
                assertTrue(abs(out.bottom - lastBottom) <= r / 2f, "bottom jumped at t=$t")
            }
            lastBottom = out.bottom
            t += 0.016f
        }
        assertTrue(out.left <= 0.5f && out.right >= w - 0.5f && out.bottom >= h + r - 2f, "did not land")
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
    fun `the neck's hairline leaves the bar flat from each foot, on the bar's own line`() {
        // The bar draws the neck's hairline over its own seam, so the two lines must be one
        // line at the feet: the outline starts on the base and leaves it level, with no kink.
        for (lift in listOf(0f, dp(4f), dp(8f), dp(14f))) {
            for (drain in listOf(0f, 0.4f)) {
                val join = InkJoin()
                val rec = Recorder()
                val body = drop(lift)
                val fillet = InkBlend.stretch(dp(10f), base.y - body.bottom)
                InkBlend.outline(body, base, fillet, false, 0f, rec, join, drain)
                if (!join.joined) continue
                val first = rec.cubics.first()
                val last = rec.cubics.last()
                assertEquals(base.y, first[1], 0.01f, "lift $lift drain $drain: left foot off the base")
                assertEquals(base.y, last[7], 0.01f, "lift $lift drain $drain: right foot off the base")
                assertEquals(base.y, first[3], 0.25f, "lift $lift drain $drain: left side leaves the base at an angle")
                assertEquals(base.y, last[5], 0.25f, "lift $lift drain $drain: right side meets the base at an angle")
                assertTrue(first[2] > first[0], "lift $lift drain $drain: left side starts backwards")
                assertTrue(last[4] < last[6], "lift $lift drain $drain: right side ends backwards")
            }
        }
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
    fun `a pill seated on the bar flares out to it, like the category drop`() {
        // Navegar's tabs pill (round 13): seated 2dp into the bar, as the drop is, its feet stand
        // outside its own sides, so the ink curves out to the bar; floated 20dp above it, the
        // drained neck drew its feet in under the pill and its sides curved in.
        val join = InkJoin()
        val pill = InkRect().set(dp(84f), barTop - dp(34f) + dp(2f), 1159f - dp(84f), barTop + dp(2f), dp(17f))
        draw(pill, join)
        assertTrue(join.joined, "seated pill not joined")
        assertTrue(join.footLeft < pill.left && join.footRight > pill.right, "feet ${join.footLeft}..${join.footRight} inside ${pill.left}..${pill.right}")
        val floated = InkRect().set(dp(84f), barTop - dp(54f), 1159f - dp(84f), barTop - dp(20f), dp(17f))
        val fillet = InkBlend.stretch(dp(10f), base.y - floated.bottom)
        InkBlend.outline(floated, base, fillet, false, 0f, Recorder(), join, InkBlend.drain(base.y - floated.bottom, 0.75f * floated.height))
        if (join.joined) assertTrue(join.footLeft > floated.left - dp(10f), "floated neck's feet not drawn in")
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

    /** The pill's fold, at the size it has on the phone: a 16ms frame of the 560ms open and 420ms close. */
    private fun foldFrames(folding: Boolean): List<InkFoldFrame> {
        val w0 = dp(316f)
        val h0 = dp(48f)
        val ms = if (folding) 420f else 560f
        val n = (ms / 16f).toInt()
        return (0..n).map { i ->
            val run = i / n.toFloat()
            val fold = if (folding) run else 1f - run
            InkFold.frame(fold, folding, w0, h0, dp(34f), dp(24f) + h0 / 2f, dp(8f), InkFoldFrame())
        }
    }

    @Test
    fun `the folding pill is never a blade and never jumps`() {
        for (folding in listOf(true, false)) {
            val frames = foldFrames(folding)
            for ((i, f) in frames.withIndex()) {
                // Never narrower than tall, and never thinner than the drop.
                assertTrue(f.w >= f.h - 0.01f, "frame $i narrower than tall (folding=$folding)")
                assertTrue(f.h >= dp(34f) - 0.01f, "frame $i thinner than the drop (folding=$folding)")
                assertEquals(min(f.w, f.h) / 2f, f.radius, 0.001f)
                if (i == 0) continue
                val p = frames[i - 1]
                // No frame turns the pill's colour or size over at once.
                assertTrue(abs(f.accent - p.accent) <= 0.12f, "accent jumps at frame $i (folding=$folding)")
                assertTrue(abs(f.w - p.w) <= dp(60f), "width jumps at frame $i (folding=$folding)")
                assertTrue(abs(f.h - p.h) <= dp(8f), "height jumps at frame $i (folding=$folding)")
            }
            // The ends are the pill and the drop.
            val open = if (folding) frames.first() else frames.last()
            val closed = if (folding) frames.last() else frames.first()
            assertEquals(dp(316f), open.w, 0.01f)
            assertEquals(1f, open.shown, 0.001f)
            assertEquals(0f, open.accent, 0.001f)
            assertEquals(dp(34f), closed.w, 0.01f)
            assertEquals(0f, closed.shown, 0.001f)
            assertEquals(1f, closed.accent, 0.001f)
        }
    }

    @Test
    fun `the arrows only show once the ink reaches them`() {
        for (folding in listOf(true, false)) {
            for (f in foldFrames(folding)) {
                // The arrows stand at the pill's ends and are clipped to the ink's own shape, so they
                // show only while the ink reaches well past the middle (more than 60% of the pill).
                if (f.shown > 0f) assertTrue(f.w > dp(316f) * 0.6f, "arrows outside the ink (folding=$folding)")
            }
        }
    }

    @Test
    fun `a body sinking through the bar melts into it`() {
        val h = dp(34f)
        var last = 2f
        for (i in 0..40) {
            val top = base.y - h + i * h / 40f
            val body = InkRect().set(dp(100f), top, dp(100f) + h, top + h, h / 2f)
            val fade = InkBlend.sinkFade(body, base.y)
            assertTrue(fade <= last + 1e-6f, "fade grows as it sinks")
            last = fade
            if (top >= base.y - h / 2f + 0.01f) assertTrue(fade < 1f)
            if (top >= base.y - 0.01f) assertEquals(0f, fade, 0.001f)
        }
        val above = InkRect().set(0f, base.y - 3 * h, h, base.y - 2 * h, h / 2f)
        assertEquals(1f, InkBlend.sinkFade(above, base.y), 0.001f)
    }

    /**
     * Rodada 10: the Browse tabs pill rests further off the bar than half its reach, so after the
     * sheet opened and closed the neck never joined again (the rule only knew "within half the
     * reach"). Opening, it drains through and parts; closing, it must join again once at rest.
     */
    @Test
    fun `a pill resting past half its reach joins the bar again after parting`() {
        val w = 1159f - 2 * dp(72f)
        val h = dp(38f)
        val left = dp(72f)
        fun pill(gap: Float) = InkRect().set(left, base.y - gap - h, left + w, base.y - gap, h / 2f)
        val reach = 0.75f * min(w, h)
        val join = InkJoin()
        // Where this pill's neck pinches by itself.
        var pinch = 0f
        while (pinch < dp(80f)) {
            draw(pill(pinch), join)
            if (!join.joined) break
            pinch += 0.5f
        }
        val margin = dp(2f)
        val rest = (reach * 0.5f + pinch - margin) / 2f
        assertTrue(rest > reach * 0.5f, "pinches at $pinch, not past half the reach ${reach * 0.5f}")
        draw(pill(rest), join)
        assertTrue(join.joined, "not joined at rest gap $rest")

        // Opening: the pill rises with the sheet, a few pixels a frame, and drains through.
        var drainedAt = Float.MAX_VALUE
        var parted = false
        var gap = rest
        while (gap < dp(200f)) {
            gap += dp(8f)
            draw(pill(gap), join)
            if (!join.joined && !parted) {
                parted = true
                drainedAt = gap
            }
        }
        assertTrue(parted, "never parted on the way up")
        // Closing: on the move it stays parted (no flicker at the threshold)...
        var lastGap = gap
        while (gap > rest) {
            gap = maxOf(rest, gap - dp(8f))
            val still = gap == lastGap
            lastGap = gap
            if (gap > rest) {
                assertFalse(InkBlend.rejoins(gap, reach, still, drainedAt, margin), "joined mid-flight at $gap")
            }
        }
        // ...and once it has come to rest it joins again, and the joined outline holds there.
        assertTrue(InkBlend.rejoins(rest, reach, true, drainedAt, margin), "stayed parted at rest gap $rest")
        draw(pill(rest), join)
        assertTrue(join.joined)
        // Resting right where it drained through, it does not join only to part again.
        assertFalse(InkBlend.rejoins(drainedAt, reach, true, drainedAt, margin))
    }
}
