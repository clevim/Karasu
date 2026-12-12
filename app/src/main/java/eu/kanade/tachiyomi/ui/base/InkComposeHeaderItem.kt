package eu.kanade.tachiyomi.ui.base

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractFlexibleItem
import eu.davidea.flexibleadapter.items.IFlexible
import eu.davidea.viewholders.FlexibleViewHolder
import eu.kanade.tachiyomi.R
import karasu.presentation.theme.KarasuTheme

/**
 * A Compose block shown in a FlexibleAdapter list, for the Sumi screens' headers and cards. The
 * content reads its own Compose state, so updating that state redraws it without rebinding.
 */
class InkComposeHeaderItem(
    private val key: Int,
    private val content: @Composable () -> Unit,
) : AbstractFlexibleItem<InkComposeHeaderItem.Holder>() {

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
        if (holder.boundTo === this) return
        holder.boundTo = this
        val compose = holder.itemView as ComposeView
        compose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        compose.setContent { KarasuTheme { content() } }
    }

    override fun isSelectable(): Boolean = false
    override fun isSwipeable(): Boolean = false
    override fun isDraggable(): Boolean = false
    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = key

    class Holder(view: View, adapter: FlexibleAdapter<*>) : FlexibleViewHolder(view, adapter) {
        var boundTo: InkComposeHeaderItem? = null
    }
}
