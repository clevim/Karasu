package eu.kanade.tachiyomi.ui.source

import android.util.TypedValue
import android.view.Gravity
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import androidx.constraintlayout.widget.ConstraintSet
import eu.kanade.tachiyomi.util.system.dpToPx
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.source.ReleasesSource
import android.content.res.ColorStateList
import android.view.View
import androidx.core.view.isVisible
import androidx.core.view.isInvisible
import eu.kanade.tachiyomi.R
import karasu.i18n.MR
import karasu.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.databinding.SourceItemBinding
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.util.lang.addExperimentalTag
import eu.kanade.tachiyomi.source.icon
import eu.kanade.tachiyomi.source.includeLangInName
import eu.kanade.tachiyomi.ui.base.holder.BaseFlexibleViewHolder
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.compatToolTipText
import android.R as AR

class SourceHolder(view: View, val adapter: SourceAdapter) :
    BaseFlexibleViewHolder(view, adapter) {

    val binding = SourceItemBinding.bind(view)

    private val isInk = view.context.isInkStyle()
    /** Sumi: the round plate behind an icon that is not round itself (the crow of the windows). */
    private val inkPlate = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    private var statusDot: View? = null

    init {
        if (isInk) applyInkTile()
        binding.sourcePin.setOnClickListener {
            adapter.sourceListener.onPinClick(flexibleAdapterPosition)
        }
        binding.sourceLatest.setOnClickListener {
            adapter.sourceListener.onLatestClick(flexibleAdapterPosition)
        }
        // The long press below makes the card take every touch, so the item click the adapter puts
        // on the row's root never fired: a tap on the tile did nothing and only Recentes opened a
        // source. The card hands its taps to the same item click, which opens Popular.
        binding.card.setOnClickListener { onClick(it) }
        binding.card.setOnLongClickListener {
            adapter.sourceListener.onSourceLongClick(flexibleAdapterPosition, it)
            true
        }
    }

    fun bind(item: SourceItem) {
        val source = item.source
        // setCardEdges(item)

        val underPinnedSection = item.header?.code?.equals(SourcePresenter.PINNED_KEY) ?: false
        val underLastUsedSection = item.header?.code?.equals(SourcePresenter.LAST_USED_KEY) ?: false
        // Sumi's single section mixes languages, so a name carries its language when it needs one.
        val underSourcesSection = item.header?.code == SourcePresenter.SOURCES_KEY
        val isPinned = item.isPinned ?: underPinnedSection
        val showLanguage = source.includeLangInName(adapter.enabledLanguages, adapter.extensionManager)
        val sourceName = if (showLanguage && (underPinnedSection || underLastUsedSection || underSourcesSection)) {
            source.toString()
        } else {
            source.name
        }
        binding.title.text = when {
            source.id !in ReleasesSource.WINDOWS -> sourceName
            // A tile is too narrow for the raised tag beside the name: it goes on its own line.
            isInk -> "$sourceName\n".addExperimentalTag(itemView.context, useSuperScript = false)
            else -> sourceName.addExperimentalTag(itemView.context)
        }

        if (isInk) inkTitleSize(source.id in ReleasesSource.WINDOWS)
        bindStatus(item)

        binding.sourcePin.isVisible = source.id !in ReleasesSource.WINDOWS
        binding.sourcePin.apply {
            imageTintList = ColorStateList.valueOf(
                context.getResourceColor(
                    if (isPinned) {
                        R.attr.colorSecondary
                    } else {
                        AR.attr.textColorSecondary
                    },
                ),
            )
            compatToolTipText = context.getString(if (isPinned) MR.strings.unpin else MR.strings.pin)
            setImageResource(
                if (isPinned) {
                    R.drawable.ic_pin_24dp
                } else {
                    R.drawable.ic_pin_outline_24dp
                },
            )
        }

        // Set circle letter image.
        itemView.post {
            val icon = source.icon()
            // The crow is a white silhouette drawn for notifications; tinted with the text colour
            // it follows the theme. The tint is cleared for everything else: the view is recycled.
            binding.sourceImage.imageTintList = if (item.source.id in ReleasesSource.WINDOWS) {
                ColorStateList.valueOf(itemView.context.getResourceColor(AR.attr.textColorPrimary))
            } else {
                null
            }
            if (isInk) inkIconFrame(window = item.source.id in ReleasesSource.WINDOWS)
            when {
                icon != null -> binding.sourceImage.setImageDrawable(icon)
                item.source.id == LocalSource.ID -> binding.sourceImage.setImageResource(
                    if (isInk) R.drawable.ic_local_source_ink else R.mipmap.ic_local_source,
                )
                item.source.id in ReleasesSource.WINDOWS -> binding.sourceImage.setImageResource(R.drawable.ic_karasu)
            }
        }

        if (isInk) {
            // Kept in place when missing, so every tile in a row stays the same height.
            binding.sourceLatest.isInvisible = !source.supportsLatest
        } else {
            binding.sourceLatest.isVisible = source.supportsLatest
        }
    }

    /**
     * Sumi: the extension icons are round already, so they fill the space on their own, with no ring
     * around them (Clevs). The crow of the built-in windows is not round: it sits on a round plate
     * of the same size, as the local source's folder does in its own drawable.
     */
    private fun inkIconFrame(window: Boolean) {
        val pad = if (window) 12.dpToPx else 0
        with(binding.sourceImage) {
            setPadding(pad, pad, pad, pad)
            background = if (window) inkPlate else null
        }
    }

    /** Sumi: the site's status as a dot in the tile's corner; none until it has been checked. */
    fun bindStatus(item: SourceItem) {
        val dot = statusDot ?: return
        val status = SourceStatusChecker.statuses.value[item.source.id]
        dot.isVisible = status != null
        if (status != null) {
            (dot.background as GradientDrawable).setColor(status.color)
            dot.contentDescription = itemView.context.getString(status.label)
        }
    }

    /**
     * Sumi: the built-in windows (Recommendations, Releases) sit side by side and carry the
     * experimental tag on a line of its own, so they share one fixed size and break a long name
     * with a hyphen; shrinking each to fit made one smaller than its neighbour. Other sources
     * shrink a long name to fit its two lines.
     */
    private fun inkTitleSize(window: Boolean) {
        with(binding.title) {
            if (window) {
                TextViewCompat.setAutoSizeTextTypeWithDefaults(this, TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 3
                hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_FULL
            } else {
                maxLines = 2
                hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
                TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 9, 13, 1, TypedValue.COMPLEX_UNIT_SP)
            }
        }
    }

    /**
     * Sumi browse (design A): each source is a raised tile in a three-column grid, its round icon
     * large at the top, the name under it, then "Latest"; the pin sits in the
     * corner. Every action the row had stays on the tile.
     */
    private fun applyInkTile() {
        val context = itemView.context
        val dp = { v: Int -> v.dpToPx }
        itemView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            setMargins(dp(5), dp(5), dp(5), dp(5))
        }
        with(binding.card) {
            updateLayoutParams<ViewGroup.LayoutParams> { height = ViewGroup.LayoutParams.WRAP_CONTENT }
            val tile = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(context.getResourceColor(R.attr.colorPrimaryVariant))
                setStroke(1.dpToPx, context.getResourceColor(R.attr.colorOutlineVariant))
            }
            // The ripple is masked by the tile itself, so it keeps the rounded corners.
            background = RippleDrawable(
                ColorStateList.valueOf(context.getResourceColor(R.attr.colorControlHighlight)),
                tile,
                null,
            )
            setPadding(0, 0, 0, dp(8))
        }
        val set = ConstraintSet().apply { clone(binding.card) }
        val parent = ConstraintSet.PARENT_ID
        listOf(binding.sourceImage, binding.title, binding.sourceLatest, binding.sourcePin).forEach { set.clear(it.id) }

        set.constrainWidth(binding.sourceImage.id, dp(52))
        set.constrainHeight(binding.sourceImage.id, dp(52))
        set.connect(binding.sourceImage.id, ConstraintSet.TOP, parent, ConstraintSet.TOP, dp(12))
        set.centerHorizontally(binding.sourceImage.id, parent)

        set.constrainWidth(binding.title.id, ConstraintSet.MATCH_CONSTRAINT)
        // Two lines' room for every name, so the tiles of a row are as tall as each other.
        set.constrainHeight(binding.title.id, dp(42))
        set.connect(binding.title.id, ConstraintSet.TOP, binding.sourceImage.id, ConstraintSet.BOTTOM, dp(8))
        set.connect(binding.title.id, ConstraintSet.START, parent, ConstraintSet.START, dp(8))
        set.connect(binding.title.id, ConstraintSet.END, parent, ConstraintSet.END, dp(8))

        set.constrainWidth(binding.sourceLatest.id, ConstraintSet.WRAP_CONTENT)
        set.constrainHeight(binding.sourceLatest.id, dp(32))
        set.connect(binding.sourceLatest.id, ConstraintSet.TOP, binding.title.id, ConstraintSet.BOTTOM, dp(2))
        set.centerHorizontally(binding.sourceLatest.id, parent)

        set.constrainWidth(binding.sourcePin.id, dp(32))
        set.constrainHeight(binding.sourcePin.id, dp(32))
        set.connect(binding.sourcePin.id, ConstraintSet.TOP, parent, ConstraintSet.TOP, dp(4))
        set.connect(binding.sourcePin.id, ConstraintSet.END, parent, ConstraintSet.END, dp(4))

        // The site's status (design A): a small dot in the corner across from the pin.
        val dot = View(context).apply {
            id = View.generateViewId()
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
            isVisible = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        binding.card.addView(dot)
        statusDot = dot
        set.constrainWidth(dot.id, dp(7))
        set.constrainHeight(dot.id, dp(7))
        set.connect(dot.id, ConstraintSet.TOP, parent, ConstraintSet.TOP, dp(12))
        set.connect(dot.id, ConstraintSet.START, parent, ConstraintSet.START, dp(12))
        set.applyTo(binding.card)

        // A square or soft-cornered icon is cut to the circle, so every tile shows the same shape.
        with(binding.sourceImage) {
            setPadding(0, 0, 0, 0)
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
        inkPlate.setColor(context.getResourceColor(R.attr.colorOutlineVariant))
        with(binding.title) {
            setPaddingRelative(0, 0, 0, 0)
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            maxLines = 2
            gravity = Gravity.CENTER
            // A long name shrinks to fit its two lines rather than breaking mid-word.
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 9, 13, 1, TypedValue.COMPLEX_UNIT_SP)
        }
        with(binding.sourceLatest) {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(context.getResourceColor(R.attr.colorOnSurfaceVariant))
            minWidth = 0
            minimumWidth = 0
            insetTop = 0
            insetBottom = 0
            setPadding(dp(10), 0, dp(10), 0)
        }
        binding.sourcePin.setPadding(dp(7), dp(7), dp(7), dp(7))
        // The swipe-to-hide layers behind the tile take its rounded shape, a little inside it:
        // the same size, their red showed through the soft pixels of the tile's edge as a red
        // outline around every tile.
        listOf(binding.startView, binding.endView).forEach {
            it.background = android.graphics.drawable.InsetDrawable(
                GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(ContextCompat.getColor(context, R.color.md_red_500))
                },
                dp(2),
            )
        }
    }

    override fun getFrontView(): View {
        return binding.card
    }

    override fun getRearStartView(): View {
        return binding.startView
    }

    override fun getRearEndView(): View {
        return binding.endView
    }
}
