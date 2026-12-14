package karasu.presentation.component.ink

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.util.view.InkShapes
import karasu.presentation.theme.LocalInkStyle

/**
 * Sumi: the Compose screens' notices, on the same raised paper as the view snackbars and the
 * menus (hairline edge, soft corners, action in the accent ink). Outside the ink theme it is the
 * Material SnackbarHost.
 */
@Composable
fun InkSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    if (!LocalInkStyle.current) {
        SnackbarHost(hostState = hostState, modifier = modifier)
        return
    }
    val shape = RoundedCornerShape(with(LocalDensity.current) { InkShapes.MENU.toDp() })
    val colors = MaterialTheme.colorScheme
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        Snackbar(
            snackbarData = data,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .border(BorderStroke(1.dp, colors.outlineVariant), shape),
            shape = shape,
            containerColor = colors.surfaceContainer,
            contentColor = colors.onBackground,
            actionColor = colors.secondary,
            dismissActionContentColor = colors.onSurfaceVariant,
        )
    }
}
