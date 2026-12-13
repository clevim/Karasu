package eu.kanade.tachiyomi.ui.setting.controllers.debug

import android.view.View
import androidx.core.view.isVisible
import com.mikepenz.fastadapter.FastAdapter
import com.mikepenz.fastadapter.items.AbstractItem
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.DebugInfoItemBinding
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.isInkStyle

class DebugInfoItem(val text: String, val header: Boolean) : AbstractItem<FastAdapter.ViewHolder<DebugInfoItem>>() {

    /** defines the type defining this item. must be unique. preferably an id */
    override val type: Int = R.id.debug_title

    /** defines the layout which will be used for this item in the list */
    override val layoutRes: Int = R.layout.debug_info_item

    override var identifier = text.hashCode().toLong()

    override fun getViewHolder(v: View): FastAdapter.ViewHolder<DebugInfoItem> {
        return ViewHolder(v)
    }

    companion object {
        private val BREAK_AFTER = Regex("([./_\$])(?=\\S)")
    }

    class ViewHolder(view: View) : FastAdapter.ViewHolder<DebugInfoItem>(view) {

        val binding = DebugInfoItemBinding.bind(view)

        override fun bindView(item: DebugInfoItem, payloads: List<Any>) {
            binding.debugTitle.isVisible = item.header
            binding.debugSummaryCard.isVisible = !item.header
            if (item.header) {
                if (binding.root.context.isInkStyle()) {
                    // Sumi: the same group title as the preference screens, not a bold sans one.
                    androidx.core.widget.TextViewCompat.setTextAppearance(
                        binding.debugTitle,
                        R.style.TextAppearance_Karasu_Sumi_PreferenceCategory,
                    )
                    binding.debugTitle.setTextColor(binding.root.context.getResourceColor(R.attr.colorSecondary))
                }
                binding.debugTitle.text = item.text
            } else {
                // Class names and paths have no spaces, so a line used to break wherever it ran
                // out ("ExtensionUpdateJo/b"). Let it break after a dot, slash or underscore.
                binding.debugSummary.text = item.text.replace(BREAK_AFTER, "$1\u200B")
            }
        }

        override fun unbindView(item: DebugInfoItem) {
            binding.debugTitle.text = ""
            binding.debugSummary.text = ""
        }
    }
}
