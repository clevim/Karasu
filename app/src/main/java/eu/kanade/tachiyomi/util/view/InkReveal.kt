package eu.kanade.tachiyomi.util.view

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.animation.LinearInterpolator
import androidx.core.animation.doOnEnd
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Sumi: liquid ink that draws a sheet or a dialog in, with no drop before it.
 *
 * The window itself is clipped to an ink shape that grows from where it comes from (the bottom
 * edge for a sheet, the middle for a dialog), arrives with a short spring and settles; the
 * content shows only once the ink has settled. Closing runs the other way: the content goes
 * first and the ink flows back. The clip is removed at the end, so nothing changes at rest.
 */
object InkReveal {

    private val FOOT = 12.dpToPx.toFloat()

    private const val OPEN_MS = 640L
    private const val CLOSE_MS = 380L

    /**
     * A bottom sheet rising out of the bottom edge, its middle leading like a liquid.
     *
     * [base], when given, is where the ink starts, in the sheet's coordinates (the top of the
     * bottom bar, for a sheet that comes out of the bar); below it the sheet is behind the bar.
     * [onInkTop] hears where the ink's top edge is on each frame, so things riding on the sheet
     * can follow it.
     */
    fun sheet(
        sheet: View,
        content: View,
        window: Window?,
        opening: Boolean,
        onEnd: () -> Unit = {},
        base: (() -> Float?)? = null,
        onInkTop: ((Float) -> Unit)? = null,
        onShape: ((Path?) -> Unit)? = null,
        hairline: Boolean = false,
        clipContent: Boolean = true,
    ) {
        val radius = 28.dpToPx.toFloat()
        val lead = 44.dpToPx.toFloat()
        var strokeBottom = Float.MAX_VALUE
        animate(sheet, content, window, opening, {
            onInkTop?.invoke(0f)
            onShape?.invoke(null)
            onEnd()
        }, strokeLimit = { strokeBottom }, hairline = hairline, clipToInk = clipContent) { w, h, p, path, rect ->
            val grow = if (opening) spring(p) else ease(p)
            val width = w * (0.58f + 0.42f * ease(p))
            val rawBase = base?.invoke()
            if (h < 1f) {
                // Still below the screen (the first call comes before the sheet has moved): no ink
                // yet, and its top is where it will start, the bar's top. Reported as 0 it told
                // the sheet its ink already stood at its top, and the category pill jumped up to
                // it for a frame.
                onInkTop?.invoke(rawBase ?: 0f)
                path.reset()
                rect.setEmpty()
                onShape?.invoke(path)
                return@animate radius
            }
            val b = rawBase?.coerceIn(0f, h) ?: h
            strokeBottom = b
            // The spring may overshoot; the ink never leaves the sheet, or its corners go square.
            val height = min(b, (b + radius) * grow)
            val top = b - height
            onInkTop?.invoke(top)
            // The middle leads the sides while the ink is moving, then the edge goes flat.
            val bulge = min(lead, b * 0.3f) * sin(PI * min(1f, p * 1.15f)).toFloat()
            val left = (w - width) / 2f
            val right = left + width
            // The ink's sides stand lower than its middle (the bulge): the rectangle is the one
            // inside the ink, so the content clipped to it never shows above the ink's edge.
            rect.set(left, max(0f, top + bulge), right, h)
            path.reset()
            if (height < 2f || width < 2f) {
                onShape?.invoke(path)
                return@animate radius
            }
            val r = min(radius, min(width, height) / 2f)
            fun edge(x: Float): Float {
                val u = (x - w / 2f) / (width / 2f)
                return min(b, top + bulge * u * u)
            }
            // Where the ink stands on its base it spreads into two small concave feet, as the
            // category pill's neck meets the bar, so it never stands on it with square corners.
            val foot = if (base != null) min(FOOT, max(0f, b - (edge(left) + r))) else 0f
            if (foot > 0f) {
                path.moveTo(left - foot, h)
                path.lineTo(left - foot, b)
                path.quadTo(left, b, left, b - foot)
            } else {
                path.moveTo(left, h)
            }
            path.lineTo(left, edge(left) + r)
            path.quadTo(left, edge(left), left + r, edge(left + r))
            var x = left + r
            val step = (width - 2 * r) / 12f
            repeat(12) {
                x += step
                path.lineTo(x, edge(x))
            }
            path.quadTo(right, edge(right), right, edge(right) + r)
            if (foot > 0f) {
                path.lineTo(right, b - foot)
                path.quadTo(right, b, right + foot, b)
                path.lineTo(right + foot, h)
            } else {
                path.lineTo(right, h)
            }
            path.close()
            onShape?.invoke(path)
            radius
        }
    }

