package eu.kanade.tachiyomi.ui.setting

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroupAdapter
import androidx.recyclerview.widget.RecyclerView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor

/**
 * Sumi settings (design A): the rows between two group titles sit on one raised card with
 * rounded corners and a hairline between rows, inset from the screen edges; the titles stay on
 * the page above their card. Drawing only: the rows, their clicks and their order are untouched.
 */
class InkPreferenceCards(context: Context) : RecyclerView.ItemDecoration() {

    private val side = 16.dpToPx
    private val gap = 8.dpToPx
    private val radius = 16.dpToPx.toFloat()
    private val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getResourceColor(R.attr.colorPrimaryVariant) }
    private val hairline = Paint().apply {
        color = context.getResourceColor(R.attr.colorOutlineVariant)
        strokeWidth = 1.dpToPx.toFloat()
    }
    private val path = Path()
    private val rect = RectF()

    private fun isTitle(parent: RecyclerView, position: Int): Boolean {
        val adapter = parent.adapter as? PreferenceGroupAdapter ?: return false
        if (position !in 0 until adapter.itemCount) return true
        return adapter.getItem(position) is PreferenceCategory
    }

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) return
        outRect.left = side
        outRect.right = side
        // A little air under each card, before the next title.
        if (!isTitle(parent, position) && isTitle(parent, position + 1)) outRect.bottom = gap
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION || isTitle(parent, position)) continue
            val first = isTitle(parent, position - 1)
            val last = isTitle(parent, position + 1)
            val top = child.top + child.translationY
            val bottom = child.bottom + child.translationY
            rect.set(child.left.toFloat(), top, child.right.toFloat(), bottom)
            val topR = if (first) radius else 0f
            val bottomR = if (last) radius else 0f
            path.reset()
            path.addRoundRect(rect, floatArrayOf(topR, topR, topR, topR, bottomR, bottomR, bottomR, bottomR), Path.Direction.CW)
            canvas.drawPath(path, card)
            if (!first) canvas.drawLine(rect.left + side, top, rect.right - side, top, hairline)
        }
    }
}
