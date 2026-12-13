package eu.kanade.tachiyomi.util.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.core.content.ContextCompat
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.getResourceColor

/**
 * Design A: a cover that has no image shows the crow's head on its sun, on raised paper,
 * instead of an empty block of the manga's colour. Drawn as the view's foreground, so the
 * cover keeps its size and scale type and the next real image simply clears it.
 */
class InkCoverPlaceholder(context: Context) : Drawable() {

    private val paper = context.getResourceColor(R.attr.colorPrimaryVariant)
    private val sun = ContextCompat.getDrawable(context, R.drawable.karasu_emblem_head_sun)!!.mutate().apply {
        setTint(context.getResourceColor(R.attr.colorSecondary))
        alpha = 0xD8
    }
    private val body = ContextCompat.getDrawable(context, R.drawable.karasu_emblem_head_body)!!.mutate().apply {
        setTint(context.getResourceColor(R.attr.colorOnBackground))
        alpha = 0xD8
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        canvas.drawColor(paper)
        val size = (minOf(b.width(), b.height()) * 0.42f).toInt()
        val left = b.left + (b.width() - size) / 2
        val top = b.top + (b.height() - size) / 2
        sun.setBounds(left, top, left + size, top + size)
        body.setBounds(left, top, left + size, top + size)
        sun.draw(canvas)
        body.draw(canvas)
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    companion object {
        /** Shows the placeholder on [view] under the ink style, or clears it. */
        fun set(view: ImageView, show: Boolean) {
            view.foreground = if (show && view.context.isInkStyle()) InkCoverPlaceholder(view.context) else null
        }
    }
}
