package eu.kanade.tachiyomi.ui.base

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View.MeasureSpec
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.textview.MaterialTextView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.contextCompatDrawable
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.util.view.themeTypeface

@SuppressLint("CustomViewStyleable")
class CenteredToolbar@JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    BaseToolbar(context, attrs) {

    override fun onFinishInflate() {
        super.onFinishInflate()
        toolbarTitle = findViewById<MaterialTextView>(R.id.toolbar_title)
        toolbarTitle.setTextAppearance(titleTextAppearance)
        toolbarTitle.setTextColor(context.getResourceColor(R.attr.actionBarTintColor))
        // Design A: the compact title reads in the Mincho title face, like every other header.
        if (context.isInkStyle()) {
            context.themeTypeface(R.attr.karasuTitleFont)?.let { toolbarTitle.typeface = it }
            toolbarTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            toolbarTitle.maxLines = 1
            toolbarTitle.ellipsize = android.text.TextUtils.TruncateAt.END
        }
        collapseIcon = context.contextCompatDrawable(R.drawable.ic_arrow_back_24dp)?.apply {
            setTint(context.getResourceColor(R.attr.actionBarTintColor))
        }
    }

    /**
     * Sumi: the root title sits at the toolbar's true centre. The stock toolbar centres it only
     * between its neighbours, so with three action icons against one navigation icon (the
     * Migration tab) it stood well left of centre. It keeps the centre when it fits there, moves
     * toward the side with room when it does not, and is cut short only past the whole room.
     */
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (!context.isInkStyle() || !onRoot || !hasToolbarTitle || !toolbarTitle.isVisible) return
        val title = toolbarTitle
        val centre = width / 2
        var leftBound = paddingLeft
        var rightBound = width - paddingRight
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child === title || child.visibility == GONE || child.width == 0) continue
            if ((child.left + child.right) / 2 < centre) {
                leftBound = maxOf(leftBound, child.right)
            } else {
                rightBound = minOf(rightBound, child.left)
            }
        }
        if (rightBound <= leftBound) return
        // The title's own width, not the one the stock toolbar measured: that one was already cut
        // to the room between the icons, so the title read "Source migr..." with room to spare.
        title.measure(
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(title.measuredHeight, MeasureSpec.EXACTLY),
        )
        val natural = title.measuredWidth
        // Centred if it fits there; otherwise as close to the centre as the icons allow, and cut
        // short only when it is wider than the whole room between them.
        val w = minOf(natural, rightBound - leftBound)
        title.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(title.measuredHeight, MeasureSpec.EXACTLY),
        )
        val left = (centre - w / 2).coerceIn(leftBound, rightBound - w)
        title.layout(left, title.top, left + w, title.top + title.measuredHeight)
    }

    override fun setCustomTitle(title: CharSequence?) {
        super.setCustomTitle(title)
        toolbarTitle.updateLayoutParams<LayoutParams> {
            gravity = if (!onRoot) Gravity.START else Gravity.CENTER
        }
        toolbarTitle.compoundDrawablePadding = if (!onRoot) 6.dpToPx else 0
    }
}
