package karasu.presentation.settings.screen.about

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import cafe.adriel.voyager.navigator.LocalNavigator
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.util.htmlReadyLicenseContent
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import karasu.i18n.MR
import karasu.presentation.AppBarType
import karasu.presentation.KarasuScaffold
import karasu.presentation.core.pinnedAppBarScrollBehavior
import karasu.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior
import karasu.presentation.theme.LocalInkStyle
import androidx.compose.foundation.lazy.rememberLazyListState
import karasu.util.Screen

class AboutLicenseScreen : Screen() {
    @Composable
    override fun Content() {
        val libraries by produceLibraries(R.raw.aboutlibraries)
        val navigator = LocalNavigator.currentOrThrow
        val backPress = LocalBackPress.currentOrThrow
        val ink = LocalInkStyle.current
        val listState = rememberLazyListState()

        KarasuScaffold(
            onNavigationIconClicked = backPress,
            title = stringResource(MR.strings.open_source_licenses),
            // Sumi: the big Mincho title, collapsing as the list scrolls.
            appBarType = if (ink) AppBarType.LARGE else AppBarType.SMALL,
            scrollBehavior = if (ink) enterAlwaysCollapsedAppBarScrollBehavior(listState) else pinnedAppBarScrollBehavior(),
        ) { innerPadding ->
            LibrariesContainer(
                libraries = libraries,
                modifier = Modifier.fillMaxSize(),
                lazyListState = listState,
                contentPadding = innerPadding,
                onLibraryClick = {
                    navigator.push(
                        AboutLibraryLicenseScreen(
                            it.name,
                            it.website,
                            it.licenses.firstOrNull()?.htmlReadyLicenseContent.orEmpty(),
                        ),
                    )
                }
            )
        }
    }
}
