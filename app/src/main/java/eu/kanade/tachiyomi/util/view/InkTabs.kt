package eu.kanade.tachiyomi.util.view

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.view.children
import com.google.android.material.tabs.TabLayout
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor

/**
 * Design A: the tabs are words, like the bottom bar. The chosen one is set in Mincho and carries
 * a small red dot under it; the others stay small and muted. No track, no underline.
 *
 * [scrollable] lines the words up from the start; otherwise they keep sharing the width.
 * [dotLift] raises the dot, for tabs drawn on a pill shorter than the tab row.
 */
fun TabLayout.applyInkWordTabs(scrollable: Boolean, dotLift: Int = 0) {
    val tabs = this
    background = null
    if (scrollable) {
        tabMode = TabLayout.MODE_SCROLLABLE
        tabGravity = TabLayout.GRAVITY_START
        setPadding(0, 0, 0, 0)
    }
    val accent = context.getResourceColor(R.attr.colorPrimary)
    setSelectedTabIndicator(InkDotIndicator(accent, dotLift))
    setSelectedTabIndicatorColor(accent)
    setSelectedTabIndicatorGravity(TabLayout.INDICATOR_GRAVITY_BOTTOM)
    setTabIndicatorFullWidth(false)
    setTabTextColors(
        context.getResourceColor(R.attr.colorOnSurfaceVariant),
        context.getResourceColor(R.attr.colorOnBackground),
    )
    tabRippleColor = null
    val mincho = context.themeTypeface(R.attr.karasuDisplayFont)
    fun styleTabs() {
        for (i in 0 until tabs.tabCount) {
            val tab = tabs.getTabAt(i) ?: continue
            val selected = i == tabs.selectedTabPosition
            (tab.view as ViewGroup).children.filterIsInstance<TextView>().forEach { text ->
                val face = if (selected) mincho ?: Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                val size = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP,
                    if (selected) 17f else 13f,
                    resources.displayMetrics,
                )
                // Only touch what differs, so the layout pass below settles instead of looping.
                if (text.isAllCaps) text.isAllCaps = false
                if (text.typeface != face) text.typeface = face
                if (text.textSize != size) text.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            }
            if (tab.view.paddingBottom != 8.dpToPx) tab.view.setPadding(12.dpToPx, 0, 12.dpToPx, 8.dpToPx)
        }
    }
    styleTabs()
    // A pager rebuilds its tabs (and their text views) after this runs, which left the first
    // chosen tab in the plain face until another one was picked. Restyle after every layout.
    viewTreeObserver.addOnGlobalLayoutListener { styleTabs() }
    addOnTabSelectedListener(
        object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) = styleTabs()
            override fun onTabUnselected(tab: TabLayout.Tab?) = Unit
            override fun onTabReselected(tab: TabLayout.Tab?) = Unit
        },
    )
}

/** The red dot under the chosen tab, centred whatever the width TabLayout gives it. */
private class InkDotIndicator(@ColorInt color: Int, private val lift: Int) : Drawable() {
    private val size = 5.dpToPx
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    override fun draw(canvas: Canvas) {
        val r = size / 2f
        canvas.drawCircle(bounds.exactCenterX(), bounds.bottom - lift - r, r, paint)
    }

    override fun getIntrinsicHeight() = size
    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }
    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