    /**
     * A sheet opened from a button: the ink starts as a drop where the button is (at the sheet's
     * top edge when the button sits above the sheet) and runs down and out until it fills the
     * sheet. Closing gathers it back into that point.
     */
    fun sheetFrom(
        sheet: View,
        content: View,
        window: Window?,
        originX: Float,
        originY: Float,
        opening: Boolean,
        onEnd: () -> Unit = {},
    ) {
        val radius = 28.dpToPx.toFloat()
        val seed = 36.dpToPx.toFloat()
        animate(sheet, content, window, opening, onEnd) { w, h, p, path, rect ->
            val ox = originX.coerceIn(seed / 2f, max(seed / 2f, w - seed / 2f))
            val oy = originY.coerceIn(0f, max(0f, h - seed))
            // Sideways it spreads with the spring; downward it trails a little, so it pours.
            val side = if (opening) spring(p) else ease(p)
            val down = if (opening) spring(max(0f, p * 1.15f - 0.15f)) else ease(p)
            // Kept inside the sheet: an overshoot past its edge would cut the round corners flat.
            val left = max(0f, (ox - seed / 2f) * (1f - side))
            val right = min(w, (ox + seed / 2f) + (w - ox - seed / 2f) * side)
            val top = max(0f, oy * (1f - side))
            val bottom = min(h, (oy + seed) + (h - oy - seed) * down)
            rect.set(left, top, right, bottom)
            path.reset()
            val ww = right - left
            val hh = bottom - top
            if (ww < 2f || hh < 2f) return@animate radius
            val r = min(min(ww, hh) / 2f, radius + (min(ww, hh) / 2f - radius) * (1f - ease(p)))
            path.addRoundRect(rect, r, r, Path.Direction.CW)
            r
        }
    }

    /** A dialog: a round blot opens in the middle and settles into the card. */
    fun dialog(decor: View, content: View?, window: Window?) {
        val radius = 28.dpToPx.toFloat()
        val seed = 48.dpToPx.toFloat()
        animate(decor, content, window, true, {}) { w, h, p, path, rect ->
            val grow = spring(p)
            // The height trails the width a little, so the blot stretches as it spreads.
            val ww = min(w, seed + (w - seed) * grow)
            val hh = min(h, seed + (h - seed) * spring(max(0f, p * 1.08f - 0.08f)))
            val r = min(min(ww, hh) / 2f, radius + (min(ww, hh) / 2f - radius) * (1f - ease(p)))
            rect.set((w - ww) / 2f, (h - hh) / 2f, (w + ww) / 2f, (h + hh) / 2f)
            path.reset()
            if (ww >= 2f && hh >= 2f) path.addRoundRect(rect, r, r, Path.Direction.CW)
            r
        }
    }

