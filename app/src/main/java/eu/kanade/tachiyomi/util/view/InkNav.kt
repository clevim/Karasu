package eu.kanade.tachiyomi.util.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor

/**
 * The Sumi bottom bar: a floating pill of raised ink with a hairline border, inset from the
 * screen edges and above the system bar. The bar view itself keeps its full size, so every
 * height and translation calculation made with it stays valid; only its drawing floats.
 * Nothing is painted around the pill: the page shows past it.
 */
fun Context.inkNavPill(systemBottomInset: Int): InkNavPill = InkNavPill(this, systemBottomInset)

class InkNavPill(context: Context, private val systemBottomInset: Int) : Drawable() {

    private val fillColor = context.getResourceColor(R.attr.colorPrimaryVariant)
    private val stroke = 1.dpToPx
    private val pill = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = InkShapes.BAR
        setColor(fillColor)
        setStroke(stroke, context.getResourceColor(R.attr.colorOutlineVariant))
    }
    private val sides = 16.dpToPx
    private val top = 6.dpToPx
    private val bottom = 10.dpToPx
    private val seam = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor }

    /** Top of the pill, from the top of the bar view. */
    val pillTop: Int get() = top

    /** The pill, in the coordinates of [bar], the view this is the background of. */
    fun pillRect(bar: android.view.View): Rect =
        Rect(sides, top, bar.width - sides, bar.height - systemBottomInset - bottom)

    /**
     * A stretch of the pill's top edge, in the bar's x coordinates, left without its hairline:
     * something drawn above (the extensions tabs) flows into the pill there.
     */
    var opening: Pair<Float, Float>? = null
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    private var openingLine: Path? = null
    private var openingLinePaint: Paint? = null

    /**
     * The hairline of whatever flows in through [opening], in the bar's coordinates. The seam
     * that opens the bar's line also covers the first stretch of that hairline, which runs flat on
     * the bar's line at each foot, so the bar draws it again over the seam: one line, one width,
     * from the bar into the neck. Set on every frame the neck is drawn, so it always redraws.
     */
    fun setOpeningLine(path: Path?, paint: Paint?) {
        if (path == null && openingLine == null) return
        openingLine = path
        openingLinePaint = paint
        invalidateSelf()
    }

    /**
     * Like [opening], for a sheet whose ink is rising out of the bar: its own stretch, so the
     * category pill's neck and the sheet's foot can both stand on the bar in the same frame.
     */
    var sheetOpening: Pair<Float, Float>? = null
        set(value) {
            if (field == value) return
            field = value
            invalidateSelf()
        }

    /** The pill's corner radius ([InkShapes.BAR]); its straight top runs between two of them. */
    val radius = InkShapes.BAR

    /**
     * How far a sheet that comes out of the bar is joined to it, 0..1. Joined, the pill's top
     * corners go square and its top hairline opens, so the sheet and the bar read as one piece
     * of ink.
     */
    var join: Float = 0f
        set(value) {
            val v = value.coerceIn(0f, 1f)
            if (field == v) return
            field = v
            val top = radius * (1f - v)
            pill.cornerRadii = floatArrayOf(top, top, top, top, radius, radius, radius, radius)
            invalidateSelf()
        }

    override fun onBoundsChange(bounds: Rect) {
        pill.setBounds(bounds.left + sides, bounds.top + top, bounds.right - sides, bounds.bottom - systemBottomInset - bottom)
    }

    override fun draw(canvas: Canvas) {
        pill.draw(canvas)
        if (join > 0f) {
            val b = pill.bounds
            val inset = radius * (1f - join) + stroke
            val y = b.top.toFloat()
            canvas.drawRect(b.left + inset, y - 0.5f, b.right - inset, y + stroke * 1.5f, seam)
        }
        val y = pill.bounds.top.toFloat()
        sheetOpening?.let { (from, to) -> canvas.drawRect(from, y - 0.5f, to, y + stroke * 1.5f, seam) }
        val (from, to) = opening ?: return
        canvas.drawRect(from, y - 0.5f, to, y + stroke * 1.5f, seam)
        val line = openingLine
        val paint = openingLinePaint
        if (line != null && paint != null) {
            val save = canvas.save()
            canvas.clipRect(from, y - 0.5f, to, y + stroke * 1.5f)
            canvas.drawPath(line, paint)
            canvas.restoreToCount(save)
        }
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(pill.bounds, radius)
    }

    override fun setAlpha(alpha: Int) {
        pill.alpha = alpha
        seam.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        pill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
