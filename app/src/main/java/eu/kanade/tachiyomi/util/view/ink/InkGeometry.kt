package eu.kanade.tachiyomi.util.view.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/*
 * Sumi: the geometry of the liquid ink, in one place and in plain Kotlin (no Android types), so
 * every frame of every ink shape comes from the same few functions and can be checked on the JVM.
 *
 * - Every card, menu, dialog, sheet, drop and pill is an [InkRect]: a rectangle with one corner
 *   radius. Each frame of an opening is the final shape grown from where it comes from, with the
 *   final radius (never more than half its side), so it never shows a square or an arch.
 * - Ink that comes out of a surface (the bottom bar, a sheet) is joined to it by [InkBlend]: a
 *   rolling-ball fillet, the circle of radius k that touches both the surface's top and the body.
 *   That is the geometric form of a circular smooth union (smooth-min) of the two shapes, the
 *   join a drop of liquid makes with the surface it sits on: the neck thins as they part and
 *   pinches off by itself, and its feet meet the surface flat, so a hairline runs on without a
 *   corner.
 * - Timing comes from [InkMotion]: springs with the Material motion stiffnesses. Sizes use a
 *   critically damped spring (no overshoot past the final shape); positions may overshoot a little.
 */

/** Receives an outline, so the same geometry can fill an Android Path or a test image. */
interface InkPathSink {
    fun moveTo(x: Float, y: Float)
    fun lineTo(x: Float, y: Float)
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float)
    fun close()
}

/** A rectangle with one corner radius: the only shape the ink takes. */
class InkRect(
    var left: Float = 0f,
    var top: Float = 0f,
    var right: Float = 0f,
    var bottom: Float = 0f,
    var radius: Float = 0f,
) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2f
    val centerY get() = (top + bottom) / 2f
    val isEmpty get() = width < 1f || height < 1f

    fun set(left: Float, top: Float, right: Float, bottom: Float, radius: Float): InkRect {
        this.left = left
        this.top = top
        this.right = right
        this.bottom = bottom
        this.radius = max(0f, min(radius, min(width, height) / 2f))
        return this
    }

    fun set(other: InkRect) = set(other.left, other.top, other.right, other.bottom, other.radius)

    fun setEmpty() = set(0f, 0f, 0f, 0f, 0f)

    /** The shape between [a] (at 0) and [b] (at 1): each edge and the radius move together. */
    fun lerp(a: InkRect, b: InkRect, t: Float) = set(
        a.left + (b.left - a.left) * t,
        a.top + (b.top - a.top) * t,
        a.right + (b.right - a.right) * t,
        a.bottom + (b.bottom - a.bottom) * t,
        a.radius + (b.radius - a.radius) * t,
    )

    /** Whether the point is inside the shape, round corners included. */
    fun contains(x: Float, y: Float, slack: Float = 0f): Boolean {
        if (x < left - slack || x > right + slack || y < top - slack || y > bottom + slack) return false
        val r = radius
        val cx = x.coerceIn(left + r, right - r)
        val cy = y.coerceIn(top + r, bottom - r)
        val dx = x - cx
        val dy = y - cy
        return dx * dx + dy * dy <= (r + slack) * (r + slack)
    }

    override fun toString() = "InkRect($left, $top, $right, $bottom, r=$radius)"
}

/** Springs, in seconds. Stiffness values are Material's motion tokens (mass 1). */
object InkMotion {
    const val FAST = 1400f
    const val DEFAULT = 700f
    const val SLOW = 300f

    /** A critically damped spring from 0 to 1: it settles without ever passing 1. */
    fun settle(t: Float, stiffness: Float): Float {
        if (t <= 0f) return 0f
        val w = sqrt(stiffness)
        val x = w * t
        return (1f - (1f + x) * exp(-x)).coerceIn(0f, 1f)
    }

    /** A spring from 0 to 1 with [damping] under 1: it passes 1 a little and comes back. */
    fun spring(t: Float, stiffness: Float, damping: Float = 0.9f): Float {
        if (t <= 0f) return 0f
        if (damping >= 1f) return settle(t, stiffness)
        val w = sqrt(stiffness)
        val wd = w * sqrt(1f - damping * damping)
        val e = exp(-damping * w * t)
        return 1f - e * (cos(wd * t) + damping * w / wd * sin(wd * t))
    }

    /** How long [settle] takes to come within [eps] of 1, in seconds. */
    fun duration(stiffness: Float, eps: Float = 0.002f): Float {
        var t = 0f
        val step = 1f / 240f
        while (t < 3f && 1f - settle(t, stiffness) > eps) t += step
        return t
    }
}

