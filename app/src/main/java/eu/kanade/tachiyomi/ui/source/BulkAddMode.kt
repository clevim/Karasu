package eu.kanade.tachiyomi.ui.source

import android.graphics.drawable.ColorDrawable
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.view.ActionMode
import androidx.core.graphics.ColorUtils
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.getResourceColor
import karasu.i18n.MR
import karasu.util.lang.getString

/** The "N selected / Add to library" bar shared by browse and global search. */
class BulkAddMode(
    private val view: View,
    private val count: () -> Int,
    private val onAdd: () -> Unit,
    private val onDestroy: () -> Unit,
) : ActionMode.Callback {

    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        menu.add(view.context.getString(MR.strings.add_to_library))
            .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS or MenuItem.SHOW_AS_ACTION_WITH_TEXT)
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
        mode.title = view.context.getString(MR.strings.selected_, count())
        return true
    }

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        onAdd()
        mode.finish()
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) = onDestroy()
}

/** Tints a card picked for bulk adding; the in-library dimming is already taken. */
fun View.showBulkPick(picked: Boolean) {
    isSelected = picked
    foreground = if (picked) {
        ColorDrawable(ColorUtils.setAlphaComponent(context.getResourceColor(R.attr.colorSecondary), 90))
    } else {
        null
    }
}