    /**
     * A menu: a blot opens at the corner where its button is (top end by default) and spreads
     * into the card. [fromEnd] false starts it at the start edge, [fromBottom] at the bottom, for
     * a menu that opened above its button.
     */
    fun menu(card: View, content: View?, fromEnd: Boolean = true, fromBottom: Boolean = false) {
        // The same corners as the menu's paper, so nothing changes when the clip comes off.
        val radius = 20.dpToPx.toFloat()
        val seed = 40.dpToPx.toFloat()
        val rtl = card.layoutDirection == View.LAYOUT_DIRECTION_RTL
        animate(card, content, null, true, {}, hairline = true) { w, h, p, path, rect ->
            // The width leads and the height follows, so the ink runs down from the corner.
            // Never wider or taller than the card: past its edge the round corners would be cut square.
            val ww = min(w, seed + (w - seed) * spring(p))
            val hh = min(h, seed + (h - seed) * spring(max(0f, p * 1.12f - 0.12f)))
            // At full size the clip takes the paper's own corners: a rounder clip would cut the
            // ends off the card's hairline and leave a bare vertical stroke beside the corner.
            val r = if (ww >= w - 0.5f && hh >= h - 0.5f) {
                radius
            } else {
                min(min(ww, hh) / 2f, radius + (min(ww, hh) / 2f - radius) * (1f - ease(p)))
            }
            val atRight = fromEnd != rtl
            val top = if (fromBottom) h - hh else 0f
            if (atRight) rect.set(w - ww, top, w, top + hh) else rect.set(0f, top, ww, top + hh)
            path.reset()
            if (ww >= 2f && hh >= 2f) path.addRoundRect(rect, r, r, Path.Direction.CW)
            r
        }
    }