/**
 * The frames of an opening. Each takes the time since the start, in seconds, and writes the
 * frame into [out]. Closing passes the time left before the end, so it runs the same path back.
 */
object InkReveals {

    /** Width leads, height trails by this long, so the ink pours rather than pops. */
    const val POUR_LAG = 0.045f

    /**
     * A sheet rising out of [base] (the bar's top, or its own bottom edge) to its full height, full
     * width and with its own top corners on every frame. Its bottom is square: the frame runs on
     * [radius] past [h], out of sight, so a rounded rectangle can stand for it.
     */
    fun sheet(t: Float, w: Float, h: Float, base: Float, radius: Float, out: InkRect): InkRect {
        val b = base.coerceIn(0f, h)
        val height = b * InkMotion.settle(t, InkMotion.DEFAULT)
        if (height < 1f || w < 1f) return out.setEmpty()
        val r = min(radius, min(w / 2f, height))
        return out.set(0f, b - height, w, h + r, r)
    }

    /**
     * A sheet opened from a button at ([ox], [oy]): a drop of [seed] across there that runs out
     * sideways and down until it fills the sheet. Over its last [radius] its bottom corners run
     * on out of sight and its sides out to the edges, so it lands as the sheet's own shape.
     */
    fun sheetFrom(
        t: Float,
        w: Float,
        h: Float,
        ox: Float,
        oy: Float,
        seed: Float,
        radius: Float,
        out: InkRect,
    ): InkRect {
        val half = seed / 2f
        val cx = ox.coerceIn(half, max(half, w - half))
        val cy = oy.coerceIn(0f, max(0f, h - seed))
        val side = InkMotion.settle(t, InkMotion.DEFAULT)
        val down = InkMotion.settle(t - POUR_LAG, InkMotion.DEFAULT * 0.8f)
        val bottom = cy + seed + (h - cy - seed) * down
        // The last [radius] of the pour: the ink's bottom corners slide out below the sheet and
        // its sides out to the screen's edges together, so the round rect becomes the sheet's own
        // shape (round top, square bottom and sides) with no jump. Before, the bottom turned
        // square in one frame, and while the bottom was still pouring the ink already spanned the
        // full width: its round bottom corners stood against the screen edges as notches.
        val land = if (radius > 0f) smoothstep((bottom - (h - radius)) / radius) else 1f
        val inset = radius * (1f - land)
        val left = min(max((cx - half) * (1f - side), inset), cx - half)
        val right = max(min(cx + half + (w - cx - half) * side, w - inset), cx + half)
        val top = cy * (1f - side)
        val r = min(radius, min(right - left, bottom - top) / 2f)
        val b = bottom + r * land
        return out.set(left, top, right, b, r)
    }

    private fun smoothstep(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /**
     * A card (a dialog) inside [card]: a drop of [seed] at its middle that spreads into it. Never
     * outside the card, whose own shadow and corners it is.
     */
    fun card(t: Float, card: InkRect, seed: Float, out: InkRect): InkRect {
        val gx = InkMotion.settle(t, InkMotion.DEFAULT)
        val gy = InkMotion.settle(t - POUR_LAG, InkMotion.DEFAULT * 0.8f)
        val s = min(seed, min(card.width, card.height))
        val ww = s + (card.width - s) * gx
        val hh = s + (card.height - s) * gy
        return out.set(
            card.centerX - ww / 2f,
            card.centerY - hh / 2f,
            card.centerX + ww / 2f,
            card.centerY + hh / 2f,
            card.radius,
        )
    }

    /**
     * A menu of [w] by [h]: a drop at the corner where its button is ([fromEnd] the right one,
     * [fromBottom] the bottom one) that runs across and down into the card.
     */
    fun menu(
        t: Float,
        w: Float,
        h: Float,
        atRight: Boolean,
        fromBottom: Boolean,
        seed: Float,
        radius: Float,
        out: InkRect,
    ): InkRect {
        val gx = InkMotion.settle(t, InkMotion.FAST)
        val gy = InkMotion.settle(t - POUR_LAG, InkMotion.DEFAULT)
        val s = min(seed, min(w, h))
        val ww = s + (w - s) * gx
        val hh = s + (h - s) * gy
        val top = if (fromBottom) h - hh else 0f
        val left = if (atRight) w - ww else 0f
        return out.set(left, top, left + ww, top + hh, radius)
    }
}

/**
 * The library's category pill folding into its drop on the bar, and back. One frame of it, as
 * the size and place of the ink (a stadium: its radius is always half its shorter side), from the
 * pill's laid-out size [w0] x [h0] and the drop's size [drop].
 *
 * Opening is the pill's own rise: the drop wells up to the pill's height, then spreads into it.
 * Closing is not that run back (which stood still for a fifth of a second): it draws in sideways
 * at once, and only then settles into the drop. Either way the ink is never narrower than it is
 * tall, so no frame is a blade.
 */
class InkFoldFrame {
    /** The ink's width and height. */
    var w = 0f
    var h = 0f

