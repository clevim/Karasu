package eu.kanade.tachiyomi.ui.recents

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.RecyclerView
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractFlexibleItem
import eu.davidea.flexibleadapter.items.IFlexible
import eu.davidea.viewholders.FlexibleViewHolder
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.presentation.recents.components.InkRecentsDigest
import karasu.presentation.theme.KarasuTheme

/** Sumi recents: the subtitle and the "what arrived" card, above the list as a scrollable header. */
class RecentsInkDigestItem(
    private val onOpenUpdates: () -> Unit,
) : AbstractFlexibleItem<RecentsInkDigestItem.Holder>() {

    var newChapters by mutableStateOf(0)
    var manga by mutableStateOf<List<Manga>>(emptyList())

    override fun getLayoutRes(): Int = R.layout.library_ink_header_item

    override fun createViewHolder(
        view: View,
        adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>,
    ): Holder = Holder(view, adapter)

    override fun bindViewHolder(
        adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>,
        holder: Holder,
        position: Int,
        payloads: MutableList<Any>,
    ) {
        if (holder.boundTo === this) return
        holder.boundTo = this
        val compose = holder.itemView as ComposeView
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        compose.setContent {
            KarasuTheme {
                InkRecentsDigest(newChapters = newChapters, manga = manga, onOpenUpdates = onOpenUpdates)
            }
        }
    }

    override fun isSelectable(): Boolean = false
    override fun isSwipeable(): Boolean = false
    override fun isDraggable(): Boolean = false
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = -300

    class Holder(view: View, adapter: FlexibleAdapter<*>) : FlexibleViewHolder(view, adapter) {
        var boundTo: RecentsInkDigestItem? = null
    }
}
