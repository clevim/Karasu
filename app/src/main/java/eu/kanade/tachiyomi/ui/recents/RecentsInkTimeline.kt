package eu.kanade.tachiyomi.ui.recents

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.recyclerview.widget.RecyclerView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.isLTR

/**
 * Sumi recents (design A): a hairline rail down the left of each run of entries, with a dot at
 * every cover — the accent where a chapter is being read, ink where one is new, grey once read.
 * It replaces the row dividers, and is drawn over the rows, whose backgrounds would hide it.
 */
class RecentsInkTimeline(context: Context) : RecyclerView.ItemDecoration() {

    private val railX = 20.dpToPx.toFloat()
    private val radius = 4.5f * context.resources.displayMetrics.density
    private val rail = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getResourceColor(R.attr.colorOutlineVariant)
        strokeWidth = context.resources.displayMetrics.density
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accent = context.getResourceColor(R.attr.colorPrimary)
    private val ink = context.getResourceColor(R.attr.colorOnBackground)
    private val read = context.getResourceColor(R.attr.colorOutline)

    override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        val ltr = parent.context.resources.isLTR
        val x = if (ltr) railX else parent.width - railX
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val holder = parent.getChildViewHolder(child) as? RecentMangaHolder ?: continue
            if (holder.inkDotState == RecentMangaHolder.INK_DOT_NONE) continue
            val top = child.top + child.translationY
            val bottom = child.bottom + child.translationY
            c.drawLine(x, top, x, bottom, rail)
            dot.color = when (holder.inkDotState) {
                RecentMangaHolder.INK_DOT_READING -> accent
                RecentMangaHolder.INK_DOT_READ -> read
                else -> ink
            }
            c.drawCircle(x, top + holder.inkDotCenterY, radius, dot)
        }
    }
}
