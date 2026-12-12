package eu.kanade.tachiyomi.widget

import android.app.Activity
import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.view.children
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.core.view.updateLayoutParams
import androidx.core.widget.NestedScrollView
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.TabbedBottomSheetBinding
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.util.view.themeTypeface
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.rootWindowInsetsCompat
import eu.kanade.tachiyomi.util.view.expand
import karasu.util.lang.getString
import kotlin.math.max

abstract class TabbedBottomSheetDialog(private val activity: Activity) :
    E2EBottomSheetDialog<TabbedBottomSheetBinding>(activity) {

    override fun createBinding(inflater: LayoutInflater) = TabbedBottomSheetBinding.inflate(inflater)

    open var offset = -1
    init {
        val height = activity.window.decorView.rootWindowInsetsCompat!!.getInsets(systemBars()).top
        binding.pager.maxHeight = activity.window.decorView.height - height - 125.dpToPx

        val adapter = TabbedSheetAdapter()
        binding.pager.offscreenPageLimit = 2
        binding.pager.adapter = adapter
        binding.tabs.setupWithViewPager(binding.pager)
        if (activity.isInkStyle()) inkTabs()
    }

    /**
     * Design A: the tabs are words, like the bottom bar. The chosen one is set in Mincho and
     * carries a small red dot under it; the others stay small and muted. No track, no underline.
     */
    private fun inkTabs() {
        val tabs = binding.tabs
        val context = tabs.context
        tabs.background = null
        tabs.tabMode = TabLayout.MODE_SCROLLABLE
        tabs.tabGravity = TabLayout.GRAVITY_START
        tabs.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = 8.dpToPx
            topMargin = 14.dpToPx
            bottomMargin = 4.dpToPx
        }
        tabs.setPadding(0, 0, 0, 0)
        val accent = context.getResourceColor(R.attr.colorPrimary)
        tabs.setSelectedTabIndicator(InkDotIndicator(accent))
        tabs.setSelectedTabIndicatorColor(accent)
        tabs.setSelectedTabIndicatorGravity(TabLayout.INDICATOR_GRAVITY_BOTTOM)
        tabs.setTabIndicatorFullWidth(false)
        tabs.setTabTextColors(
            context.getResourceColor(R.attr.colorOnSurfaceVariant),
            context.getResourceColor(R.attr.colorOnBackground),
        )
        tabs.tabRippleColor = null
        val mincho = context.themeTypeface(R.attr.karasuDisplayFont)
        fun styleTabs() {
            for (i in 0 until tabs.tabCount) {
                val tab = tabs.getTabAt(i) ?: continue
                val selected = i == tabs.selectedTabPosition
                (tab.view as ViewGroup).children.filterIsInstance<TextView>().forEach { text ->
                    text.isAllCaps = false
                    text.typeface = if (selected) mincho ?: Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    text.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (selected) 17f else 13f)
                }
                tab.view.setPadding(12.dpToPx, 0, 12.dpToPx, 8.dpToPx)
            }
        }
        styleTabs()
        tabs.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab?) = styleTabs()
                override fun onTabUnselected(tab: TabLayout.Tab?) = Unit
                override fun onTabReselected(tab: TabLayout.Tab?) = Unit
            },
        )
    }

    /** The red dot under the chosen tab, centred whatever the width TabLayout gives it. */
    private class InkDotIndicator(@ColorInt color: Int) : Drawable() {
        private val size = 5.dpToPx
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        override fun draw(canvas: Canvas) {
            val r = size / 2f
            canvas.drawCircle(bounds.exactCenterX(), bounds.bottom - r, r, paint)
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

    override fun onStart() {
        super.onStart()
        sheetBehavior.skipCollapsed = true
        sheetBehavior.expand()
        getTabViews().forEachIndexed { index, nestedScrollView ->
            val view = nestedScrollView as? NestedScrollView
            view?.isNestedScrollingEnabled = binding.pager.currentItem == index
            view?.requestLayout()
        }
        binding.tabs.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener {
                override fun onTabSelected(tab: TabLayout.Tab?) {
                    val view = getTabViews()[tab?.position ?: 0] as? NestedScrollView
                    view?.isNestedScrollingEnabled = true
                    view?.requestLayout()
                }

                override fun onTabUnselected(tab: TabLayout.Tab?) {
                    val view = getTabViews()[tab?.position ?: 0] as? NestedScrollView
                    view?.isNestedScrollingEnabled = false
                    view?.requestLayout()
                }

                override fun onTabReselected(tab: TabLayout.Tab?) {
                    val view = getTabViews()[tab?.position ?: 0] as? NestedScrollView
                    view?.isNestedScrollingEnabled = true
                    view?.requestLayout()
                }
            },
        )
    }

    abstract fun getTabViews(): List<View>

    abstract fun getTabTitles(): List<StringResource>

    private inner class TabbedSheetAdapter : ViewPagerAdapter() {

        override fun createView(container: ViewGroup, position: Int): View {
            return getTabViews()[position]
        }

        override fun getCount(): Int {
            return getTabViews().size
        }

        override fun getPageTitle(position: Int): CharSequence {
            return activity.getString(getTabTitles()[position])
        }
    }
}

class MeasuredViewPager @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewPager(context, attrs) {

    var maxHeight = 0
        set(value) {
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var heightSpec = heightMeasureSpec
        super.onMeasure(widthMeasureSpec, heightSpec)
        var height = 0
        val childWidthSpec = MeasureSpec.makeMeasureSpec(
            max(0, MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight),
            MeasureSpec.getMode(widthMeasureSpec),
        )
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.measure(childWidthSpec, MeasureSpec.UNSPECIFIED)
            val h = child.measuredHeight
            if (h > height) height = h
        }
        if (height != 0) {
            heightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        }
        if (maxHeight < height + (rootWindowInsetsCompat?.getInsets(systemBars())?.bottom ?: 0)) {
            heightSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST)
        }
        super.onMeasure(widthMeasureSpec, heightSpec)
    }
}
