package eu.kanade.tachiyomi.ui.source

import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.view.isInkStyle
import android.view.View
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
        // Sumi: the grid's tiles start 20dp in, after the list's 15dp; the section title follows.
        if (itemView.context.isInkStyle()) {
            binding.title.setPaddingRelative(5.dpToPx, 18.dpToPx, 5.dpToPx, 6.dpToPx)
        }
    }
}
