package eu.kanade.tachiyomi.ui.source

import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.view.isInkStyle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.view.isVisible
import karasu.util.lang.getString
import androidx.core.widget.TextViewCompat
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.getResourceColor
import androidx.recyclerview.widget.RecyclerView
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.IFlexible
import eu.kanade.tachiyomi.databinding.SourceHeaderItemBinding
import eu.kanade.tachiyomi.ui.base.holder.BaseFlexibleViewHolder
import eu.kanade.tachiyomi.util.system.LocaleHelper

class LangHolder(view: View, adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>) :
    BaseFlexibleViewHolder(view, adapter) {

    fun bind(item: LangItem) {
        val binding = SourceHeaderItemBinding.bind(itemView)
        binding.title.text = LocaleHelper.getSourceDisplayName(item.code, itemView.context)
        // Sumi: section titles as every other screen's: the Mincho title face in the accent,
        // 32dp from the screen's edge (the list itself starts 11dp in). In white, 21dp in, they
        // read as a different kind of title from the settings' and the library's.
        if (itemView.context.isInkStyle()) {
            TextViewCompat.setTextAppearance(binding.title, R.style.TextAppearance_Karasu_Sumi_PreferenceCategory)
            binding.title.setTextColor(itemView.context.getResourceColor(R.attr.colorSecondary))
            binding.title.setPaddingRelative(21.dpToPx, 18.dpToPx, 5.dpToPx, 6.dpToPx)
        }
        // The legend for the status dots sits at the end of the "Your sources" title (design A).
        val showLegend = itemView.context.isInkStyle() && item.code == SourcePresenter.SOURCES_KEY
        if (showLegend) legend().isVisible = true else legend?.isVisible = false
    }

    private var legend: TextView? = null

    private fun legend(): TextView = legend ?: TextView(itemView.context).apply {
        val context = itemView.context
        textSize = 11f
        setTextColor(context.getResourceColor(R.attr.colorOnSurfaceVariant))
        text = buildSpannedString {
            SourceStatus.entries.forEachIndexed { i, status ->
                if (i > 0) append("   ")
                color(status.color) { append("\u25CF") }
                append(" ")
                append(context.getString(status.label))
            }
        }
        (itemView as ViewGroup).addView(
            this,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.BOTTOM,
            ).apply {
                marginEnd = 6.dpToPx
                bottomMargin = 9.dpToPx
            },
        )
        legend = this
    }
}
