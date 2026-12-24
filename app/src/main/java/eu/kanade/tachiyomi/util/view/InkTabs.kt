package eu.kanade.tachiyomi.util.view

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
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
 *
 * [plain] keeps every word in one face and size, chosen or not, so nothing jumps when the choice
 * changes: for tabs that are buttons first (a tap opens that page) and show which one is chosen
 * only as much as [setInkTabsChosen] says, by colour and the dot.
 */
fun TabLayout.applyInkWordTabs(scrollable: Boolean, dotLift: Int = 0, plain: Boolean = false) {
    val tabs = this
    background = null
    if (scrollable) {
        tabMode = TabLayout.MODE_SCROLLABLE
        tabGravity = TabLayout.GRAVITY_START
        // Each word sits 12dp inside its tab; 4dp more puts the first and last words on the
        // screen's 16dp margin, like the rows under them (at 0 they stood 4dp outside it).
        setPaddingRelative(INK_TAB_EDGE_DP.dpToPx, 0, INK_TAB_EDGE_DP.dpToPx, 0)
        clipToPadding = false
    }
    val accent = context.getResourceColor(R.attr.colorPrimary)
    val dot = InkDotIndicator(accent, dotLift)
    setTag(R.id.ink_tabs_dot, dot)
    setSelectedTabIndicator(dot)
    setSelectedTabIndicatorColor(accent)
    setSelectedTabIndicatorGravity(TabLayout.INDICATOR_GRAVITY_BOTTOM)
    // Full width, so the dot takes the tab's own centre, where its word is centred. Fitted to
    // the content, it was centred on bounds that a count badge or a word restyled after the
    // measure pulled aside (14px off under "Extensions").
    setTabIndicatorFullWidth(true)
    setTabTextColors(
        context.getResourceColor(R.attr.colorOnSurfaceVariant),
        context.getResourceColor(R.attr.colorOnBackground),
    )
    tabRippleColor = null
    val mincho = context.themeTypeface(R.attr.karasuDisplayFont)
    val body = context.themeTypeface(R.attr.karasuBodyFont) ?: Typeface.DEFAULT
    val colors = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
        intArrayOf(
            context.getResourceColor(R.attr.colorOnBackground),
            context.getResourceColor(R.attr.colorOnSurfaceVariant),
        ),
    )
    val selectedSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, if (plain) 14f else 17f, resources.displayMetrics)
    val restSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, if (plain) 14f else 13f, resources.displayMetrics)
    fun styleTabs() {
        for (i in 0 until tabs.tabCount) {
            val tab = tabs.getTabAt(i) ?: continue
            val selected = i == tabs.selectedTabPosition
            // TabLayout resets the size of its own text view on every measure, so a size set on it
            // never sticks and restyling it after each layout looped forever. A text view of our
            // own (id text1, so TabLayout still fills in the label) keeps what we give it.
            val text = (tab.customView as? TextView)?.takeIf { it.tag === INK_TAB_TAG }
                ?: TextView(context).apply {
                    id = android.R.id.text1
                    tag = INK_TAB_TAG
                    gravity = Gravity.CENTER
                    isSingleLine = true
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(colors)
                }.also { tab.customView = it }
            val face = if (selected && !plain) mincho ?: Typeface.DEFAULT_BOLD else body
            val size = if (selected) selectedSize else restSize
            if (text.typeface != face) text.typeface = face
            if (text.textSize != size) text.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            val padBottom = if (plain) INK_PLAIN_TAB_BOTTOM_DP.dpToPx else 8.dpToPx
            if (tab.view.paddingBottom != padBottom) tab.view.setPadding(12.dpToPx, 0, 12.dpToPx, padBottom)
        }
        // Tabs a pager rebuilds come with the default colours: give them the choice as it stands.
        if (plain) setInkTabsChosen((getTag(R.id.ink_tabs_chosen) as? Float) ?: 1f)
    }
    styleTabs()
    // A pager rebuilds its tabs after this runs. Style each new tab once it is added, rather than
    // after every layout pass.
    (getChildAt(0) as? ViewGroup)?.setOnHierarchyChangeListener(
        object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) {
                tabs.post { styleTabs() }
            }
            override fun onChildViewRemoved(parent: View?, child: View?) = Unit
        },
    )
    addOnTabSelectedListener(
        object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) = styleTabs()
            override fun onTabUnselected(tab: TabLayout.Tab?) = Unit
            override fun onTabReselected(tab: TabLayout.Tab?) = Unit
        },
    )
}

private val INK_TAB_TAG = Any()

/**
 * For [applyInkWordTabs] with plain words: how much the chosen tab stands out, 0..1. At 0 every
 * word reads the same and there is no dot (a pill of buttons); at 1 the chosen word takes the
 * full ink colour, the others stay muted, and the dot shows under it.
 */
fun TabLayout.setInkTabsChosen(amount: Float) {
    val a = amount.coerceIn(0f, 1f)
    setTag(R.id.ink_tabs_chosen, a)
    val on = context.getResourceColor(R.attr.colorOnBackground)
    val muted = ColorUtils.blendARGB(on, context.getResourceColor(R.attr.colorOnSurfaceVariant), a)
    val colors = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
        intArrayOf(on, muted),
    )
    for (i in 0 until tabCount) {
        val text = getTabAt(i)?.customView as? TextView ?: continue
        if (text.textColors != colors) text.setTextColor(colors)
    }
    (getTag(R.id.ink_tabs_dot) as? Drawable)?.alpha = (255 * a).toInt()
    invalidate()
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

/** Plain tabs sit on a pill whose middle is this much above the tab row's: the word centred on it. */
private const val INK_PLAIN_TAB_BOTTOM_DP = 4

/** With the tab's own 12dp, the scrollable words line up on the 16dp screen margin. */
private const val INK_TAB_EDGE_DP = 4
