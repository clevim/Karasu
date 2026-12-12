package karasu.presentation.component.ink

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import karasu.presentation.theme.Motion

/**
 * A count or short label shown as a hanko seal: a small square stamp, slightly tilted.
 * Used for unread counts and "new" markers.
 *
 * With [animateIn], the seal drops in once, when it first enters composition (scale 1.25 to 1 and
 * a fade), drawn on the layer only, so it costs no layout pass. Recycled list rows that keep the
 * composition do not replay it.
 */
@Composable
fun HankoBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    tilt: Float = -6f,
    animateIn: Boolean = true,
) {
    val appear = remember { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (appear.value < 1f) appear.animateTo(1f, Motion.stamp())
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                val progress = appear.value
                rotationZ = tilt
                scaleX = 1.25f - 0.25f * progress
                scaleY = 1.25f - 0.25f * progress
                alpha = progress.coerceIn(0f, 1f)
            }
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .background(containerColor, RoundedCornerShape(5.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = text,
            color = contentColor,
            maxLines = 1,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = MaterialTheme.typography.headlineSmall.fontFamily,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}
