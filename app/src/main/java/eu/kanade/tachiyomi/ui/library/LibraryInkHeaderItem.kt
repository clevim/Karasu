package eu.kanade.tachiyomi.ui.library

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractFlexibleItem
import eu.davidea.flexibleadapter.items.IFlexible
import eu.davidea.viewholders.FlexibleViewHolder
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.presentation.library.components.InkCategoryTab
import karasu.presentation.library.components.InkContinue
import karasu.presentation.library.components.InkLibraryHeader
import karasu.presentation.theme.KarasuTheme

/**
 * The Sumi library header: a summary line, the "continue reading" card and the categories as
 * text tabs. It sits above the grid as a scrollable header, so it scrolls away with the list.
 */
class LibraryInkHeaderItem(
    private val onOpenManga: (Manga) -> Unit,
    private val onContinue: (Manga) -> Unit,
    private val onTab: (Int) -> Unit,
) : AbstractFlexibleItem<LibraryInkHeaderItem.Holder>() {

    var seriesCount by mutableStateOf(0)
    var newChapters by mutableStateOf(0)
    var continueReading by mutableStateOf<InkContinue?>(null)
    var tabs by mutableStateOf<List<InkCategoryTab>>(emptyList())
    var activeTab by mutableStateOf(-1)

    /** The library list's own start padding, in dp, so the header can line up 16dp from the edge. */
    var listInsetDp by mutableStateOf(0)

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
        (holder.itemView.layoutParams as? StaggeredGridLayoutManager.LayoutParams)?.isFullSpan = true
        val compose = holder.itemView as ComposeView
        if (holder.boundTo === this) return
        holder.boundTo = this
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        compose.setContent {
            KarasuTheme {
                InkLibraryHeader(
                    seriesCount = seriesCount,
                    newChapters = newChapters,
                    continueReading = continueReading,
                    tabs = tabs,
                    activeTab = activeTab,
                    onOpenManga = onOpenManga,
                    onContinue = onContinue,
                    onTab = onTab,
                    listInset = listInsetDp.dp,
                )
            }
        }
    }

    override fun isSelectable(): Boolean = false
    override fun isSwipeable(): Boolean = false
    override fun isDraggable(): Boolean = false

    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = -200

    class Holder(view: View, adapter: FlexibleAdapter<*>) : FlexibleViewHolder(view, adapter) {
        var boundTo: LibraryInkHeaderItem? = null
    }
}
