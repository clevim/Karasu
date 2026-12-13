package eu.kanade.tachiyomi.ui.extension

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.core.view.updatePaddingRelative
import dev.icerock.moko.resources.StringResource
import androidx.recyclerview.widget.RecyclerView
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.IFlexible
import eu.kanade.tachiyomi.databinding.RecyclerWithScrollerBinding
import eu.kanade.tachiyomi.ui.migration.SourceItem
import eu.kanade.tachiyomi.util.view.InkGroupCards
import eu.kanade.tachiyomi.util.view.inkCardOnSheetColor
import eu.kanade.tachiyomi.util.view.isInkStyle

class RecyclerWithScrollerView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    FrameLayout(context, attrs) {

    var binding: RecyclerWithScrollerBinding? = null
    fun setUp(sheet: ExtensionBottomSheet, binding: RecyclerWithScrollerBinding, height: Int) {
        binding.recycler.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(context)
        binding.recycler.setHasFixedSize(true)
        if (context.isInkStyle()) {
            // Design A: each group of extensions (or of sources to migrate) sits on one card, a step above the sheet.
            binding.recycler.addItemDecoration(
                InkGroupCards(context, context.inkCardOnSheetColor()) { list, position ->
                    val item = (list.adapter as? FlexibleAdapter<*>)?.getItem(position)
                    item !is ExtensionItem && item !is SourceItem
                },
            )
        } else {
            binding.recycler.addItemDecoration(ExtensionDividerItemDecoration(context))
        }
        binding.recycler.updatePaddingRelative(bottom = height)
        binding.recycler.addOnScrollListener(
            object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    super.onScrollStateChanged(recyclerView, newState)
                    if (newState == RecyclerView.SCROLL_STATE_IDLE ||
                        newState == RecyclerView.SCROLL_STATE_SETTLING
                    ) {
                        sheet.sheetBehavior?.isDraggable = true
                    } else {
                        sheet.sheetBehavior?.isDraggable = !recyclerView.canScrollVertically(-1)
                    }
                }
            },
        )

        this.binding = binding
    }

    /** An empty list says so, with the crow, like every other empty screen; [message] null hides it. */
    fun showEmpty(message: StringResource?) {
        val empty = binding?.emptyView ?: return
        if (message == null) {
            empty.hide()
        } else {
            empty.show(Icons.Outlined.Extension, message)
        }
    }

    fun onBind(adapter: FlexibleAdapter<IFlexible<*>>) {
        binding?.recycler?.adapter = adapter
        adapter.fastScroller = binding?.fastScroller
    }
}
