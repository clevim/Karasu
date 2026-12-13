package eu.kanade.tachiyomi.util.view

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.animation.LinearInterpolator
import androidx.core.animation.doOnEnd
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.ink.InkBlend
import eu.kanade.tachiyomi.util.view.ink.InkMotion
import eu.kanade.tachiyomi.util.view.ink.InkPathSink
import eu.kanade.tachiyomi.util.view.ink.InkRect
import eu.kanade.tachiyomi.util.view.ink.InkReveals
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Sumi: liquid ink that draws a sheet, a dialog or a menu in.
 *
 * Every frame's shape comes from [InkReveals] (plain geometry, tested on the JVM): the final
 * card's own rounded rectangle, grown from where it comes from, with its own corner radius from
 * the first frame. The view is clipped to it by its outline as a round rect, which also casts the
 * shadow, so the clip, the shadow and the hairline are one shape. Closing runs the same frames
 * back. The clip is removed at the end, so nothing changes at rest.
 */
object InkReveal {

    private val SHEET_RADIUS get() = InkShapes.SHEET
    private val DIALOG_RADIUS get() = InkShapes.DIALOG
    private val MENU_RADIUS get() = InkShapes.MENU

    /** How long an opening runs, in seconds: until its slowest edge has settled. */
    val OPEN_S = InkMotion.duration(InkMotion.DEFAULT * 0.8f) + InkReveals.POUR_LAG

    /** Closing runs the same frames back, a little quicker. */
    private const val CLOSE_SPEED = 1.5f

    /**
     * A bottom sheet rising out of the bottom edge. Every frame is the sheet's own shape
     * ([InkReveals.sheet]): full width, its round top corners, only its height grows.
     *
     * [base], when given, is where the ink starts, in the sheet's coordinates (the top of the
     * bottom bar, for a sheet that comes out of the bar); below it the sheet is behind the bar.
     * [onInkTop] hears where the ink's top edge is on each frame, so things riding on the sheet
     * can follow it. [onShape] gets the frame's outline (null at the end), for a view that clips
     * its own drawing to it. [cornerRadius] is the sheet's own top corner.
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
        cornerRadius: Float = SHEET_RADIUS,
    ) {
        var strokeBottom = Float.MAX_VALUE
        val ended = {
            onInkTop?.invoke(0f)
            onShape?.invoke(null)
            onEnd()
        }
        animate(
            sheet, content, window, opening, ended,
            strokeLimit = { strokeBottom }, hairline = hairline, onShape = onShape, contentByCover = true,
        ) { t, w, h, out ->
            val rawBase = base?.invoke()
            if (h < 1f) {
                // Still below the screen (the first call comes before the sheet has moved): no
                // ink yet, and its top is where it will start, the bar's top.
                onInkTop?.invoke(rawBase ?: 0f)
                return@animate out.setEmpty()
            }
            val b = rawBase?.coerceIn(0f, h) ?: h
            strokeBottom = b
            InkReveals.sheet(t, w, h, b, cornerRadius, out)
            onInkTop?.invoke(if (out.isEmpty) b else out.top)
            out
        }
    }

    /**
     * A sheet opened from a button: the ink starts as a drop where the button is and runs out
     * and down until it fills the sheet ([InkReveals.sheetFrom]). Closing gathers it back.
     */
    fun sheetFrom(
        sheet: View,
        content: View,
        window: Window?,
        originX: Float,
        originY: Float,
        opening: Boolean,
        onEnd: () -> Unit = {},
        cornerRadius: Float = SHEET_RADIUS,
    ) {
        val seed = 36.dpToPx.toFloat()
        animate(sheet, content, window, opening, onEnd, contentByCover = true) { t, w, h, out ->
            InkReveals.sheetFrom(t, w, h, originX, originY, seed, cornerRadius, out)
        }
    }

    /**
     * A dialog: the card grows out of its middle in its own shape ([InkReveals.card]). The ink is
     * kept to the card, not the whole window: the window is wider than the card by the
     * background's insets, and a clip of the window's size squared the card's edges off and cast
     * a rectangular shadow around it.
     */
    fun dialog(decor: View, content: View?, window: Window?) {
        val seed = 56.dpToPx.toFloat()
        val inset = android.graphics.Rect()
        decor.background?.getPadding(inset)
        val card = InkRect()
        animate(decor, content, window, true, {}) { t, w, h, out ->
            card.set(inset.left.toFloat(), inset.top.toFloat(), w - inset.right, h - inset.bottom, DIALOG_RADIUS)
            InkReveals.card(t, card, seed, out)
        }
    }

    /**
     * A menu: a drop opens at the corner where its button is (top end by default) and runs into
     * the card ([InkReveals.menu]), with the card's own corners on every frame. [fromEnd] false
     * starts it at the start edge, [fromBottom] at the bottom, for a menu that opened above.
     */
    fun menu(card: View, content: View?, fromEnd: Boolean = true, fromBottom: Boolean = false) {
        val seed = 40.dpToPx.toFloat()
        val atRight = fromEnd != (card.layoutDirection == View.LAYOUT_DIRECTION_RTL)
        animate(card, content, null, true, {}, hairline = true) { t, w, h, out ->
            InkReveals.menu(t, w, h, atRight, fromBottom, seed, MENU_RADIUS, out)
        }
    }

