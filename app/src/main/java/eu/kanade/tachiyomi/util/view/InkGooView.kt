package eu.kanade.tachiyomi.util.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import androidx.core.graphics.ColorUtils
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.ink.InkBase
import eu.kanade.tachiyomi.util.view.ink.InkBlend
import eu.kanade.tachiyomi.util.view.ink.InkJoin
import eu.kanade.tachiyomi.util.view.ink.InkMotion
import eu.kanade.tachiyomi.util.view.ink.InkRect
import kotlin.math.max
import kotlin.math.min

/**
 * Sumi: liquid ink between a floating pill and the bottom bar.
 *
 * It draws the pill and its join to the bar as one outline from [InkBlend] (plain geometry,
 * tested on the JVM): the pill is an [InkRect], the bar's straight top an [InkBase], and the
 * two meet through rolling-ball fillets, the shape of a drop sitting on a surface. As they part
 * the neck drains and thins until it pinches by itself; the two tips it leaves draw back into
 * their bodies. It joins again, from a thread, when the pill comes back close.
 * [rise] makes the pill well up out of the bar as a drop that grows into it.
 *
 * Put it in the same parent as the floating view, just below it, filling the parent. It never
 * takes touches.
 */
class InkGooView(context: Context) : View(context) {

    /** The floating pill, in this view's coordinates, or null when there is none to draw. */
    var card: (() -> RectF?)? = null

    /** How much of the whole thing shows, 0..1 (the floating view's own fade, a sheet opening). */
    var presence: () -> Float = { 1f }

    /**
     * A surface the pill sits on instead of the bottom bar, in this view's coordinates (a sheet
     * that came out of the bar), or null to use the bar. The neck then joins the pill to it.
     */
    var surface: (() -> RectF?)? = null

    /** Faded in as the pill rises. */
    var content: List<View> = emptyList()

    /**
     * How much of the accent the ink takes, 0..1: a folded pill is a drop of the accent colour,
     * so it reads on the cards behind it; it turns to the pill's own paper as it opens.
     */
    var accent: () -> Float = { 0f }

