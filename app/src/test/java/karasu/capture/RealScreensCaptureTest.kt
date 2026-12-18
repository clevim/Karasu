package karasu.capture

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.ComposeView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.create
import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.presentation.library.components.InkCategoryTab
import karasu.presentation.library.components.InkContinue
import karasu.presentation.library.components.InkLibraryHeader
import karasu.presentation.recents.components.InkRecentsDigest
import karasu.presentation.theme.KarasuTheme
import org.junit.Assert.assertEquals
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

/**
 * Pictures of the real screens' parts, drawn by the app's own code, as a base for the mockups of
 * the new features. Not a check: it only writes PNGs to build/captures/<name>/, one per 16ms frame
 * for the ones that animate, so they can be turned into GIFs.
 *
 * Sumi dark with the ink look, in Portuguese, on the phone the app is tested on.
 * Covers stay empty: the app's image loader is not set up here.
 *
 * Run: ./gradlew :app:testStandardDebugUnitTest --tests "karasu.capture.*"
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(
    sdk = [34],
    qualifiers = "pt-rBR-w421dp-h937dp-night-440dpi",
    application = android.app.Application::class,
)
class RealScreensCaptureTest {

    private lateinit var activity: AppCompatActivity
    private lateinit var root: FrameLayout

    private fun setUp() {
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
        activity = controller.get()
        activity.setTheme(R.style.Theme_Tachiyomi_Sumi)
        activity.theme.applyStyle(R.style.ThemeOverlay_Karasu_Ink, true)
        controller.create()
        root = FrameLayout(activity).apply { setBackgroundColor(Color.rgb(17, 17, 19)) }
        activity.setContentView(root)
        controller.start().resume().visible()
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        idle(16)
    }

    private fun idle(ms: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    }

    private fun capture(): Bitmap {
        val decor = activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(activity.window, bitmap, { result = it }, Handler(Looper.getMainLooper()))
        idle(0)
        assertEquals("PixelCopy failed", PixelCopy.SUCCESS, result)
        return bitmap
    }

    private fun save(name: String, file: String, bitmap: Bitmap) {
        val dir = File("build/captures/$name").apply { mkdirs() }
        File(dir, "$file.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** [frames] frames 16ms apart, then the still at rest. */
    private fun record(name: String, frames: Int) {
        for (i in 0 until frames) {
            save(name, "f%03d".format(i), capture())
            idle(16)
        }
        idle(1000)
        save(name, "final", capture())
    }

    private fun manga(id: Long, title: String): Manga =
        Manga.create(url = "/m/$id", title = title, source = 1L).apply {
            this.id = id
            thumbnail_url = null
        }

    private val sample = listOf(
        manga(1, "As Aventuras de Greed"),
        manga(2, "O Pastor Mágico"),
        manga(3, "Odisseia da Masmorra"),
        manga(4, "Me Pegue!"),
    )

    private fun compose(content: @androidx.compose.runtime.Composable () -> Unit) {
        val view = ComposeView(activity).apply { setContent { KarasuTheme { content() } } }
        root.addView(
            view,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = (48 * activity.resources.displayMetrics.density).toInt() },
        )
    }

    @Test
    fun libraryHeader() {
        setUp()
        compose {
            InkLibraryHeader(
                seriesCount = 12,
                newChapters = 355,
                continueReading = InkContinue(sample[0], chapterNumber = "0", page = 3, pageCount = 15),
                tabs = listOf(InkCategoryTab(0, "Padrão", 9), InkCategoryTab(1, "Lendo", 3)),
                activeTab = 0,
                onOpenManga = {},
                onContinue = {},
                onTab = {},
            )
        }
        record("biblioteca-cabecalho", frames = 40)
    }

    @Test
    fun recentsDigest() {
        setUp()
        compose {
            Column {
                InkRecentsDigest(newChapters = 5, manga = sample.take(3), onOpenUpdates = {})
                InkRecentsDigest(newChapters = 2, manga = sample.take(2), onOpenUpdates = {})
                InkRecentsDigest(newChapters = 1, manga = sample.take(1), onOpenUpdates = {})
            }
        }
        record("diario-leque", frames = 40)
    }

    @Test
    fun readerNav() {
        setUp()
        val holder = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
        }
        root.addView(holder, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val nav = LayoutInflater.from(activity).inflate(R.layout.reader_nav, holder, false)
        holder.addView(nav)
        val slider = nav.findViewById<eu.kanade.tachiyomi.ui.reader.ReaderSlider>(R.id.page_seekbar)
        slider.valueFrom = 0f
        slider.valueTo = 24f
        slider.value = 0f
        idle(32)
        save("leitor-barra", "f000", capture())
        // The knob moved along, as when dragging.
        for (i in 1..24) {
            slider.value = i.toFloat()
            idle(16)
            save("leitor-barra", "f%03d".format(i), capture())
        }
    }
}
