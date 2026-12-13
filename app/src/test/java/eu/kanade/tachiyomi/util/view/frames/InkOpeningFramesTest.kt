package eu.kanade.tachiyomi.util.view.frames

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.FrameLayout
import eu.kanade.tachiyomi.util.view.InkReveal
import eu.kanade.tachiyomi.util.view.InkShapes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The ink's openings drawn the way the phone draws them: Robolectric's native graphics with
 * hardware rendering (outline clipping and shadows included, which the default software capture
 * skips), on a screen the size and density of the phone the app is tested on.
 *
 * Each opening runs frame by frame (16ms). Every frame is captured from the window and checked:
 * - no ink outside the final card;
 * - the ink's corners are round on every frame (a square corner is what the phone showed);
 * - the content never shows outside the ink.
 * The frames are written to build/ink-frames, for anyone checking the motion by eye.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// The app ships conscrypt-android, whose native library only exists on Android: Robolectric tried to
// install it as the JVM's security provider and failed with "no conscrypt_jni". These tests need none.
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [34], qualifiers = "w421dp-h937dp-440dpi", application = Application::class)
class InkOpeningFramesTest {

    private val bgColor = Color.rgb(16, 16, 18)
    private val inkColor = Color.rgb(232, 224, 208)
    private val contentColor = Color.rgb(40, 90, 200)

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private lateinit var activity: Activity
    private lateinit var root: FrameLayout

    private fun dp(v: Int) = (v * activity.resources.displayMetrics.density).roundToInt()

    private fun setUp() {
        // No title bar: only our views on the screen, nothing else in the colors the checks look for.
        val controller = Robolectric.buildActivity(Activity::class.java).create()
        activity = controller.get()
        activity.requestWindowFeature(Window.FEATURE_NO_TITLE)
        root = FrameLayout(activity).apply { setBackgroundColor(bgColor) }
        activity.setContentView(root)
        controller.start().resume().visible()
        // One real frame per 16ms step, driven only by the clock: left running, the choreographer
        // ran the opening to its end within the first step and only the rest frame was checked.
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        idle(0)
    }

    private fun idle(ms: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    }

    /** A card [w] x [h] dp at ([x], [y]) dp, filled with ink and holding a content block inset [pad] dp. */
    private fun card(
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        pad: Int,
        radius: Float = 0f,
        topOnly: Boolean = false,
    ): Pair<FrameLayout, View> {
        // At rest the card is its own round shape, as the app's cards are: once the opening ends
        // and its clip is removed, a square fixture read as a square corner.
        val shape = GradientDrawable().apply {
            setColor(inkColor)
            if (topOnly) {
                cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
            } else {
                cornerRadius = radius
            }
        }
        val card = FrameLayout(activity).apply {
            background = shape
            clipToOutline = radius > 0f
        }
        val block = View(activity).apply { setBackgroundColor(contentColor) }
        card.addView(
            block,
            FrameLayout.LayoutParams(MATCH, MATCH).apply {
                setMargins(dp(pad), dp(pad), dp(pad), dp(pad))
            },
        )
        val params = FrameLayout.LayoutParams(dp(w), dp(h)).apply {
            leftMargin = dp(x)
            topMargin = dp(y)
        }
        root.addView(card, params)
        idle(16)
        return card to block
    }

    private fun capture(): Bitmap {
        // The whole window, at its own size: PixelCopy scales the window into the bitmap, so a
        // bitmap of another size shifts every pixel away from where the views are.
        val decor = activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        idle(0)
        assertEquals("PixelCopy failed", PixelCopy.SUCCESS, result)
        return bitmap
    }

    /**
     * The ink's own paper, the content, or the content part way through its fade-in over the
     * paper (a colour on the line between the two). A menu grows from its corner over a card
     * whose content is laid out at its final place: part way in, the window shows mostly the
     * fading content and only two strips of bare paper. Counting only the two pure colours, the
     * ink's box was taken from those strips, its true edge lay inside the fading content, and a
     * round corner of the real shape read as a square one of a box too small.
     */
    private fun isInk(c: Int): Boolean {
        if (near(c, inkColor) || near(c, contentColor)) return true
        val dr = Color.red(contentColor) - Color.red(inkColor)
        val dg = Color.green(contentColor) - Color.green(inkColor)
        val db = Color.blue(contentColor) - Color.blue(inkColor)
        val a = ((Color.red(c) - Color.red(inkColor)) * dr + (Color.green(c) - Color.green(inkColor)) * dg +
            (Color.blue(c) - Color.blue(inkColor)) * db).toFloat() / (dr * dr + dg * dg + db * db)
        if (a !in 0f..1f) return false
        val mix = Color.rgb(
            (Color.red(inkColor) + dr * a).roundToInt(),
            (Color.green(inkColor) + dg * a).roundToInt(),
            (Color.blue(inkColor) + db * a).roundToInt(),
        )
        return near(c, mix, 12)
    }

