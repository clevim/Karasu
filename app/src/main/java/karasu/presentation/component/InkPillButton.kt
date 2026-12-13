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
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.launch

/** The reader's ink chips' curve: fast out of the drop, slow as it reaches the edge. */
private val InkEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val SPREAD_MS = 320
private const val DRAIN_MS = 260

/**
 * Design A's quiet pill (a hairline edge, ink text) with the liquid ink of the reader's chips: a
 * drop of the accent starts where the finger lands and spreads to fill the pill, clipped to its
 * round shape from the first frame, while the edge turns to the accent. The action runs once the
 * ink has filled the pill, so it is seen before the screen changes, and the ink then drains away.
 */
@Composable
fun InkPillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val edge = MaterialTheme.colorScheme.outlineVariant
    val interaction = remember { MutableInteractionSource() }
    val level = remember { Animatable(0f) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(interaction) {
        interaction.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    origin = event.pressPosition
                    launch { level.animateTo(1f, tween(SPREAD_MS, easing = InkEase)) }
                }
                // A finger that slid off: the ink goes back without running the action.
                is PressInteraction.Cancel -> launch { level.animateTo(0f, tween(DRAIN_MS, easing = InkEase)) }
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
                scope.launch {
                    level.animateTo(1f, tween(SPREAD_MS, easing = InkEase))
                    onClick()
                    level.animateTo(0f, tween(DRAIN_MS, easing = InkEase))
                }
            }
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
