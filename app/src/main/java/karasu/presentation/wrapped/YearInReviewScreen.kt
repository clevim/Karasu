package karasu.presentation.wrapped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.domain.releases.Release
import karasu.domain.wrapped.BoosterPick
import karasu.domain.wrapped.YearInReview
import karasu.i18n.MR
import kotlinx.coroutines.launch
import kotlin.random.Random

internal enum class Tone { INK, PAPER, SEAL }

internal enum class Kind(val tone: Tone, val interactive: Boolean = false) {
    INTRO(Tone.INK),
    GUESS(Tone.INK, interactive = true),
    CHAPTERS(Tone.PAPER),
    MARATHON(Tone.INK),
    NIGHT(Tone.PAPER),
    SAME_DAY(Tone.INK),
    TOP(Tone.INK, interactive = true),
    PACE(Tone.SEAL),
    FAITHFUL(Tone.PAPER, interactive = true),
    COMEBACK(Tone.INK),
    NEW_SERIES(Tone.PAPER),
    HOURS(Tone.INK),
    GENRES(Tone.SEAL, interactive = true),
    PERSONA(Tone.INK, interactive = true),
    SUMMARY(Tone.INK, interactive = true),
    BOOSTER(Tone.PAPER, interactive = true),
}

/** The stories this year has enough for, in order. The booster joins once its picks arrive. */
internal fun storiesFor(review: YearInReview, booster: List<BoosterPick>?): List<Kind> = buildList {
    add(Kind.INTRO)
    if (review.totalMs >= 60 * 60 * 1000L) add(Kind.GUESS)
    add(Kind.CHAPTERS)
    if (review.marathon != null) add(Kind.MARATHON)
    if (review.night != null) add(Kind.NIGHT)
    if (review.sameDay != null) add(Kind.SAME_DAY)
    if (review.top.size >= 2) add(Kind.TOP)
    if (review.pace != null) add(Kind.PACE)
    if (review.faithful != null) add(Kind.FAITHFUL)
    if (review.comeback != null) add(Kind.COMEBACK)
    if (review.newSeries != null) add(Kind.NEW_SERIES)
    if (review.hours != null) add(Kind.HOURS)
    if (review.genres.size >= 2) add(Kind.GENRES)
    add(Kind.PERSONA)
    add(Kind.SUMMARY)
    if (booster == null || booster.isNotEmpty()) add(Kind.BOOSTER)
}

/** How long a story that asks nothing stays before the next one pours in. */
private const val STORY_MS = 8_000f

/**
 * The year as stories: tap the right of the screen for the next one, the left for the one before,
 * hold anywhere to pause. Each new story pours in as ink from where the finger lifted, over a
 * picture of the one before, so nothing underneath restarts. Stories that ask something (a guess,
 * cards to turn, a seal to hold) wait for it before their bar fills.
 */
@Composable
fun YearInReviewScreen(
    review: YearInReview,
    manga: Map<Long, Manga>,
    sourceName: String?,
    booster: List<BoosterPick>?,
    onClose: () -> Unit,
    onOpenRelease: (Release) -> Unit,
    onShare: (ImageBitmap) -> Unit,
) {
    val stories = remember(review, booster) { storiesFor(review, booster) }
    var index by remember { mutableIntStateOf(0) }
    val kind = stories[index.coerceIn(0, stories.lastIndex)]
    var progress by remember { mutableFloatStateOf(0f) }
    var paused by remember { mutableStateOf(false) }
    val done = remember { mutableStateOf(setOf<Kind>()) }
    val scope = rememberCoroutineScope()
    val storyLayer = rememberGraphicsLayer()
    var under by remember { mutableStateOf<ImageBitmap?>(null) }
    val reveal = remember { Animatable(1f) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    var seed by remember { mutableFloatStateOf(0f) }
    val scheme = MaterialTheme.colorScheme

    fun paletteOf(tone: Tone) = when (tone) {
        Tone.INK -> Palette(scheme.background, scheme.onBackground, scheme.onBackground.copy(alpha = 0.62f), scheme.primary)
        Tone.PAPER -> Palette(scheme.onBackground, scheme.background, scheme.background.copy(alpha = 0.66f), scheme.primary)
        Tone.SEAL -> Palette(scheme.primary, scheme.onPrimary, scheme.onPrimary.copy(alpha = 0.72f), scheme.background)
    }

    fun go(to: Int, at: Offset?) {
        if (to !in stories.indices || to == index || reveal.isRunning) return
        scope.launch {
            under = runCatching { storyLayer.toImageBitmap() }.getOrNull()
            origin = at
            seed = Random.nextFloat() * 6f
            progress = 0f
            index = to
            reveal.snapTo(0f)
            reveal.animateTo(1f, tween(720, easing = LinearEasing))
            under = null
        }
    }

    val finished = !kind.interactive || kind in done.value
    LaunchedEffect(index, finished, paused) {
        if (!finished) return@LaunchedEffect
        if (kind.interactive) {
            progress = 1f
            return@LaunchedEffect
        }
        var last = 0L
        while (progress < 1f && !paused) {
            androidx.compose.runtime.withFrameMillis { now ->
                if (last != 0L) progress = (progress + (now - last) / STORY_MS).coerceAtMost(1f)
                last = now
            }
        }
        if (progress >= 1f && index < stories.lastIndex) go(index + 1, null)
    }

    val palette = paletteOf(kind.tone)
    Box(Modifier.fillMaxSize().background(palette.page)) {
        under?.let { picture ->
            Image(picture, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier
                .fillMaxSize()
                .clip(InkBlotShape(reveal.value, origin, seed))
                .drawWithContent {
                    storyLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(storyLayer)
                }
                .background(palette.page)
                .pointerInput(stories.size) {
                    detectTapGestures(
                        onPress = {
                            paused = true
                            tryAwaitRelease()
                            paused = false
                        },
                        // A hold is for reading: without this, lifting the finger after a long
                        // press still counts as a tap and jumps to the next story.
                        onLongPress = {},
                        onTap = { at ->
                            if (at.x < size.width * 0.3f) go(index - 1, at) else go(index + 1, at)
                        },
                    )
                },
        ) {
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                key(index) {
                    Story(
                        kind = kind,
                        review = review,
                        manga = manga,
                        sourceName = sourceName,
                        booster = booster,
                        palette = palette,
                        onDone = { done.value = done.value + kind },
                        onRestart = { go(0, null) },
                        onOpenRelease = onOpenRelease,
                        onShare = onShare,
                        modifier = Modifier.fillMaxSize().padding(top = 64.dp),
                    )
                }
                val chrome by animateFloatAsState(if (paused) 0f else 1f, tween(220), label = "chrome")
                Header(stories.size, index, progress, palette, review.year, onClose, Modifier.graphicsLayer { alpha = chrome })
            }
        }
    }
}

@Composable
private fun Header(count: Int, index: Int, progress: Float, palette: Palette, year: Int, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(count) { i ->
                val fill = when {
                    i < index -> 1f
                    i == index -> progress
                    else -> 0f
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.ink.copy(alpha = 0.22f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fill)
                            .height(3.dp)
                            .background(palette.ink),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(MR.strings.wr_header, year),
                style = mincho(minchoFace, 15.sp),
                color = palette.ink,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(MR.strings.close), tint = palette.ink)
            }
        }
    }
}
