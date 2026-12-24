package eu.kanade.tachiyomi.widget.preference

import android.content.Context
import android.widget.TextView
import androidx.core.view.updateLayoutParams
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceViewHolder
import androidx.recyclerview.widget.RecyclerView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.view.themeTypeface

/**
 * PreferenceCategory that hides the title placeholder layout if the title is unset
 */
class AdaptiveTitlePreferenceCategory(context: Context) : PreferenceCategory(context) {
    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        // The ink look sets its body face on the theme, which beats the category's text
        // appearance; the title face is put back here so group titles read as titles.
        (holder.findViewById(android.R.id.title) as? TextView)?.let { title ->
            context.themeTypeface(R.attr.karasuTitleFont)?.let { title.typeface = it }
        }
        if (title.isNullOrBlank()) {
            holder.itemView.updateLayoutParams<RecyclerView.LayoutParams> {
                height = 0
                topMargin = 0
            }
        }
    }
}
