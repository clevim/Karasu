package karasu.presentation.component

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.view.isInkStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.util.compose.textHint
import eu.kanade.tachiyomi.widget.EmptyView
import karasu.i18n.MR

private val defaultIconModifier =
    Modifier.size(128.dp)

/**
 * Composable replacement for [eu.kanade.tachiyomi.widget.EmptyView]
 */
@Composable
fun EmptyScreen(
    modifier: Modifier = Modifier,
    image: ImageVector,
    message: String,
    isTablet: Boolean,
    actions: List<EmptyView.Action> = emptyList(),
) = EmptyScreenImpl(
    modifier = modifier,
    image = {
        if (LocalContext.current.isInkStyle()) {
            InkEmblemHead()
        } else {
            Image(
                modifier = defaultIconModifier,
                imageVector = image,
                contentDescription = null,
                colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.textHint),
            )
        }
    },
    message = message,
    actions = { EmptyScreenActions(actions, isTablet) },
    isTablet = isTablet,
)

/** Design A: an empty screen shows the crow's head on its sun, the emblem cut to a circle, softly. */
@Composable
private fun InkEmblemHead() {
    Box(modifier = Modifier.size(104.dp).alpha(0.9f)) {
        Image(
            modifier = Modifier.matchParentSize(),
            painter = painterResource(R.drawable.karasu_emblem_head_sun),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary),
        )
        Image(
            modifier = Modifier.matchParentSize(),
            painter = painterResource(R.drawable.karasu_emblem_head_body),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
        )
    }
}

@Composable
fun EmptyScreen(
    modifier: Modifier = Modifier,
    image: ImageBitmap,
    message: String,
    isTablet: Boolean,
    actions: List<EmptyView.Action> = emptyList(),
) = EmptyScreenImpl(
    modifier = modifier,
    image = {
        Image(
            modifier = defaultIconModifier,
            bitmap = image,
            contentDescription = null,
        )
    },
    message = message,
    actions = { EmptyScreenActions(actions, isTablet) },
    isTablet = isTablet,
)

@Composable
private fun EmptyScreenActions(actions: List<EmptyView.Action>, isTablet: Boolean) {
    if (isTablet) {
        FlowRow {
            actions.forEach { action ->
                EmptyScreenAction(action)
            }
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            actions.forEach { action ->
                EmptyScreenAction(action)
            }
        }
    }
}

@Composable
private fun EmptyScreenAction(action: EmptyView.Action) {
    if (LocalContext.current.isInkStyle()) {
        // Design A: a quiet pill in ink with a hairline edge; the red stays for what is new.
        OutlinedButton(
            onClick = { action.listener() },
            shape = CircleShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) {
            Text(text = stringResource(action.resId), fontSize = 14.sp)
        }
    } else {
        TextButton(onClick = { action.listener() }) {
            Text(
                text = stringResource(action.resId),
                fontSize = 14.sp,
            )
        }
    }
}

@Composable
private fun EmptyScreenImpl(
    modifier: Modifier = Modifier,
    image: @Composable () -> Unit,
    message: String,
    actions: @Composable () -> Unit,
    isTablet: Boolean,
) {
    if (isTablet) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row {
                image()
                Text(
                    modifier = Modifier
                        .padding(vertical = 4.dp),
                    text = message,
                    color = MaterialTheme.colorScheme.textHint,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            actions()
        }
    } else {
        // Design A: the crow sits at the same height on every screen: its centre at
        // INK_EMPTY_CROW_Y of the window, as far as the room the screen leaves allows.
        //
        // The place is worked out while the box is placed, from where the room stands in the
        // window at that moment. It used to be read off earlier layouts (onGloballyPositioned)
        // and kept in state: on the Duplicates and Saved pages, which show a loader first and
        // then the empty state, the reading was taken before the screen settled and the crow
        // stood 212px low.
        val ink = LocalContext.current.isInkStyle()
        val rootView = LocalView.current.rootView
        val crowCentre = with(LocalDensity.current) { (16 + 52).dp.roundToPx() }
        Box(
            modifier = modifier
                .fillMaxSize()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
                    layout(width, height) {
                        val free = (height - placeable.height).coerceAtLeast(0)
                        val y = if (!ink) {
                            free / 2
                        } else {
                            val roomTop = coordinates?.positionInWindow()?.y ?: 0f
                            val wanted = rootView.height * INK_EMPTY_CROW_Y - crowCentre - roomTop
                            wanted.roundToInt().coerceIn(0, free)
                        }
                        placeable.place((width - placeable.width) / 2, y)
                    }
                },
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                image()
                Text(
                    modifier = Modifier
                        .padding(vertical = 16.dp),
                    text = message,
                    color = MaterialTheme.colorScheme.textHint,
                    // Balanced lines, as the View version (breakStrategy balanced): a greedy
                    // break left one word ("here.") alone on the last line.
                    style = MaterialTheme.typography.labelMedium.copy(lineBreak = LineBreak.Heading),
                    textAlign = TextAlign.Center,
                )
                actions()
            }
        }
    }
}

/** Where the crow's centre sits on an empty screen, as a share of the window height. */
const val INK_EMPTY_CROW_Y = 0.46f

@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true)
@Composable
private fun EmptyScreenPreview() {
    EmptyScreen(
        image = Icons.Filled.Download,
        message = "Something went wrong",
        actions = listOf(
            EmptyView.Action(MR.strings.download) {},
            EmptyView.Action(MR.strings.download) {},
            EmptyView.Action(MR.strings.download) {},
            EmptyView.Action(MR.strings.download) {},
            EmptyView.Action(MR.strings.download) {},
        ),
        isTablet = false,
    )
}