    /**
     * Runs an opening (or a closing, the same frames back) on [view]. [frame] gives the ink's
     * shape at a time in seconds; the view's outline is that shape as a round rect, which clips
     * the view and its children and casts its shadow on every API level (a path outline clips
     * only from API 33). Nothing else clips: the content is a child, so the outline holds it.
     */
    private fun animate(
        view: View,
        content: View?,
        window: Window?,
        opening: Boolean,
        onEnd: () -> Unit,
        strokeLimit: (() -> Float)? = null,
        hairline: Boolean = false,
        onShape: ((Path?) -> Unit)? = null,
        contentByCover: Boolean = false,
        frame: (t: Float, w: Float, h: Float, out: InkRect) -> InkRect,
    ) {
        val ink = InkRect()
        val landed = InkRect()
        var landedCover = 0f
        val path = Path()
        val sink = AndroidInkPath(path)
        var t = if (opening) 0f else OPEN_S
        // Grow from the visible bottom edge, not from a part of the sheet below the screen.
        fun visibleHeight(v: View): Float {
            val parentHeight = (v.parent as? View)?.height ?: 0
            return if (parentHeight > 0) min(v.height, parentHeight - v.top).toFloat() else v.height.toFloat()
        }
        fun shape(): InkRect {
            frame(t, view.width.toFloat(), visibleHeight(view), ink)
            path.reset()
            if (!ink.isEmpty) InkBlend.roundRect(ink, sink)
            return ink
        }
        // The hairline follows the ink's moving edge; the card's own one traces the final card
        // and showed in loose pieces under the reveal, so a copy without it stands in till the end.
        val edgeLine = if (hairline) HairlineOverlay(view, path, strokeLimit) else null
        edgeLine?.let {
            it.setBounds(0, 0, view.width, view.height)
            view.overlay.add(it)
        }
        val ownBackground = view.background
        if (hairline && ownBackground is GradientDrawable) {
            (ownBackground.constantState?.newDrawable(view.resources)?.mutate() as? GradientDrawable)?.let {
                it.setStroke(0, Color.TRANSPARENT)
                view.background = it
            }
        }
        val oldProvider = view.outlineProvider
        val oldClip = view.clipToOutline
        val dim = window?.attributes?.dimAmount ?: 0f
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                val r = shape()
                if (r.isEmpty) {
                    // Nothing of the ink yet: clip to a single point, never to nothing (no clip).
                    outline.setRect(0, 0, 1, 1)
                    outline.alpha = 0f
                } else {
                    outline.setRoundRect(
                        r.left.roundToInt(), r.top.roundToInt(), r.right.roundToInt(), r.bottom.roundToInt(), r.radius,
                    )
                    outline.alpha = 1f
                }
            }
        }
        view.clipToOutline = true
        fun step() {
            val p = (t / OPEN_S).coerceIn(0f, 1f)
            content?.alpha = if (contentByCover) {
                val w = view.width.toFloat()
                val h = visibleHeight(view)
                // Against the landed ink's own cover: a sheet out of the bar never covers the
                // part of itself behind the bar. Taken once, before the frame's own shape, as the
                // frame function also tells listeners where the ink is.
                if (landedCover <= 0f) landedCover = cover(frame(OPEN_S, w, h, landed), w, h)
                val now = cover(shape(), w, h)
                if (landedCover <= 0f) 0f else coverAlpha(now / landedCover)
            } else {
                contentAlpha(p, opening)
            }
            window?.setDimAmount(dim * min(1f, p * 1.4f))
            view.invalidateOutline()
            if (onShape != null) {
                shape()
                onShape(path)
            }
            edgeLine?.setBounds(0, 0, view.width, view.height)
            edgeLine?.invalidateSelf()
        }
        step()
        val seconds = if (opening) OPEN_S else OPEN_S / CLOSE_SPEED
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (seconds * 1000f).toLong()
            interpolator = LinearInterpolator()
            addUpdateListener {
                val f = it.animatedFraction
                t = if (opening) f * OPEN_S else (1f - f) * OPEN_S
                step()
            }
            doOnEnd {
                edgeLine?.let { view.overlay.remove(it) }
                if (view.background !== ownBackground && hairline) view.background = ownBackground
                view.outlineProvider = oldProvider
                view.clipToOutline = oldClip
                view.invalidateOutline()
                if (opening) content?.alpha = 1f
                window?.setDimAmount(dim)
                onEnd()
            }
            start()
        }
    }

    /** How much of a [w] x [h] view the [ink] covers, 0..1. */
    private fun cover(ink: InkRect, w: Float, h: Float): Float {
        if (ink.isEmpty || w <= 0f || h <= 0f) return 0f
        val iw = (min(ink.right, w) - max(ink.left, 0f)).coerceAtLeast(0f)
        val ih = (min(ink.bottom, h) - max(ink.top, 0f)).coerceAtLeast(0f)
        return iw * ih / (w * h)
    }

    /**
     * For a sheet, over the page: its content comes in by how much of the sheet the ink covers
     * ([covered], of the landed ink), from half to nine tenths. By time it came in while the ink
     * was a narrow column, and cut words and chips stood over the page around it.
     */
    private fun coverAlpha(covered: Float): Float {
        val c = ((covered - 0.5f) / 0.4f).coerceIn(0f, 1f)
        return c * c * (3 - 2 * c)
    }

    /**
     * The content comes in with the ink, from its second frame, fully in once the ink is most of
     * its size, so the card is never empty paper. Closing, it is gone before the ink pulls back.
     */
    private fun contentAlpha(p: Float, opening: Boolean): Float {
        val t = if (opening) ((p - 0.04f) / 0.3f) else ((p - 0.55f) / 0.4f)
        val c = t.coerceIn(0f, 1f)
        return c * c * (3 - 2 * c)
    }

    /** Writes an ink outline into an Android [Path]. */
    class AndroidInkPath(val path: Path) : InkPathSink {
        override fun moveTo(x: Float, y: Float) = path.moveTo(x, y)
        override fun lineTo(x: Float, y: Float) = path.lineTo(x, y)
        override fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) =
            path.cubicTo(x1, y1, x2, y2, x, y)
        override fun close() = path.close()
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
