package eu.kanade.tachiyomi.ui.library.filter

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isVisible
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.databinding.FilterTagGroupBinding
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.isInkStyle
import karasu.util.lang.getString

class FilterTagGroup@JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout
(context, attrs) {

    private var listener: FilterTagGroupListener? = null

    var itemCount = 0
        private set

    private var root: ViewGroup? = null

    private val buttons by lazy {
        arrayOf(
            binding.firstButton,
            binding.secondButton,
            binding.thirdButton,
            binding.fourthButton,
            binding.fifthButton,
        )
    }

    private val separators by lazy {
        arrayOf(
            binding.separator1,
            binding.separator2,
            binding.separator3,
            binding.separator4,
        )
    }

    val items: List<String>
        get() = buttons.filter { it.text.isNotBlank() }.map { it.text.toString() }

    override fun isActivated(): Boolean {
        return buttons.any { it.isActivated }
    }

    lateinit var binding: FilterTagGroupBinding

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FilterTagGroupBinding.bind(this)
        if (ink) {
            background = inkBorder
            buttons.forEach { it.background = null }
        }
    }

    // Design A: an outlined pill, ringed in red while one of its choices is on. No fill.
    private val ink = context.isInkStyle()
    private val inkBorder by lazy {
        GradientDrawable().apply {
            cornerRadius = 16.dpToPx.toFloat()
            setColor(Color.TRANSPARENT)
        }
    }

    private fun inkPaint() {
        if (!ink) return
        val on = isActivated
        inkBorder.setStroke(
            1.dpToPx,
            context.getResourceColor(if (on) R.attr.colorPrimary else R.attr.colorOutlineVariant),
        )
        buttons.forEach {
            it.setTextColor(
                context.getResourceColor(if (on) R.attr.colorOnBackground else R.attr.colorOnSurfaceVariant),
            )
        }
    }

    fun nameOf(index: Int): String? = buttons.getOrNull(index)?.text as? String

    fun setup(root: ViewGroup, firstText: StringResource, vararg extra: StringResource?) {
        val text1 = context.getString(firstText)
        val strings = extra.mapNotNull { if (it != null) context.getString(it) else null }
        setup(root, text1, extra = strings.toTypedArray())
    }

    fun setup(root: ViewGroup, firstText: Int, vararg extra: Int?) {
        val text1 = context.getString(firstText)
        val strings = extra.mapNotNull { if (it != null) context.getString(it) else null }
        setup(root, text1, extra = strings.toTypedArray())
    }

    fun setup(root: ViewGroup, firstText: String, vararg extra: String?) {
        listener = root as? FilterTagGroupListener
        (layoutParams as? MarginLayoutParams)?.rightMargin = 5.dpToPx
        (layoutParams as? MarginLayoutParams)?.leftMargin = 5.dpToPx
        binding.firstButton.text = firstText
        val extras = (extra.toList() + listOf<String?>(null, null, null)).take(separators.size)
        extras.forEachIndexed { index, text ->
            buttons[index + 1].text = text
            separators[index].isVisible = text != null
            buttons[index + 1].isVisible = text != null
        }
        itemCount = buttons.count { !it.text.isNullOrBlank() }
        this.root = root
        buttons.forEachIndexed { index, textView ->
            textView.setOnClickListener { toggleButton(index) }
        }
        inkPaint()
    }

    var state: Int
        get() = buttons.indexOfFirst { it.isActivated }
        set(index) = toggleButton(index, false)

    fun setState(preference: Preference<Int>) {
        state = preference.get() - 1
    }

    fun setState(text: String) {
        state = buttons.indexOfFirst { it.text == text && it.visibility == View.VISIBLE }
    }

    fun reset() {
        buttons.forEach {
            it.isActivated = false
        }
        for (i in 0 until itemCount) {
            buttons[i].isVisible = true
            buttons[i].setTextColor(context.getResourceColor(R.attr.colorOnBackground))
        }
        for (i in 0 until (itemCount - 1)) separators[i].isVisible = true
        inkPaint()
    }

    private fun toggleButton(index: Int, callBack: Boolean = true) {
        if (index < 0 || itemCount == 0 ||
            (isActivated && index != buttons.indexOfFirst { it.isActivated })
        ) {
            return
        }
        if (callBack) {
            val transition = androidx.transition.AutoTransition()
            transition.duration = 150
            androidx.transition.TransitionManager.beginDelayedTransition(
                parent.parent as ViewGroup,
                transition,
            )
        }
        if (itemCount == 1) {
            binding.firstButton.isActivated = !binding.firstButton.isActivated
            binding.firstButton.setTextColor(
                context.getResourceColor(
                    if (binding.firstButton.isActivated) {
                        R.attr.colorOnSecondary
                    } else {
                        R.attr.colorOnBackground
                    },
                ),
            )
            listener?.onFilterClicked(
                this,
                if (binding.firstButton.isActivated) index else -1,
                callBack,
            )
            inkPaint()
            return
        }
        val mainButton = buttons[index]

        if (mainButton.isActivated) {
            mainButton.isActivated = false
            listener?.onFilterClicked(this, -1, callBack)
            buttons.forEachIndexed { viewIndex, textView ->
                if (!textView.text.isNullOrBlank()) {
                    textView.isVisible = true
                    if (viewIndex > 0) {
                        separators[viewIndex - 1].isVisible = true
                    }
                }
            }
        } else {
            mainButton.isActivated = true
            listener?.onFilterClicked(this, index, callBack)
            buttons.forEach { if (it != mainButton) it.isVisible = false }
            separators.forEach { it.isVisible = false }
        }
        mainButton.setTextColor(
            context.getResourceColor(
                if (mainButton.isActivated) {
                    R.attr.colorOnSecondary
                } else {
                    R.attr.colorOnBackground
                },
            ),
        )
        inkPaint()
    }
}

interface FilterTagGroupListener {
    fun onFilterClicked(view: FilterTagGroup, index: Int, updatePreference: Boolean)
}
