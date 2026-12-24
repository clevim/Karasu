package eu.kanade.tachiyomi.ui.recents

import android.util.TypedValue
import eu.kanade.tachiyomi.util.system.getResourceColor
import android.text.style.ForegroundColorSpan
import android.text.style.AbsoluteSizeSpan
import android.text.style.TypefaceSpan
import androidx.core.text.inSpans
import androidx.core.text.buildSpannedString
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.util.view.InkTypefaceSpan
import eu.kanade.tachiyomi.util.view.themeTypeface
import android.text.format.DateUtils
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractHeaderItem
import eu.davidea.flexibleadapter.items.IFlexible
import eu.davidea.viewholders.FlexibleViewHolder
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.spToPx
import eu.kanade.tachiyomi.util.system.timeSpanFromNow
import karasu.i18n.MR
import karasu.util.lang.getString
import java.util.*

class DateItem(val date: Date, val addedString: Boolean = false) : AbstractHeaderItem<DateItem.Holder>() {

    override fun getLayoutRes(): Int {
        return R.layout.recent_chapters_section_item
    }

    override fun createViewHolder(view: View, adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>): Holder {
        return Holder(view, adapter as RecentMangaAdapter)
    }

    override fun bindViewHolder(adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>, holder: Holder, position: Int, payloads: MutableList<Any?>?) {
        holder.bind(this)
    }

    override fun isSwipeable(): Boolean {
        return false
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other is DateItem) {
            return date == other.date
        }
        return false
    }

    override fun hashCode(): Int {
        return date.hashCode()
    }

    class Holder(view: View, val adapter: RecentMangaAdapter) : FlexibleViewHolder(view, adapter, true) {

        private val now = Date().time
        private val isInk = view.context.isInkStyle()

        private val sectionText: TextView = view.findViewById(R.id.section_text)
        private val lastUpdatedText: TextView = view.findViewById(R.id.last_updated_text)

        init {
            if (isInk) {
                // 16dp in, as the search field and the journal's dots.
                sectionText.setPaddingRelative(
                    16.dpToPx,
                    sectionText.paddingTop,
                    sectionText.paddingEnd,
                    sectionText.paddingBottom,
                )
                sectionText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            }
        }

        fun bind(item: DateItem) {
            val dateString = DateUtils.getRelativeTimeSpanString(item.date.time, now, DateUtils.DAY_IN_MILLIS)
            sectionText.text =
                if (item.addedString) itemView.context.getString(MR.strings.fetched_, dateString) else dateString
            if (isInk) {
                // Sumi: "Today  Sat, 12 Dec" — the day in Mincho, its date small and muted. The
                // header only names the day: "fetched" belongs to the rows, not to the date.
                sectionText.text = dateString
                val days = (now - item.date.time) / DateUtils.DAY_IN_MILLIS
                if (days >= 7) {
                    // Past a week the relative words are a full date already; one date is enough.
                    sectionText.text = DateUtils.formatDateTime(
                        itemView.context,
                        item.date.time,
                        DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or
                            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
                    )
                }
                val date = if (days >= 7) "" else DateUtils.formatDateTime(
                    itemView.context,
                    item.date.time,
                    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR,
                )
                if (date.isNotEmpty() && date != dateString.toString()) {
                    sectionText.text = buildSpannedString {
                        append(sectionText.text)
                        append("  ")
                        inSpans(
                            itemView.context.themeTypeface(R.attr.karasuBodyFont)?.let { InkTypefaceSpan(it) } ?: TypefaceSpan("sans-serif"),
                            AbsoluteSizeSpan(13, true),
                            ForegroundColorSpan(itemView.context.getResourceColor(R.attr.colorOnSurfaceVariant)),
                        ) { append(date) }
                    }
                }
            }
            lastUpdatedText.isVisible = false
            if (bindingAdapterPosition == 0) {
                sectionText.updatePadding(
                    top = if (adapter.lastUpdatedTime > 0L) {
                        lastUpdatedText.isVisible = true
                        lastUpdatedText.text = lastUpdatedText.context.timeSpanFromNow(
                            MR.strings.updates_last_update_info,
                            adapter.lastUpdatedTime,
                        )
                        18.spToPx + 8.dpToPx
                    } else {
                        4.dpToPx
                    },
                )
            } else {
                // Named: the first argument of updatePadding is the left side, so this once pushed
                // every later date 4dp right of "Today".
                sectionText.updatePadding(top = if (isInk) 20.dpToPx else 18.dpToPx)
            }
        }

        override fun onLongClick(view: View?): Boolean {
            super.onLongClick(view)
            return false
        }
    }
}
