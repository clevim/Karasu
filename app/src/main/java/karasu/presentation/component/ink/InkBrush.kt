package karasu.presentation.component.ink

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RuntimeShader
import android.graphics.SweepGradient
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Paints one ensō brush stroke in a given colour.
 *
 * - The ink is heaviest at the round head and thins out towards the tail.
 * - The edges wobble a little, like a brush on paper.
 * - Bristle grooves run along the stroke.
 * - The tail splits into dry fibres.
 * - A faint wet halo sits around the stroke.
 * - On Android 13 and up, a washi paper grain shows through the ink.
 *
 * The view and the Compose loading indicators share it, so both look the same. Not thread safe:
 * use one instance per indicator.
 */
class InkBrush {

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val fibre = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val groove = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    private val grain: Grain? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { Grain() }.getOrNull()
    } else {
        null
    }
    private val path = Path()
    private val matrix = Matrix()
    private val outer = FloatArray((STEPS + 1) * 2)
    private val inner = FloatArray((STEPS + 1) * 2)
    private val gradientColors = IntArray(4)
    private val gradientStops = FloatArray(4)

    /**
     * Draws the stroke centred in a [size] square at [left], [top], with its head at [rotation]
     * degrees and its tail [sweep] degrees behind it, counter-clockwise, in [color].
     */
    fun draw(canvas: Canvas, left: Float, top: Float, size: Float, rotation: Float, sweep: Float, color: Int) {
        if (size <= 0f || sweep <= 0f) return
        val maxHalf = size * HALF_WIDTH
        val radius = size / 2f - maxHalf * 1.25f
        val cx = left + size / 2f
        val cy = top + size / 2f
        val start = rotation - sweep
        val alpha = Color.alpha(color)

        // Outline of the stroke, the wobble tied to the stroke itself so the shape stays put as it turns.
        for (i in 0..STEPS) {
            val t = i / STEPS.toFloat()
            val a = Math.toRadians((start + sweep * t).toDouble())
            val half = maxHalf * width(1f - t)
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            val ro = radius + half * (1f + 0.10f * wobble(t * 5.3f))
            val ri = radius - half * (0.8f + 0.12f * wobble(t * 4.1f + 2f))
            outer[i * 2] = cx + ro * c
            outer[i * 2 + 1] = cy + ro * s
            inner[i * 2] = cx + ri * c
            inner[i * 2 + 1] = cy + ri * s
        }
        path.rewind()
        path.moveTo(outer[0], outer[1])
        for (i in 1..STEPS) path.lineTo(outer[i * 2], outer[i * 2 + 1])
        for (i in STEPS downTo 0) path.lineTo(inner[i * 2], inner[i * 2 + 1])
        path.close()
        val headRad = Math.toRadians(rotation.toDouble())
        val headHalf = maxHalf * width(0f)
        path.addCircle(
            cx + (radius + headHalf * 0.1f) * cos(headRad).toFloat(),
            cy + (radius + headHalf * 0.1f) * sin(headRad).toFloat(),
            headHalf * 0.95f,
            Path.Direction.CW,
        )

        // Wet halo: the ink spreading a little into the paper.
        halo.color = ColorUtils.setAlphaComponent(color, alpha * 10 / 100)
        halo.strokeWidth = maxHalf * 0.9f
        canvas.drawPath(path, halo)
        halo.color = ColorUtils.setAlphaComponent(color, alpha * 8 / 100)
        halo.strokeWidth = maxHalf * 0.4f
        canvas.drawPath(path, halo)

        val layer = canvas.saveLayer(left - maxHalf, top - maxHalf, left + size + maxHalf, top + size + maxHalf, null)

        // Ink is heaviest where the brush first touched (the head) and runs dry towards the tail.
        val sweepShare = min(sweep, 359f) / 360f
        gradientColors[0] = ColorUtils.setAlphaComponent(color, alpha * 45 / 100)
        gradientColors[1] = ColorUtils.setAlphaComponent(color, alpha * 80 / 100)
        gradientColors[2] = color
        gradientColors[3] = ColorUtils.setAlphaComponent(color, alpha * 45 / 100)
        gradientStops[0] = 0f
        gradientStops[1] = sweepShare * 0.55f
        gradientStops[2] = sweepShare
        gradientStops[3] = 1f
        val gradient = SweepGradient(cx, cy, gradientColors, gradientStops)
        matrix.setRotate(start - 6f, cx, cy)
        gradient.setLocalMatrix(matrix)
        body.shader = gradient
        canvas.drawPath(path, body)
        body.shader = null

        // Bristle grooves: thin lines along the stroke where the hairs carried less ink.
        GROOVES.forEachIndexed { index, (offset, strength) ->
            groove.strokeWidth = max(1f, maxHalf * 0.12f)
            groove.alpha = (255 * strength).toInt()
            val r = radius + maxHalf * offset
            arcDashes(canvas, groove, cx, cy, r, start + sweep * 0.08f, rotation - 4f, index, 14f, 5f)
        }

        // Software canvases (bitmaps, screenshots) refuse runtime shaders: the grain is skipped there.
        if (canvas.isHardwareAccelerated) grain?.draw(canvas, left - maxHalf, top - maxHalf, size + maxHalf * 2f)
        canvas.restoreToCount(layer)

        // Dry fibres: the tail splits into hairs that taper off past the end of the stroke.
        val tail = min(sweep, 140f)
        FIBRES.forEachIndexed { index, (offset, length) ->
            val r = radius + maxHalf * offset
            val from = start + tail * 0.22f
            val to = start - tail * 0.2f * length
            val segments = 10
            for (s in 0 until segments) {
                val f0 = s / segments.toFloat()
                val f1 = (s + 1) / segments.toFloat()
                val fade = 1f - f0
                fibre.strokeWidth = max(0.8f, maxHalf * 0.2f * (1f - f0 * 0.7f))
                fibre.color = ColorUtils.setAlphaComponent(color, (alpha * 0.5f * fade * (1f - index * 0.12f)).toInt())
                val a0 = from + (to - from) * f0
                val a1 = from + (to - from) * f1
                canvas.drawLine(cx + r * cosd(a0), cy + r * sind(a0), cx + r * cosd(a1), cy + r * sind(a1), fibre)
            }
        }
    }

    private fun arcDashes(
        canvas: Canvas,
        paint: Paint,
        cx: Float,
        cy: Float,
        r: Float,
        from: Float,
        to: Float,
        seed: Int,
        dashBase: Float,
        gapBase: Float,
    ) {
        var a = from
        var k = seed
        while (a < to) {
            val dash = dashBase + (k * 7 % 5) * 3f
            val gap = gapBase + (k * 3 % 4) * 2f
            val end = min(a + dash, to)
            canvas.drawLine(cx + r * cosd(a), cy + r * sind(a), cx + r * cosd(end), cy + r * sind(end), paint)
            a = end + gap
            k++
        }
    }

    private fun cosd(deg: Float) = cos(deg * PI / 180.0).toFloat()
    private fun sind(deg: Float) = sin(deg * PI / 180.0).toFloat()

    /** Washi paper grain, punched out of the ink with a small AGSL noise shader. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private class Grain {
        private val shader = RuntimeShader(
            """
            uniform float2 origin;
            uniform float scale;
            float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
            half4 main(float2 xy) {
                float2 p = (xy - origin) / scale;
                float n = hash(floor(p));
                float fibreLine = hash(floor(float2(p.x * 0.15 + p.y * 0.6, p.y * 0.08)));
                float a = step(0.82, n) * 0.35 + step(0.93, fibreLine) * 0.25;
                return half4(0.0, 0.0, 0.0, a);
            }
            """.trimIndent(),
        )
        private val paint = Paint().apply {
            shader = this@Grain.shader
            blendMode = BlendMode.DST_OUT
        }

        fun draw(canvas: Canvas, left: Float, top: Float, size: Float) {
            shader.setFloatUniform("origin", left, top)
            shader.setFloatUniform("scale", max(1f, size / 70f))
            canvas.drawRect(left, top, left + size, top + size, paint)
        }
    }

    companion object {
        private const val STEPS = 72

        /** Widest half-width of the stroke, as a share of the indicator's size. */
        private const val HALF_WIDTH = 0.075f

        /** One draw-and-lift cycle of the indeterminate indicator, in milliseconds. */
        private const val CYCLE_MS = 1500L

        /** The slow turn under the brush, in milliseconds per turn. */
        private const val TURN_MS = 2600L

        private const val REACH = 290f
        private const val MIN_SWEEP = 24f

        // offset across the stroke (-1 inside .. 1 outside) and groove strength
        private val GROOVES = listOf(0.45f to 0.35f, -0.2f to 0.28f, 0.15f to 0.18f)

        // offset across the stroke and relative fibre length
        private val FIBRES = listOf(0.6f to 1f, 0.2f to 0.75f, -0.25f to 0.55f, -0.55f to 0.35f)

        /** Brush pressure along the stroke: 0 is the head, 1 the tail. */
        private fun width(t: Float): Float = when {
            t < 0.06f -> 0.75f + t / 0.06f * 0.25f
            else -> {
                val f = (t - 0.06f) / 0.94f
                (1f - f.pow(1.3f) * 0.9f) * (0.92f + 0.08f * sin(f * 9f))
            }
        }.coerceAtLeast(0.06f)

        /** Smooth, fixed noise in -1..1. */
        private fun wobble(x: Float): Float = (sin(x * 2.1f) * 0.6f + sin(x * 5.7f + 1.3f) * 0.4f)

        private fun ease(x: Float): Float {
            val c = x.coerceIn(0f, 1f)
            return c * c * (3f - 2f * c)
        }

        /**
         * Indeterminate pose at [timeMs]: the brush paints the circle from the head, then the
         * tail catches up as the ink lifts, all while the paper turns slowly. Returns the head's
         * rotation and the stroke's sweep, in degrees.
         */
        fun indeterminate(elapsedMs: Long): Pair<Float, Float> {
            // Start half a cycle in, so the first frame is already a full stroke and never a dot.
            val timeMs = elapsedMs + CYCLE_MS / 2
            val cycles = timeMs / CYCLE_MS.toFloat()
            val p = cycles - floor(cycles)
            val head = ease(p / 0.6f) * REACH
            val tail = ease((p - 0.4f) / 0.6f) * REACH
            val base = floor(cycles) * REACH + (timeMs % TURN_MS) / TURN_MS.toFloat() * 360f - 90f
            val sweep = max(MIN_SWEEP, head - tail + MIN_SWEEP)
            return base + head to sweep
        }
    }
}
