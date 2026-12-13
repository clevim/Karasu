package karasu.presentation.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The reader's ink chips' curve: fast out of the drop, slow as it reaches the edge. */
private val InkEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)
internal const val SPREAD_MS = 320
internal const val DRAIN_MS = 260

/**
 * The ink of one pill: what a press, a slide off and a tap do to it, and when the tap's action runs.
 *
 * The action never waits on an animation of its own. Before round 13 the tap ran
 * `level.animateTo(1f)` and then the action, in one coroutine, while the press ran its own
 * `level.animateTo(1f)`. An [Animatable] runs one animation at a time and cancels the coroutine
 * of the one it replaces. In a scrolling screen (the source's error page) a quick tap delivers the
 * press after the click, so the press's animation cancelled the tap's coroutine before it reached
 * the action: the pill filled, stayed full, and nothing happened. Here the tap only watches the
 * ink, frame by frame, until it is full or the spread's time is up, then runs the action, so a
 * press, a second animation or a cut frame can only change how it looks, never whether it runs.
 */
internal class InkFill(private val scope: CoroutineScope) {
    val level = Animatable(0f)
    private var pending = false

    fun press() {
        scope.launch { level.animateTo(1f, tween(SPREAD_MS, easing = InkEase)) }
    }

    /** A finger that slid off: the ink goes back without running the action. */
    fun cancel() {
        if (!pending) scope.launch { level.animateTo(0f, tween(DRAIN_MS, easing = InkEase)) }
    }

    /** Runs [action] once the pill has filled, at most [SPREAD_MS] plus a little from now. */
    fun click(action: () -> Unit) {
        if (pending) return
        pending = true
        // Its own coroutine: whatever replaces this animation cancels it, not the action.
        scope.launch { level.animateTo(1f, tween(SPREAD_MS, easing = InkEase)) }
        scope.launch {
            try {
                withTimeoutOrNull(SPREAD_MS + ACTION_SLACK_MS) {
                    while (level.value < 0.99f) withFrameNanos { }
                }
            } finally {
                pending = false
            }
            action()
            level.animateTo(0f, tween(DRAIN_MS, easing = InkEase))
        }
    }
}

private const val ACTION_SLACK_MS = 120L

/**
 * Design A's quiet pill (a hairline edge, ink text) with the liquid ink of the reader's chips: a
 * drop of the accent starts where the finger lands and spreads to fill the pill, clipped to its
 * round shape from the first frame, while the edge turns to the accent. The action runs once the
 * ink has filled the pill, so it is seen before the screen changes, and the ink then drains away.
 * It runs whatever happens to the animation on the way ([InkFill]).
 */
@Composable
fun InkPillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val edge = MaterialTheme.colorScheme.outlineVariant
    val interaction = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val fill = remember(scope) { InkFill(scope) }
    val level = fill.level
    val action by rememberUpdatedState(onClick)
    var origin by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(interaction) {
        interaction.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    origin = event.pressPosition
                    fill.press()
                }
                is PressInteraction.Cancel -> fill.cancel()
            }
        }
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .border(1.dp, lerp(edge, accent, level.value), CircleShape)
            .drawBehind {
                val v = level.value
                if (v <= 0f) return@drawBehind
                val o = origin ?: center
                val reach = max(
                    max(hypot(o.x, o.y), hypot(size.width - o.x, o.y)),
                    max(hypot(o.x, size.height - o.y), hypot(size.width - o.x, size.height - o.y)),
                )
                val seed = size.height * 0.3f
                drawCircle(accent.copy(alpha = 0.22f), radius = seed + (reach - seed) * v, center = o)
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                fill.click { action() }
            }
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
