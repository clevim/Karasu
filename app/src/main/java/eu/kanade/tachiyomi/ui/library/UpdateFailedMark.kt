package eu.kanade.tachiyomi.ui.library

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.core.view.isVisible

/**
 * A drop of vermilion ink running down from the top edge of a cover: the series did not update
 * the last time the library did. Hanko red so it reads the same in every theme, with a white
 * stroke in the drop that says "look here".
 *
 * Drawn, not a picture, so the drip can grow out of the edge when it first shows.
 */
class UpdateFailedMark @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = VERMILION }
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val path = Path()

    /** 0 with nothing out of the edge, 1 with the drop fully down. */
    private var grown = 1f
    private var animator: ValueAnimator? = null

    /** Shows or hides the mark; showing it after it was hidden lets the drip run down again. */
    fun setFailed(failed: Boolean) {
        if (failed == isVisible) return
        animator?.cancel()
        isVisible = failed
        if (!failed) return
        grown = 0f
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520
            interpolator = OvershootInterpolator(1.6f)
            addUpdateListener {
                grown = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        grown = 1f
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = w / 2f
        // Where the drop sits: it runs from the edge down to its full length as it grows.
        val dropY = r + (h - 2 * r) * grown
        path.reset()
        // A band hugging the top edge, narrowing into the neck of the drip.
        path.moveTo(w * 0.08f, 0f)
        path.lineTo(w * 0.92f, 0f)
        path.cubicTo(w * 0.78f, h * 0.10f, w * 0.80f, dropY - r * 0.9f, w / 2f + r, dropY)
        // The round drop at the bottom.
        path.arcTo(w / 2f - r, dropY - r, w / 2f + r, dropY + r, 0f, 180f, false)
        path.cubicTo(w * 0.20f, dropY - r * 0.9f, w * 0.22f, h * 0.10f, w * 0.08f, 0f)
        path.close()
        canvas.drawPath(path, ink)
        if (grown > 0.6f) {
            // "!" inside the drop.
            mark.alpha = (((grown - 0.6f) / 0.4f).coerceIn(0f, 1f) * 255).toInt()
            mark.strokeWidth = r * 0.26f
            canvas.drawLine(w / 2f, dropY - r * 0.52f, w / 2f, dropY + r * 0.1f, mark)
            canvas.drawPoint(w / 2f, dropY + r * 0.46f, mark)
        }
    }

    private companion object {
        const val VERMILION = 0xFFC8402E.toInt()
    }
}