    private fun near(a: Int, b: Int, tol: Int = 24) =
        kotlin.math.abs(Color.red(a) - Color.red(b)) <= tol &&
            kotlin.math.abs(Color.green(a) - Color.green(b)) <= tol &&
            kotlin.math.abs(Color.blue(a) - Color.blue(b)) <= tol

    private fun save(name: String, frame: Int, bitmap: Bitmap) {
        val dir = File("build/ink-frames/$name").apply { mkdirs() }
        File(dir, "f%02d.png".format(frame)).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /**
     * Checks one frame: [cardLeft]..[cardBottom] in px is the final card, [radius] its corner.
     * Returns how many ink pixels the frame has.
     */
    private fun checkFrame(
        name: String,
        frame: Int,
        bitmap: Bitmap,
        view: View,
        radius: Float,
        topOnly: Boolean = false,
    ): Int {
        val loc = IntArray(2)
        view.getLocationInWindow(loc)
        val l = loc[0]
        val t = loc[1]
        val r = l + view.width
        val b = t + view.height
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        var count = 0
        // Only inside our own root view: system bars, if any, are not ours.
        val rootLoc = IntArray(2)
        root.getLocationInWindow(rootLoc)
        val yEnd = min(bitmap.height, rootLoc[1] + root.height)
        val xEnd = min(bitmap.width, rootLoc[0] + root.width)
        for (y in rootLoc[1] until yEnd step 2) {
            for (x in rootLoc[0] until xEnd step 2) {
                val c = bitmap.getPixel(x, y)
                if (near(c, bgColor, 10)) continue
                if (!isInk(c)) continue
                // Nothing of the ink outside the final card (no shadow or square behind it).
                assertTrue(
                    "$name f$frame: ink ${Integer.toHexString(c)} at ($x,$y) outside the card $l,$t..$r,$b",
                    x in l - 1..r && y in t - 1..b,
                )
                count++
                minX = min(minX, x)
                minY = min(minY, y)
                maxX = maxOf(maxX, x)
                maxY = maxOf(maxY, y)
            }
        }
        if (count == 0) return 0
        // The ink's corners are round: with its corner radius over 4px, its bounding box's own
        // corner pixel is background, not ink (a square frame fills it).
        val w = maxX - minX
        val h = maxY - minY
        val cornerR = min(radius, min(w, h) / 2f)
        if (cornerR > 6f) {
            val inset = (cornerR * 0.2f).roundToInt().coerceAtLeast(1)
            val corners = mutableListOf(minX + inset to minY + inset, maxX - inset to minY + inset)
            // A sheet's bottom edge is the screen's: square by design.
            if (!topOnly) corners += listOf(minX + inset to maxY - inset, maxX - inset to maxY - inset)
            for ((cx, cy) in corners) {
                val c = bitmap.getPixel(cx, cy)
                assertTrue(
                    "$name f$frame: square corner at ($cx,$cy) of ink $minX,$minY..$maxX,$maxY, radius $cornerR," +
                        " card $l,$t..$r,$b, row ${inkRun(bitmap, (minY + maxY) / 2)}," +
                        " column ${inkRun(bitmap, (minX + maxX) / 2, across = false)}",
                    !isInk(c),
                )
            }
        }
        return count
    }

    /** Where the ink starts and ends along one row (or, not [across], one column): for failure messages. */
    private fun inkRun(bitmap: Bitmap, at: Int, across: Boolean = true): String {
        val n = if (across) bitmap.width else bitmap.height
        var first = -1
        var last = -1
        for (i in 0 until n) {
            val c = if (across) bitmap.getPixel(i, at) else bitmap.getPixel(at, i)
            if (isInk(c)) {
                if (first < 0) first = i
                last = i
            }
        }
        return "$first..$last"
    }

    private fun play(name: String, view: View, radius: Float, topOnly: Boolean = false, start: () -> Unit) {
        start()
        // The first frame on screen is the first vsync after the start: with the choreographer
        // paused, nothing is drawn until the clock moves, and a capture taken right after start()
        // read a render the opening had not reached yet.
        idle(16)
        var frame = 0
        var last = 0
        val total = ((InkReveal.OPEN_S * 1000f) / 16f).toInt() + 4
        while (frame <= total) {
            val bitmap = capture()
            save(name, frame, bitmap)
            last = checkFrame(name, frame, bitmap, view, radius, topOnly)
            idle(16)
            frame++
        }
        assertTrue("$name: the card never filled in", last > 0)
    }

    @Test
    fun `the rendering clips to a round outline, as the phone does`() {
        setUp()
        val (card, _) = card(40, 200, 300, 200, 0)
        card.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(40).toFloat())
            }
        }
        card.clipToOutline = true
        idle(16)
        val bitmap = capture()
        save("sanity", 0, bitmap)
        // If this fails the capture is software rendering, which ignores outlines: every other
        // check here would then miss exactly what the phone shows.
        checkFrame("sanity", 0, bitmap, card, dp(40).toFloat())
    }

    @Test
    fun `a child clipped to its own round outline inside a scaled card is round`() {
        // The library's category pill: the card is scaled, its content scaled back and clipped
        // by its own round outline to the ink's shape.
        setUp()
        val (card, block) = card(40, 400, 300, 48, 0)
        card.setBackgroundColor(Color.TRANSPARENT)
        card.pivotX = 0f
        card.pivotY = 0f
        card.scaleX = 0.4f
        card.scaleY = 0.9f
        block.pivotX = block.width / 2f
        block.pivotY = block.height / 2f
        block.scaleX = 1f / card.scaleX
        block.scaleY = 1f / card.scaleY
        val px = block.pivotX
        val py = block.pivotY
        val l = px - px * card.scaleX
        val t = py - py * card.scaleY
        val r = px + (card.width - px) * card.scaleX
        val b = py + (card.height - py) * card.scaleY
        block.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val radius = min(r - l, b - t) / 2f
                outline.setRoundRect(l.roundToInt(), t.roundToInt(), r.roundToInt(), b.roundToInt(), radius)
            }
        }
        block.clipToOutline = true
        idle(16)
        val bitmap = capture()
        save("pill-clip", 0, bitmap)
        val loc = IntArray(2)
        card.getLocationInWindow(loc)
        // Its ends are half circles: the corner of its box is background.
        val w = (card.width * card.scaleX).roundToInt()
        val h = (card.height * card.scaleY).roundToInt()
        val corner = bitmap.getPixel(loc[0] + 2, loc[1] + 2)
        assertTrue("square end on the pill: ${Integer.toHexString(corner)}", near(corner, bgColor, 10))
        val middle = bitmap.getPixel(loc[0] + w / 2, loc[1] + h / 2)
        assertTrue("no pill drawn: ${Integer.toHexString(middle)} at ${loc.toList()}", near(middle, contentColor))
    }

    @Test
    fun `a dialog opens in its own round shape on every frame`() {
        setUp()
        val (card, block) = card(30, 300, 360, 260, 16, InkShapes.DIALOG)
        play("dialog", card, InkShapes.DIALOG) { InkReveal.dialog(card, block, null) }
    }

    @Test
    fun `a menu opens from its corner in its own round shape on every frame`() {
        setUp()
        val (card, block) = card(170, 120, 240, 320, 8, InkShapes.MENU)
        play("menu", card, InkShapes.MENU) { InkReveal.menu(card, block, fromEnd = true) }
    }

    @Test
    fun `a sheet rises in its own round shape on every frame`() {
        setUp()
        val (card, block) = card(0, 560, 421, 377, 16, InkShapes.SHEET, topOnly = true)
        play("sheet", card, InkShapes.SHEET, topOnly = true) { InkReveal.sheet(card, block, null, opening = true) }
    }

    @Test
    fun `a sheet opened from a button runs out in its own round shape on every frame`() {
        setUp()
        val (card, block) = card(0, 400, 421, 537, 16, InkShapes.SHEET, topOnly = true)
        play("sheet-from", card, InkShapes.SHEET, topOnly = true) {
            val x = card.width - dp(40).toFloat()
            InkReveal.sheetFrom(card, block, null, x, dp(30).toFloat(), opening = true)
        }
    }
}