    /** The ink's centre, across, in the pill's own coordinates. */
    var cx = 0f

    /** How far the ink's top stands below the open pill's top. */
    var drop = 0f

    /** 1 while it is the red drop, 0 once it is the paper pill. */
    var accent = 0f

    /** How much of the arrows and label show: they come in only once the ink is mostly out. */
    var shown = 0f

    val radius get() = min(w, h) / 2f
}

object InkFold {
    /**
     * The frame at [fold] (0 the open pill, 1 the drop), [folding] when it is closing. [dropX] is
     * where the drop stands across the pill; [extraSink] how much deeper the drop sits in the bar.
     */
    fun frame(
        fold: Float,
        folding: Boolean,
        w0: Float,
        h0: Float,
        drop: Float,
        dropX: Float,
        extraSink: Float,
        out: InkFoldFrame,
    ): InkFoldFrame {
        val f = fold.coerceIn(0f, 1f)
        val d = min(drop, h0)
        val up: Float
        val spread: Float
        if (folding) {
            spread = 1f - easeOutCubic((f / 0.6f).coerceIn(0f, 1f))
            up = 1f - easeInOutCubic(((f - 0.35f) / 0.65f).coerceIn(0f, 1f))
        } else {
            val t = 1f - f
            up = easeOutCubic((t / 0.55f).coerceIn(0f, 1f))
            spread = easeInOutCubic(((t - 0.3f) / 0.7f).coerceIn(0f, 1f))
        }
        out.h = d + (h0 - d) * up
        // The drop's width follows its height, so the ink is never narrower than tall.
        out.w = out.h + (w0 - out.h) * spread
        out.cx = dropX + (w0 / 2f - dropX) * spread
        out.drop = h0 - out.h + extraSink * (1f - up)
        out.shown = ((spread - 0.6f) / 0.4f).coerceIn(0f, 1f)
        // The colour runs on its own gentle curve over most of the run: read off the width (which
        // falls steeply in the first frames of closing) or on a steep ease, the pill turned from
        // paper to red in a frame or two.
        out.accent = if (folding) smooth((f - 0.1f) / 0.8f) else 1f - smooth((1f - f - 0.25f) / 0.75f)
        return out
    }

    fun easeOutCubic(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)

    private fun smooth(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun easeInOutCubic(x: Float): Float {
        if (x < 0.5f) return 4f * x * x * x
        val y = -2f * x + 2f
        return 1f - y * y * y / 2f
    }
}

/** The straight top of what ink joins: the bar, or a sheet that came out of it. */
class InkBase(
    var y: Float = Float.NaN,
    /** Where its straight top begins and ends: its own round corners take the rest. */
    var straightLeft: Float = 0f,
    var straightRight: Float = 0f,
) {
    val isSet get() = !y.isNaN() && straightRight - straightLeft > 1f
}

/** What [InkBlend.outline] drew: where its feet stand on the base, or none. */
class InkJoin {
    /** The narrowest width of the neck, in px. */
    var waist = 0f
    var joined = false
    var footLeft = 0f
    var footRight = 0f
    var fillet = 0f

    /**
     * Where each side has risen by the rise asked of [InkBlend.risenAt] above the base, after
     * the feet: between the feet and here the side still lies on the base's own line.
     */
    var risenLeft = 0f
    var risenRight = 0f
}

/**
 * Joins an [InkRect] body to an [InkBase] the way a drop of liquid joins the surface it sits on:
 * on each side a circle of radius k rolls against both, and the arc between where it touches
 * them is the outline. The arc meets the base flat (its foot) and the body along the body's own
 * tangent, so the outline has no corner anywhere.
 *
 * k is the most up to [fillet] that keeps both feet on the base's straight top. The join exists
 * while the body is at most 2k above the base and the two circles leave a waist between them;
 * past that it has pinched off and the body is drawn alone.
 */
object InkBlend {

