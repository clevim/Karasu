package karasu.presentation.component.ink

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import eu.kanade.tachiyomi.util.view.InkReveal
import eu.kanade.tachiyomi.util.view.InkShapes
import eu.kanade.tachiyomi.util.view.ink.InkRect
import eu.kanade.tachiyomi.util.view.ink.InkReveals
import karasu.presentation.theme.LocalInkStyle

/**
 * Sumi: a Compose menu on the same raised paper as the view menus, opened by ink that runs out of
 * the corner nearest its button and gathered back when it closes. The items are the usual
 * DropdownMenuItems. Outside the ink theme it is the Material DropdownMenu.
 *
 * [alignment] places the card in its parent: TopEnd for a toolbar's three dots, TopStart for a
 * selector that opens under its label.
 */
@Composable
fun InkDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopEnd,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalInkStyle.current) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier, offset = offset, content = content)
        return
    }
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded
    if (!state.currentState && !state.targetState) return

    val fromEnd = alignment == Alignment.TopEnd || alignment == Alignment.BottomEnd || alignment == Alignment.CenterEnd
    val density = androidx.compose.ui.platform.LocalDensity.current
    Popup(
        alignment = alignment,
        offset = with(density) { IntOffset(offset.x.roundToPx(), offset.y.roundToPx()) },
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        val transition = rememberTransition(state, label = "ink menu")
        val progress = transition.animateFloat(
            transitionSpec = {
                tween((InkReveal.OPEN_S * if (targetState) 1000f else 667f).toInt(), easing = LinearEasing)
            },
            label = "ink",
        ) { open -> if (open) 1f else 0f }
        val shape = RoundedCornerShape(with(density) { InkShapes.MENU.toDp() })
        Column(
            modifier
                .padding(4.dp)
                .graphicsLayer {
                    this.shape = InkMenuShape(progress.value, fromEnd)
                    clip = true
                }
                .width(IntrinsicSize.Max)
                .widthIn(min = 180.dp, max = 280.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer, shape)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape)
                .padding(vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Column(Modifier.graphicsLayer { alpha = contentAlpha(progress.value) }, content = content)
        }
    }
}

/**
 * The ink blot: a drop at the button's corner that runs across and down into the card
 * ([InkReveals.menu], the same frames as a View menu), with the card's own corners on every
 * frame. Closing runs the same frames back.
 */
private class InkMenuShape(
    private val p: Float,
    private val fromEnd: Boolean,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val empty = Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, 0f, 0f))
        if (p <= 0f) return empty
        val atRight = fromEnd != (layoutDirection == LayoutDirection.Rtl)
        val seed = with(density) { 40.dp.toPx() }
        val f = InkReveals.menu(
            if (p >= 1f) 10f else p * InkReveal.OPEN_S,
            size.width, size.height, atRight, false, seed, InkShapes.MENU, InkRect(),
        )
        if (f.isEmpty) return empty
        return Outline.Rounded(RoundRect(f.left, f.top, f.right, f.bottom, CornerRadius(f.radius, f.radius)))
    }
}

/** The items show with the ink, and go first when it closes. */
private fun contentAlpha(p: Float): Float {
    val t = ((p - 0.04f) / 0.3f).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}
