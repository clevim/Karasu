package eu.kanade.tachiyomi.ui.manga

import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.core.view.updateLayoutParams
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import co.touchlab.kermit.Logger
import com.google.android.material.bottomsheet.BottomSheetBehavior
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.databinding.AlternativeCoversSheetBinding
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.system.ImageUtil
import eu.kanade.tachiyomi.util.system.rootWindowInsetsCompat
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.widget.E2EBottomSheetDialog
import java.io.ByteArrayOutputStream
import karasu.domain.manga.covers.CoverCandidate
import karasu.domain.manga.covers.FindAlternativeCovers
import karasu.i18n.MR
import karasu.presentation.component.InkPillButton
import karasu.presentation.component.ink.InkBrushLoading
import karasu.presentation.theme.KarasuTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Other covers for the series on show, from the catalogues its trackers know and the reader's
 * other sources, in a grid the reader picks one from. Opened from the full cover, it runs out of
 * the "Covers" button in ink like every other Sumi sheet, and fills most of the window so the
 * grid scrolls inside it: no tile or label reaches under the navigation bar.
 */
class AlternativeCoversSheet(
    private val controller: MangaDetailsController,
    private val coverDialog: FullCoverDialog,
) : E2EBottomSheetDialog<AlternativeCoversSheetBinding>(controller.activity!!) {

    private val presenter = controller.presenter
    private val finder: FindAlternativeCovers = Injekt.get()
    private val network: NetworkHelper = Injekt.get()
    private val sourceManager: SourceManager = Injekt.get()

    override fun createBinding(inflater: LayoutInflater) = AlternativeCoversSheetBinding.inflate(inflater)

    init {
        val activity = controller.activity!!
        val decor = activity.window.decorView
        val insets = decor.rootWindowInsetsCompat?.getInsets(systemBars())
        val bottomInset = insets?.bottom ?: 0
        val topInset = insets?.top ?: 0
        // Most of the window, below the status bar: tall enough for three rows on a phone, and a
        // fixed height so the sheet doesn't jump as covers arrive.
        val height = ((decor.height - topInset) * SHEET_FRACTION).toInt()
        binding.alternativeCoversCompose.updateLayoutParams<ViewGroup.LayoutParams> { this.height = height }
        sheetBehavior.peekHeight = height
        sheetBehavior.skipCollapsed = true
        sheetBehavior.state = BottomSheetBehavior.STATE_EXPANDED

        val density = activity.resources.displayMetrics.density
        val navBar = (bottomInset / density).dp
        binding.alternativeCoversCompose.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        binding.alternativeCoversCompose.setContent {
            KarasuTheme {
                Content(navBar)
            }
        }
    }

    @Composable
    private fun Content(navBar: Dp) {
        val candidates = remember { mutableStateListOf<CoverCandidate>() }
        var searching by remember { mutableStateOf(true) }
        var applying by remember { mutableStateOf<String?>(null) }
        val hasCustom = remember { presenter.hasCustomCover }
        val places = remember { finder.placeCount() }
        val scope = rememberCoroutineScope()
        val platformContext = LocalPlatformContext.current

        LaunchedEffect(Unit) {
            try {
                finder.search(presenter.manga).collect { candidate ->
                    if (candidates.none { it.url == candidate.url }) {
                        // Kept in the order of the places' trust: the catalogues' own scans
                        // first, then whatever the sources carry, each in the order it came.
                        val at = candidates.indexOfFirst { it.rank > candidate.rank }
                        if (at < 0) candidates.add(candidate) else candidates.add(at, candidate)
                    }
                }
            } finally {
                searching = false
            }
        }

        val pick: (CoverCandidate) -> Unit = pick@{ candidate ->
            if (applying != null) return@pick
            applying = candidate.url
            scope.launch {
                val bytes = download(candidate)
                val applied = bytes != null && presenter.applyCover(bytes)
                applying = null
                if (applied) {
                    decode(bytes!!)?.let { coverDialog.showCover(it) }
                    context.toast(MR.strings.alternative_covers_applied)
                    cancel()
                } else {
                    context.toast(MR.strings.alternative_covers_failed)
                }
            }
        }

        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(MR.strings.alternative_covers_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (searching) {
                            stringResource(MR.strings.alternative_covers_searching, places)
                        } else {
                            pluralStringResource(MR.plurals.alternative_covers_found, candidates.size, candidates.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (searching) {
                    Spacer(Modifier.width(12.dp))
                    InkBrushLoading(size = 32.dp)
                }
            }
            if (hasCustom) {
                InkPillButton(
                    text = stringResource(MR.strings.alternative_covers_restore),
                    onClick = {
                        if (applying == null) {
                            scope.launch {
                                presenter.restoreOriginalCover()
                                context.toast(MR.strings.alternative_covers_restored)
                                cancel()
                            }
                        }
                    },
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!searching && candidates.isEmpty()) {
                    Text(
                        text = stringResource(MR.strings.alternative_covers_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 32.dp),
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(TILE_WIDTH),
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(rememberNestedScrollInteropConnection()),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 20.dp + navBar),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(candidates, key = { it.url }) { candidate ->
                        val request = remember(candidate.thumbnailUrl) {
                            ImageRequest.Builder(platformContext)
                                .data(candidate.thumbnailUrl)
                                .apply { headersFor(candidate.sourceId)?.let { httpHeaders(it) } }
                                .build()
                        }
                        Column(
                            Modifier
                                .animateItem()
                                .clip(RoundedCornerShape(TILE_RADIUS))
                                .clickable(enabled = applying == null) { pick(candidate) },
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(TILE_RADIUS))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            ) {
                                AsyncImage(
                                    model = request,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    // A link that answers with no image is no choice: it leaves.
                                    onError = { candidates.remove(candidate) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (applying == candidate.url) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        InkBrushLoading(size = 40.dp)
                                    }
                                }
                            }
                            Text(
                                text = candidate.origin,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp),
                            )
                            Text(
                                text = candidate.detail.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .height(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    /** The headers an installed source's images need (a referer, its own user agent); none for the catalogues. */
    private fun headersFor(sourceId: Long?): NetworkHeaders? {
        val source = sourceId?.let { sourceManager.get(it) as? HttpSource } ?: return null
        return NetworkHeaders.Builder().apply {
            source.headers.forEach { (name, value) -> add(name, value) }
        }.build()
    }

    /** The full-size image, or null when it can't be fetched, is too large or isn't an image. */
    private suspend fun download(candidate: CoverCandidate): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val source = candidate.sourceId?.let { sourceManager.get(it) as? HttpSource }
            val call = if (source != null) {
                source.client.newCall(GET(candidate.url, source.headers))
            } else {
                network.client.newCall(GET(candidate.url))
            }
            call.awaitSuccess().use { response ->
                val body = response.body
                if (body.contentLength() > MAX_BYTES) return@withContext null
                val out = ByteArrayOutputStream()
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        if (out.size() > MAX_BYTES) return@withContext null
                    }
                }
                out.toByteArray().takeIf { ImageUtil.findImageType(it.inputStream()) != null }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(e) { "Alternative covers: couldn't download a cover from ${candidate.origin}" }
            null
        }
    }

    /** The picked cover, sampled down to screen size, to show at once in the open full cover. */
    private suspend fun decode(bytes: ByteArray): BitmapDrawable? = withContext(Dispatchers.Default) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outHeight / (sample * 2) >= MAX_SIDE || bounds.outWidth / (sample * 2) >= MAX_SIDE) sample *= 2
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            bitmap?.let { BitmapDrawable(context.resources, it) }
        }.getOrNull()
    }

    private companion object {
        const val SHEET_FRACTION = 0.85f
        val TILE_WIDTH = 104.dp
        val TILE_RADIUS = 14.dp
        const val MAX_BYTES = 20L * 1024 * 1024
        const val BUFFER = 64 * 1024
        const val MAX_SIDE = 2048
    }
}
