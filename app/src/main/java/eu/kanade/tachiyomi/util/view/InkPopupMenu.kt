package eu.kanade.tachiyomi.util.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import kotlin.math.min

/**
 * Sumi: the small menus (a row's three dots, a download button, a spinner) as an ink card.
 *
 * It draws the items of an existing [Menu] on the same raised paper as the main menu and opens
 * with the same ink, from the corner nearest the button. A tap goes back through the menu itself
 * ([Menu.performIdentifierAction]), so the PopupMenu's own click listener runs unchanged and every
 * screen keeps its logic. A submenu replaces the list in place. Outside Sumi nothing changes.
 */
object InkPopupMenu {

    /** Least room between a menu card and the screen edge. */
    private const val MENU_EDGE_DP = 12

    /**
     * Shows [menu] as an ink card anchored on [anchor]. [gravity] is the PopupMenu's: END lines
     * the card up with the anchor's end edge, anything else with its start edge.
     */
    @SuppressLint("RestrictedApi")
    fun show(
        anchor: View,
        menu: Menu,
        gravity: Int = Gravity.NO_GRAVITY,
        showIcons: Boolean = false,
        include: (MenuItem) -> Boolean = { true },
    ): PopupWindow? {
        val context = anchor.context
        if (!anchor.isAttachedToWindow) return null

        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.sumi_menu_background)
            elevation = 6f.dpToPx
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val window = PopupWindow(card, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            animationStyle = 0
            elevation = 6f.dpToPx
        }

        // Set once the card is placed; a submenu opens from the same edge.
        var opensUpward = false
        var placeX = 0
        // Tallest a card gets; past it the list scrolls.
        val maxH = (anchor.resources.displayMetrics.heightPixels * 0.7f).toInt()

