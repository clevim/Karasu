package karasu.presentation.wrapped

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.size.Scale
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.source.key
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.source.releases.ReleaseDetailsController
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.withIOContext
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import karasu.domain.wrapped.BoosterPick
import karasu.domain.wrapped.GetYearInReview
import karasu.i18n.MR
import karasu.presentation.component.ink.InkBrushLoading
import karasu.util.lang.getString
import java.io.File

/** The year in review: a run of stories built from the reading history, opened from More. */
class YearInReviewController : BaseComposeController() {

    private val getYearInReview = GetYearInReview()

    private var result by mutableStateOf<GetYearInReview.Result?>(null)
    private var booster by mutableStateOf<List<BoosterPick>?>(null)
    private var loaded by mutableStateOf(false)
    private var failed by mutableStateOf(false)
    private var attempt by mutableIntStateOf(0)

    @Composable
    override fun ScreenContent() {
        LaunchedEffect(attempt) {
            if (loaded) return@LaunchedEffect
            val year = GetYearInReview.currentYear()
            // Never an endless spinner: a review that fails or takes too long says so, with a way to try again.
            val computed = try {
                withTimeoutOrNull(LOAD_TIMEOUT_MS) { withIOContext { getYearInReview.await(year) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e(e) { "Year in review failed" }
                null
            }
            result = computed
            failed = computed == null
            loaded = true
            val review = computed?.review ?: return@LaunchedEffect
            if (review.isEmpty) return@LaunchedEffect
            val picks = withIOContext { getYearInReview.booster(review) }
            prefetchCovers(picks)
            booster = picks
        }
        val current = result
        when {
            !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { InkBrushLoading(size = 64.dp) }
            failed -> Failed()
            current == null || current.review.isEmpty -> Empty(GetYearInReview.currentYear())
            else -> YearInReviewScreen(
                review = current.review,
                manga = current.manga,
                sourceName = current.sourceName,
                booster = booster,
                onClose = { router.handleBack() },
                onOpenRelease = { router.pushController(ReleaseDetailsController(it.key).withFadeTransaction()) },
                onShare = ::share,
            )
        }
    }

    @Composable
    private fun Failed() {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrushEnso(MaterialTheme.colorScheme.primary, 140.dp)
            Text(
                stringResource(MR.strings.wr_failed_title),
                style = mincho(minchoFace, MaterialTheme.typography.headlineSmall.fontSize),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 24.dp),
            )
            OutlinedButton(
                onClick = {
                    failed = false
                    loaded = false
                    attempt++
                },
                modifier = Modifier.padding(top = 16.dp),
            ) { Text(stringResource(MR.strings.retry)) }
        }
    }

    @Composable
    private fun Empty(year: Int) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrushEnso(MaterialTheme.colorScheme.primary, 140.dp)
            Text(
                stringResource(MR.strings.wr_empty_title, year),
                style = mincho(minchoFace, MaterialTheme.typography.headlineSmall.fontSize),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 24.dp),
            )
            Text(
                stringResource(MR.strings.wr_empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    /**
     * The booster's covers, fetched while the stories play rather than when the pack tears open:
     * fetched only as each card came out, they arrived late and one by one, worst of all when the
     * stories were swiped through quickly. Each is decoded at the card's own size, so the card
     * takes it straight from memory. The pack waits for the first few (a few seconds at most),
     * the cards that show first; the rest keep loading behind.
     */
    private suspend fun prefetchCovers(picks: List<BoosterPick>) {
        val context = activity?.applicationContext ?: return
        val density = context.resources.displayMetrics.density
        val width = (BOOSTER_CARD_WIDTH.value * density).roundToInt()
        val height = (BOOSTER_CARD_HEIGHT.value * density).roundToInt()
        val loader = context.imageLoader
        val jobs = picks.mapNotNull { it.release.cover }.map { cover ->
            loader.enqueue(ImageRequest.Builder(context).data(cover).size(width, height).scale(Scale.FILL).build()).job
        }
        withTimeoutOrNull(COVER_WAIT_MS) { jobs.take(COVERS_FIRST).awaitAll() }
    }

    /** The summary card as a PNG in the cache, handed to the system share sheet. */
    private fun share(image: ImageBitmap) {
        val context = activity ?: return
        viewScope.launchIO {
            val file = runCatching {
                File(context.cacheDir, "karasu_year.png").also { out ->
                    // The card can hold covers, which come as hardware bitmaps: copy to plain pixels first.
                    val bitmap = image.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
                    out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }.getOrNull()
            context.runOnUiThread {
                if (file == null) {
                    context.toast(MR.strings.wr_share_failed)
                    return@runOnUiThread
                }
                val uri = file.getUriCompat(context)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    putExtra(Intent.EXTRA_STREAM, uri)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                    clipData = ClipData.newRawUri(null, uri)
                    type = "image/png"
                }
                startActivity(Intent.createChooser(intent, context.getString(MR.strings.share)))
            }
        }
    }

    private companion object {
        const val COVERS_FIRST = 3
        const val COVER_WAIT_MS = 2_500L
        /** The longest the review is waited for before it offers to try again. */
        const val LOAD_TIMEOUT_MS = 20_000L
    }
}
