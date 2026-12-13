package karasu.presentation

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults.topAppBarColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat
import dev.icerock.moko.resources.compose.stringResource
import karasu.i18n.MR
import karasu.presentation.component.ToolTipButton
import karasu.presentation.core.JayAppBarScrollBehavior
import karasu.presentation.core.JayExpandedTopAppBar
import karasu.presentation.core.JayTopAppBar
import androidx.compose.ui.unit.dp
import karasu.presentation.theme.LocalInkStyle
import karasu.presentation.core.enterAlwaysAppBarScrollBehavior

@Composable
fun KarasuScaffold(
    onNavigationIconClicked: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "",
    scrollBehavior: JayAppBarScrollBehavior? = null,
    fab: @Composable () -> Unit = {},
    navigationIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    navigationIconLabel: String = stringResource(MR.strings.back),
    actions: @Composable RowScope.() -> Unit = {},
    appBarType: AppBarType = AppBarType.LARGE,
    snackbarHost: @Composable () -> Unit = {},
    textFieldState: TextFieldState? = null,
    searchResult: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val scrollBehaviorOrDefault = scrollBehavior ?: enterAlwaysAppBarScrollBehavior()
    val view = LocalView.current
    val useDarkIcons = MaterialTheme.colorScheme.surface.luminance() > .5
    val (color, scrolledColor) = getTopAppBarColor(title)

    SideEffect {
        val activity  = view.context as Activity
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM)
                activity.window.statusBarColor = Color.Transparent.toArgb()
            WindowInsetsControllerCompat(activity.window, view).isAppearanceLightStatusBars = useDarkIcons
        }
    }

    // Design A: the bar's icons are as bright as its title, like the View screens' toolbar; Material's default
    // greys them (onSurfaceVariant), which read as disabled next to the white ones elsewhere.
    val barIcon = if (LocalInkStyle.current) MaterialTheme.colorScheme.onBackground else Color.Unspecified
    val barColors = if (LocalInkStyle.current) {
        topAppBarColors(
            containerColor = color,
            scrolledContainerColor = scrolledColor,
            navigationIconContentColor = barIcon,
            actionIconContentColor = barIcon,
        )
    } else {
        topAppBarColors(containerColor = color, scrolledContainerColor = scrolledColor)
    }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehaviorOrDefault.nestedScrollConnection),
        floatingActionButton = fab,
        topBar = {
            when (appBarType) {
                AppBarType.SMALL -> JayTopAppBar(
                    title = {
                        Text(text = title)
                    },
                    // modifier = Modifier.statusBarsPadding(),
                    colors = barColors,
                    navigationIcon = {
                        ToolTipButton(
                            toolTipLabel = navigationIconLabel,
                            icon = navigationIcon,
                            buttonClicked = onNavigationIconClicked,
                        )
                    },
                    scrollBehavior = scrollBehaviorOrDefault,
                    actions = actions,
                    textFieldState = textFieldState,
                    searchResult = searchResult,
                )
                AppBarType.LARGE -> JayExpandedTopAppBar(
                    title = {
                        Text(text = title)
                    },
                    // modifier = Modifier.statusBarsPadding(),
                    colors = barColors,
                    navigationIcon = {
                        ToolTipButton(
                            toolTipLabel = navigationIconLabel,
                            icon = navigationIcon,
                            buttonClicked = onNavigationIconClicked,
                        )
                    },
                    scrollBehavior = scrollBehaviorOrDefault,
                    actions = actions,
                    textFieldState = textFieldState,
                    searchResult = searchResult,
                    // Design A: the same header as the View screens (main_activity's toolbar and
                    // big_title): a 56dp bar row, then the Mincho title in HeadlineLarge just under
                    // it, with the font padding a TextView keeps. Measured on the prints, 4dp
                    // under the row put its glyphs 3dp lower than the View screens' (y 229 against
                    // 220, baseline 300 against 291), so it is 1dp.
                    titleTopPadding = if (LocalInkStyle.current) 1.dp else 64.dp,
                    topRowMinHeight = if (LocalInkStyle.current) 56.dp else 0.dp,
                    titleTextStyle = if (LocalInkStyle.current) {
                        MaterialTheme.typography.headlineLarge.copy(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = true),
                        )
                    } else {
                        MaterialTheme.typography.headlineMedium
                    },
                )
                AppBarType.NONE -> {}
            }
        },
        snackbarHost = snackbarHost,
        content = content,
    )
}

@Composable
fun getTopAppBarColor(title: String): Pair<Color, Color> {
    return when (title.isEmpty()) {
        true -> Color.Transparent to Color.Transparent
        false -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.primaryContainer
    }
}

enum class AppBarType {
    // FIXME: Delete "NONE" later
    NONE,
    SMALL,
    LARGE,
}

/**
 * The header every pushed list screen shares: back arrow and title, as the big Mincho title under
 * Design A that collapses into the bar as [listState] scrolls, and the small bar otherwise.
 */
@Composable
fun KarasuListScaffold(
    title: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val ink = LocalInkStyle.current
    KarasuScaffold(
        onNavigationIconClicked = eu.kanade.tachiyomi.util.compose.LocalBackPress.current ?: {},
        title = title,
        appBarType = if (ink) AppBarType.LARGE else AppBarType.SMALL,
        scrollBehavior = if (ink) {
            karasu.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior(listState)
        } else {
            enterAlwaysAppBarScrollBehavior(
                canScroll = { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 },
            )
        },
        actions = actions,
        content = content,
    )
}

/** [KarasuListScaffold] for a screen that scrolls a grid. */
@Composable
fun KarasuGridScaffold(
    title: String,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val ink = LocalInkStyle.current
    val scrolled = { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
    KarasuScaffold(
        onNavigationIconClicked = eu.kanade.tachiyomi.util.compose.LocalBackPress.current ?: {},
        title = title,
        appBarType = if (ink) AppBarType.LARGE else AppBarType.SMALL,
        scrollBehavior = if (ink) {
            karasu.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior(
                canScroll = { gridState.canScrollForward || gridState.canScrollBackward },
                isAtTop = { !scrolled() },
            )
        } else {
            enterAlwaysAppBarScrollBehavior(canScroll = scrolled)
        },
        actions = actions,
        content = content,
    )
}
