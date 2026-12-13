package eu.kanade.tachiyomi.ui.source

import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.view.isInkStyle
import android.view.View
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
    }
}
