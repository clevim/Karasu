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
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.graphics.ColorUtils
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Sumi: liquid ink between a floating pill and the bottom bar.
 *
 * It draws the pill itself (the floating view keeps only its content) and a neck that joins it
 * to the bottom bar's pill. The neck stretches thinner as the two drift apart, comes unstuck
 * past a distance and pulls back into two drops, and joins up again when they come close.
 * [rise] makes the pill well up out of the bar.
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

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getResourceColor(R.attr.colorPrimaryVariant) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.dpToPx.toFloat()
        color = context.getResourceColor(R.attr.colorOutlineVariant)
    }
    private val paperColor = fill.color
    private val accentColor = context.getResourceColor(R.attr.colorSecondary)
    private val fillAlpha = fill.alpha
    private val lineAlpha = line.alpha

    private val neckHalf = 20.dpToPx.toFloat()
    private val flare = 14.dpToPx.toFloat()
    private val detachGap = 76.dpToPx.toFloat()
    private val attachGap = 56.dpToPx.toFloat()
    private val overlap = 6.dpToPx.toFloat()

    private val shape = Path()
    private val piece = Path()
    private val lowerDrop = Path()
    private val drawn = RectF()
    private val loc = IntArray(2)
    private val navLoc = IntArray(2)

    private var attached = true

    /** 1 joined, 0.5 pinched to a point, 0 pulled back into the two bodies. */
    private var bond = 1f
    private var bondAnimator: ValueAnimator? = null

    private var rise = 1f
    private var riseAnimator: ValueAnimator? = null

    private var lastSignature = 0f
    private var ownsOpening = false

    private val preDraw = ViewTreeObserver.OnPreDrawListener {
        val signature = compute()
        if (signature != lastSignature) {
            lastSignature = signature
            invalidate()
        }
        true
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Wells the pill up out of the bottom bar. */
    fun rise() {
        riseAnimator?.cancel()
        attached = true
        bond = 1f
        bondAnimator?.cancel()
        riseAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 620
            interpolator = LinearInterpolator()
            addUpdateListener {
                rise = it.animatedValue as Float
                applyContentAlpha()
                invalidate()
            }
            start()
        }
        rise = 0f
        applyContentAlpha()
        invalidate()
    }

    private fun applyContentAlpha() {
        val a = ((rise - 0.55f) / 0.45f).coerceIn(0f, 1f)
        content.forEach { it.alpha = a }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(preDraw)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDraw)
        riseAnimator?.cancel()
        bondAnimator?.cancel()
        releaseOpening()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: android.view.MotionEvent?): Boolean = false

    private fun navPill(): Pair<View, InkNavPill>? {
        val nav = rootView.findViewById<View>(R.id.bottom_nav) ?: return null
        val pill = nav.background as? InkNavPill ?: return null
        if (!nav.isShown) return null
        return nav to pill
    }

    private fun releaseOpening() {
        if (ownsOpening) {
            navPill()?.second?.opening = null
            ownsOpening = false
        }
    }

    // Geometry of the last frame, in this view's coordinates.
    private var top = 0f
    private var navTop = Float.NaN
    private var navLeft = 0f
    private var navRight = 0f
    private var xTop = 0f
    private var xBottom = 0f
    private var navLeaving = false
    private var onSurface = false

    /** Works out this frame's shape and returns a signature of it, to redraw only on change. */
    private fun compute(): Float {
        val c = card?.invoke()
        val p = presence().coerceIn(0f, 1f)
        if (c == null || c.isEmpty || p <= 0f || !isShown) {
            drawn.setEmpty()
            releaseOpening()
            return -1f
        }
        getLocationOnScreen(loc)
        val s = surface?.invoke()?.takeIf { !it.isEmpty }
        onSurface = s != null
        val nav = if (s == null) navPill() else null
        // The bar sliding away (as the list scrolls) pulls the ink back up into the pill.
        navLeaving = nav != null && nav.first.translationY > 2.dpToPx
        if (s != null) {
            // The bar's seam belongs to the sheet now.
            releaseOpening()
            navTop = s.top
            navLeft = s.left
            navRight = s.right
            if (navRight - navLeft < (neckHalf + flare) * 4f) navTop = Float.NaN
        } else if (nav != null) {
            val (navView, pill) = nav
            navView.getLocationOnScreen(navLoc)
            val pr = pill.pillRect(navView)
            navTop = (navLoc[1] - loc[1] + pr.top).toFloat()
            navLeft = (navLoc[0] - loc[0] + pr.left).toFloat()
            navRight = (navLoc[0] - loc[0] + pr.right).toFloat()
            // Not laid out yet, or too narrow to carry a neck: as if there were no bar.
            if (navRight - navLeft < (neckHalf + flare) * 4f) navTop = Float.NaN
        } else {
            navTop = Float.NaN
        }

        // Rising: the bead on the bar is the start of the pill. It first wells up as a drop to the
        // pill's height, then the same drop spreads sideways into the pill, with no break between.
        if (rise < 1f && !navTop.isNaN()) {
            val foot = neckHalf + flare
            val cx = c.centerX().coerceIn(navLeft + foot, max(navLeft + foot, navRight - foot))
            val up = easeOut((rise / 0.55f).coerceIn(0f, 1f))
            val out = easeInOut(((rise - 0.3f) / 0.7f).coerceIn(0f, 1f))
            val dropWidth = lerp(foot * 1.2f, min(c.height(), c.width()), up)
            val width = lerp(dropWidth, c.width(), out)
            val centerX = lerp(cx, c.centerX(), out)
            drawn.set(
                centerX - width / 2f,
                lerp(navTop - 4.dpToPx, c.top, up),
                centerX + width / 2f,
                lerp(navTop, c.bottom, up),
            )
        } else {
            drawn.set(c)
        }

        val gap = if (navTop.isNaN()) Float.MAX_VALUE else navTop - drawn.bottom
        xTop = drawn.centerX()
        val foot = neckHalf + flare
        val over = !navTop.isNaN() && xTop in (navLeft + foot)..(navRight - foot)
        if (rise >= 1f) {
            // A pill sunk into the bar (gap at or under 0) is joined to it with no neck at all, so
            // it stays attached: once it rises out of the bar its neck is there from the start.
            if (attached && (!over || navLeaving || gap > detachGap)) setAttached(false)
            if (!attached && over && !navLeaving && gap <= attachGap) setAttached(true)
        }
        xBottom = xTop.coerceIn(navLeft + foot, max(navLeft + foot, navRight - foot))
        top = drawn.top
        return drawn.left * 3f + drawn.top * 5f + drawn.right * 7f + drawn.bottom * 11f +
            navTop * 13f + bond * 17f + rise * 19f + p * 23f
    }

    private fun setAttached(value: Boolean) {
        if (attached == value) return
        attached = value
        bondAnimator?.cancel()
        bondAnimator = ValueAnimator.ofFloat(bond, if (value) 1f else 0f).apply {
            duration = if (value) 380 else 260
            interpolator = if (value) OvershootInterpolator(0.6f) else DecelerateInterpolator()
            addUpdateListener {
                bond = (it.animatedValue as Float).coerceIn(0f, 1f)
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (drawn.isEmpty) return
        val p = presence().coerceIn(0f, 1f)
        val a = accent().coerceIn(0f, 1f)
        fill.color = ColorUtils.blendARGB(paperColor, accentColor, a)
        fill.alpha = (fillAlpha * p).toInt()
        // A red drop needs no hairline; the paper pill does, against the paper cards.
        line.alpha = (lineAlpha * p * (1f - a)).toInt()

        val r = min(drawn.height(), drawn.width()) / 2f
        shape.rewind()
        shape.addRoundRect(drawn, r, r, Path.Direction.CW)
        lowerDrop.rewind()

        var opening: Pair<Float, Float>? = null
        var merged = false
        val n = navTop
        val y0 = drawn.bottom
        val gap = n - y0
        if (!n.isNaN() && gap <= 0f && drawn.top < n) {
            // Sunk into the bar (the folded drop, the pill at rest): the body stands in the bar
            // and rises out of it through two concave feet, as one piece of ink with it.
            val cy = drawn.top + r
            val half = if (n >= cy) {
                drawn.width() / 2f
            } else {
                val d = cy - n
                drawn.width() / 2f - r + sqrt(max(0f, r * r - d * d))
            }
            val fl = min(flare, max(3.dpToPx.toFloat(), (n - drawn.top) * 0.45f))
            val xl = drawn.centerX() - half
            val xr = drawn.centerX() + half
            val ext = 3.dpToPx.toFloat()
            piece.rewind()
            piece.moveTo(xl - fl, n + ext)
            piece.lineTo(xl - fl, n)
            piece.quadTo(xl, n, xl + fl * 0.15f, n - fl)
            piece.lineTo(xr - fl * 0.15f, n - fl)
            piece.quadTo(xr, n, xr + fl, n)
            piece.lineTo(xr + fl, n + ext)
            piece.close()
            shape.op(piece, Path.Op.UNION)
            opening = xl - fl to xr + fl
            merged = true
        } else if (!n.isNaN() && gap > 0f && bond > 0f) {
            // Shorter gaps leave less room for the flares; longer ones stretch the neck thinner.
            val fl = min(flare, max(4.dpToPx.toFloat(), gap * 0.8f))
            val thin = (1f - max(0f, gap - 12.dpToPx) / (detachGap * 1.15f)).coerceIn(0.32f, 1f)
            // A short gap gets a slim waist and feet that flare well past it, so the neck reads
            // as a liquid bridge with curved sides. A waist as wide as its feet read as a block
            // (two square tabs) and hid what was behind it.
            val half = min(neckHalf, max(3.dpToPx.toFloat(), gap * 0.45f))
            val foot = half * thin + fl
            if (bond >= 0.5f) {
                val m = half * thin * ((bond - 0.5f) * 2f).coerceIn(0.04f, 1f)
                neck(piece, y0, n, xTop, xBottom, m, foot)
                shape.op(piece, Path.Op.UNION)
                opening = xBottom - foot to xBottom + foot
            } else if (!onSurface) {
                // On a sheet the pill simply lets go: two drops left on the sheet's edge read as
                // stray outline under the pill.
                val t = bond * 2f
                val len = gap * 0.5f * t
                val footD = foot * sqrt(t)
                drop(piece, y0, len, xTop, footD, down = true)
                shape.op(piece, Path.Op.UNION)
                drop(lowerDrop, n, len, xBottom, footD, down = false)
                opening = xBottom - footD to xBottom + footD
            }
        }

        val fillSave = canvas.save()
        // Sunk into the bar or the sheet, the body below their edge is theirs: drawn, it would lie
        // over the sheet's own content.
        if (merged) canvas.clipRect(0f, 0f, width.toFloat(), n + 3.dpToPx / 2f)
        canvas.drawPath(shape, fill)
        canvas.restoreToCount(fillSave)
        if (!lowerDrop.isEmpty) canvas.drawPath(lowerDrop, fill)
        // On a sheet, open the sheet's own top hairline under the neck, as the bar does: left
        // closed, the neck's two sides read as loose stubs standing on a line. It goes before
        // the neck's own outline, which meets the sheet's edge flat at the feet: drawn after, it
        // cut the ends of those curves off and left two short stubs at the join.
        if (onSurface && opening != null) {
            val (a, b) = opening
            canvas.drawRect(a, n - 0.5f.dpToPx, b, n + 1.5f.dpToPx, fill)
        }
        // The hairline stops where the ink meets the bar, whose own hairline is open there.
        val save = canvas.save()
        // Down to the bottom of the opening cut in the line below, so the feet's curves run on
        // until they meet that line: stopped at n + 0.5 they ended a dp short, as two stubs.
        if (!n.isNaN()) canvas.clipRect(0f, 0f, width.toFloat(), n + 3.dpToPx / 2f)
        canvas.drawPath(shape, line)
        if (!lowerDrop.isEmpty) canvas.drawPath(lowerDrop, line)
        canvas.restoreToCount(save)

        val g = glyph
        val bottom = if (n.isNaN()) drawn.bottom else min(drawn.bottom, n)
        val size = 16.dpToPx
        if (g != null && a > 0f && min(drawn.width(), bottom - drawn.top) >= size) {
            val cx = drawn.centerX().toInt()
            val cy = ((drawn.top + bottom) / 2f).toInt()
            g.setBounds(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
            g.alpha = (255 * p * a * a).toInt()
            g.draw(canvas)
        }

        val pill = if (onSurface) null else navPill()?.second
        if (pill != null && (opening != null || ownsOpening)) {
            val shift = (loc[0] - navLoc[0]).toFloat()
            pill.opening = opening?.let { (a, b) -> a + shift to b + shift }
            ownsOpening = opening != null
        }
    }

    private fun neck(path: Path, y0: Float, n: Float, xt: Float, xb: Float, m: Float, foot: Float) {
        val mid = (y0 + n) / 2f
        val xm = (xt + xb) / 2f
        val ext = 3.dpToPx.toFloat()
        path.rewind()
        path.moveTo(xb - foot, n + ext)
        path.lineTo(xb - foot, n)
        // Each side is two fillets: flat along the body it leaves, then turning into the waist,
        // so the outline is concave all the way (no straight, square-looking walls).
        path.cubicTo(xb - m - (foot - m) * 0.35f, n, xm - m, n - (n - mid) * 0.35f, xm - m, mid)
        path.cubicTo(xm - m, mid - (mid - y0) * 0.65f, xt - m - (foot - m) * 0.35f, y0, xt - foot, y0)
        path.lineTo(xt - foot, y0 - overlap)
        path.lineTo(xt + foot, y0 - overlap)
        path.lineTo(xt + foot, y0)
        path.cubicTo(xt + m + (foot - m) * 0.35f, y0, xm + m, mid - (mid - y0) * 0.65f, xm + m, mid)
        path.cubicTo(xm + m, n - (n - mid) * 0.35f, xb + m + (foot - m) * 0.35f, n, xb + foot, n)
        path.lineTo(xb + foot, n + ext)
        path.close()
    }

    /** A drop hanging from [y] ([down]) or standing on it, [len] long. */
    private fun drop(path: Path, y: Float, len: Float, x: Float, foot: Float, down: Boolean) {
        val s = if (down) 1f else -1f
        val tip = y + s * len
        path.rewind()
        path.moveTo(x - foot, y - s * overlap)
        path.lineTo(x - foot, y)
        path.cubicTo(x - foot * 0.4f, y, x - foot * 0.25f, tip, x, tip)
        path.cubicTo(x + foot * 0.25f, tip, x + foot * 0.4f, y, x + foot, y)
        path.lineTo(x + foot, y - s * overlap)
        path.close()
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)

    private fun easeInOut(t: Float) = t * t * (3f - 2f * t)
}
