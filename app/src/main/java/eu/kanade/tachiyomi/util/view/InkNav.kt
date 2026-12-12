package eu.kanade.tachiyomi.util.view

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor

/**
 * The Sumi bottom bar: a floating pill of raised ink with a hairline border, inset from the
 * screen edges and above the system bar. The bar view itself keeps its full size, so every
 * height and translation calculation made with it stays valid; only its drawing floats.
 */
fun Context.inkNavPill(systemBottomInset: Int): Drawable {
    val pill = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 32.dpToPx.toFloat()
        setColor(getResourceColor(R.attr.colorPrimaryVariant))
        setStroke(1.dpToPx, getResourceColor(R.attr.colorOutlineVariant))
    }
    // Nothing behind the pill: the page shows around it, as a floating bar should. Collapsed sheets
    // (extensions, downloads, filters) carry their own surface down behind it.
    return InsetDrawable(
        pill,
        16.dpToPx,
        6.dpToPx,
        16.dpToPx,
        systemBottomInset + 10.dpToPx,
    )
}
