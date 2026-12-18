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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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

    @Composable
    override fun ScreenContent() {
        LaunchedEffect(Unit) {
            if (loaded) return@LaunchedEffect
            val year = GetYearInReview.currentYear()
            val computed = withIOContext { runCatching { getYearInReview.await(year) }.getOrNull() }
            result = computed
            loaded = true
            val review = computed?.review ?: return@LaunchedEffect
            if (!review.isEmpty) booster = withIOContext { getYearInReview.booster(review) }
        }
        val current = result
        when {
            !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { InkBrushLoading(size = 64.dp) }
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
}