        fun fill(items: Menu) {
            list.removeAllViews()
            for (i in 0 until items.size()) {
                val item = items.getItem(i)
                if (!item.isVisible || (items === menu && !include(item))) continue
                list.addView(
                    row(context, item, showIcons) {
                        val sub = item.subMenu
                        if (item.hasSubMenu() && sub != null) {
                            fill(sub)
                            card.measure(
                                View.MeasureSpec.makeMeasureSpec(window.width, View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                            )
                            // Round 24: the submenu gets its own height, up to the same cap as
                            // the first list. It was held to the first list's height, so a longer
                            // submenu lost its last rows below the card's edge. Placed again from
                            // the button, so a card that opened upward keeps its bottom edge there.
                            // A taller submenu that would now run under the bottom bar opens
                            // upward, as the first list would have at that height.
                            val newH = min(card.measuredHeight, maxH)
                            if (!opensUpward && opensUp(anchor, newH)) opensUpward = true
                            val y = if (opensUpward) -newH else -anchor.height
                            window.update(anchor, placeX, y, window.width, newH)
                            card.doOnPreDraw { InkReveal.menu(card, scroll, fromEnd = gravity.isEnd(), fromBottom = opensUpward || window.isAboveAnchor) }
                        } else {
                            window.dismiss()
                            items.performIdentifierAction(item.itemId, 0)
                        }
                    },
                )
            }
        }
        fill(menu)

        // Width: what the longest item needs, within the usual menu sizes.
        val minW = 180.dpToPx
        val maxW = 280.dpToPx
        card.measure(
            View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        window.width = card.measuredWidth.coerceIn(minW, maxW)
        window.height = min(card.measuredHeight, maxH)

        val dropGravity = if (gravity.isEnd()) Gravity.END else Gravity.START
        // Over the button, like the main menu, so the ink seems to come out of it. Near the
        // bottom (where the bottom bar or the system bar would cover it) it opens upward, its
        // bottom edge on the button's.
        val up = opensUp(anchor, window.height)
        opensUpward = up
        val dropY = if (up) -window.height else -anchor.height
        placeX = edgeShift(anchor, gravity.isEnd())
        window.showAsDropDown(anchor, placeX, dropY, dropGravity)
        card.doOnPreDraw {
            InkReveal.menu(card, scroll, fromEnd = gravity.isEnd(), fromBottom = up || window.isAboveAnchor)
        }
        hideAnchorUnderInk(anchor, card)
        return window
    }

    /**
     * The card lines up with its button's edge. A button flush with the screen edge (the details' ⋮ beside the
     * shortcut row) put the card's hairline on the glass; keep it MENU_EDGE_DP in, like the other menus.
     */
    private fun edgeShift(anchor: View, fromEnd: Boolean): Int {
        val margin = MENU_EDGE_DP.dpToPx
        val location = IntArray(2)
        anchor.getLocationInWindow(location)
        return if (fromEnd) {
            val gap = anchor.rootView.width - (location[0] + anchor.width)
            -(margin - gap).coerceAtLeast(0)
        } else {
            (margin - location[0]).coerceAtLeast(0)
        }
    }

    /**
     * The card opens over its button. A wide button (a row with words) would be eaten letter by
     * letter as the ink spreads from one corner, leaving a cut letter and loose strokes for a few
     * frames; it fades out with the first frames instead, and comes back when the card goes.
     */
    private fun hideAnchorUnderInk(anchor: View, card: View) {
        if (anchor.width < 72.dpToPx) return
        val before = anchor.alpha
        anchor.animate().alpha(0f).setDuration(90).start()
        card.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit

                override fun onViewDetachedFromWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    anchor.animate().cancel()
                    anchor.alpha = before
                }
            },
        )
    }

    /**
     * True when a card [height] tall, laid from the top of [anchor], would run under the bottom
     * bar (when it shows) or the system bar, and there is more room above the button.
     */
    private fun opensUp(anchor: View, height: Int): Boolean {
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)
        val root = anchor.rootView
        val rootLoc = IntArray(2)
        root.getLocationOnScreen(rootLoc)
        var floor = rootLoc[1] + root.height -
            (androidx.core.view.ViewCompat.getRootWindowInsets(anchor)
                ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())?.bottom ?: 0)
        val nav = root.findViewById<View>(R.id.bottom_nav)
        if (nav != null && nav.isShown && nav.height > 0) {
            val navLoc = IntArray(2)
            nav.getLocationOnScreen(navLoc)
            floor = min(floor, navLoc[1])
        }
        val below = floor - loc[1]
        val above = loc[1] + anchor.height - rootLoc[1]
        return height > below && above > below
    }

    private fun Int.isEnd(): Boolean {
        val g = this and Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK
        return g == Gravity.END || g == Gravity.RIGHT
    }

    private fun row(context: Context, item: MenuItem, showIcons: Boolean, onClick: () -> Unit): View {
        val onSurface = context.getResourceColor(R.attr.colorOnBackground)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = 48.dpToPx
            setPaddingRelative(16.dpToPx, 0, 16.dpToPx, 0)
            val value = TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
            if (value.resourceId != 0) background = ContextCompat.getDrawable(context, value.resourceId)
            isEnabled = item.isEnabled
            alpha = if (item.isEnabled) 1f else 0.38f
            setOnClickListener { onClick() }
        }
        if (showIcons && item.icon != null) {
            row.addView(
                ImageView(context).apply { setImageDrawable(item.icon) },
                LinearLayout.LayoutParams(24.dpToPx, 24.dpToPx).apply { marginEnd = 16.dpToPx },
            )
        }
        row.addView(
            TextView(context).apply {
                text = item.title
                setTextColor(onSurface)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        if (item.isCheckable || item.hasSubMenu()) {
            val icon = when {
                item.hasSubMenu() -> R.drawable.ic_chevron_right_24dp
                item.isChecked -> R.drawable.ic_check_24dp
                else -> 0
            }
            row.addView(
                ImageView(context).apply {
                    if (icon != 0) {
                        setImageDrawable(
                            ContextCompat.getDrawable(context, icon)?.mutate()?.apply {
                                setTint(context.getResourceColor(R.attr.colorSecondary))
                            },
                        )
                    }
                    isVisible = icon != 0
                },
                LinearLayout.LayoutParams(24.dpToPx, 24.dpToPx).apply { marginStart = 12.dpToPx },
            )
        }
        return row
    }
}

