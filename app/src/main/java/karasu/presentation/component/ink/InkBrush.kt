package karasu.presentation.component.ink

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Paints one ensō brush stroke: a heavy, rounded head that thins out along the circle and breaks
 * into dry bristle streaks at the tail. Shared by the view and the Compose loading indicators so
 * both look the same. Not thread safe: use one instance per indicator.
 */
class InkBrush {

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val bristle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val outer = FloatArray((STEPS + 1) * 2)
    private val inner = FloatArray((STEPS + 1) * 2)

    /**
     * Draws the stroke centred in a [size] square at [left], [top], with its head at [rotation]
     * degrees and running [sweep] degrees clockwise, in [color].
     */
    fun draw(canvas: Canvas, left: Float, top: Float, size: Float, rotation: Float, sweep: Float, color: Int) {
        if (size <= 0f || sweep <= 0f) return
        val maxHalf = size * HALF_WIDTH
        val radius = size / 2f - maxHalf
        val cx = left + size / 2f
        val cy = top + size / 2f
        // The head is drawn last along the sweep, so the stroke reads as moving clockwise.
        val start = rotation - sweep

        for (i in 0..STEPS) {
            val t = i / STEPS.toFloat()
            val a = Math.toRadians((start + sweep * t).toDouble())
            val half = maxHalf * width(1f - t)
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            outer[i * 2] = cx + (radius + half) * c
            outer[i * 2 + 1] = cy + (radius + half) * s
            inner[i * 2] = cx + (radius - half * 0.8f) * c
            inner[i * 2 + 1] = cy + (radius - half * 0.8f) * s
        }
        path.rewind()
        path.moveTo(outer[0], outer[1])
        for (i in 1..STEPS) path.lineTo(outer[i * 2], outer[i * 2 + 1])
        for (i in STEPS downTo 0) path.lineTo(inner[i * 2], inner[i * 2 + 1])
        path.close()
        body.color = color
        canvas.drawPath(path, body)

        // A round, loaded head where the brush first touched the paper.
        val head = Math.toRadians(rotation.toDouble())
        val headHalf = maxHalf * width(0f)
        canvas.drawCircle(
            cx + (radius + headHalf * 0.1f) * cos(head).toFloat(),
            cy + (radius + headHalf * 0.1f) * sin(head).toFloat(),
            headHalf * 0.95f,
            body,
        )

        // Dry bristles trailing past the tail, each a little shorter and fainter.
        bristle.strokeWidth = maxHalf * 0.22f
        val tail = min(sweep, 120f)
        BRISTLES.forEachIndexed { index, (offset, length) ->
            bristle.color = ColorUtils.setAlphaComponent(color, (android.graphics.Color.alpha(color) * (0.55f - index * 0.12f)).toInt())
            val r = radius + maxHalf * offset
            val from = start - tail * 0.18f * length
            val to = start + tail * 0.35f
            arcSegments(canvas, cx, cy, r, from, to, index)
        }
    }

    private fun arcSegments(canvas: Canvas, cx: Float, cy: Float, r: Float, from: Float, to: Float, seed: Int) {
        // Broken into dashes, as a dry brush skips over the paper's grain.
        var a = from
        var k = seed
        while (a < to) {
            val dash = 6f + (k * 7 % 5) * 2f
            val gap = 3f + (k * 3 % 4)
            val end = min(a + dash, to)
            canvas.drawLine(
                cx + r * cosd(a), cy + r * sind(a),
                cx + r * cosd(end), cy + r * sind(end),
                bristle,
            )
            a = end + gap
            k++
        }
    }

    private fun cosd(deg: Float) = cos(deg * PI / 180.0).toFloat()
    private fun sind(deg: Float) = sin(deg * PI / 180.0).toFloat()

    companion object {
        private const val STEPS = 72

        /** Widest half-width of the stroke, as a share of the indicator's size. */
        private const val HALF_WIDTH = 0.078f

        /** Full turn of the indeterminate indicator, in milliseconds. */
        const val TURN_MS = 1400L

        /** Sweep of the indeterminate stroke breathes between these, in degrees. */
        const val SWEEP_MIN = 210f
        const val SWEEP_MAX = 300f

        // offset across the stroke (-1 inside .. 1 outside) and relative trail length
        private val BRISTLES = listOf(0.55f to 1f, -0.35f to 0.7f, 0.1f to 0.45f)

        /** Brush pressure along the stroke: 0 is the head, 1 the tail. */
        private fun width(t: Float): Float = when {
            t < 0.06f -> 0.75f + t / 0.06f * 0.25f
            else -> {
                val f = (t - 0.06f) / 0.94f
                (1f - f.pow(1.3f) * 0.9f) * (0.92f + 0.08f * sin(f * 9f))
            }
        }.coerceAtLeast(0.06f)

        /** Indeterminate pose at [timeMs]: rotation and sweep, in degrees. */
        fun indeterminate(timeMs: Long): Pair<Float, Float> {
            val turn = (timeMs % TURN_MS) / TURN_MS.toFloat()
            val breathe = ((timeMs % (TURN_MS * 2)) / (TURN_MS * 2f) * 2f * PI).toFloat()
            val sweep = SWEEP_MIN + (SWEEP_MAX - SWEEP_MIN) * (0.5f + 0.5f * sin(breathe))
            return turn * 360f - 90f to sweep
        }
    }
}
