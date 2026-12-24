package eu.kanade.tachiyomi.ui.reader

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import android.view.View
import android.view.animation.PathInterpolator
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor

/**
 * Trickplay for the reader's page slider: while the slider is held, a card over the thumb shows
 * the page under it, its neighbours faded at the sides and the page number in a pill. Drawn on
 * one full-screen view that takes no touches, so the slider keeps the gesture.
 *
 * The card grows out of the thumb with a uniform scale, so its rounded shape is the final one
 * from the first frame. Pages are drawn from what the reader has already fetched; a page not yet
 * loaded shows its number on a plain card, and nothing is fetched just for the preview.
 */
class PageScrubPreview(context: Context) : View(context) {

    private val surface = context.getResourceColor(R.attr.colorPrimaryVariant)
    private val ink = context.getResourceColor(R.attr.colorOnBackground)
    private val muted = context.getResourceColor(R.attr.colorOnSurfaceVariant)
    private val accent = context.getResourceColor(R.attr.colorPrimary)
    private val outline = context.getResourceColor(R.attr.colorOutlineVariant)
    private val mincho: Typeface =
        ResourcesCompat.getFont(context, R.font.zen_kaku_gothic_new_bold) ?: Typeface.DEFAULT_BOLD

    private val cardWidth = 72f.dpToPx
    private val cardHeight = 106f.dpToPx
    private val sideWidth = 52f.dpToPx
    private val sideHeight = 76f.dpToPx
    private val sideGap = 10f.dpToPx
    private val pillHeight = 26f.dpToPx
    private val margin = 12f.dpToPx

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f.dpToPx
    }
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val matrix = Matrix()
    private val rect = RectF()

    /** Thumbnails of the open chapter by page index; cleared when the chapter changes. */
    // Bounded by bytes, not by count: a long-strip page decoded at the card's width was several
    // MB on its own, and 24 of them could take well over 100 MB on a webtoon.
    private val thumbs = object : LruCache<Int, Bitmap>(THUMBS_BYTES) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
    }
    private var chapterKey: Long? = null

    private var pages: List<ReaderPage> = emptyList()
    private var index = 0
    private var anchorX = 0f
    private var anchorY = 0f
    private var progress = 0f
    private var animator: ValueAnimator? = null

    /** True while the card is up or on its way up. */
    var isShowing = false
        private set

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    /** Puts the card up over ([x], [y]), the thumb's centre and the slider's top, in this view. */
    fun show(chapterId: Long?, pages: List<ReaderPage>, index: Int, x: Float, y: Float) {
        if (chapterId != chapterKey) {
            thumbs.evictAll()
            chapterKey = chapterId
        }
        this.pages = pages
        this.index = index
        anchorX = x
        anchorY = y
        isShowing = true
        animateTo(1f, 200L)
    }

    /** Follows the thumb while the slider is held. */
    fun move(index: Int, x: Float) {
        if (!isShowing) return
        if (index == this.index && x == anchorX) return
        this.index = index
        anchorX = x
        invalidate()
    }

    fun hide() {
        if (!isShowing) return
        isShowing = false
        animateTo(0f, 140L)
    }

    /**
     * The thumbnail of page [i], decoded small, or null when the page isn't loaded. Decoding
     * reads the page's file, so call it off the main thread; [onThumbnail] then redraws.
     */
    fun decode(i: Int): Bitmap? {
        thumbs.get(i)?.let { return it }
        val page = pages.getOrNull(i) ?: return null
        if (page.status != Page.State.Ready) return null
        val stream = page.stream ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            stream().use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= cardWidth * 1.5f) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = stream().use { BitmapFactory.decodeStream(it, null, options) } ?: return null
            // A tall strip only ever shows its top ([drawPage]): keep three widths of it, which
            // still reads as "tall" there, and let the rest of the page go.
            val keep = bitmap.width * 3
            if (bitmap.height <= keep) return bitmap
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, keep).also { if (it !== bitmap) bitmap.recycle() }
        } catch (_: Throwable) {
            null
        }
    }

    fun onThumbnail(i: Int, bitmap: Bitmap) {
        thumbs.put(i, bitmap)
        if (isShowing && kotlin.math.abs(i - index) <= 1) invalidate()
    }

    /** Pages whose thumbnails the card shows now and has not decoded yet. */
    fun missing(): List<Int> =
        listOf(index, index - 1, index + 1).filter { it in pages.indices && thumbs.get(it) == null }

    private fun animateTo(target: Float, duration: Long) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(progress, target).apply {
            this.duration = duration
            interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (progress <= 0.001f || pages.isEmpty()) return
        val pillBottom = anchorY - 8f.dpToPx
        val pillTop = pillBottom - pillHeight
        val cardBottom = pillTop - 6f.dpToPx
        val cardTop = cardBottom - cardHeight
        // Keep the card and its neighbours on screen, whatever the thumb's position.
        val reach = cardWidth / 2f + sideGap + sideWidth
        val centre = anchorX.coerceIn(margin + reach, (width - margin - reach).coerceAtLeast(margin + reach))

        canvas.save()
        val scale = 0.55f + 0.45f * progress
        canvas.scale(scale, scale, anchorX, anchorY)
        val alpha = (255 * progress).toInt().coerceIn(0, 255)

        // Neighbours first, behind the card.
        val sideTop = cardBottom - sideHeight - 4f.dpToPx
        listOf(-1, 1).forEach { side ->
            val i = index + side
            if (i !in pages.indices) return@forEach
            val left = if (side < 0) {
                centre - cardWidth / 2f - sideGap - sideWidth
            } else {
                centre + cardWidth / 2f + sideGap
            }
            rect.set(left, sideTop, left + sideWidth, sideTop + sideHeight)
            drawPage(canvas, i, rect, 7f.dpToPx, (alpha * 0.45f).toInt(), false)
        }

        rect.set(centre - cardWidth / 2f, cardTop, centre + cardWidth / 2f, cardBottom)
        drawPage(canvas, index, rect, 9f.dpToPx, alpha, true)

        // The number, in the Mincho pill.
        val label = (index + 1).toString()
        text.typeface = mincho
        text.textSize = 14f.dpToPx
        val pillWidth = (text.measureText(label) + 24f.dpToPx).coerceAtLeast(44f.dpToPx)
        rect.set(centre - pillWidth / 2f, pillTop, centre + pillWidth / 2f, pillBottom)
        fill.color = ColorUtils.setAlphaComponent(surface, alpha)
        canvas.drawRoundRect(rect, pillHeight / 2f, pillHeight / 2f, fill)
        stroke.color = ColorUtils.setAlphaComponent(accent, alpha)
        canvas.drawRoundRect(rect, pillHeight / 2f, pillHeight / 2f, stroke)
        text.color = ColorUtils.setAlphaComponent(ink, alpha)
        val baseline = rect.centerY() - (text.descent() + text.ascent()) / 2f
        canvas.drawText(label, rect.centerX(), baseline, text)
        canvas.restore()
    }

    private fun drawPage(canvas: Canvas, i: Int, box: RectF, radius: Float, alpha: Int, current: Boolean) {
        fill.color = ColorUtils.setAlphaComponent(surface, alpha)
        canvas.drawRoundRect(box, radius, radius, fill)
        val bitmap = thumbs.get(i)
        if (bitmap != null && !bitmap.isRecycled) {
            val scale = maxOf(box.width() / bitmap.width, box.height() / bitmap.height)
            matrix.setScale(scale, scale)
            matrix.postTranslate(
                box.left + (box.width() - bitmap.width * scale) / 2f,
                // A tall strip shows its top, where its page starts.
                box.top + if (bitmap.height * scale > box.height() * 1.6f) 0f else (box.height() - bitmap.height * scale) / 2f,
            )
            image.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(matrix)
            }
            image.alpha = alpha
            canvas.drawRoundRect(box, radius, radius, image)
        } else {
            text.typeface = mincho
            text.textSize = (if (current) 22f else 16f).dpToPx
            text.color = ColorUtils.setAlphaComponent(muted, alpha)
            val baseline = box.centerY() - (text.descent() + text.ascent()) / 2f
            canvas.drawText((i + 1).toString(), box.centerX(), baseline, text)
        }
        stroke.color = ColorUtils.setAlphaComponent(if (current) accent else outline, alpha)
        canvas.drawRoundRect(box, radius, radius, stroke)
    }

    private companion object {
        /** The thumbnails kept, in bytes: the three on the card and a few on either side. */
        const val THUMBS_BYTES = 16 * 1024 * 1024
    }
}
