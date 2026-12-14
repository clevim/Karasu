package eu.kanade.tachiyomi.ui.recents

import androidx.annotation.StringRes
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import karasu.i18n.MR
import karasu.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource

/**
 * The Diary's views, in the order of their tabs: Grouped, Updates, History, All. [mainValue] is
 * the number each view has always been saved under (and that the display sheet counts from), so it
 * stays as it was; the tab a view sits on is [tabIndex], its place in this list.
 */
enum class RecentsViewType(val mainValue: Int, val stringRes: StringResource) {
    GroupedAll(0, MR.strings.grouped),
    Updates(3, MR.strings.updates),
    History(2, MR.strings.history),
    UngroupedAll(1, MR.strings.all),
    ;

    val tabIndex get() = entries.indexOf(this)

    val isAll get() = this == GroupedAll || this == UngroupedAll
    val isHistory get() = this == History
    val isUpdates get() = this == Updates

    companion object {
        fun valueOf(value: Int?) = entries.find { it.mainValue == value } ?: GroupedAll

        /** The view on the tab at [position]. */
        fun fromTab(position: Int?) = entries.getOrNull(position ?: -1) ?: GroupedAll
    }
}
