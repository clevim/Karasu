package karasu.presentation.component.ink

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import karasu.presentation.theme.Motion

enum class InkDotState { Unread, InProgress, Read }

/**
 * The read state of a chapter as an ink dot: full for unread, half for started, an outline for read.
 * The colour change between states is animated in the draw phase.
 */
@Composable
fun InkDot(
    state: InkDotState,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp,
) {
    val target = when (state) {
        InkDotState.Unread, InkDotState.InProgress -> MaterialTheme.colorScheme.primary
        InkDotState.Read -> MaterialTheme.colorScheme.outline
    }
    val color by animateColorAsState(target, Motion.short(), label = "inkDot")
    Canvas(modifier.size(size)) {
        val radius = this.size.minDimension / 2f
        when (state) {
            InkDotState.Unread -> drawCircle(color, radius)
            InkDotState.InProgress -> {
                drawCircle(color, radius - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                drawArc(
                    color = color,
                    startAngle = 90f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset.Zero,
                    size = Size(radius * 2, radius * 2),
                )
            }
            InkDotState.Read -> drawCircle(color, radius - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
        }
    }
}
