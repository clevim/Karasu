package eu.kanade.tachiyomi.ui.recents

import eu.kanade.tachiyomi.util.system.dpToPx
import android.view.ViewGroup
import androidx.core.view.updateLayoutParams
import eu.kanade.tachiyomi.util.view.isInkStyle
import android.view.View
import eu.kanade.tachiyomi.R
import karasu.i18n.MR
import karasu.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.databinding.RecentsFooterItemBinding
import eu.kanade.tachiyomi.ui.manga.chapter.BaseChapterHolder
import eu.kanade.tachiyomi.util.view.setText

class RecentMangaFooterHolder(
    view: View,
    val adapter: RecentMangaAdapter,
) : BaseChapterHolder(view, adapter) {
    private val binding = RecentsFooterItemBinding.bind(view)

    init {
        // Sumi: the link starts where the journal's covers do.
        if (view.context.isInkStyle()) {
            binding.arrow.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 35.dpToPx }
            binding.title.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 10.dpToPx }
        }
    }

    fun bind(recentsType: Int) {
        when (recentsType) {
            RecentMangaHeaderItem.CONTINUE_READING -> {
                binding.title.setText(MR.strings.view_history)
            }
            RecentMangaHeaderItem.NEW_CHAPTERS -> {
                binding.title.setText(MR.strings.view_all_updates)
            }
        }
    }

    override fun onLongClick(view: View?): Boolean {
        super.onLongClick(view)
        return false
    }
}