    private const val SEG_LOWER_LEFT = 0
    private const val SEG_LEFT = 1
    private const val SEG_UPPER_LEFT = 2
    private const val SEG_TOP = 3
    private const val SEG_UPPER_RIGHT = 4
    private const val SEG_RIGHT = 5
    private const val SEG_LOWER_RIGHT = 6

    /** Where a fillet touches the body: a segment of its outline and an angle or a y on it. */
    private class Contact {
        var seg = 0
        var value = 0f
        var footX = 0f
        var cx = 0f
        var cy = 0f
        var px = 0f
        var py = 0f
        var ok = false
    }

    private val left = Contact()
    private val right = Contact()

    /**
     * Writes the ink's outline above [base] into [sink]: the body with its two fillets, or the
     * body alone when it is not joined. [closed] gives a fillable shape (it runs [ext] down past
     * the base between the feet, over the base's own hairline); otherwise an open line from foot
     * to foot, to stroke as the ink's hairline. Returns where the feet stand, in [join].
     */
    fun outline(
        body: InkRect,
        base: InkBase?,
        fillet: Float,
        closed: Boolean,
        ext: Float,
        sink: InkPathSink,
        join: InkJoin,
        drain: Float = 0f,
    ) {
        join.joined = false
        if (body.isEmpty) return
        if (base == null || !base.isSet) {
            roundRect(body, sink)
            return
        }
        val n = base.y
        // Wholly behind the base: nothing of it shows.
        if (body.top >= n - 0.5f) return
        val k = solveFillet(body, base, fillet)
        if (k < 0.5f || !contacts(body, n, k) || right.cx - left.cx < 2f * k) {
            // Not joined. A body that runs into the base is cut by it (the base is in front).
            if (body.bottom > n) {
                cutAt(body, n, ext, closed, sink)
            } else {
                roundRect(body, sink)
            }
            return
        }
        // Left fillet: from straight under its circle's centre, back round (against the clock on
        // screen) to where it touches the body. Right fillet: from the body the same way round to
        // straight under its centre.
        var sweepLeft = angle(left.px - left.cx, left.py - left.cy) - 90f
        if (sweepLeft > 0f) sweepLeft -= 360f
        val aRight = angle(right.px - right.cx, right.py - right.cy)
        var sweepRight = 90f - aRight
        if (sweepRight > 0f) sweepRight -= 360f
        val d = drain.coerceIn(0f, 1f)
        if (d > 0f && !neck(n, k, d, sweepLeft, sweepRight)) {
            // Drained through: the waist has closed and the neck has pinched off.
            if (body.bottom > n) cutAt(body, n, ext, closed, sink) else roundRect(body, sink)
            return
        }
        join.joined = true
        join.fillet = k
        lastBase = n
        lastDrain = d
        join.footLeft = if (d > 0f) neckLeft[0] else left.footX
        join.footRight = if (d > 0f) neckRight[6] else right.footX
        join.waist = if (d > 0f) neckWaist else right.cx - left.cx - 2f * k
        if (closed) {
            sink.moveTo(join.footLeft, n + ext)
            sink.lineTo(join.footLeft, n)
        } else {
            sink.moveTo(join.footLeft, n)
        }
        if (d > 0f) {
            val c = neckLeft
            sink.cubicTo(c[2], c[3], c[4], c[5], c[6], c[7])
        } else {
            arc(sink, left.cx, left.cy, k, 90f, sweepLeft)
        }
        walk(body, left, right, sink)
        if (d > 0f) {
            val c = neckRight
            sink.cubicTo(c[2], c[3], c[4], c[5], c[6], c[7])
        } else {
            arc(sink, right.cx, right.cy, k, aRight, sweepRight)
        }
        if (closed) {
            sink.lineTo(join.footRight, n + ext)
            sink.close()
        }
    }

    private var lastBase = 0f
    private var lastDrain = 0f

