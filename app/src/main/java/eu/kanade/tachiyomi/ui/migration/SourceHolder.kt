package eu.kanade.tachiyomi.ui.migration

import android.view.View
import eu.kanade.tachiyomi.util.view.inkRowBackground
import eu.kanade.tachiyomi.util.view.isInkStyle
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import eu.kanade.tachiyomi.R
import karasu.i18n.MR
import karasu.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.databinding.MigrationCardItemBinding
import eu.kanade.tachiyomi.source.icon
import eu.kanade.tachiyomi.ui.base.holder.BaseFlexibleViewHolder
import eu.kanade.tachiyomi.util.lang.withColor
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.getResourceColor
import java.util.Locale

class SourceHolder(view: View, val adapter: SourceAdapter) :
    BaseFlexibleViewHolder(view, adapter) {

    private val binding = MigrationCardItemBinding.bind(view)
    init {
        if (view.context.isInkStyle()) binding.card.inkRowBackground()
        binding.migrationAll.setOnClickListener {
            adapter.allClickListener.onAllClick(flexibleAdapterPosition)
        }
    }

    fun bind(item: SourceItem) {
        val source = item.source

        // Set source name
        // A source nobody has installed has no name to show, only its number: say so instead.
        val name = if (item.isUninstalled && source.name == source.id.toString()) {
            itemView.context.getString(MR.strings.unknown_source)
        } else {
            source.name.replaceFirstChar { it.titlecase(Locale.getDefault()) }
        }
        val sourceName = "$name (${item.numberOfItems})"
        binding.title.text = sourceName
        binding.lang.text = when {
            item.isUninstalled -> itemView.context.getString(MR.strings.source_not_installed)
                .withColor(itemView.context.getResourceColor(R.attr.colorError))
            item.isObsolete -> buildSpannedString {
                append(LocaleHelper.getSourceDisplayName(source.lang, itemView.context))
                append("  ")
                color(itemView.context.getResourceColor(R.attr.colorError)) {
                    append(itemView.context.getString(MR.strings.obsolete).uppercase())
                }
            }
            else -> LocaleHelper.getSourceDisplayName(source.lang, itemView.context)
        }

        // Set circle letter image.
        itemView.post {
            binding.sourceImage.setImageDrawable(source.icon())
        }
    }
}