    private fun animate(
        view: View,
        content: View?,
        window: Window?,
        opening: Boolean,
        onEnd: () -> Unit,
        strokeLimit: (() -> Float)? = null,
        hairline: Boolean = false,
        clipToInk: Boolean = true,
        shape: (w: Float, h: Float, p: Float, path: Path, rect: RectF) -> Float,
    ) {
        val path = Path()
        val rect = RectF()
        // The hairline follows the ink's moving edge. The card's own hairline belongs to its
        // final shape, so under the reveal only pieces of it showed (an arc, then a bottom line,
        // then the sides) and the edge that moves had none. Drawn twice as wide inside a clip to
        // the ink, the same 1dp shows whether or not the renderer applies the outline clip.
        val edgeLine = if (hairline) HairlineOverlay(view, path, strokeLimit) else null
        edgeLine?.let {
            it.setBounds(0, 0, view.width, view.height)
            view.overlay.add(it)
        }
        // While the ink grows the background's own hairline is hidden: it traces the final card,
        // and the reveal showed loose pieces of it (an arc, a bottom line, one side). A copy
        // without it stands in until the end, when the card's own drawable comes back.
        val ownBackground = view.background
        if (hairline && ownBackground is GradientDrawable) {
            (ownBackground.constantState?.newDrawable(view.resources)?.mutate() as? GradientDrawable)?.let {
                it.setStroke(0, Color.TRANSPARENT)
                view.background = it
            }
        }
        var progress = if (opening) 0f else 1f
        val oldProvider = view.outlineProvider
        val oldClip = view.clipToOutline
        val dim = window?.attributes?.dimAmount ?: 0f
        // Grow from the visible bottom edge, not from a part of the sheet below the screen.
        fun visibleHeight(v: View): Float {
            val parentHeight = (v.parent as? View)?.height ?: 0
            return if (parentHeight > 0) min(v.height, parentHeight - v.top).toFloat() else v.height.toFloat()
        }
        // The content is clipped to the ink as well: where the outline clip is not applied
        // (a software layer), a line of text could show beside the ink before it got there.
        // A view that clips its own drawing to the ink's path (the library's filter sheet) passes
        // clipToInk false: this rectangle, the one inside the round ink, cut its icons in half
        // where the ink already covered them.
        val clipContent = clipToInk && content != null && content.parent === view
        val clipPath = Path()
        val clipRect = RectF()
        val clipBounds = android.graphics.Rect()
        fun clipContentToInk() {
            if (!clipContent || content == null) return
            val r = shape(view.width.toFloat(), visibleHeight(view), progress, clipPath, clipRect)
            // A clip can only be a rectangle, and the ink is round: keep to the rectangle that
            // fits inside its round corners, or a letter in a corner would show beside the blot.
            val corner = (r * 0.3f).coerceAtMost(min(clipRect.width(), clipRect.height()) / 2f)
            clipBounds.set(
                (clipRect.left + corner - content.left).toInt(),
                (clipRect.top + corner - content.top).toInt(),
                (clipRect.right - corner - content.left).toInt(),
                (clipRect.bottom - corner - content.top).toInt(),
            )
            content.clipBounds = clipBounds
        }
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                val w = v.width.toFloat()
                val h = visibleHeight(v)
                val r = shape(w, h, progress, path, rect)
                if (rect.width() < 1f || rect.height() < 1f || w < 1f) {
                    // Nothing of the ink yet: clip to a single point, never to nothing (no clip).
                    outline.setRect(0, 0, 1, 1)
                    outline.alpha = 0f
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !path.isEmpty) {
                    outline.setPath(path)
                } else {
                    outline.setRoundRect(
                        rect.left.toInt(), rect.top.toInt(), rect.right.toInt(), rect.bottom.toInt(), r,
                    )
                }
            }
        }
        view.clipToOutline = true
        content?.alpha = contentAlpha(progress)
        clipContentToInk()
        ValueAnimator.ofFloat(progress, if (opening) 1f else 0f).apply {
            duration = if (opening) OPEN_MS else CLOSE_MS
            interpolator = LinearInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                content?.alpha = contentAlpha(progress)
                clipContentToInk()
                window?.setDimAmount(dim * ease(min(1f, progress * 1.4f)))
                view.invalidateOutline()
                edgeLine?.setBounds(0, 0, view.width, view.height)
                edgeLine?.invalidateSelf()
            }
            doOnEnd {
                edgeLine?.let { view.overlay.remove(it) }
                if (view.background !== ownBackground && hairline) view.background = ownBackground
                view.outlineProvider = oldProvider
                view.clipToOutline = oldClip
                view.invalidateOutline()
                if (opening) content?.alpha = 1f
                if (clipContent) content?.clipBounds = null
                window?.setDimAmount(dim)
                onEnd()
            }
            start()
        }
    }

    /**
     * The content comes in with the ink, starting on its second frame and fully in as the spring
     * reaches its size (about 0.17 of the run), so the card is never empty paper.
     * Closing runs it the other way: the content is gone before the ink pulls back.
     */
    private fun contentAlpha(p: Float): Float {
        val t = ((p - 0.05f) / 0.22f).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private fun ease(p: Float) = 1f - (1f - p.coerceIn(0f, 1f)).pow(3)

    /**
     * Arrives a touch past the mark and settles back, like a liquid finding its level, and never
     * falls short of the mark once it got there. The plain wave dips below 1 after its overshoot;
     * a card already at full size then shrank by a few percent and, for a few frames, showed what
     * was behind its edge (the "y" of the row under the categories menu).
     */
    private fun spring(p: Float): Float {
        if (p >= REACHED) return max(1f, wave(p))
        return wave(p)
    }

    /** Where the wave first reaches the mark: cos(9.5p) = 0. */
    private const val REACHED = 0.16534698f

    private fun wave(p: Float): Float {
        if (p <= 0f) return 0f
        if (p >= 1f) return 1f
        return 1f - exp(-5.2f * p) * cos(9.5f * p)
    }

    /** The hairline along the ink's current edge, drawn over the view while it is revealed. */
    private class HairlineOverlay(
        private val view: View,
        private val path: Path,
        private val limit: (() -> Float)?,
    ) : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2.dpToPx.toFloat()
            color = view.context.getResourceColor(eu.kanade.tachiyomi.R.attr.colorOutlineVariant)
        }

        override fun draw(canvas: android.graphics.Canvas) {
            if (path.isEmpty) return
            val save = canvas.save()
            canvas.clipPath(path)
            // Not below the ink's base (inside the bar), where its sides are hidden by the bar.
            limit?.invoke()?.takeIf { it < Float.MAX_VALUE }?.let {
                canvas.clipRect(0f, 0f, view.width.toFloat(), it + 0.5f)
            }
            canvas.drawPath(path, paint)
            canvas.restoreToCount(save)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }
}