    /**
     * For the outline just drawn into [join] (joined), where each side has risen [rise] above its
     * base, into [join]'s risenLeft and risenRight. Near its foot a side runs almost flat along the
     * base: a hairline drawn on the base and one drawn on the side lie on the same pixels there,
     * so the base's own line has to stay on under that stretch and open only past it. Opened from
     * the feet, it took the side's line with it, and the side's line came out of the base a pixel
     * above the base's line, thinner, with a step at each foot.
     */
    fun risenAt(rise: Float, join: InkJoin) {
        if (!join.joined) return
        val n = lastBase
        if (lastDrain > 0f) {
            join.risenLeft = cubicXAtRise(neckLeft, n, rise, fromStart = true)
            join.risenRight = cubicXAtRise(neckRight, n, rise, fromStart = false)
        } else {
            val k = join.fillet
            val c = (1f - (rise / k).coerceIn(0f, 1f)).coerceIn(-1f, 1f)
            val run = k * kotlin.math.sqrt(1f - c * c)
            join.risenLeft = left.footX + run
            join.risenRight = right.footX - run
        }
        // Never past the middle of the neck.
        val mid = (join.footLeft + join.footRight) / 2f
        join.risenLeft = join.risenLeft.coerceIn(join.footLeft, mid)
        join.risenRight = join.risenRight.coerceIn(mid, join.footRight)
    }

    /** The x where a side's cubic first stands [rise] above [n], walking from its foot. */
    private fun cubicXAtRise(c: FloatArray, n: Float, rise: Float, fromStart: Boolean): Float {
        val steps = NECK_SAMPLES * 2
        var lastX = if (fromStart) c[0] else c[6]
        for (i in 0..steps) {
            val t = if (fromStart) i / steps.toFloat() else 1f - i / steps.toFloat()
            val x = bez(c, 0, t)
            val y = bez(c, 1, t)
            if (n - y >= rise) return x
            lastX = x
        }
        return lastX
    }

    // The two sides of a draining neck as cubics (x0, y0, x1, y1, x2, y2, x3, y3): the left one
    // from its foot up to the body, the right one from the body down to its foot.
    private val neckLeft = FloatArray(8)
    private val neckRight = FloatArray(8)
    private var neckWaist = 0f

    /**
     * Turns each fillet arc into the cubic that matches it ([drain] 0), then drains it: the feet
     * draw in under the body and the handles lengthen, so the sides bow in and the waist narrows,
     * the way a liquid bridge thins as it empties. False once the waist has closed (pinched).
     */
    private fun neck(n: Float, k: Float, drain: Float, sweepLeft: Float, sweepRight: Float): Boolean {
        side(left, n, k, 90f, sweepLeft, drain, true, neckLeft)
        side(right, n, k, angle(right.px - right.cx, right.py - right.cy), sweepRight, drain, false, neckRight)
        // Narrowest gap between the two sides, over their shared heights.
        var waist = Float.MAX_VALUE
        for (i in 0..NECK_SAMPLES) {
            val t = i / NECK_SAMPLES.toFloat()
            val y = bez(neckLeft, 1, t)
            val xl = bez(neckLeft, 0, t)
            val xr = xAtY(neckRight, y)
            if (!xr.isNaN()) waist = min(waist, xr - xl)
        }
        neckWaist = if (waist == Float.MAX_VALUE) 0f else waist
        return neckWaist > PINCH
    }

    /** One fillet arc of the circle under [c] as a cubic, drained by [drain]. */
    private fun side(
        c: Contact,
        n: Float,
        k: Float,
        startDeg: Float,
        sweepDeg: Float,
        drain: Float,
        isLeft: Boolean,
        out: FloatArray,
    ) {
        val sweep = abs(sweepDeg)
        val h = (k * 4.0 / 3.0 * tan(Math.toRadians(min(sweep, 120f) / 4.0))).toFloat()
        val dir = if (sweepDeg < 0f) -1f else 1f
        // Tangents along the direction of travel at the arc's start and end.
        val a0 = Math.toRadians(startDeg.toDouble())
        val a1 = Math.toRadians((startDeg + sweepDeg).toDouble())
        val t0x = (-sin(a0)).toFloat() * dir
        val t0y = cos(a0).toFloat() * dir
        val t1x = (-sin(a1)).toFloat() * dir
        val t1y = cos(a1).toFloat() * dir
        val sx = c.cx + k * cos(a0).toFloat()
        val sy = c.cy + k * sin(a0).toFloat()
        val ex = c.cx + k * cos(a1).toFloat()
        val ey = c.cy + k * sin(a1).toFloat()
        val grow = 1f + NECK_HANDLE * drain
        // The foot is the end on the base: the start of the left side, the end of the right one.
        val footX = if (isLeft) sx else ex
        val drawn = footX + (c.px - footX) * NECK_FOOT * drain
        if (isLeft) {
            out[0] = drawn; out[1] = sy
            out[2] = drawn + t0x * h * grow; out[3] = sy + t0y * h * grow
            out[4] = ex - t1x * h; out[5] = ey - t1y * h
            out[6] = ex; out[7] = ey
        } else {
            out[0] = sx; out[1] = sy
            out[2] = sx + t0x * h; out[3] = sy + t0y * h
            out[4] = drawn - t1x * h * grow; out[5] = ey - t1y * h * grow
            out[6] = drawn; out[7] = ey
        }
        // A foot at the base keeps the base's own level exactly.
        if (isLeft) out[1] = n else out[7] = n
    }

