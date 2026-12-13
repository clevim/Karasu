package eu.kanade.tachiyomi.ui.base

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import androidx.appcompat.widget.Toolbar
import android.util.AttributeSet
import android.view.Gravity
import android.view.MenuItem
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.textview.MaterialTextView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.contextCompatDrawable
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor

class FloatingToolbar @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    BaseToolbar(context, attrs) {

    private val actionColorAlpha = ColorUtils.setAlphaComponent(context.getResourceColor(R.attr.actionBarTintColor), 200)
    private val actionColorAlphaSecondary = ColorUtils.setAlphaComponent(context.getResourceColor(R.attr.actionBarTintColor), 150)

    private lateinit var toolbarsubTitle: TextView
    private lateinit var cardIncogImage: ImageView
    private val defStyleRes = com.google.android.material.R.style.Widget_Material3_Toolbar
    private val subtitleTextAppearance: Int

    private var countChip: TextView? = null

    /**
     * Sumi: a count at the end of the bar, such as Browse's "9 sources". Made on first use and
     * hidden again by null. As a plain child of the toolbar it is put away while the search field
     * is open, with the title.
     */
    var countText: CharSequence?
        get() = countChip?.text
        set(value) {
            if (value.isNullOrBlank()) {
                countChip?.isVisible = false
                return
            }
            val chip = countChip ?: MaterialTextView(context).apply {
                textSize = 11.5f
                setTextColor(actionColorAlphaSecondary)
                background = GradientDrawable().apply {
                    cornerRadius = 10.dpToPx.toFloat()
                    setColor(context.getResourceColor(R.attr.colorOutlineVariant))
                }
                setPadding(8.dpToPx, 3.dpToPx, 8.dpToPx, 3.dpToPx)
                maxLines = 1
                addView(
                    this,
                    Toolbar.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.END or Gravity.CENTER_VERTICAL,
                    ).apply { marginEnd = 6.dpToPx },
                )
                countChip = this
            }
            chip.text = value
            chip.isVisible = true
        }

    val isSearchExpanded: Boolean
        get() {
            return searchItem?.isActionViewExpanded == true
        }

    var searchQueryHint: CharSequence?
        get() {
            val searchView = searchItem?.actionView as? SearchView ?: return null
            return searchView.queryHint
        }
        set(value) {
            setQueryHint(value)
        }

    fun setQueryHint(query: CharSequence?, collapseSearch: Boolean = true) {
        val searchView = searchItem?.actionView as? SearchView ?: return
        val oldV = searchView.queryHint
        searchView.queryHint = query
        if (oldV != query && collapseSearch) {
            searchView.setQuery("", false)
            searchItem?.collapseActionView()
        }
    }

    val searchView: SearchView?
        get() {
            return searchItem?.actionView as? SearchView
        }

    val searchItem: MenuItem?
        get() {
            return menu.findItem(R.id.action_search)
        }

    init {
        val a = context.obtainStyledAttributes(
            attrs,
            R.styleable.Toolbar,
            0,
            defStyleRes,
        )
        subtitleTextAppearance = a.getResourceId(R.styleable.Toolbar_subtitleTextAppearance, 0)
        a.recycle()
    }
    override fun onFinishInflate() {
        super.onFinishInflate()
        toolbarTitle = findViewById<MaterialTextView>(R.id.card_title)
        toolbarTitle.setTextAppearance(titleTextAppearance)
        toolbarTitle.setTextColor(actionColorAlpha)

        toolbarsubTitle = findViewById<MaterialTextView>(R.id.card_subtitle)
        toolbarsubTitle.setTextAppearance(subtitleTextAppearance)
        toolbarsubTitle.setTextColor(actionColorAlphaSecondary)
        toolbarsubTitle.isVisible = false

        cardIncogImage = findViewById(R.id.card_incog_image)

        setNavigationIconTint(actionColorAlpha)
        collapseIcon = context.contextCompatDrawable(R.drawable.ic_arrow_back_24dp)?.apply {
            setTint(actionColorAlpha)
        }
        inflateMenu(R.menu.search)
    }

    override fun setSubtitle(resId: Int) {
        setCustomSubtitle(context.getString(resId))
    }

    override fun setSubtitle(subtitle: CharSequence?) {
        setCustomSubtitle(subtitle)
    }

    override fun setIcons() {
        cardIncogImage.isVisible = incognito
    }

    private fun setCustomSubtitle(title: CharSequence?) {
        toolbarsubTitle.isVisible = !title.isNullOrBlank()
        toolbarsubTitle.text = title
        super.setSubtitle(null)
    }

    override fun setCustomTitle(title: CharSequence?) {
        super.setCustomTitle(title)
        toolbarTitle.updateLayoutParams<LinearLayout.LayoutParams> {
            gravity = Gravity.START
        }
    }
}
