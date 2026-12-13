package karasu.presentation.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.compose.LocalDialogHostState
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import uy.kohesive.injekt.injectLazy
import karasu.presentation.AppBarType
import karasu.presentation.KarasuScaffold
import karasu.presentation.component.Gap
import karasu.presentation.component.ink.InkCardRow
import karasu.presentation.component.preference.Preference
import karasu.presentation.component.preference.PreferenceItem
import karasu.presentation.component.preference.widget.PreferenceGroupHeader
import karasu.presentation.theme.LocalInkStyle
import karasu.presentation.core.JayAppBarScrollBehavior
import karasu.presentation.core.drawVerticalScrollbar
import karasu.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior

@Composable
fun SettingsScaffold(
    title: String,
    appBarType: AppBarType,
    appBarActions: @Composable RowScope.() -> Unit = {},
    appBarScrollBehavior: JayAppBarScrollBehavior? = null,
    snackbarHost: @Composable () -> Unit = {},
    textFieldState: TextFieldState? = null,
    searchResult: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val onBackPress = LocalBackPress.currentOrThrow
    val alertDialog = LocalDialogHostState.currentOrThrow

    KarasuScaffold(
        onNavigationIconClicked = onBackPress,
        title = title,
        appBarType = appBarType,
        actions = appBarActions,
        scrollBehavior = appBarScrollBehavior,
        snackbarHost = snackbarHost,
        textFieldState = textFieldState,
        searchResult = searchResult,
    ) { innerPadding ->
        content(innerPadding)

        alertDialog.value?.invoke()
    }
}

@Composable
fun SettingsScaffold(
    title: String,
    appBarType: AppBarType? = null,
    appBarActions: @Composable RowScope.() -> Unit = {},
    itemsProvider: @Composable () -> List<Preference>,
    textFieldState: TextFieldState? = null,
    searchResult: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val preferences: PreferencesHelper by injectLazy()
    val useLargeAppBar by preferences.useLargeToolbar().collectAsState()
    val listState = rememberLazyListState()

    SettingsScaffold(
        title = title,
        appBarType = appBarType ?: if (useLargeAppBar) AppBarType.LARGE else AppBarType.SMALL,
        appBarActions = appBarActions,
        appBarScrollBehavior = if (useLargeAppBar) enterAlwaysCollapsedAppBarScrollBehavior(listState) else null,
        textFieldState = textFieldState,
        searchResult = searchResult,
    ) { innerPadding ->
        PreferenceScreen(
            items = itemsProvider(),
            listState = listState,
            contentPadding = innerPadding,
        )
    }
}

@Composable
fun PreferenceScreen(
    items: List<Preference>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val highlightKey = ComposableSettings.highlightKey
    if (highlightKey != null) {
        LaunchedEffect(Unit) {
            val i = items.findHighlightedIndex(highlightKey)
            if (i >= 0) {
                delay(0.5.seconds)
                listState.animateScrollToItem(i)
            }
            ComposableSettings.highlightKey = null
        }
    }

    val ink = LocalInkStyle.current
    LazyColumn(
        modifier = modifier.drawVerticalScrollbar(listState),
        contentPadding = contentPadding,
        state = listState
    ) {
        items.fastForEachIndexed { i, preference ->
            when (preference) {
                is Preference.PreferenceGroup -> {
                    if (!preference.enabled) return@fastForEachIndexed

                    item {
                        Column {
                            PreferenceGroupHeader(title = preference.title)
                        }
                    }
                    // On the ink cards a hidden row (a disabled one) still drew its hairline, so the
                    // rows around it showed two, and a hidden last row left the card's bottom
                    // square: the cards count only the rows that show.
                    val rows = if (ink) preference.preferenceItems.filter { it.enabled } else preference.preferenceItems
                    itemsIndexed(rows) { index, item ->
                        InkCardRow(index = index, lastIndex = rows.lastIndex) {
                            PreferenceItem(item = item, highlightKey = highlightKey)
                        }
                    }
                    item {
                        if (i < items.lastIndex) {
                            Gap(padding = 12.dp)
                        }
                    }
                }
                is Preference.PreferenceItem<*> -> item {
                    // Loose rows (not in a group) share a card with the loose rows next to them.
                    val runStart = (i downTo 0).takeWhile { items[it] is Preference.PreferenceItem<*> }.last()
                    val runEnd = (i..items.lastIndex).takeWhile { items[it] is Preference.PreferenceItem<*> }.last()
                    Column {
                        InkCardRow(index = i - runStart, lastIndex = runEnd - runStart) {
                            PreferenceItem(item = preference, highlightKey = highlightKey)
                        }
                        if (i == runEnd && i < items.lastIndex && LocalInkStyle.current) Gap(height = 12.dp)
                    }
                }
            }
        }
    }
}

private fun List<Preference>.findHighlightedIndex(highlightKey: String): Int {
    return flatMap {
        if (it is Preference.PreferenceGroup) {
            buildList<String?> {
                add(null) // Header
                addAll(it.preferenceItems.map { groupItem -> groupItem.title })
                add(null) // Spacer
            }
        } else {
            listOf(it.title)
        }
    }.indexOfFirst { it == highlightKey }
}
