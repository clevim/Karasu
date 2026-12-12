package karasu.presentation.component.ink

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import karasu.presentation.theme.Motion

/**
 * Reading progress as an ensō, the brush circle: a faint full ring with the read part drawn over it.
 * A finished ring is left slightly open, as an ensō is. Changes in [progress] sweep in.
 * Size it with [modifier]; it is exposed to accessibility services as a progress bar.
 */
@Composable
fun EnsoProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 3.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
) {
    val clamped = progress.coerceIn(0f, 1f)
    val sweep by animateFloatAsState(clamped * 340f, Motion.medium(), label = "enso")
    Canvas(
        modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) },
    ) {
        val stroke = strokeWidth.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)
        drawArc(trackColor, -100f, 340f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        if (sweep > 0f) {
            drawArc(color, -100f, sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}
