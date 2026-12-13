package eu.kanade.tachiyomi.util.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.View
import androidx.annotation.ColorInt
import androidx.recyclerview.widget.RecyclerView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor

/**
 * Design A (Sumi) lists: the rows between two titles sit on one raised card with rounded corners
 * and a hairline between rows, inset from the screen edges; the titles stay on the page above
 * their card. Drawing only: the rows, their clicks and their order are untouched, so rows need a
 * see-through background (see [inkRowBackground]).
 *
 * [isTitle] says whether the adapter position is a title; positions outside the list count as
 * titles. [cardColor] defaults to the raised surface; a list that already sits on a raised sheet
 * passes a step above it. [isActive] turns the cards off for an adapter that has none, for a
 * list that swaps adapters.
 */
class InkGroupCards(
    context: Context,
    @ColorInt cardColor: Int = context.getResourceColor(R.attr.colorPrimaryVariant),
    private val isActive: (RecyclerView) -> Boolean = { true },
    /** Ends a card after this position even with no title below it, to split a long run of rows. */
    private val endsGroup: (RecyclerView, Int) -> Boolean = { _, _ -> false },
    private val isTitle: (RecyclerView, Int) -> Boolean,
) : RecyclerView.ItemDecoration() {

    private val side = 16.dpToPx
    private val gap = 8.dpToPx
    private val radius = 16.dpToPx.toFloat()
    private val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardColor }
    private val hairline = Paint().apply {
        color = context.getResourceColor(R.attr.colorOutlineVariant)
        strokeWidth = 1.dpToPx.toFloat()
    }
    private val path = Path()
    private val rect = RectF()

    private fun isTitleAt(parent: RecyclerView, position: Int): Boolean {
        val count = parent.adapter?.itemCount ?: return true
        if (position !in 0 until count) return true
        return isTitle(parent, position)
    }

    private fun isFirst(parent: RecyclerView, position: Int) =
        isTitleAt(parent, position - 1) || endsGroup(parent, position - 1)

    private fun isLast(parent: RecyclerView, position: Int) =
        isTitleAt(parent, position + 1) || endsGroup(parent, position)

    override fun getItemOffsets(outRect: Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION || !isActive(parent)) return
        outRect.left = side
        outRect.right = side
        // A little air under each card, before the next title.
        if (!isTitleAt(parent, position) && isLast(parent, position)) outRect.bottom = gap
    }

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        if (!isActive(parent)) return
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION || isTitleAt(parent, position)) continue
            val first = isFirst(parent, position)
            val last = isLast(parent, position)
            val top = child.top + child.translationY
            val bottom = child.bottom + child.translationY
            rect.set(child.left.toFloat(), top, child.right.toFloat(), bottom)
            val topR = if (first) radius else 0f
            val bottomR = if (last) radius else 0f
            path.reset()
            path.addRoundRect(rect, floatArrayOf(topR, topR, topR, topR, bottomR, bottomR, bottomR, bottomR), Path.Direction.CW)
            canvas.drawPath(path, card)
            if (!first) {
                // On whole pixels, as Compose draws its dividers: a line centred on a fractional
                // y was smeared over four rows of pixels, wider and fainter than the Compose
                // screens' hairline.
                val y = kotlin.math.floor(top)
                canvas.drawRect(rect.left + side, y, rect.right - side, y + hairline.strokeWidth, hairline)
            }
        }
    }
}

/** A row background that only shows the press ripple, so an [InkGroupCards] card shows through. */
fun View.inkRowBackground() {
    background = android.graphics.drawable.RippleDrawable(
        android.content.res.ColorStateList.valueOf(context.getResourceColor(R.attr.colorControlHighlight)),
        null,
        android.graphics.drawable.ColorDrawable(android.graphics.Color.WHITE),
    )
}

/** One step above [R.attr.colorPrimaryVariant], for cards on a list that sits on a raised sheet. */
@ColorInt
fun Context.inkCardOnSheetColor(): Int = androidx.core.graphics.ColorUtils.blendARGB(
    getResourceColor(R.attr.colorPrimaryVariant),
    getResourceColor(R.attr.colorOnBackground),
    0.06f,
)

/** Design A: gives a plain view the raised card look (row card colour, rounded corners). */
fun View.inkCardBackground(radiusDp: Int = 16) {
    background = android.graphics.drawable.GradientDrawable().apply {
        setColor(context.getResourceColor(R.attr.karasuRowCardColor))
        cornerRadius = radiusDp * resources.displayMetrics.density
    }
}
