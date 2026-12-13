package eu.kanade.tachiyomi.ui.setting.controllers.debug

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.LeadingMarginSpan
import android.view.View
import androidx.core.view.isVisible
import com.mikepenz.fastadapter.FastAdapter
import com.mikepenz.fastadapter.items.AbstractItem
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.DebugInfoItemBinding
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.isInkStyle
import kotlin.math.roundToInt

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
        // " - ", "Key: ", or the indent of a nested line (with the protobuf label of a schema field).
        private val HANGING_PREFIX =
            Regex("^(\\s*-\\s+|[^:\\s][^:]{0,30}:\\s+|\\s+(?:(?:optional|repeated|required)\\s+)?)")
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
                // A wrapped line hangs under the text after its " - " or "Key: ", so it reads as
                // the same entry rather than a new one starting at the margin. A nested line, like a
                // field of the backup schema, hangs under its own text too, never at the margin.
                val paint = binding.debugSummary.paint
                val text = SpannableStringBuilder()
                item.text.split('\n').forEachIndexed { i, line ->
                    if (i > 0) text.append('\n')
                    val start = text.length
                    text.append(line.replace(BREAK_AFTER, "$1\u200B"))
                    val prefix = HANGING_PREFIX.find(line)?.value
                    if (!prefix.isNullOrEmpty()) {
                        val indent = paint.measureText(prefix).roundToInt()
                        text.setSpan(
                            LeadingMarginSpan.Standard(0, indent),
                            start,
                            text.length,
                            Spanned.SPAN_INCLUSIVE_EXCLUSIVE,
                        )
                    }
                }
                binding.debugSummary.text = text
            }
        }

        override fun unbindView(item: DebugInfoItem) {
            binding.debugTitle.text = ""
            binding.debugSummary.text = ""
        }
    }
}