    /** Drawn on the drop while it holds the accent, so the drop reads as the categories button. */
    var glyph: Drawable? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getResourceColor(R.attr.colorPrimaryVariant)
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.dpToPx.toFloat()
        color = context.getResourceColor(R.attr.colorOutlineVariant)
    }
    private val paperColor = fill.color
    private val accentColor = context.getResourceColor(R.attr.colorSecondary)
    private val fillAlpha = fill.alpha
    private val lineAlpha = line.alpha

    /** The drop the pill wells up from. */
    private val seed = 24.dpToPx.toFloat()

    /** How far below the base the fill runs, under the base's own hairline. */
    private val ext = 1.dpToPx * 1.5f

    private val fillPath = Path()
    private val linePath = Path()
    private val tipPath = Path()
    private val fillSink = InkReveal.AndroidInkPath(fillPath)
    private val lineSink = InkReveal.AndroidInkPath(linePath)
    private val tipSink = InkReveal.AndroidInkPath(tipPath)

    private val body = InkRect()
    private val start = InkRect()
    private val risen = InkRect()
    private val column = InkRect()
    private val base = InkBase()

    /**
     * [base] for the hairline: on the bar, the centre of the bar's own 1dp hairline, which the
     * stroke draws inside its top edge. A foot that ended on the edge itself stood half a stroke
     * above the bar's line, a 1dp step where the two lines meet.
     */
    private val lineBase = InkBase()
    private val join = InkJoin()
    private val loc = IntArray(2)
    private val navLoc = IntArray(2)

    /** Seconds since the rise began, or past its end. */
    private var riseT = RISE_S
    private var riseAnimator: ValueAnimator? = null

    /**
     * The neck has pinched off and the ink is two bodies. Moving, it joins again only once the body
     * comes back within half its reach, so it never flickers at the threshold. At rest it joins
     * again anywhere inside its reach, short of the gap it drained through ([drainedAt]): a pill
     * whose resting gap is over half its reach (the Browse tabs pill, held off the bar so the ink
     * reads as a neck) would otherwise never join again once a sheet or a scroll had parted it.
     */
    private var parted = false

    /** The gap the neck last drained through, or [Float.MAX_VALUE] when it was pulled apart. */
    private var drainedAt = Float.MAX_VALUE

    /** Last frame's body bottom and base, to tell a pill at rest from one on the move. */
    private var lastBottom = Float.NaN
    private var lastBaseY = Float.NaN

    /** 0..1 how much of the neck is back after rejoining; the rest of it is still drained. */
    private var bridge = 1f
    private var bridgeAnimator: ValueAnimator? = null

    /** 1 just after the neck pinched: the two tips it left, drawing back into their bodies. */
    private var tips = 0f
    private var tipGap = 0f
    private var tipX = 0f
    private var tipsAnimator: ValueAnimator? = null

    private var lastSignature = 0f
    private var ownsOpening = false

    /** What [card], [surface], [presence] and the bar gave when this frame was computed. */
    private var lastInputs = Float.NaN

    /**
     * What the drawn body was computed from, or NaN when no body was computed (the ink hidden).
     * Round 15: [lastInputs] alone was not enough. With a source's page on top the ink is hidden,
     * [compute] leaves early and keeps the body it had, but the pre-draw pass still records where
     * things are. Back on Navegar nothing has moved, so the inputs match what was recorded, and a
     * frame drawn without a pre-draw pass (the window coming back, a drawing to a bitmap) drew that
     * old body: no ink, the words loose above a lump. A hidden ink now records no inputs for its
     * body, so the next draw computes it again.
     */
    private var bodyInputs = Float.NaN
    private val inLoc = IntArray(2)

    /** The neck's hairline, in the bar's coordinates, for the bar to draw over its seam. */
    private val barLinePath = Path()

    /**
     * The ink reads where the pill and the bar are only here, before a frame is drawn, and only
     * redraws when something asks for a frame. So whenever it moved, it asks for one more frame
     * itself and looks again: a move that ends on a frame it read too early (a sheet settling, a
     * page coming back, a pill coming to rest) is never left drawn where it was mid-way. An
     * invalidate() here only redraws in the frame being drawn; postInvalidateOnAnimation() asks
     * for the next one.
     */
    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        val signature = compute()
        lastInputs = inputs()
        bodyInputs = if (visible) lastInputs else Float.NaN
        if (signature != lastSignature) {
            lastSignature = signature
            invalidate()
            postInvalidateOnAnimation()
        }
        true
    }

    /**
     * After every other pre-draw step of the frame: a parent's own pre-draw pass (the coordinator
     * laying out its sheet) can move the pill after [preDraw] read it, and then nothing draws
     * again. Seeing that here, it asks for one more frame.
     */
    private val drawCheck = ViewTreeObserver.OnDrawListener {
        if (inputs() != lastInputs) postInvalidateOnAnimation()
    }

    /** A sum of everything the ink is drawn from, its own animations included, cheap to compare. */
    private fun inputs(): Float {
        val c = card?.invoke()?.takeIf { !it.isEmpty } ?: return -1f
        var sum = c.left * 3f + c.top * 5f + c.right * 7f + c.bottom * 11f + presence() * 13f
        // The ink's own animations change the shape with no view moving: a frame drawn without a
        // pre-draw pass (an animator that only invalidates) must still see that it changed.
        sum += riseT * 47f + bridge * 53f + tips * 59f
        surface?.invoke()?.let { sum += it.left * 17f + it.top * 19f + it.right * 23f }
        navPill()?.first?.let {
            it.getLocationOnScreen(inLoc)
            sum += inLoc[0] * 29f + inLoc[1] * 31f + it.translationY * 37f
        }
        getLocationOnScreen(inLoc)
        return sum + inLoc[0] * 41f + inLoc[1] * 43f
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Wells the pill up out of the bottom bar. */
    fun rise() {
        riseAnimator?.cancel()
        parted = false
        drainedAt = Float.MAX_VALUE
        bridge = 1f
        riseT = 0f
        riseAnimator = timeAnimator(RISE_S) {
            riseT = it
            applyContentAlpha()
            invalidate()
        }
        applyContentAlpha()
        invalidate()
    }

    private fun applyContentAlpha() {
        val a = ((riseT / RISE_S - 0.55f) / 0.45f).coerceIn(0f, 1f)
        content.forEach { it.alpha = a }
    }

    /** Runs [onTime] with the seconds since the start, for [seconds]. */
    private fun timeAnimator(seconds: Float, onTime: (Float) -> Unit) =
        ValueAnimator.ofFloat(0f, seconds).apply {
            duration = (seconds * 1000f).toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { onTime(it.animatedValue as Float) }
            start()
        }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(preDraw)
        viewTreeObserver.addOnDrawListener(drawCheck)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDraw)
        viewTreeObserver.removeOnDrawListener(drawCheck)
        riseAnimator?.cancel()
        bridgeAnimator?.cancel()
        tipsAnimator?.cancel()
        releaseOpening()
        navView = null
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: android.view.MotionEvent?): Boolean = false

    /** Back from another activity: one more look once the window is ours again and laid out. */
    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) postInvalidateOnAnimation()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) postInvalidateOnAnimation()
    }

    /**
     * The bottom bar, found once: [navPill] runs several times a frame (pre-draw, the draw check,
     * onDraw), and the draw check runs on every frame the window draws, a list scroll included.
     * A findViewById from the root walked the whole window each time. Looked up again only when the
     * bar it holds has left this window.
     */
    private var navView: View? = null

    private fun navPill(): Pair<View, InkNavPill>? {
        val nav = navView?.takeIf { it.isAttachedToWindow && it.rootView === rootView }
            ?: rootView.findViewById<View>(R.id.bottom_nav)?.also { navView = it }
            ?: return null
        val pill = nav.background as? InkNavPill ?: return null
        if (!nav.isShown) return null
        return nav to pill
    }

    private fun releaseOpening() {
        if (ownsOpening) {
            navPill()?.second?.let {
                it.opening = null
                it.setOpeningLine(null, null)
            }
            ownsOpening = false
        }
    }

    private var onSurface = false
    private var visible = false

    /**
     * Works out this frame's body and base and returns a signature of them, to redraw only on
     * change. The body is the floating card, or while rising a drop on the base turning into it.
     */
    private fun compute(): Float {
        val c = card?.invoke()
        val p = presence().coerceIn(0f, 1f)
        visible = c != null && !c.isEmpty && p > 0f && isShown
        if (!visible || c == null) {
            releaseOpening()
            return -1f
        }
        getLocationOnScreen(loc)
        val s = surface?.invoke()?.takeIf { !it.isEmpty }
        onSurface = s != null
        val nav = if (s == null) navPill() else null
        base.y = Float.NaN
        var leaving = false
        if (s != null) {
            // The bar's seam belongs to the sheet now.
            releaseOpening()
            base.y = s.top
            base.straightLeft = s.left + InkShapes.BAR_SHEET
            base.straightRight = s.right - InkShapes.BAR_SHEET
        } else if (nav != null) {
            val (navView, pill) = nav
            navView.getLocationOnScreen(navLoc)
            val pr = pill.pillRect(navView)
            base.y = (navLoc[1] - loc[1] + pr.top).toFloat()
            base.straightLeft = (navLoc[0] - loc[0] + pr.left) + pill.radius
            base.straightRight = (navLoc[0] - loc[0] + pr.right) - pill.radius
            // The bar sliding away (as the list scrolls) pulls the ink back into the pill.
            leaving = navView.translationY > 2.dpToPx
        }
        val r = min(c.width(), c.height()) / 2f
        risen.set(c.left, c.top, c.right, c.bottom, r)
        if (riseT < RISE_S && base.isSet) {
            // Rising: a drop on the base wells up to the pill's height (a spring, so it may
            // overshoot a little in place), then spreads sideways into the pill. One rounded
            // rectangle on every frame, morphed edge by edge.
            val half = seed / 2f
            val room = half + InkShapes.JOIN
            val lo = base.straightLeft + room
            val cx = c.centerX().coerceIn(lo, max(lo, base.straightRight - room))
            start.set(cx - half, base.y - seed * 0.6f, cx + half, base.y + seed * 0.4f, half)
            val up = InkMotion.spring(riseT, InkMotion.DEFAULT, 0.9f)
            val out = InkMotion.settle(riseT - RISE_LAG, InkMotion.DEFAULT)
            val h = c.height()
            column.set(cx - h / 2f, c.top, cx + h / 2f, c.bottom, h / 2f)
            body.lerp(start, column, up)
            body.lerp(body, risen, out)
        } else {
            body.set(risen)
        }

        val gap = if (base.isSet) base.y - body.bottom else Float.MAX_VALUE
        val reach = REACH * min(body.width, body.height)
        val over = base.isSet && body.centerX in base.straightLeft..base.straightRight
        // Same body on the same base as last frame: the pill has come to rest.
        val still = body.bottom == lastBottom && (base.y == lastBaseY || (base.y.isNaN() && lastBaseY.isNaN()))
        lastBottom = body.bottom
        lastBaseY = base.y
        if (!parted && (leaving || !over)) {
            drainedAt = Float.MAX_VALUE
            part(gap)
        }
        if (parted && over && !leaving && riseT >= RISE_S &&
            InkBlend.rejoins(gap, reach, still, drainedAt, REJOIN_MARGIN)
        ) {
            rejoin()
        }
        return body.left * 3f + body.top * 5f + body.right * 7f + body.bottom * 11f +
            base.y * 13f + bridge * 17f + riseT * 19f + p * 23f + tips * 29f
    }

    /** The neck has let go ([gap] above the base): the two bodies keep a tip each for a moment. */
    private fun part(gap: Float) {
        if (parted) return
        parted = true
        bridgeAnimator?.cancel()
        tipsAnimator?.cancel()
        if (!base.isSet || gap <= 0f || gap == Float.MAX_VALUE) {
            tips = 0f
            return
        }
        tipGap = gap
        tipX = body.centerX.coerceIn(base.straightLeft, base.straightRight)
        tipsAnimator = timeAnimator(InkMotion.duration(InkMotion.FAST)) {
            tips = 1f - InkMotion.settle(it, InkMotion.FAST)
            invalidate()
        }
    }

    /** Back within reach: the neck fills in again from a thread. */
    private fun rejoin() {
        parted = false
        tipsAnimator?.cancel()
        tips = 0f
        bridgeAnimator?.cancel()
        bridge = 0f
        bridgeAnimator = timeAnimator(InkMotion.duration(InkMotion.DEFAULT)) {
            bridge = InkMotion.settle(it, InkMotion.DEFAULT)
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Drawn without a pre-draw pass having computed the body from where things are now (see
        // [bodyInputs]): compute it here first. A frame is asked for only when the shape changed,
        // so a hidden ink drawn again and again does not keep frames coming.
        val now = inputs()
        if (now != bodyInputs) {
            val signature = compute()
            lastInputs = now
            bodyInputs = if (visible) now else Float.NaN
            if (signature != lastSignature) {
                lastSignature = signature
                postInvalidateOnAnimation()
            }
        }
        if (!visible || body.isEmpty) return
        // Let go of the base and sinking through it (the list scrolled it down past the bar), it
        // melts into the bar: cut at the base, its last pixels read as a blade lying on the bar.
        val sinking = if (parted && base.isSet) InkBlend.sinkFade(body, base.y) else 1f
        val p = presence().coerceIn(0f, 1f) * sinking
        val a = accent().coerceIn(0f, 1f)
        fill.color = ColorUtils.blendARGB(paperColor, accentColor, a)
        fill.alpha = (fillAlpha * p).toInt()
        // A red drop needs no hairline; the paper pill does, against the paper cards.
        line.alpha = (lineAlpha * p * (1f - a)).toInt()

        val n = base.y
        val joinTo = if (parted || !base.isSet) null else base
        val gap = if (base.isSet) n - body.bottom else 0f
        val reach = REACH * min(body.width, body.height)
        // Drained by the gap, and while it rejoins by however much of the neck is not back yet.
        val drain = max(InkBlend.drain(gap, reach), 1f - bridge)
        val fillet = InkBlend.stretch(InkShapes.JOIN, gap)
        fillPath.rewind()
        linePath.rewind()
        InkBlend.outline(body, joinTo, fillet, true, ext, fillSink, join, drain)
        val joined = join.joined
        val lineTo = joinTo?.let {
            lineBase.y = it.y + if (onSurface) 0f else line.strokeWidth / 2f
            lineBase.straightLeft = it.straightLeft
            lineBase.straightRight = it.straightRight
            lineBase
        }
        InkBlend.outline(body, lineTo, fillet, false, 0f, lineSink, join, drain)
        // Drained through: the neck has pinched (not while it is still filling back in).
        if (joinTo != null && !joined && gap > 0f && bridge >= 1f) {
            drainedAt = gap
            part(gap)
        }

        var opening: Pair<Float, Float>? = if (joined) join.footLeft to join.footRight else null
        tipPath.rewind()
        if (base.isSet && body.bottom > n && !joined) {
            // A body passing through the base unjoined: cut by it, the base in front.
            val half = InkBlend.halfWidthAt(body, n)
            opening = body.centerX - half to body.centerX + half
        }
        if (tips > 0f && base.isSet && !onSurface) {
            // On a sheet the pill simply lets go: stray tips there read as loose outline.
            val len = min(tipGap * 0.5f, 12.dpToPx.toFloat()) * tips
            val foot = 5.dpToPx * tips
            InkBlend.tip(body.centerX, body.bottom, len, foot, true, 2.dpToPx.toFloat(), tipSink)
            InkBlend.tip(tipX, n, len, foot, false, 2.dpToPx.toFloat(), tipSink)
            if (opening == null) opening = tipX - foot to tipX + foot
        }

        val save = canvas.save()
        // Nothing below the base's hairline: under it the ink is the bar's or the sheet's.
        if (base.isSet) canvas.clipRect(0f, 0f, width.toFloat(), n + ext)
        canvas.drawPath(fillPath, fill)
        if (!tipPath.isEmpty) canvas.drawPath(tipPath, fill)
        // On a sheet, open the sheet's own top hairline under the neck, as the bar does.
        if (onSurface && opening != null) {
            val (l, r) = opening
            canvas.drawRect(l, n - 0.5f.dpToPx, r, n + ext, fill)
        }
        // The ink's hairline stops at the base, whose own hairline is open between the feet.
        if (base.isSet) {
            val lineFloor = if (joinTo != null && !onSurface) n + line.strokeWidth else n + 0.5f
            canvas.clipRect(0f, 0f, width.toFloat(), lineFloor)
        }
        canvas.drawPath(linePath, line)
        canvas.restoreToCount(save)

        val g = glyph
        val bottom = if (base.isSet) min(body.bottom, n) else body.bottom
        val size = 16.dpToPx
        if (g != null && a > 0.5f && min(body.width, bottom - body.top) >= size) {
            val cx = body.centerX.toInt()
            val cy = ((body.top + bottom) / 2f).toInt()
            g.setBounds(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
            // Gone by the time the pill is half out: the pill's own label comes in after it.
            g.alpha = (255 * p * ((a - 0.5f) / 0.5f).coerceIn(0f, 1f)).toInt()
            g.draw(canvas)
        }

        val pill = if (onSurface) null else navPill()?.second
        if (pill != null && (opening != null || ownsOpening)) {
            val shiftX = (loc[0] - navLoc[0]).toFloat()
            val shiftY = (loc[1] - navLoc[1]).toFloat()
            pill.opening = opening?.let { (l, r) -> l + shiftX to r + shiftX }
            // The bar draws above this view, and its seam (which opens its hairline between the
            // feet) also covered the first stretch of the neck's hairline, which runs flat on the
            // bar's line there: the neck's line came out of the seam a pixel higher and thinner
            // than the bar's, a step at each foot. The bar draws that stretch itself, over its
            // seam, from this very path, so the two lines are one line of one width.
            if (joined && lineTo != null) {
                barLinePath.set(linePath)
                barLinePath.offset(shiftX, shiftY)
                pill.setOpeningLine(barLinePath, line)
            } else {
                pill.setOpeningLine(null, null)
            }
            ownsOpening = opening != null
        }
    }

    private companion object {
        /** How long the rise runs, in seconds. */
        val RISE_S = InkMotion.duration(InkMotion.DEFAULT) + 0.06f

        /** The spread trails the welling up by this long. */
        const val RISE_LAG = 0.06f

        /** How far the ink stretches before it parts, as a share of the body's smaller side. */
        const val REACH = 0.75f

        /** At rest, it joins again only this much closer than the gap it last drained through. */
        val REJOIN_MARGIN = 2.dpToPx.toFloat()
    }
}
