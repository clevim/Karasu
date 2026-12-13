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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import karasu.presentation.theme.LocalInkStyle
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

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
                tween(if (targetState) 640 else 380, easing = LinearEasing)
            },
            label = "ink",
        ) { open -> if (open) 1f else 0f }
        val opening = state.targetState
        val shape = RoundedCornerShape(20.dp)
        Column(
            modifier
                .padding(4.dp)
                .graphicsLayer {
                    this.shape = InkMenuShape(progress.value, opening, fromEnd)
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

/** The ink blot: a seed at the button's corner that spreads into the card, width first. */
private class InkMenuShape(
    private val p: Float,
    private val opening: Boolean,
    private val fromEnd: Boolean,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val seed = with(density) { 40.dp.toPx() }
        val radius = with(density) { 20.dp.toPx() }
        val w = size.width
        val h = size.height
        val grow = if (opening) spring(p) else ease(p)
        val growDown = if (opening) spring(max(0f, p * 1.12f - 0.12f)) else ease(p)
        val ww = min(w, seed + (w - seed) * grow)
        val hh = min(h, seed + (h - seed) * growDown)
        if (ww < 1f || hh < 1f || p <= 0f) {
            return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, 0f, 0f))
        }
        val r = min(min(ww, hh) / 2f, radius + (min(ww, hh) / 2f - radius) * (1f - ease(p)))
        val atRight = fromEnd != (layoutDirection == LayoutDirection.Rtl)
        val left = if (atRight) w - ww else 0f
        val path = Path().apply {
            addRoundRect(RoundRect(left, 0f, left + ww, hh, CornerRadius(r, r)))
        }
        return Outline.Generic(path)
    }
}

/** The items show once the ink has settled, and go first when it closes. */
private fun contentAlpha(p: Float): Float {
    val t = ((p - 0.14f) / 0.3f).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

private fun ease(p: Float) = 1f - (1f - p.coerceIn(0f, 1f)).pow(3)

private fun spring(p: Float): Float {
    if (p <= 0f) return 0f
    if (p >= 1f) return 1f
    val wave = 1f - exp(-5.2f * p) * cos(9.5f * p)
    // Once at full size it never dips below it again, or the card would shrink for a few
    // frames and show what is behind its edge.
    return if (p >= 0.16534698f) max(1f, wave) else wave
}
