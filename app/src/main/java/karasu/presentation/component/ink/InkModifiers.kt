package karasu.presentation.component.ink

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import karasu.presentation.theme.Motion

/**
 * Shrinks the element slightly while it is pressed, like paper giving under a finger.
 * Pass the same [interactionSource] as the clickable. The scale is applied on the layer.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, Motion.quick(), label = "pressScale")
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Loading placeholder: a surface with a soft ink wash passing over it.
 * The wash position is read only while drawing, so it redraws without recomposing or relayouting.
 */
fun Modifier.inkWashPlaceholder(): Modifier = composed {
    val base = MaterialTheme.colorScheme.surfaceVariant
    val wash = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val transition = rememberInfiniteTransition(label = "inkWash")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "inkWashProgress",
    )
    drawBehind {
        drawRect(base)
        val width = size.width
        val x = -width + 2f * width * progress
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, wash, Color.Transparent),
                start = Offset(x, 0f),
                end = Offset(x + width, size.height),
            ),
        )
    }
}
