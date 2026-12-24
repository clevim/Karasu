package karasu.presentation.wrapped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import karasu.presentation.component.ink.InkBrush
import karasu.presentation.theme.Motion
import kotlinx.coroutines.delay
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** The colours of one story: its page, its ink, the quieter ink and the accent. */
internal data class Palette(val page: Color, val ink: Color, val dim: Color, val accent: Color)

/** The theme's title face (Zen Kaku Gothic New under the ink look), for the big figures and titles. */
internal val minchoFace: FontFamily?
    @Composable get() = MaterialTheme.typography.headlineSmall.fontFamily

internal fun mincho(face: FontFamily?, size: TextUnit, lineHeight: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = face, fontSize = size, lineHeight = lineHeight)

/**
 * Comes up into place and fades in, [delayMs] after the story opens: the one entrance every line
 * of a story uses, so a story reads top to bottom as it appears. Drawn on the layer only.
 */
internal fun Modifier.rise(delayMs: Int, distance: Dp = 22.dp): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        progress.animateTo(1f, tween(560, easing = Motion.EmphasizedDecelerate))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * distance.toPx()
    }
}

/** A number counting up to [target] once, [delayMs] after the story opens. */
@Composable
internal fun CountUp(
    target: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    delayMs: Int = 200,
    durationMs: Int = 1500,
    format: (Long) -> String = { NumberFormat.getIntegerInstance().format(it) },
) {
    var shown by remember { mutableLongStateOf(0L) }
    LaunchedEffect(target) {
        val progress = Animatable(0f)
        delay(delayMs.toLong())
        progress.animateTo(1f, tween(durationMs, easing = Motion.EmphasizedDecelerate)) {
            shown = (target * value).toLong()
        }
        shown = target
    }
    Text(format(shown), style = style, color = color, modifier = modifier)
}

/** The ensō brush stroke drawing itself in, the app's loading stroke at a larger size. */
@Composable
internal fun BrushEnso(color: Color, size: Dp, modifier: Modifier = Modifier, delayMs: Int = 150, sweepTo: Float = 330f) {
    val brush = remember { InkBrush() }
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        sweep.animateTo(sweepTo, tween(1400, easing = Motion.EmphasizedDecelerate))
    }
    Canvas(modifier.size(size)) {
        drawIntoCanvas {
            brush.draw(it.nativeCanvas, 0f, 0f, this.size.minDimension, -80f + sweep.value, sweep.value, color.toArgb())
        }
    }
}

/**
 * Ink spreading from [origin]: a round blot whose edge wobbles like ink soaking into paper, with a
 * few drops flung ahead of it. At [progress] 1 it covers the whole page. The next story is clipped
 * to it, so a story change pours in from where the finger lifted.
 */
internal class InkBlotShape(
    private val progress: Float,
    private val origin: Offset?,
    private val seed: Float,
    /** A drop that stays inside its own box, for bubbles and seals, instead of a page-covering spread. */
    private val closed: Boolean = false,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        if (closed) {
            blob(path, Offset(size.width / 2f, size.height / 2f), size.minDimension / 2f * 0.9f)
            return Outline.Generic(path)
        }
        if (progress >= 1f) {
            path.addRect(Rect(Offset.Zero, size))
            return Outline.Generic(path)
        }
        val center = origin ?: Offset(size.width * 0.8f, size.height * 0.55f)
        val far = listOf(Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height))
            .maxOf { hypot(it.x - center.x, it.y - center.y) }
        val eased = 1f - (1f - progress) * (1f - progress) * (1f - progress)
        val radius = far * 1.12f * eased
        if (radius <= 0f) return Outline.Generic(path)
        blob(path, center, radius)
        if (progress < 0.75f) {
            repeat(5) { k ->
                val a = seed * 1.7f + k * 1.31f
                val distance = radius * (1.1f + 0.06f * k)
                val drop = max(2f, radius * (0.05f - 0.007f * k))
                path.addOval(Rect(Offset(center.x + cos(a) * distance, center.y + sin(a) * distance), drop))
            }
        }
        return Outline.Generic(path)
    }

    private fun blob(path: Path, center: Offset, radius: Float) {
        val steps = 90
        for (i in 0..steps) {
            val a = (i.toFloat() / steps) * 2f * PI.toFloat()
            val wobble = 1f + 0.07f * sin(3f * a + seed) + 0.04f * sin(7f * a + seed * 2.3f) + 0.025f * sin(13f * a + seed * 4.1f)
            val r = radius * wobble
            val x = center.x + cos(a) * r
            val y = center.y + sin(a) * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }
}