/**
 * Sumi: this PopupMenu as an ink card; outside Sumi the usual popup. [showIcons] for menus that
 * turned on their optional icons (a check beside the chosen entry).
 */
fun androidx.appcompat.widget.PopupMenu.showInk(anchor: View, gravity: Int = Gravity.NO_GRAVITY, showIcons: Boolean = false) {
    if (anchor.context.isInkStyle()) {
        if (InkPopupMenu.show(anchor, menu, gravity, showIcons) == null) show()
    } else {
        show()
    }
}

/** Sumi: this framework PopupMenu as an ink card; outside Sumi the usual popup. */
fun android.widget.PopupMenu.showInk(anchor: View, gravity: Int = Gravity.NO_GRAVITY, showIcons: Boolean = false) {
    if (anchor.context.isInkStyle()) {
        if (InkPopupMenu.show(anchor, menu, gravity, showIcons) == null) show()
    } else {
        show()
    }
}

/**
 * Sumi: the three dots of a toolbar (and of a selection bar) open the ink card instead of the
 * system overflow. It finds the overflow button whenever the bar lays out, takes over its tap and
 * lists the items the bar did not show as buttons; a tap still goes through the bar's own menu,
 * so each screen's onOptionsItemSelected runs as before. Outside Sumi it does nothing.
 */
@SuppressLint("RestrictedApi", "ClickableViewAccessibility")
fun ViewGroup.inkOverflowMenus() {
    if (!context.isInkStyle() || getTag(R.id.ink_overflow_hooked) != null) return
    setTag(R.id.ink_overflow_hooked, true)
    fun hook(group: ViewGroup) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child is androidx.appcompat.widget.ActionMenuView) {
                for (j in 0 until child.childCount) {
                    val button = child.getChildAt(j)
                    val params = button.layoutParams as? androidx.appcompat.widget.ActionMenuView.LayoutParams
                    if (params?.isOverflowButton != true || button.getTag(R.id.ink_overflow_hooked) != null) continue
                    button.setTag(R.id.ink_overflow_hooked, true)
                    // The system's drag-to-open would bring back the old popup.
                    button.setOnTouchListener(null)
                    button.setOnClickListener { v ->
                        child.dismissPopupMenus()
                        InkPopupMenu.show(v, child.menu, Gravity.END) { item ->
                            (item as? androidx.appcompat.view.menu.MenuItemImpl)?.isActionButton != true
                        }
                    }
                }
            } else if (child is ViewGroup && child !is androidx.recyclerview.widget.RecyclerView) {
                hook(child)
            }
        }
    }
    hook(this)
    // One watcher per bar, and only while the bar is on screen. Before, every call added one more
    // listener to the window's observer and none was ever taken off: Browse calls this on each
    // switch between Extensions and Migration, the selection bar on each long press, and Browse
    // and Recents again on each rebuild of their view. The listeners piled up, kept the old
    // toolbars alive, and all walked their bars on every layout of the whole window.
    if (getTag(R.id.ink_overflow_watched) != null) return
    setTag(R.id.ink_overflow_watched, true)
    val onLayout = android.view.ViewTreeObserver.OnGlobalLayoutListener { hook(this) }
    addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.viewTreeObserver.addOnGlobalLayoutListener(onLayout)
            }

            override fun onViewDetachedFromWindow(v: View) {
                v.viewTreeObserver.removeOnGlobalLayoutListener(onLayout)
            }
        },
    )
    if (isAttachedToWindow) viewTreeObserver.addOnGlobalLayoutListener(onLayout)
}
