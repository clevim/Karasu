package karasu.presentation.component.ink

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Loading indicator painted as a turning ensō brush stroke, in the theme's primary colour by default.
 * With a [progress] the stroke grows with it while it keeps turning; without one it breathes.
 */
@Composable
fun InkBrushLoading(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    progress: (() -> Float)? = null,
) {
    val brush = remember { InkBrush() }
    val time = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { time.longValue = it - start }
    }
    val target = progress?.invoke()?.coerceIn(0f, 1f)
    val determinate by animateFloatAsState(
        targetValue = target?.let { 40f + it * 300f } ?: 0f,
        label = "inkBrushSweep",
    )
    Canvas(
        modifier
            .size(size)
            .semantics { if (target != null) progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f) },
    ) {
        val (rotation, sweep) = InkBrush.indeterminate(time.longValue)
        drawIntoCanvas {
            brush.draw(
                it.nativeCanvas, 0f, 0f, this.size.minDimension, rotation,
                if (target != null) determinate else sweep, color.toArgb(),
            )
        }
    }
}