    private fun bez(c: FloatArray, o: Int, t: Float): Float {
        val u = 1f - t
        return u * u * u * c[o] + 3f * u * u * t * c[2 + o] + 3f * u * t * t * c[4 + o] + t * t * t * c[6 + o]
    }

    /** x of a cubic whose y runs one way, at height [y], or NaN outside it. */
    private fun xAtY(c: FloatArray, y: Float): Float {
        val y0 = c[1]
        val y3 = c[7]
        if (y < min(y0, y3) || y > max(y0, y3)) return Float.NaN
        var lo = 0f
        var hi = 1f
        val rising = y3 > y0
        repeat(24) {
            val mid = (lo + hi) / 2f
            if ((bez(c, 1, mid) < y) == rising) lo = mid else hi = mid
        }
        return bez(c, 0, (lo + hi) / 2f)
    }

    /**
     * How drained a neck is with its body [gap] above the base: none while it sits on the base,
     * all of it by [reach] (the body's own size sets how far ink can stretch before it parts).
     */
    fun drain(gap: Float, reach: Float): Float {
        if (reach <= 0f) return 1f
        val t = (gap / reach).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Whether a neck that has parted joins the base again, [gap] above it. On the move it waits
     * until the body is back within half its [reach], so it never flickers at the threshold. At
     * rest ([still]) it joins anywhere inside the reach, short by [margin] of the gap it last
     * drained through ([drainedAt]; [Float.MAX_VALUE] when it was pulled apart instead), so a
     * body whose resting gap is over half its reach does not stay parted for good, and one that
     * rests where it drained through does not part and join on every frame.
     */
    fun rejoins(gap: Float, reach: Float, still: Boolean, drainedAt: Float, margin: Float): Boolean =
        gap <= reach * 0.5f || (still && gap < min(reach * REJOIN_AT_REST, drainedAt - margin))

    /** At rest, a parted neck joins again within this share of its reach. */
    const val REJOIN_AT_REST = 0.95f

    /**
     * How much of a body that has let go of the base still shows as it sinks through it (the
     * list scrolled the pill down past the bar): all of it while at least half of it stands above
     * the base, none once it is under. Cut at the base and drawn whole, the last few pixels above
     * it read as a thin blade of ink lying on the bar.
     */
    fun sinkFade(body: InkRect, base: Float): Float {
        if (body.isEmpty || base.isNaN()) return 1f
        val above = ((base - body.top) / body.height).coerceIn(0f, 1f)
        val t = (above / 0.5f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private const val NECK_SAMPLES = 24
    /** How far a fully drained foot draws in toward the body's contact. */
    private const val NECK_FOOT = 0.7f
    /** How much longer a fully drained foot's handle grows. */
    private const val NECK_HANDLE = 1.6f
    /** A waist this narrow (px) has pinched. */
    private const val PINCH = 0.75f

    /**
     * The fillet for a body [gap] above the base (negative when sunk into it): [rest] while it sits
     * on the base, growing as it pulls away, so the neck stretches thinner (a liquid bridge) until
     * its waist closes and it pinches off by itself, rather than snapping while still thick.
     */
    fun stretch(rest: Float, gap: Float): Float = rest + max(0f, gap) * STRETCH

    /** How much the fillet grows per pixel of gap. Over 0.5 the neck can always reach the base. */
    const val STRETCH = 0.62f

    /** The largest fillet up to [max] whose feet both stand on the base's straight top. */
    fun solveFillet(body: InkRect, base: InkBase, max: Float): Float {
        fun fits(k: Float) = contacts(body, base.y, k) &&
            left.footX >= base.straightLeft - 0.01f && right.footX <= base.straightRight + 0.01f
        if (fits(max)) return max
        var lo = 0f
        var hi = max
        repeat(14) {
            val mid = (lo + hi) / 2f
            if (fits(mid)) lo = mid else hi = mid
        }
        return lo
    }

    /** Works out both fillets of radius [k] against a base at [n]; false if one has none. */
    private fun contacts(body: InkRect, n: Float, k: Float): Boolean {
        contact(body, n, k, true, left)
        contact(body, n, k, false, right)
        return left.ok && right.ok
    }

    private fun contact(body: InkRect, n: Float, k: Float, isLeft: Boolean, c: Contact) {
        c.ok = false
        if (k <= 0f) return
        val rb = body.radius
        val fy = n - k
        val s = if (isLeft) -1f else 1f
        val cornerX = if (isLeft) body.left + rb else body.right - rb
        val sideX = if (isLeft) body.left else body.right
        c.cy = fy
        when {
            fy >= body.bottom - rb -> {
                // Against the lower corner.
                val ccy = body.bottom - rb
                val dy = fy - ccy
                val d2 = (rb + k) * (rb + k) - dy * dy
                if (d2 < 0f) return
                c.cx = cornerX + s * sqrt(d2)
                c.px = cornerX + (c.cx - cornerX) * rb / (rb + k)
                c.py = ccy + dy * rb / (rb + k)
                c.seg = if (isLeft) SEG_LOWER_LEFT else SEG_LOWER_RIGHT
                c.value = angle(c.px - cornerX, c.py - ccy)
            }
            fy >= body.top + rb -> {
                // Against the straight side.
                c.cx = sideX + s * k
                c.px = sideX
                c.py = fy
                c.seg = if (isLeft) SEG_LEFT else SEG_RIGHT
                c.value = fy
            }
            else -> {
                // Against the upper corner (a body sunk nearly all the way).
                val ccy = body.top + rb
                val dy = fy - ccy
                val d2 = (rb + k) * (rb + k) - dy * dy
                if (d2 < 0f) return
                c.cx = cornerX + s * sqrt(d2)
                c.px = cornerX + (c.cx - cornerX) * rb / (rb + k)
                c.py = ccy + dy * rb / (rb + k)
                c.seg = if (isLeft) SEG_UPPER_LEFT else SEG_UPPER_RIGHT
                c.value = angle(c.px - cornerX, c.py - ccy)
            }
        }
        c.footX = c.cx
        c.ok = true
    }

    /**
     * The body's outline clockwise (up its left side, over the top, down its right) from where the
     * left fillet touches it to where the right one does. The pen is at the left contact.
     */
    private fun walk(body: InkRect, from: Contact, to: Contact, sink: InkPathSink) {
        val r = body.radius
        val l = body.left
        val t = body.top
        val rt = body.right
        val b = body.bottom
        var seg = from.seg
        while (true) {
            val last = seg == to.seg
            when (seg) {
                SEG_LOWER_LEFT -> {
                    val a0 = if (seg == from.seg) from.value else 90f
                    arc(sink, l + r, b - r, r, a0, 180f - a0)
                }
                SEG_LEFT -> {
                    if (last) sink.lineTo(l, to.value) else sink.lineTo(l, t + r)
                }
                SEG_UPPER_LEFT -> {
                    val a0 = if (seg == from.seg) from.value else 180f
                    val a1 = if (last) to.value else 270f
                    arc(sink, l + r, t + r, r, a0, a1 - a0)
                }
                SEG_TOP -> sink.lineTo(rt - r, t)
                SEG_UPPER_RIGHT -> {
                    val a0 = if (seg == from.seg) from.value else 270f
                    val a1 = if (last) norm360(to.value) else 360f
                    arc(sink, rt - r, t + r, r, norm360(a0), a1 - norm360(a0))
                }
                SEG_RIGHT -> {
                    if (last) sink.lineTo(rt, to.value) else sink.lineTo(rt, b - r)
                }
                SEG_LOWER_RIGHT -> {
                    val a1 = norm90(to.value)
                    arc(sink, rt - r, b - r, r, 0f, a1)
                }
            }
            if (last || seg >= SEG_LOWER_RIGHT) break
            seg++
        }
    }

    /** The body as a closed rounded rectangle. */
    fun roundRect(body: InkRect, sink: InkPathSink) {
        val r = body.radius
        sink.moveTo(body.left + r, body.top)
        sink.lineTo(body.right - r, body.top)
        arc(sink, body.right - r, body.top + r, r, 270f, 90f)
        sink.lineTo(body.right, body.bottom - r)
        arc(sink, body.right - r, body.bottom - r, r, 0f, 90f)
        sink.lineTo(body.left + r, body.bottom)
        arc(sink, body.left + r, body.bottom - r, r, 90f, 90f)
        sink.lineTo(body.left, body.top + r)
        arc(sink, body.left + r, body.top + r, r, 180f, 90f)
        sink.close()
    }

    private val cutLeft = Contact()
    private val cutRight = Contact()

    /** The part of the body above [n], with no fillets: a body passing through the base unjoined. */
    private fun cutAt(body: InkRect, n: Float, ext: Float, closed: Boolean, sink: InkPathSink) {
        val half = halfWidthAt(body, n)
        val cx = body.centerX
        onOutline(body, n, cx - half, true, cutLeft)
        onOutline(body, n, cx + half, false, cutRight)
        if (closed) {
            sink.moveTo(cx - half, n + ext)
            sink.lineTo(cx - half, n)
        } else {
            sink.moveTo(cx - half, n)
        }
        walk(body, cutLeft, cutRight, sink)
        if (closed) {
            sink.lineTo(cx + half, n + ext)
            sink.close()
        }
    }

    /** The point ([x], [y]) on the body's outline, as a segment and a value on it. */
    private fun onOutline(body: InkRect, y: Float, x: Float, isLeft: Boolean, c: Contact) {
        val r = body.radius
        val cornerX = if (isLeft) body.left + r else body.right - r
        when {
            y > body.bottom - r -> {
                c.seg = if (isLeft) SEG_LOWER_LEFT else SEG_LOWER_RIGHT
                c.value = angle(x - cornerX, y - (body.bottom - r))
            }
            y >= body.top + r -> {
                c.seg = if (isLeft) SEG_LEFT else SEG_RIGHT
                c.value = y
            }
            else -> {
                c.seg = if (isLeft) SEG_UPPER_LEFT else SEG_UPPER_RIGHT
                c.value = angle(x - cornerX, y - (body.top + r))
            }
        }
        c.px = x
        c.py = y
    }

    /** Half the body's width at height [y]. */
    fun halfWidthAt(body: InkRect, y: Float): Float {
        val r = body.radius
        val d = when {
            y < body.top + r -> body.top + r - y
            y > body.bottom - r -> y - (body.bottom - r)
            else -> 0f
        }
        return body.width / 2f - r + sqrt(max(0f, r * r - d * d))
    }

    /**
     * A drop hanging from [y] (or standing on it, [down] false), [len] long and [foot] wide at its
     * root: what is left on each side for a moment after the neck pinches off.
     */
    fun tip(x: Float, y: Float, len: Float, foot: Float, down: Boolean, overlap: Float, sink: InkPathSink) {
        val s = if (down) 1f else -1f
        val end = y + s * len
        sink.moveTo(x - foot, y - s * overlap)
        sink.lineTo(x - foot, y)
        sink.cubicTo(x - foot * 0.4f, y, x - foot * 0.25f, end, x, end)
        sink.cubicTo(x + foot * 0.25f, end, x + foot * 0.4f, y, x + foot, y)
        sink.lineTo(x + foot, y - s * overlap)
        sink.close()
    }

    /** Angle of a vector in degrees, 0 to the right and 90 down (screen space). */
    fun angle(dx: Float, dy: Float): Float = norm360((atan2(dy, dx) * 180.0 / PI).toFloat())

    private fun norm360(a: Float): Float {
        var v = a % 360f
        if (v < 0f) v += 360f
        return v
    }

    /** An angle on the lower right corner, 0..90 (an angle a hair under 360 is 0). */
    private fun norm90(a: Float): Float {
        val v = norm360(a)
        return if (v > 270f) 0f else v.coerceIn(0f, 90f)
    }

    /**
     * An arc of the circle at ([cx], [cy]) of radius [r] from [startDeg] through [sweepDeg], as
     * cubic curves. The pen must already be at its start.
     */
    fun arc(sink: InkPathSink, cx: Float, cy: Float, r: Float, startDeg: Float, sweepDeg: Float) {
        if (abs(sweepDeg) < 0.01f || r <= 0f) return
        val pieces = ceil(abs(sweepDeg) / 90f).toInt().coerceAtLeast(1)
        val step = sweepDeg / pieces
        val k = (4.0 / 3.0 * tan(Math.toRadians(step / 4.0))).toFloat()
        var a = Math.toRadians(startDeg.toDouble())
        repeat(pieces) {
            val b = a + Math.toRadians(step.toDouble())
            val c0 = cos(a).toFloat()
            val s0 = sin(a).toFloat()
            val c1 = cos(b).toFloat()
            val s1 = sin(b).toFloat()
            sink.cubicTo(
                cx + r * (c0 - k * s0), cy + r * (s0 + k * c0),
                cx + r * (c1 + k * s1), cy + r * (s1 - k * c1),
                cx + r * c1, cy + r * s1,
            )
            a = b
        }
    }
}
