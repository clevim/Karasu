package eu.kanade.tachiyomi.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.TextView
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MenuItem
import android.widget.FrameLayout
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.appcompat.view.menu.MenuBuilder
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.core.view.forEach
import androidx.core.view.isVisible
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import androidx.core.view.get
import eu.kanade.tachiyomi.R
import karasu.i18n.MR
import karasu.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.databinding.MaterialSpinnerViewBinding
import eu.kanade.tachiyomi.util.lang.tintText
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.util.view.showInk
import eu.kanade.tachiyomi.util.view.themeTypeface
import eu.kanade.tachiyomi.util.system.toast
import kotlin.math.max

class MaterialSpinnerView constructor(context: Context, attrs: AttributeSet?) :
    FrameLayout(context, attrs) {

    private var entries = emptyList<String>()

    // Design A: a Mincho label over outlined pills, one per choice, instead of a dropdown row.
    private var inkTitle: TextView? = null
    private var inkChips: LinearLayout? = null

    var selectedPosition = 0
        private set
    var originalPosition: Int? = null
    var originalIcon: Drawable? = null
    private var pref: Preference<Int>? = null
    private var prefOffset = 0
    private var popup: PopupMenu? = null
    var title: CharSequence
        get() {
            return binding.titleView.text
        }
        set(value) {
            binding.titleView.text = value
            inkTitle?.text = value
        }

    private val blendedAccent = ColorUtils.blendARGB(
        context.getResourceColor(R.attr.colorSecondary),
        context.getResourceColor(R.attr.colorOnBackground),
        0.5f,
    )

    private val slightAccent by lazy {
        ColorUtils.blendARGB(
            context.getResourceColor(R.attr.colorSecondary),
            context.getResourceColor(R.attr.colorOnBackground),
            0.9f,
        )
    }

    var onItemSelectedListener: ((Int) -> Unit)? = null
        set(value) {
            field = value
            if (value != null) {
                popup = makeSettingsPopup()
                setOnTouchListener(if (context.isInkStyle()) null else popup?.dragToOpenListener)
                setOnClickListener {
                    popup?.showInk(this, Gravity.END, showIcons = true)
                }
            }
        }

    private val binding = MaterialSpinnerViewBinding.inflate(
        LayoutInflater.from(context),
        this,
        false,
    )

    init {
        addView(binding.root)
        val a = context.obtainStyledAttributes(attrs, R.styleable.MaterialSpinnerView, 0, 0)

        val str = a.getString(R.styleable.MaterialSpinnerView_title) ?: ""
        title = str

        val entries = (a.getTextArray(R.styleable.MaterialSpinnerView_android_entries) ?: emptyArray()).map { it.toString() }
        this.entries = entries

        val maxLines = a.getInt(R.styleable.MaterialSpinnerView_android_maxLines, Int.MAX_VALUE)
        binding.titleView.maxLines = maxLines
        this.entries = entries

        binding.detailView.text = entries.firstOrNull().orEmpty()

        if (entries.isNotEmpty()) {
            popup = makeSettingsPopup()
            setOnTouchListener(if (context.isInkStyle()) null else popup?.dragToOpenListener)
            setOnClickListener {
                popup?.showInk(this, Gravity.END, showIcons = true)
            }
        }

        a.recycle()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Pills only where a few short choices fit: not in fixed-height rows or long lists.
        if (inkChips == null && entries.size in 2..6 &&
            layoutParams?.height == LayoutParams.WRAP_CONTENT && context.isInkStyle()
        ) {
            inkLayout()
        }
    }

    private fun inkLayout() {
        binding.root.isVisible = false
        val label = TextView(context).apply {
            text = binding.titleView.text
            typeface = context.themeTypeface(R.attr.karasuDisplayFont) ?: Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextColor(context.getResourceColor(R.attr.colorOnBackground))
        }
        val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        addView(
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 12.dpToPx, 0, 6.dpToPx)
                addView(label)
                val gridParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                gridParams.topMargin = 10.dpToPx
                addView(grid, gridParams)
            },
        )
        background = null
        inkTitle = label
        inkChips = grid
        inkBuildChips()
    }

    /**
     * Design A: the choices sit in an even grid of rounded cells, every cell the same width and
     * lined up with the ones above, so a mix of short and long names never wraps into a ragged
     * row. Short names take three columns, longer ones two.
     */
    private fun inkBuildChips() {
        val grid = inkChips ?: return
        grid.removeAllViews()
        val columns = if (entries.all { it.length <= INK_SHORT_CHOICE }) 3 else 2
        val gap = 8.dpToPx
        entries.chunked(columns).forEachIndexed { rowIndex, row ->
            val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            repeat(columns) { column ->
                val index = rowIndex * columns + column
                val entry = row.getOrNull(column)
                val cell = if (entry == null) {
                    android.widget.Space(context)
                } else {
                    TextView(context).apply {
                        text = entry
                        gravity = Gravity.CENTER
                        minHeight = 40.dpToPx
                        maxLines = 2
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setPadding(10.dpToPx, 6.dpToPx, 10.dpToPx, 6.dpToPx)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            val menu = popup?.menu
                            if (menu == null || index >= menu.size()) {
                                this@MaterialSpinnerView.performClick()
                            } else {
                                menu.performIdentifierAction(index, 0)
                            }
                        }
                    }
                }
                line.addView(
                    cell,
                    LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                        if (column > 0) marginStart = gap
                    },
                )
            }
            grid.addView(
                line,
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    if (rowIndex > 0) topMargin = gap
                },
            )
        }
        inkUpdateChips()
    }

    private fun inkUpdateChips() {
        val grid = inkChips ?: return
        val accent = context.getResourceColor(R.attr.colorPrimary)
        val hairline = context.getResourceColor(R.attr.colorOutlineVariant)
        val on = context.getResourceColor(R.attr.colorOnBackground)
        val muted = context.getResourceColor(R.attr.colorOnSurfaceVariant)
        val ripple = ColorStateList.valueOf(ColorUtils.setAlphaComponent(on, 0x22))
        val cells = grid.children.flatMap { (it as? LinearLayout)?.children.orEmpty() }.filterIsInstance<TextView>()
        cells.forEachIndexed { index, cell ->
            val selected = index == selectedPosition
            val shape = GradientDrawable().apply {
                cornerRadius = 12.dpToPx.toFloat()
                setColor(if (selected) ColorUtils.setAlphaComponent(accent, 0x24) else Color.TRANSPARENT)
                val stroke = if (selected) (1.5f * resources.displayMetrics.density).toInt() else 1.dpToPx
                setStroke(stroke, if (selected) accent else hairline)
            }
            cell.background = RippleDrawable(ripple, shape, shape)
            cell.setTextColor(if (selected) on else muted)
            cell.isSelected = selected
        }
    }

    fun setEntries(entries: List<String>) {
        this.entries = entries
        inkBuildChips()
        popup = makeSettingsPopup()
        setOnTouchListener(if (context.isInkStyle()) null else popup?.dragToOpenListener)
        setOnClickListener {
            popup?.showInk(this, Gravity.END, showIcons = true)
        }
    }

    fun setSelection(selection: Int) {
        if (selectedPosition >= 0 && selectedPosition < (popup?.menu?.size() ?: 0)) {
            popup?.menu?.get(selectedPosition)?.let {
                it.icon = ContextCompat.getDrawable(context, R.drawable.ic_blank_24dp)
                it.title = entries[selectedPosition]
            }
        }
        selectedPosition = selection
        if (selectedPosition >= 0 && selectedPosition < (popup?.menu?.size() ?: 0)) {
            popup?.menu?.get(selectedPosition)?.let {
                it.icon = tintedCheck()
                it.title = it.title?.tintText(blendedAccent)
            }
        }
        updateOriginalPositionMenu()
        binding.detailView.text = entries.getOrNull(selection).orEmpty()
        inkUpdateChips()
    }

    fun setDisabledState(@StringRes messageRes: Int = 0) {
        alpha = 0.5f
        popup = null
        setOnTouchListener(null)
        setOnClickListener {
            if (messageRes != 0) {
                context.toast(messageRes)
            }
        }
    }

    fun bindToPreference(pref: Preference<Int>, offset: Int = 0, block: ((Int) -> Unit)? = null) {
        setSelection(pref.get() - offset)
        this.pref = pref
        prefOffset = offset
        popup = makeSettingsPopup(pref, prefOffset, block)
        setOnTouchListener(if (context.isInkStyle()) null else popup?.dragToOpenListener)
        setOnClickListener {
            popup?.showInk(this, Gravity.END, showIcons = true)
        }
    }

    inline fun <reified T : Enum<T>> bindToPreference(pref: Preference<T>, crossinline block: (T) -> Unit) {
        val enumConstants = T::class.java.enumConstants
        enumConstants?.indexOf(pref.get())?.let { setSelection(it) }
        val popup = makeSettingsPopup(pref, block)
        setOnTouchListener(if (context.isInkStyle()) null else popup.dragToOpenListener)
        setOnClickListener {
            popup.showInk(this, Gravity.END, showIcons = true)
        }
    }

    inline fun <reified T : Enum<T>> bindToPreference(pref: Preference<T>) = bindToPreference(pref) { }

    fun bindToIntPreference(
        pref: Preference<Int>,
        @ArrayRes intValuesResource: Int,
        block: ((Int) -> Unit)? = null,
    ) {
        this.pref = pref
        prefOffset = 0
        val intValues = resources.getStringArray(intValuesResource).map { it.toIntOrNull() }
        setSelection(max(0, intValues.indexOf(pref.get())))
        popup = makeSettingsPopup(pref, intValues, block)
        setOnTouchListener(if (context.isInkStyle()) null else popup?.dragToOpenListener)
        setOnClickListener {
            popup?.showInk(this, Gravity.END, showIcons = true)
        }
    }

    inline fun <reified T : Enum<T>> makeSettingsPopup(preference: Preference<T>, crossinline block: (T) -> Unit): PopupMenu {
        val popup = popup()

        // Set a listener so we are notified if a menu item is clicked
        popup.setOnMenuItemClickListener { menuItem ->
            val pos = menuClicked(menuItem)
            onItemSelectedListener?.invoke(pos)
            true
        }
        // Set a listener so we are notified if a menu item is clicked
        popup.setOnMenuItemClickListener { menuItem ->
            val enumConstants = T::class.java.enumConstants
            val pos = menuClicked(menuItem)
            enumConstants?.get(pos)?.let {
                preference.set(it)
                block.invoke(it)
            }
            true
        }
        return popup
    }

    private fun makeSettingsPopup(
        preference: Preference<Int>,
        intValues: List<Int?>,
        block: ((Int) -> Unit)? = null,
    ): PopupMenu {
        val popup = popup()
        // Set a listener so we are notified if a menu item is clicked
        popup.setOnMenuItemClickListener { menuItem ->
            val pos = menuClicked(menuItem)
            preference.set(intValues[pos] ?: 0)
            block?.invoke(pos)
            true
        }
        return popup
    }

    private fun makeSettingsPopup(
        preference: Preference<Int>,
        offset: Int = 0,
        block: ((Int) -> Unit)? = null,
    ): PopupMenu {
        val popup = popup()
        // Set a listener so we are notified if a menu item is clicked
        popup.setOnMenuItemClickListener { menuItem ->
            val pos = menuClicked(menuItem)
            preference.set(pos + offset)
            block?.invoke(pos)
            true
        }
        return popup
    }

    private fun makeSettingsPopup(): PopupMenu {
        val popup = popup()

        // Set a listener so we are notified if a menu item is clicked
        popup.setOnMenuItemClickListener { menuItem ->
            val pos = menuClicked(menuItem)
            onItemSelectedListener?.invoke(pos)
            true
        }
        return popup
    }

    fun menuClicked(menuItem: MenuItem): Int {
        val pos = menuItem.itemId
        setSelection(pos)
        return pos
    }

    @SuppressLint("RestrictedApi")
    fun popup(): PopupMenu {
        val popup = PopupMenu(context, this, Gravity.END)
        entries.forEachIndexed { index, entry ->
            popup.menu.add(0, index, 0, entry)
        }
        if (popup.menu is MenuBuilder) {
            val m = popup.menu as MenuBuilder
            m.setOptionalIconsVisible(true)
        }
        popup.menu.forEach {
            it.icon = ContextCompat.getDrawable(context, R.drawable.ic_blank_24dp)
        }
        popup.menu.getItem(selectedPosition)?.let { menuItem ->
            menuItem.icon = tintedCheck()
            menuItem.title =
                menuItem.title?.tintText(blendedAccent)
        }
        this.popup = popup
        updateOriginalPositionMenu()
        return popup
    }

    private fun updateOriginalPositionMenu() {
        popup ?: return
        val originalPosition = originalPosition ?: return
        if (originalPosition != selectedPosition &&
            originalPosition >= 0 && originalPosition < popup?.menu?.size() ?: 0
        ) {
            popup?.menu?.getItem(originalPosition)?.let { menuItem ->
                menuItem.icon = tintedOG()
                menuItem
            }
        }
    }

    private fun tintedOG(): Drawable? {
        return originalIcon ?: ContextCompat.getDrawable(context, R.drawable.ic_browse_outline_24dp)?.mutate()?.apply {
            setTint(slightAccent)
        }
    }

    private fun tintedCheck(): Drawable? {
        return ContextCompat.getDrawable(context, R.drawable.ic_check_24dp)?.mutate()?.apply {
            setTint(blendedAccent)
        }
    }
}

/** Names this short fit three to a row in the reader sheet's grid of choices. */
private const val INK_SHORT_CHOICE = 10
