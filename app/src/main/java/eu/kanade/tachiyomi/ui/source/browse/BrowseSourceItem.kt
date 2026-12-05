package eu.kanade.tachiyomi.ui.source.browse

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.setMargins
import androidx.recyclerview.widget.RecyclerView
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractFlexibleItem
import eu.davidea.flexibleadapter.items.IFlexible
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.ui.library.LibraryItem
import eu.kanade.tachiyomi.ui.source.showBulkPick
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.widget.AutofitRecyclerView

// FIXME: Migrate to compose
class BrowseSourceItem(
    initialManga: Manga,
    private val catalogueAsList: Preference<Boolean>,
    private val catalogueListType: Preference<Int>,
    private val outlineOnCovers: Preference<Boolean>,
    /** A line under the title in list layout; the recommendations put their reason here. */
    val subtitle: String? = null,
    /** In the library under another source: a release the reader already has. */
    private val inLibrary: Boolean = false,
) :
    AbstractFlexibleItem<BrowseSourceHolder>() {

    val mangaId: Long = initialManga.id!!
    var manga: Manga = initialManga
        private set

    override fun getLayoutRes(): Int {
        return if (catalogueAsList.get()) {
            R.layout.manga_list_item
        } else {
            R.layout.manga_grid_item
        }
    }

    override fun createViewHolder(view: View, adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>): BrowseSourceHolder {
        val parent = adapter.recyclerView
        return if (parent is AutofitRecyclerView && !catalogueAsList.get()) {
            val listType = catalogueListType.get()
            val composeView = ComposeView(parent.context).apply {
                // A holder that scrolls off is detached, and the default strategy disposes the
                // composition with it — so coming back rebuilt the card from nothing and showed
                // a blank frame first. Every other ComposeView in the app already says this;
                // this one lives in a RecyclerView pool, where it matters most.
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool,
                )
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    setMargins(4.dpToPx)
                }
            }
            BrowseSourceGridHolder(composeView, adapter, listType == LibraryItem.LAYOUT_COMPACT_GRID, outlineOnCovers.get())
        } else {
            BrowseSourceListHolder(view, adapter, outlineOnCovers.get())
        }
    }

    fun updateManga(
        holder: BrowseSourceHolder,
        manga: Manga,
    ) {
        if (manga.id != mangaId) return

        this.manga = manga
        holder.onSetValues(manga)
    }

    override fun bindViewHolder(
        adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>,
        holder: BrowseSourceHolder,
        position: Int,
        payloads: MutableList<Any?>?,
    ) {
        holder.onSetValues(manga)
        holder.onSetSubtitle(subtitle)
        holder.setInLibrary(inLibrary)
        holder.bindChapterCount(manga)
        holder.itemView.showBulkPick(adapter.isSelected(position))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other is BrowseSourceItem) {
            return this.mangaId == other.mangaId
        }
        return false
    }

    override fun hashCode(): Int {
        return mangaId.hashCode()
    }
}
