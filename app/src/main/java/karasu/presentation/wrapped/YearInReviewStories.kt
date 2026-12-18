package karasu.presentation.wrapped

import android.graphics.Paint
import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.composed
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.RELEASE_GENRE_NAMES
import eu.kanade.tachiyomi.source.key
import karasu.domain.releases.Release
import karasu.domain.wrapped.BoosterPick
import karasu.domain.wrapped.YearInReview
import karasu.i18n.MR
import karasu.presentation.component.ink.InkBrushLoading
import karasu.presentation.manga.components.MangaCover
import karasu.presentation.theme.Motion
import karasu.util.lang.getString
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val HOUR = 3_600_000L
private const val MINUTE = 60_000L
private const val DAY = 24 * HOUR

private fun count(value: Number): String = NumberFormat.getIntegerInstance().format(value)

private fun chapterLabel(number: Float): String =
    if (number == number.roundToInt().toFloat()) number.roundToInt().toString() else String.format(Locale.getDefault(), "%.1f", number)

/**
 * A length of time in words a person would read out: "1 h 05 min", "30 min", "3 min 11 s", "45 s".
 * Two units at most, the larger first; "h", "min" and "s" read the same in English and Portuguese.
 * "3min11" glued together read as a code, not a time.
 */
private fun durationParts(ms: Long): List<Pair<String, String>> {
    val seconds = (ms / 1000).coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val rest = seconds % 60
    return when {
        hours > 0 && minutes > 0 -> listOf(hours.toString() to "h", "%02d".format(minutes) to "min")
        hours > 0 -> listOf(hours.toString() to "h")
        minutes > 0 && rest > 0 && minutes < 10 -> listOf(minutes.toString() to "min", "%02d".format(rest) to "s")
        minutes > 0 -> listOf(minutes.toString() to "min")
        else -> listOf(rest.coerceAtLeast(1).toString() to "s")
    }
}

/** [durationParts] as plain text, for a line of body copy. */
private fun durationText(ms: Long): String = durationParts(ms).joinToString(" ") { (n, unit) -> "$n $unit" }

/** [durationParts] for a big number: the figures at full size, each unit small beside its figure. */
private fun durationBig(ms: Long): AnnotatedString = buildAnnotatedString {
    durationParts(ms).forEachIndexed { i, (n, unit) ->
        if (i > 0) append("  ")
        append(n)
        withStyle(SpanStyle(fontSize = 0.38.em, letterSpacing = 0.02.em)) { append(" $unit") }
    }
}

@Composable
private fun shortWait(ms: Long): String = when {
    ms < HOUR -> stringResource(MR.strings.wr_minutes, max(1L, ms / MINUTE).toInt())
    ms < 2 * DAY -> durationText(ms)
    else -> pluralStringResource(MR.plurals.wr_days, (ms / DAY).toInt(), (ms / DAY).toInt())
}

@Composable
private fun clockTime(time: Long): String = DateFormat.getTimeFormat(LocalContext.current).format(time)

private fun dayAndMonth(time: Long): String {
    val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "dMMMM")
    return DateFormat.format(pattern, time).toString()
}

private fun monthName(month: Int): String {
    val calendar = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.MONTH, month) }
    return DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMM"), calendar).toString()
}

private fun monthInitial(month: Int): String {
    val calendar = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); set(Calendar.MONTH, month) }
    return DateFormat.format("MMM", calendar).toString().take(1).uppercase()
}

@Composable
internal fun Story(
    kind: Kind,
    review: YearInReview,
    manga: Map<Long, Manga>,
    sourceName: String?,
    booster: List<BoosterPick>?,
    palette: Palette,
    onDone: () -> Unit,
    onRestart: () -> Unit,
    onOpenRelease: (Release) -> Unit,
    onShare: (ImageBitmap) -> Unit,
    modifier: Modifier,
) {
    Box(modifier) {
        when (kind) {
            Kind.INTRO -> Intro(review, palette)
            Kind.GUESS -> Guess(review, palette, onDone)
            Kind.CHAPTERS -> Chapters(review, palette)
            Kind.MARATHON -> review.marathon?.let { Marathon(it, palette) }
            Kind.NIGHT -> review.night?.let { Night(it, palette) }
            Kind.SAME_DAY -> review.sameDay?.let { SameDay(it, palette) }
            Kind.TOP -> Top(review.top, manga, palette, onDone)
            Kind.PACE -> review.pace?.let { Pace(it, palette) }
            Kind.FAITHFUL -> review.faithful?.let { Faithful(it, review.seriesRead, manga, palette, onDone) }
            Kind.COMEBACK -> review.comeback?.let { Comeback(it, palette) }
            Kind.NEW_SERIES -> review.newSeries?.let { NewSeries(it, manga, palette) }
            Kind.HOURS -> review.hours?.let { Hours(it, review.topSource?.second, sourceName, palette) }
            Kind.GENRES -> Genres(review.genres, review.chapters, palette, onDone)
            Kind.PERSONA -> Persona(review, palette, onDone)
            Kind.SUMMARY -> Summary(review, manga, palette, onDone, onRestart, onShare)
            Kind.BOOSTER -> Booster(review.year, booster, palette, onDone, onOpenRelease)
        }
    }
}

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp).padding(top = 24.dp), content = content)
}

@Composable
private fun Kicker(text: String, color: Color, delayMs: Int = 0) {
    Text(
        text.uppercase(),
        fontSize = 12.sp,
        letterSpacing = 2.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = Modifier.rise(delayMs),
    )
}

/** A hanko seal pressed onto the page: drops in large and settles, slightly tilted. */
@Composable
private fun Seal(text: String, color: Color, delayMs: Int, modifier: Modifier = Modifier, size: Dp = 76.dp) {
    val press = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        press.animateTo(1f, Motion.stamp())
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val p = press.value
                rotationZ = -10f
                scaleX = 1.6f - 0.6f * p
                scaleY = 1.6f - 0.6f * p
                alpha = p.coerceIn(0f, 1f)
            }
            .border(3.dp, color, RoundedCornerShape(14.dp)),
    ) {
        Text(text, style = mincho(minchoFace, (size.value * if (text.length > 1) 0.3f else 0.4f).sp), color = color)
    }
}

/**
 * A seal with what it means beside it, so the kanji says something to someone who can't read it:
 * the reading in the seal's colour, then the meaning. Laid out in a row of its own, never over
 * text or the edge of a card.
 */
@Composable
private fun SealNote(text: String, meaning: String, palette: Palette, delayMs: Int, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Seal(text, palette.accent, delayMs, Modifier.padding(6.dp), size = size)
        Text(
            meaning,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            color = palette.dim,
            modifier = Modifier.padding(start = 14.dp).rise(delayMs + 250, distance = 6.dp),
        )
    }
}

/** A long title steps down a size or two rather than being cut. */
private fun titleSize(title: String, big: Int = 34) = when {
    title.length <= 22 -> big
    title.length <= 40 -> big - 6
    else -> big - 10
}

/** Ink drops flung around a point, each popping in after the last. */
@Composable
private fun InkSplash(color: Color, modifier: Modifier, seed: Int, delayMs: Int = 900) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        time.animateTo(1f, tween(900, easing = LinearEasing))
    }
    val drops = remember(seed) {
        val random = Random(seed)
        List(9) { Triple(random.nextFloat() * 2f * PI.toFloat(), 0.36f + random.nextFloat() * 0.14f, 3f + random.nextFloat() * 7f) }
    }
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        drops.forEachIndexed { i, (angle, distance, radius) ->
            val local = ((time.value - i * 0.07f) / 0.35f).coerceIn(0f, 1f)
            if (local <= 0f) return@forEachIndexed
            val pop = if (local < 0.7f) local / 0.7f * 1.25f else 1.25f - (local - 0.7f) / 0.3f * 0.25f
            drawCircle(
                color,
                radius = radius.dp.toPx() * pop,
                center = center + Offset(cos(angle), sin(angle)) * (size.minDimension * distance),
            )
        }
    }
}

@Composable
private fun Intro(review: YearInReview, palette: Palette) {
    Page {
        Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
            BrushEnso(palette.accent, 270.dp)
            InkSplash(palette.accent, Modifier.size(320.dp), seed = review.year)
            Text("烏", style = mincho(minchoFace, 96.sp), color = palette.ink, modifier = Modifier.rise(1100))
        }
        Spacer(Modifier.height(24.dp))
        Text(stringResource(MR.strings.wr_intro_title), style = mincho(minchoFace, 40.sp, 44.sp), color = palette.ink, modifier = Modifier.rise(1300))
        Text(
            stringResource(MR.strings.wr_intro_body, review.year),
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = palette.dim,
            modifier = Modifier.padding(top = 12.dp).rise(1500),
        )
        Text(stringResource(MR.strings.wr_intro_hint), fontSize = 13.sp, color = palette.dim, modifier = Modifier.padding(top = 28.dp).rise(2200))
    }
}

@Composable
private fun Guess(review: YearInReview, palette: Palette, onDone: () -> Unit) {
    val hours = (review.totalMs / HOUR.toDouble()).roundToInt().coerceAtLeast(1)
    val options = remember(hours) {
        listOf(hours, max(1, (hours * 0.45).roundToInt()), (hours * 1.9).roundToInt() + 1).distinct().shuffled(Random(review.year))
    }
    var picked by remember { mutableStateOf<Int?>(null) }
    Page {
        Text(stringResource(MR.strings.wr_guess_kicker), fontSize = 15.sp, color = palette.dim, modifier = Modifier.rise(0))
        Text(
            stringResource(MR.strings.wr_guess_question),
            style = mincho(minchoFace, 34.sp, 39.sp),
            color = palette.ink,
            modifier = Modifier.padding(top = 10.dp).rise(100),
        )
        Row(Modifier.padding(top = 30.dp).fillMaxWidth().rise(250), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            options.forEach { option ->
                val right = picked != null && option == hours
                val wrong = picked == option && option != hours
                val background by animateColorAsState(
                    when {
                        right -> palette.accent
                        wrong -> palette.ink.copy(alpha = 0.12f)
                        else -> Color.Transparent
                    },
                    tween(300),
                    label = "guessFill",
                )
                val text by animateColorAsState(if (right) palette.page else palette.ink, tween(300), label = "guessText")
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(background)
                        .border(1.5.dp, if (right) palette.accent else palette.ink.copy(alpha = 0.4f), RoundedCornerShape(28.dp))
                        .clickable(enabled = picked == null) {
                            picked = option
                            onDone()
                        },
                ) {
                    Text(stringResource(MR.strings.wr_hours_short, count(option)), fontSize = 18.sp, color = text)
                }
            }
        }
        val choice = picked
        if (choice != null) {
            Row(Modifier.padding(top = 40.dp), verticalAlignment = Alignment.Bottom) {
                CountUp(hours.toLong(), mincho(minchoFace, 112.sp, 112.sp), palette.ink, delayMs = 100)
                Text("h", style = mincho(minchoFace, 44.sp), color = palette.accent, modifier = Modifier.padding(start = 6.dp, bottom = 14.dp))
            }
            val verdict = when {
                choice == hours -> MR.strings.wr_guess_right
                choice < hours -> MR.strings.wr_guess_more
                else -> MR.strings.wr_guess_less
            }
            Text(stringResource(verdict), fontSize = 17.sp, lineHeight = 25.sp, color = palette.ink, modifier = Modifier.padding(top = 18.dp).rise(1400))
            val compare = if (hours >= 48) {
                stringResource(MR.strings.wr_guess_days, String.format(Locale.getDefault(), "%.1f", hours / 24f))
            } else {
                stringResource(MR.strings.wr_guess_movies, max(1, hours / 2))
            }
            Text(compare, fontSize = 14.sp, lineHeight = 21.sp, color = palette.dim, modifier = Modifier.padding(top = 10.dp).rise(1700))
        }
    }
}

@Composable
private fun Chapters(review: YearInReview, palette: Palette) {
    val centimetres = review.pages * 0.01f
    val height = if (centimetres >= 100f) {
        stringResource(MR.strings.wr_metres, String.format(Locale.getDefault(), "%.1f", centimetres / 100f))
    } else {
        stringResource(MR.strings.wr_centimetres, centimetres.roundToInt().coerceAtLeast(1))
    }
    Page {
        Text(stringResource(MR.strings.wr_chapters_kicker), fontSize = 15.sp, color = palette.dim, modifier = Modifier.rise(0))
        CountUp(review.chapters.toLong(), mincho(minchoFace, 104.sp, 108.sp), palette.ink, Modifier.padding(top = 10.dp), delayMs = 150, durationMs = 1800)
        Text(
            pluralStringResource(MR.plurals.wr_chapters_word, review.chapters),
            style = mincho(minchoFace, 30.sp),
            color = palette.ink,
            modifier = Modifier.rise(600),
        )
        Row(Modifier.padding(top = 24.dp).fillMaxWidth().height(250.dp)) {
            PageStack(palette, Modifier.width(150.dp).fillMaxHeight())
            Text(
                stringResource(MR.strings.wr_chapters_stack, count(review.pages), height),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = palette.ink,
                modifier = Modifier.padding(start = 18.dp).align(Alignment.Bottom).rise(2000),
            )
        }
        Text(
            stringResource(MR.strings.wr_chapters_spread, count(review.days), count(review.seriesRead)),
            fontSize = 14.sp,
            color = palette.dim,
            modifier = Modifier.padding(top = 18.dp).rise(2300),
        )
    }
}

/** Twelve sheets falling onto a pile, one after the other. */
@Composable
private fun PageStack(palette: Palette, modifier: Modifier) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(500)
        time.animateTo(1f, tween(1700, easing = LinearEasing))
    }
    val tilts = remember { List(12) { (Random(it * 31).nextFloat() - 0.5f) * 8f } }
    Canvas(modifier) {
        val sheet = Size(size.width, 14.dp.toPx())
        val step = 17.dp.toPx()
        tilts.forEachIndexed { i, tilt ->
            val local = ((time.value - i * 0.06f) / 0.32f).coerceIn(0f, 1f)
            if (local <= 0f) return@forEachIndexed
            val eased = 1f - (1f - local) * (1f - local)
            val target = size.height - (i + 1) * step
            val y = -sheet.height + (target + sheet.height) * eased
            rotate(tilt * (1.6f - 0.6f * eased), pivot = Offset(size.width / 2f, y + sheet.height / 2f)) {
                drawRoundRect(palette.ink.copy(alpha = 0.88f), Offset(0f, y), sheet, CornerRadius(3.dp.toPx()))
                drawRoundRect(palette.page.copy(alpha = 0.35f), Offset(0f, y + sheet.height - 2.dp.toPx()), Size(sheet.width, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
            }
        }
    }
}

@Composable
private fun Marathon(marathon: YearInReview.Marathon, palette: Palette) {
    val most = marathon.perDay.maxOrNull()?.coerceAtLeast(1) ?: 1
    val size = titleSize(marathon.title)
    Page {
        Kicker(stringResource(MR.strings.wr_marathon_kicker), palette.accent)
        Text(
            marathon.title,
            style = mincho(minchoFace, size.sp, (size + 5).sp),
            color = palette.ink,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 12.dp).rise(100),
        )
        Text(
            stringResource(MR.strings.wr_marathon_range, chapterLabel(marathon.from), chapterLabel(marathon.to)),
            fontSize = 16.sp,
            color = palette.dim,
            modifier = Modifier.padding(top = 6.dp).rise(200),
        )
        Row(Modifier.padding(top = 10.dp).rise(300), verticalAlignment = Alignment.Bottom) {
            Text(count(marathon.days), style = mincho(minchoFace, 80.sp, 80.sp), color = palette.accent)
            Text(
                pluralStringResource(MR.plurals.wr_days_word, marathon.days),
                style = mincho(minchoFace, 26.sp),
                color = palette.ink,
                modifier = Modifier.padding(start = 10.dp, bottom = 10.dp),
            )
        }
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            marathon.perDay.take(7).forEachIndexed { i, chapters ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(count(chapters), style = mincho(minchoFace, 18.sp), color = palette.ink, modifier = Modifier.rise(700 + i * 120))
                    InkBar(chapters / most.toFloat(), palette.accent, 500 + i * 120, Modifier.padding(top = 6.dp))
                    Text(
                        stringResource(MR.strings.wr_marathon_day, i + 1),
                        fontSize = 12.sp,
                        color = palette.dim,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
        val perDay = marathon.chapters / marathon.days.coerceAtLeast(1)
        Text(
            stringResource(MR.strings.wr_marathon_rate, count(perDay)),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = palette.ink,
            modifier = Modifier.padding(top = 18.dp).rise(1800),
        )
        SealNote("一気", stringResource(MR.strings.wr_seal_ikki), palette, 2100, Modifier.padding(top = 14.dp))
    }
}

/** A bar that drips down into place with a little overshoot, and a drop that falls off it. */
@Composable
private fun InkBar(fraction: Float, color: Color, delayMs: Int, modifier: Modifier) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        grow.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
    }
    Box(modifier.fillMaxWidth().height((12 + 90 * fraction).dp)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleY = grow.value
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                .background(color),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 10.dp)
                .size(8.dp)
                .rise(delayMs + 500, distance = (-10).dp)
                .clip(CircleShape)
                .background(color),
        )
    }
}

@Composable
private fun Night(night: YearInReview.Night, palette: Palette) {
    val length = night.end - night.start
    val calendar = Calendar.getInstance().apply { timeInMillis = night.start }
    val startHour = calendar.get(Calendar.HOUR_OF_DAY)
    val isNight = startHour >= 20 || startHour < 5
    val dialStart = (calendar.get(Calendar.HOUR) * 30f + calendar.get(Calendar.MINUTE) * 0.5f) - 90f
    val dialSweep = (length / (12f * HOUR)).coerceAtMost(1f) * 360f
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(2200, delayMillis = 300, easing = Motion.Standard)) }
    Page {
        Text(
            stringResource(if (isNight) MR.strings.wr_night_kicker else MR.strings.wr_session_kicker),
            fontSize = 15.sp,
            color = palette.dim,
            modifier = Modifier.rise(0),
        )
        Box(Modifier.padding(top = 22.dp).size(230.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                val inset = stroke / 2f
                val arc = Size(size.width - stroke, size.height - stroke)
                drawArc(palette.ink.copy(alpha = 0.14f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                drawArc(palette.accent, dialStart, dialSweep * sweep.value, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                val hand = (dialStart + dialSweep * sweep.value) * PI.toFloat() / 180f
                val center = Offset(size.width / 2f, size.height / 2f)
                drawLine(palette.ink, center, center + Offset(cos(hand), sin(hand)) * (size.width * 0.36f), 4.dp.toPx(), StrokeCap.Round)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.rise(1600)) {
                Text(durationBig(length), style = mincho(minchoFace, 50.sp), color = palette.ink)
                Text(stringResource(MR.strings.wr_night_nonstop), fontSize = 13.sp, color = palette.dim)
            }
        }
        Text(
            stringResource(MR.strings.wr_night_when, clockTime(night.start), clockTime(night.end), dayAndMonth(night.start)),
            style = mincho(minchoFace, 28.sp, 34.sp),
            color = palette.ink,
            modifier = Modifier.padding(top = 28.dp).rise(2200),
        )
        Text(
            stringResource(MR.strings.wr_night_detail, count(night.chapters), chapterLabel(night.chapter), night.title),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = palette.dim,
            modifier = Modifier.padding(top = 12.dp).rise(2500),
        )
    }
}

@Composable
private fun SameDay(same: YearInReview.SameDay, palette: Palette) {
    val line = remember { Animatable(0f) }
    LaunchedEffect(Unit) { line.animateTo(1f, tween(900, delayMillis = 1300, easing = Motion.Standard)) }
    Page {
        Text(stringResource(MR.strings.wr_same_day_kicker), fontSize = 15.sp, color = palette.dim, modifier = Modifier.rise(0))
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Bottom) {
            CountUp(same.percent.toLong(), mincho(minchoFace, 110.sp, 110.sp), palette.ink, delayMs = 150)
            Text("%", style = mincho(minchoFace, 44.sp), color = palette.accent, modifier = Modifier.padding(start = 4.dp, bottom = 16.dp))
        }
        Text(stringResource(MR.strings.wr_same_day_body), fontSize = 17.sp, lineHeight = 25.sp, color = palette.ink, modifier = Modifier.rise(300))
        Column(
            Modifier
                .padding(top = 34.dp)
                .fillMaxWidth()
                .rise(800)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.ink.copy(alpha = 0.07f))
                .padding(18.dp),
        ) {
            Text(stringResource(MR.strings.wr_same_day_fastest_kicker).uppercase(), fontSize = 12.sp, letterSpacing = 2.sp, color = palette.dim)
            Canvas(Modifier.padding(top = 16.dp).fillMaxWidth().height(20.dp)) {
                val y = size.height / 2f
                drawLine(palette.ink.copy(alpha = 0.18f), Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
                drawLine(palette.accent, Offset(0f, y), Offset(size.width * line.value, y), 2.dp.toPx())
                drawCircle(palette.ink, 7.dp.toPx(), Offset(7.dp.toPx(), y))
                if (line.value >= 1f) drawCircle(palette.accent, 9.dp.toPx(), Offset(size.width - 9.dp.toPx(), y))
            }
            Row(Modifier.padding(top = 8.dp).fillMaxWidth()) {
                Text(stringResource(MR.strings.wr_same_day_arrived, clockTime(same.arrived)), fontSize = 12.5.sp, color = palette.dim, modifier = Modifier.weight(1f))
                Text(
                    stringResource(MR.strings.wr_same_day_read, clockTime(same.arrived + same.fastestMs)),
                    fontSize = 12.5.sp,
                    color = palette.ink,
                    modifier = Modifier.rise(2100),
                )
            }
            Text(
                stringResource(MR.strings.wr_same_day_fastest, same.fastestTitle, chapterLabel(same.fastestChapter), shortWait(same.fastestMs)),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = palette.ink,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/**
 * The top five as a deck to swipe, counting down: fifth place first, the number one last. Each card
 * is solid, so the ones beside it never show through, and its neighbours peek in at the sides.
 * A tap on the card turns to the next one as well.
 */
@Composable
private fun Top(top: List<YearInReview.TopSeries>, manga: Map<Long, Manga>, palette: Palette, onDone: () -> Unit) {
    val deck = remember(top) { top.withIndex().reversed() }
    val pager = rememberPagerState(pageCount = { deck.size })
    val scope = rememberCoroutineScope()
    val atFirst = pager.currentPage == deck.lastIndex
    LaunchedEffect(atFirst) { if (atFirst) onDone() }
    Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Column(Modifier.padding(horizontal = 28.dp)) {
            Text(stringResource(MR.strings.wr_top_title, top.size), style = mincho(minchoFace, 32.sp, 37.sp), color = palette.ink, modifier = Modifier.rise(0))
            Text(stringResource(MR.strings.wr_top_hint), fontSize = 14.sp, color = palette.dim, modifier = Modifier.padding(top = 8.dp).rise(100))
        }
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 52.dp),
            pageSpacing = 14.dp,
            modifier = Modifier.padding(top = 22.dp).fillMaxWidth().height(380.dp).rise(250),
        ) { page ->
            val (i, series) = deck[page]
            val rank = i + 1
            val card = RoundedCornerShape(22.dp)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val away = (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                        val near = 1f - kotlin.math.abs(away)
                        scaleX = 0.88f + 0.12f * near
                        scaleY = 0.88f + 0.12f * near
                        rotationZ = away * 6f
                        alpha = 0.55f + 0.45f * near
                    }
                    .clip(card)
                    // Solid under the cover: a cover still loading is see-through.
                    .background(CARD_INK)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (page < deck.lastIndex) scope.launch { pager.animateScrollToPage(page + 1) }
                    },
            ) {
                MangaCover(data = manga[series.mangaId], shape = card, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xE60A0A0C))))
                Text(
                    rank.toString(),
                    style = mincho(minchoFace, 72.sp, 72.sp),
                    color = CARD_TEXT,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                )
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text(series.title, style = mincho(minchoFace, 22.sp, 26.sp), color = CARD_TEXT, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(MR.strings.wr_top_detail, count(series.chapters), durationText(series.ms)),
                        fontSize = 13.sp,
                        color = Color(0xFFC9C5BD),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        Box(Modifier.padding(horizontal = 28.dp).padding(top = 14.dp).fillMaxWidth().height(70.dp)) {
            if (atFirst) {
                SealNote("一", stringResource(MR.strings.wr_seal_ichi), palette, 200)
            } else {
                Text(
                    stringResource(MR.strings.wr_top_turn),
                    fontSize = 14.sp,
                    color = palette.accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).rise(600),
                )
            }
        }
    }
}

private const val COVERS_PER_ROW = 6
private val CARD_INK = Color(0xFF16161A)
private val CARD_TEXT = Color(0xFFF4EFE6)

@Composable
private fun Pace(pace: YearInReview.Pace, palette: Palette) {
    val fraction = (pace.averageMs / (10f * MINUTE)).coerceIn(0.04f, 1f)
    val needle = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(300)
        needle.animateTo(fraction, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessVeryLow))
    }
    Page {
        Text(stringResource(MR.strings.wr_pace_kicker), fontSize = 15.sp, color = palette.dim, modifier = Modifier.rise(0))
        Canvas(Modifier.padding(top = 30.dp).size(width = 300.dp, height = 170.dp).align(Alignment.CenterHorizontally)) {
            val stroke = 18.dp.toPx()
            val box = Size(size.width - stroke, (size.width - stroke))
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            drawArc(palette.ink.copy(alpha = 0.22f), 180f, 180f, false, topLeft, box, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(palette.ink, 180f, 180f * needle.value.coerceIn(0f, 1f), false, topLeft, box, style = Stroke(stroke, cap = StrokeCap.Round))
            val angle = (180f + 180f * needle.value) * PI.toFloat() / 180f
            val center = Offset(size.width / 2f, stroke / 2f + box.height / 2f)
            drawLine(palette.page, center, center + Offset(cos(angle), sin(angle)) * (box.width * 0.42f), 8.dp.toPx(), StrokeCap.Round)
            drawCircle(palette.page, 12.dp.toPx(), center)
        }
        Text(durationBig(pace.averageMs), style = mincho(minchoFace, 76.sp, 80.sp), color = palette.ink, modifier = Modifier.padding(top = 20.dp).rise(1400))
        Text(stringResource(MR.strings.wr_pace_body), fontSize = 17.sp, color = palette.ink, modifier = Modifier.rise(1600))
        Row(Modifier.padding(top = 22.dp).fillMaxWidth().rise(1900), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pace.verticalMs?.let { PaceChip(stringResource(MR.strings.wr_pace_vertical), it, palette, Modifier.weight(1f)) }
            pace.pagedMs?.let { PaceChip(stringResource(MR.strings.wr_pace_paged), it, palette, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PaceChip(label: String, ms: Long, palette: Palette, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(palette.ink.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, fontSize = 12.sp, color = palette.dim)
        Text(durationBig(ms), style = mincho(minchoFace, 24.sp), color = palette.ink)
    }
}

@Composable
private fun Faithful(faithful: YearInReview.Faithful, seriesRead: Int, manga: Map<Long, Manga>, palette: Palette, onDone: () -> Unit) {
    var selected by remember { mutableStateOf<Int?>(null) }
    Page {
        Kicker(stringResource(MR.strings.wr_faithful_kicker), palette.accent)
        Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                MangaCover(
                    data = manga[faithful.mangaId],
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(width = 96.dp, height = 138.dp).rotate(-4f).rise(100),
                )
            }
            Text(
                stringResource(MR.strings.wr_faithful_title, faithful.title, faithful.monthsRead),
                style = mincho(minchoFace, 26.sp, 31.sp),
                color = palette.ink,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 22.dp).rise(250),
            )
        }
        Row(Modifier.padding(top = 34.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            faithful.months.forEachIndexed { month, chapters ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        selected = month
                        onDone()
                    },
                ) {
                    MonthDrop(chapters > 0, selected == month, palette, 500 + month * 90)
                    Text(monthInitial(month), fontSize = 11.sp, color = if (selected == month) palette.accent else palette.dim, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        val month = selected
        Box(Modifier.padding(top = 16.dp).height(48.dp)) {
            if (month == null) {
                Text(stringResource(MR.strings.wr_faithful_hint), fontSize = 14.sp, color = palette.dim, modifier = Modifier.rise(1600))
            } else {
                key(month) {
                    val chapters = faithful.months[month]
                    Text(
                        if (chapters > 0) {
                            pluralStringResource(MR.plurals.wr_faithful_month, chapters, monthName(month), chapters)
                        } else {
                            stringResource(MR.strings.wr_faithful_month_none, monthName(month))
                        },
                        fontSize = 15.sp,
                        color = palette.ink,
                        modifier = Modifier.rise(0, distance = 10.dp),
                    )
                }
            }
        }
        val others = (seriesRead - 1).coerceAtLeast(0)
        Text(
            if (others > 0) {
                stringResource(MR.strings.wr_faithful_body, count(faithful.chapters), count(others))
            } else {
                stringResource(MR.strings.wr_faithful_body_alone, count(faithful.chapters))
            },
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = palette.ink,
            modifier = Modifier.padding(top = 8.dp).rise(1700),
        )
        SealNote("忠", stringResource(MR.strings.wr_seal_chu), palette, 1900, Modifier.padding(top = 14.dp))
    }
}

/** A month as an ink drop: pressed in when the series was read that month, an empty ring if not. */
@Composable
private fun MonthDrop(read: Boolean, selected: Boolean, palette: Palette, delayMs: Int) {
    val drop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        drop.animateTo(1f, Motion.stamp())
    }
    val grow by animateFloatAsState(if (selected) 1.3f else 1f, Motion.stamp(), label = "month")
    Canvas(Modifier.size(22.dp)) {
        val r = size.minDimension / 2f
        if (read) {
            drawCircle(palette.accent, r * drop.value.coerceIn(0f, 1.2f) * grow)
        } else {
            drawCircle(palette.ink.copy(alpha = 0.3f * drop.value.coerceIn(0f, 1f)), r * 0.8f * grow, style = Stroke(1.5.dp.toPx()))
        }
    }
}

@Composable
private fun Comeback(comeback: YearInReview.Comeback, palette: Palette) {
    val left = remember { Animatable(0f) }
    val gap = remember { Animatable(0f) }
    val right = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { left.animateTo(1f, tween(700, delayMillis = 500, easing = Motion.Standard)) }
        launch { gap.animateTo(1f, tween(400, delayMillis = 1100)) }
        launch { right.animateTo(1f, tween(700, delayMillis = 1700, easing = Motion.Standard)) }
    }
    Page {
        Kicker(stringResource(MR.strings.wr_comeback_kicker), palette.accent)
        Text(
            stringResource(MR.strings.wr_comeback_title, comeback.title, comeback.gapDays),
            style = mincho(minchoFace, 32.sp, 37.sp),
            color = palette.ink,
            modifier = Modifier.padding(top = 12.dp).rise(100),
        )
        Box(Modifier.padding(top = 40.dp).fillMaxWidth().height(110.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val y = 54.dp.toPx()
                val bar = 10.dp.toPx()
                val leftEnd = size.width * 0.22f
                val rightStart = size.width * 0.8f
                drawRoundRect(palette.accent, Offset(0f, y - bar / 2f), Size(leftEnd * left.value, bar), CornerRadius(bar / 2f))
                drawLine(
                    palette.ink.copy(alpha = 0.4f * gap.value),
                    Offset(size.width * 0.24f, y),
                    Offset(size.width * 0.78f, y),
                    2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
                drawRoundRect(palette.accent, Offset(rightStart, y - bar / 2f), Size((size.width - rightStart) * right.value, bar), CornerRadius(bar / 2f))
            }
            Text(
                pluralStringResource(MR.plurals.wr_days, comeback.gapDays, comeback.gapDays),
                style = mincho(minchoFace, 28.sp),
                color = palette.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().rise(1300, distance = 12.dp),
            )
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                Text(stringResource(MR.strings.wr_comeback_stopped, chapterLabel(comeback.stoppedAt)), fontSize = 12.sp, color = palette.dim, modifier = Modifier.weight(1f))
                Text(dayAndMonth(comeback.cameBack), fontSize = 12.sp, color = palette.dim)
            }
        }
        Text(
            stringResource(MR.strings.wr_comeback_body, count(comeback.chaptersAfter), pluralStringResource(MR.plurals.wr_days, comeback.daysAfter, comeback.daysAfter)),
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = palette.ink,
            modifier = Modifier.padding(top = 16.dp).rise(2100),
        )
    }
}

/**
 * The series that came in this year, as their covers: small, tilted a little each, pressed in one
 * after the other, with the ones read to the end marked by a drop of the accent.
 */
@Composable
private fun NewSeries(new: YearInReview.NewSeries, manga: Map<Long, Manga>, palette: Palette) {
    val shown = new.ids.filter { it in manga }.take(COVERS_PER_ROW * 3 - 1)
    Page {
        Text(
            pluralStringResource(MR.plurals.wr_new_title, new.added, count(new.added)),
            style = mincho(minchoFace, 34.sp, 39.sp),
            color = palette.ink,
            modifier = Modifier.rise(0),
        )
        Text(
            if (new.finished > 0) {
                pluralStringResource(MR.plurals.wr_new_finished, new.finished, count(new.finished))
            } else {
                stringResource(MR.strings.wr_new_none_finished)
            },
            fontSize = 16.sp,
            lineHeight = 22.sp,
            color = palette.dim,
            modifier = Modifier.padding(top = 8.dp).rise(100),
        )
        BoxWithConstraints(Modifier.padding(top = 24.dp).fillMaxWidth()) {
            val gap = 8.dp
            val tile = (maxWidth - gap * (COVERS_PER_ROW - 1)) / COVERS_PER_ROW
            val more = new.added - shown.size
            FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                shown.forEachIndexed { i, id ->
                    val pop = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        delay(300L + i * 55L)
                        pop.animateTo(1f, Motion.stamp())
                    }
                    val tilt = remember(id) { Random(id).nextFloat() * 8f - 4f }
                    Box(
                        Modifier
                            .size(tile, tile * 1.5f)
                            .graphicsLayer {
                                scaleX = 1.4f - 0.4f * pop.value
                                scaleY = 1.4f - 0.4f * pop.value
                                alpha = pop.value.coerceIn(0f, 1f)
                                rotationZ = tilt
                            },
                    ) {
                        MangaCover(
                            data = manga[id],
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(CARD_INK),
                        )
                        if (id in new.finishedIds) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                                    .border(1.5.dp, CARD_TEXT, CircleShape),
                            )
                        }
                    }
                }
                if (more > 0) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(tile, tile * 1.5f)
                            .rise(300 + shown.size * 55)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.5.dp, palette.ink.copy(alpha = 0.3f), RoundedCornerShape(6.dp)),
                    ) {
                        Text("+${count(more)}", style = mincho(minchoFace, 15.sp), color = palette.ink)
                    }
                }
            }
        }
        if (new.finished > 0) {
            Row(Modifier.padding(top = 12.dp).rise(1700), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(palette.accent))
                Text(stringResource(MR.strings.wr_new_legend), fontSize = 12.sp, color = palette.dim, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (new.quickestTitle != null) {
            Text(
                stringResource(MR.strings.wr_new_quickest, new.quickestTitle, count(new.quickestChapters), shortWait(new.quickestMs)),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = palette.ink,
                modifier = Modifier.padding(top = 18.dp).rise(1900),
            )
        }
    }
}

/**
 * When you read, as an ink watch face with midnight at the top: the night half washed darker, a
 * petal for every hour as long as the chapters read in it, the busiest stretch traced in the accent
 * outside. The hand sweeps round once and settles on your busiest hour, shown in the middle; drag
 * round the face to see any other hour.
 */
@Composable
private fun Hours(hours: YearInReview.Hours, sourceChapters: Int?, sourceName: String?, palette: Palette) {
    val grow = remember { Animatable(0f) }
    val hand = remember { Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    val most = hours.byHour.maxOrNull()?.coerceAtLeast(1) ?: 1
    val busiest = hours.byHour.indices.maxByOrNull { hours.byHour[it] } ?: hours.peakStart
    var picked by remember { mutableStateOf<Int?>(null) }
    val shown = picked ?: busiest
    val labelColor = palette.dim.toArgb()
    LaunchedEffect(Unit) {
        launch { grow.animateTo(1f, tween(1500, delayMillis = 200, easing = Motion.EmphasizedDecelerate)) }
        // Its own coroutine: a drag takes the hand over mid-sweep without stopping the petals.
        launch {
            delay(500)
            hand.animateTo(360f + busiest * 15f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessVeryLow))
        }
    }
    LaunchedEffect(picked) {
        val hour = picked ?: return@LaunchedEffect
        // The short way round from wherever the hand is.
        var target = hour * 15f
        while (target - hand.value > 180f) target -= 360f
        while (hand.value - target > 180f) target += 360f
        hand.animateTo(target, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow))
    }
    val title = when {
        hours.night -> MR.strings.wr_hours_owl
        hours.peakStart in 5..10 -> MR.strings.wr_hours_morning
        hours.peakStart in 11..15 -> MR.strings.wr_hours_afternoon
        else -> MR.strings.wr_hours_evening
    }
    Page {
        Text(stringResource(MR.strings.wr_hours_kicker), fontSize = 15.sp, color = palette.dim, modifier = Modifier.rise(0))
        Box(Modifier.padding(top = 10.dp).size(286.dp).align(Alignment.CenterHorizontally).rise(100, distance = 10.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        fun hourAt(at: Offset): Int {
                            val degrees = Math.toDegrees(atan2((at.y - size.height / 2f).toDouble(), (at.x - size.width / 2f).toDouble())).toFloat()
                            return (((degrees + 90f + 360f) % 360f + 7.5f) / 15f).toInt() % 24
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            picked = hourAt(down.position)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                                val hour = hourAt(change.position)
                                if (hour != picked) {
                                    picked = hour
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    },
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val face = size.minDimension * 0.41f
                val inner = face * 0.42f
                val reach = face * 0.86f
                fun angle(hour: Float) = (hour * 15f - 90f) * PI.toFloat() / 180f
                fun at(hour: Float, radius: Float) = center + Offset(cos(angle(hour)), sin(angle(hour))) * radius
                // The face, its night half (18:00 to 06:00, over the top) washed darker, and the rim.
                drawCircle(palette.ink.copy(alpha = 0.04f), face, center)
                drawArc(
                    palette.ink.copy(alpha = 0.08f * grow.value),
                    180f,
                    180f,
                    true,
                    Offset(center.x - face, center.y - face),
                    Size(face * 2, face * 2),
                )
                drawCircle(palette.ink.copy(alpha = 0.22f), face, center, style = Stroke(1.5.dp.toPx()))
                for (hour in 0 until 24) {
                    val major = hour % 6 == 0
                    drawLine(
                        palette.ink.copy(alpha = if (major) 0.5f else 0.2f),
                        at(hour.toFloat(), face - (if (major) 7.dp else 4.dp).toPx()),
                        at(hour.toFloat(), face),
                        (if (major) 2.dp else 1.dp).toPx(),
                        StrokeCap.Round,
                    )
                }
                // A petal per hour, growing one after the other round the face.
                hours.byHour.forEachIndexed { hour, chapters ->
                    val local = ((grow.value * 1.5f - hour / 24f * 0.5f)).coerceIn(0f, 1f)
                    if (local <= 0f) return@forEachIndexed
                    val length = (reach - inner) * (0.06f + 0.94f * chapters / most.toFloat()) * local
                    val inPeak = (hour - hours.peakStart + 24) % 24 < 7
                    val color = when {
                        hour == shown -> palette.accent
                        inPeak -> palette.accent.copy(alpha = 0.55f)
                        else -> palette.ink.copy(alpha = 0.35f)
                    }
                    val mid = inner + length / 2f
                    drawArc(
                        color,
                        hour * 15f - 90f - 5.5f,
                        11f,
                        false,
                        Offset(center.x - mid, center.y - mid),
                        Size(mid * 2, mid * 2),
                        style = Stroke(length.coerceAtLeast(1f)),
                    )
                }
                // The busiest seven hours, traced outside the face like a brush stroke.
                val traced = face + 9.dp.toPx()
                drawArc(
                    palette.accent,
                    hours.peakStart * 15f - 90f - 5f,
                    (7 * 15f - 5f) * grow.value,
                    false,
                    Offset(center.x - traced, center.y - traced),
                    Size(traced * 2, traced * 2),
                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = labelColor
                    textSize = 12.sp.toPx()
                    textAlign = Paint.Align.CENTER
                }
                listOf(6, 18).forEach { hour ->
                    val label = at(hour.toFloat(), face + 20.dp.toPx())
                    drawContext.canvas.nativeCanvas.drawText(hour.toString(), label.x, label.y + paint.textSize / 3f, paint)
                }
                // The hand, from the hub to the petals' edge, with a drop of ink at its tip.
                val tip = center + Offset(cos((hand.value - 90f) * PI.toFloat() / 180f), sin((hand.value - 90f) * PI.toFloat() / 180f)) * (reach + 2.dp.toPx())
                val base = center + (tip - center) * (inner / (reach + 2.dp.toPx()))
                drawLine(palette.ink, base, tip, 2.5.dp.toPx(), StrokeCap.Round)
                drawCircle(palette.accent, 4.5.dp.toPx(), tip)
                drawCircle(palette.page, inner - 3.dp.toPx(), center)
            }
            Icon(
                Icons.Outlined.Bedtime,
                contentDescription = null,
                tint = palette.dim,
                modifier = Modifier.align(Alignment.TopCenter).size(16.dp),
            )
            Icon(
                Icons.Outlined.WbSunny,
                contentDescription = null,
                tint = palette.dim,
                modifier = Modifier.align(Alignment.BottomCenter).size(16.dp),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(hourLabel(shown), style = mincho(minchoFace, 24.sp, 26.sp), color = palette.ink, maxLines = 1)
                Text(
                    pluralStringResource(MR.plurals.wr_chapters, hours.byHour.getOrElse(shown) { 0 }, count(hours.byHour.getOrElse(shown) { 0 })),
                    fontSize = 11.sp,
                    color = palette.dim,
                    maxLines = 1,
                )
            }
        }
        Text(
            stringResource(MR.strings.wr_hours_scrub),
            fontSize = 12.5.sp,
            color = palette.dim,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().rise(1500),
        )
        Text(stringResource(title), style = mincho(minchoFace, 32.sp, 37.sp), color = palette.ink, modifier = Modifier.padding(top = 14.dp).rise(1300))
        val end = (hours.peakStart + 7) % 24
        Text(
            stringResource(MR.strings.wr_hours_body, hours.peakShare, hourLabel(hours.peakStart), hourLabel(end)),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = palette.dim,
            modifier = Modifier.padding(top = 8.dp).rise(1500),
        )
        if (sourceName != null && sourceChapters != null) {
            Text(
                stringResource(MR.strings.wr_hours_source, sourceName, count(sourceChapters)),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = palette.dim,
                modifier = Modifier.padding(top = 6.dp).rise(1700),
            )
        }
    }
}

@Composable
private fun hourLabel(hour: Int): String {
    val calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
    }
    return clockTime(calendar.timeInMillis)
}

/** A genre's name in the reader's language when it is one of AniList's, the source's tag otherwise. */
@Composable
private fun genreName(genre: String): String = RELEASE_GENRE_NAMES[genre]?.let { stringResource(it) } ?: genre

/**
 * The year's genres as a ranking: each on its own line, with a brush stroke as long as its share
 * of the chapters, drawn one after the other from the top. Nothing overlaps and no name is cut.
 */
@Composable
private fun Genres(genres: List<Pair<String, Int>>, chapters: Int, palette: Palette, onDone: () -> Unit) {
    val most = genres.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    LaunchedEffect(Unit) {
        delay(400L + genres.size * 220L)
        onDone()
    }
    Page {
        Text(stringResource(MR.strings.wr_genres_title), style = mincho(minchoFace, 32.sp, 37.sp), color = palette.ink, modifier = Modifier.rise(0))
        Text(stringResource(MR.strings.wr_genres_hint), fontSize = 14.sp, color = palette.dim, modifier = Modifier.padding(top = 8.dp).rise(100))
        Column(Modifier.padding(top = 26.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            genres.forEachIndexed { i, (genre, read) ->
                val grow = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(300L + i * 220L)
                    grow.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow))
                }
                val first = i == 0
                Row(Modifier.fillMaxWidth().rise(200 + i * 220), verticalAlignment = Alignment.Top) {
                    Text(
                        (i + 1).toString(),
                        style = mincho(minchoFace, if (first) 40.sp else 28.sp, if (first) 42.sp else 30.sp),
                        color = if (first) palette.accent else palette.dim,
                        modifier = Modifier.width(40.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            genreName(genre),
                            style = mincho(minchoFace, if (first) 26.sp else 20.sp, if (first) 30.sp else 24.sp),
                            color = palette.ink,
                        )
                        Canvas(Modifier.padding(top = 6.dp).fillMaxWidth().height(if (first) 14.dp else 10.dp)) {
                            val length = size.width * (0.12f + 0.88f * read / most.toFloat()) * grow.value
                            val thick = size.height
                            // A brush stroke: full at the start, thinning a little towards its tail.
                            drawRoundRect(palette.ink.copy(alpha = 0.12f), cornerRadius = CornerRadius(thick / 2f))
                            drawRoundRect(
                                if (first) palette.accent else palette.ink,
                                size = Size(length.coerceAtLeast(thick), thick),
                                cornerRadius = CornerRadius(thick / 2f),
                            )
                        }
                        val share = if (chapters > 0) (read * 100f / chapters).roundToInt() else 0
                        Text(
                            stringResource(
                                MR.strings.wr_genres_detail,
                                pluralStringResource(MR.plurals.wr_chapters, read, count(read)),
                                share,
                            ),
                            fontSize = 12.5.sp,
                            color = palette.dim,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun traitsOf(review: YearInReview) = buildList {
    if ((review.marathon?.chapters ?: 0) >= 30) add(MR.strings.wr_trait_marathon)
    if (review.hours?.night == true) add(MR.strings.wr_trait_night)
    if ((review.sameDay?.percent ?: 0) >= 40) add(MR.strings.wr_trait_punctual)
    if ((review.faithful?.monthsRead ?: 0) >= 8) add(MR.strings.wr_trait_faithful)
    if ((review.newSeries?.added ?: 0) >= 10) add(MR.strings.wr_trait_explorer)
    if ((review.pace?.averageMs ?: Long.MAX_VALUE) < 4 * MINUTE) add(MR.strings.wr_trait_fast)
    if (review.streak >= 7) add(MR.strings.wr_trait_steady)
}.take(3)

private fun personaName(persona: YearInReview.Persona) = when (persona) {
    YearInReview.Persona.MARATHONER -> MR.strings.wr_persona_marathoner
    YearInReview.Persona.OWL -> MR.strings.wr_persona_owl
    YearInReview.Persona.FIRST_IN_LINE -> MR.strings.wr_persona_first
    YearInReview.Persona.FAITHFUL -> MR.strings.wr_persona_faithful
    YearInReview.Persona.EXPLORER -> MR.strings.wr_persona_explorer
    YearInReview.Persona.SPRINTER -> MR.strings.wr_persona_sprinter
    YearInReview.Persona.STEADY -> MR.strings.wr_persona_steady
}

private fun personaLine(persona: YearInReview.Persona) = when (persona) {
    YearInReview.Persona.MARATHONER -> MR.strings.wr_persona_marathoner_line
    YearInReview.Persona.OWL -> MR.strings.wr_persona_owl_line
    YearInReview.Persona.FIRST_IN_LINE -> MR.strings.wr_persona_first_line
    YearInReview.Persona.FAITHFUL -> MR.strings.wr_persona_faithful_line
    YearInReview.Persona.EXPLORER -> MR.strings.wr_persona_explorer_line
    YearInReview.Persona.SPRINTER -> MR.strings.wr_persona_sprinter_line
    YearInReview.Persona.STEADY -> MR.strings.wr_persona_steady_line
}

/** The kanji a reader type is stamped with, and what it says. */
private fun personaSeal(persona: YearInReview.Persona) = when (persona) {
    YearInReview.Persona.MARATHONER -> "走" to MR.strings.wr_seal_hashiru
    YearInReview.Persona.OWL -> "夜" to MR.strings.wr_seal_yoru
    YearInReview.Persona.FIRST_IN_LINE -> "先" to MR.strings.wr_seal_saki
    YearInReview.Persona.FAITHFUL -> "忠" to MR.strings.wr_seal_chu
    YearInReview.Persona.EXPLORER -> "探" to MR.strings.wr_seal_saguru
    YearInReview.Persona.SPRINTER -> "速" to MR.strings.wr_seal_hayai
    YearInReview.Persona.STEADY -> "常" to MR.strings.wr_seal_tsune
}

/**
 * A scratch card: the reader type waits under a coat of ink in the accent colour, with a sheen
 * running over it. The finger scratches the coat away where it passes, with a light tick now and
 * then; once most of it is gone the rest washes off, the seal is stamped and the name, what the
 * seal means and the traits that led there follow one after the other.
 */
@Composable
private fun Persona(review: YearInReview, palette: Palette, onDone: () -> Unit) {
    var revealed by remember { mutableStateOf(false) }
    val coat = remember { Animatable(1f) }
    val haptics = LocalHapticFeedback.current
    val (kanji, meaning) = personaSeal(review.persona)
    val scratch = remember { Path() }
    // Bumped on every stroke, so the coat redraws: the path itself is not observed.
    var strokes by remember { mutableIntStateOf(0) }
    val cleared = remember { BooleanArray(SCRATCH_COLUMNS * SCRATCH_ROWS) }
    val hint = stringResource(MR.strings.wr_persona_scratch)
    val hintColor = CARD_INK.copy(alpha = 0.55f).toArgb()
    val sheen by rememberInfiniteTransition(label = "sheen")
        .animateFloat(-0.6f, 1.6f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "sheen")
    val streaks = remember(review.year) {
        val random = Random(review.year)
        List(14) { floatArrayOf(random.nextFloat(), random.nextFloat(), 0.25f + random.nextFloat() * 0.5f, random.nextFloat() * 0.5f - 0.25f) }
    }
    LaunchedEffect(revealed) {
        if (revealed) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            coat.animateTo(0f, tween(520, easing = Motion.EmphasizedDecelerate))
        }
    }
    Page {
        Text(stringResource(MR.strings.wr_persona_kicker), fontSize = 15.sp, color = palette.dim, modifier = Modifier.rise(0))
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
            if (revealed) {
                InkSplash(palette.accent, Modifier.size(340.dp), seed = review.persona.ordinal + review.year, delayMs = 60)
            }
            Box(
                Modifier
                    .size(width = 290.dp, height = 214.dp)
                    .rise(200, distance = 14.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(CARD_INK),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        BrushEnso(palette.accent.copy(alpha = 0.45f), 118.dp, delayMs = 0)
                        Text(kanji, style = mincho(minchoFace, 56.sp, 60.sp), color = palette.accent)
                    }
                    Text(
                        stringResource(personaName(review.persona)),
                        style = mincho(minchoFace, 28.sp, 32.sp),
                        color = CARD_TEXT,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (coat.value > 0f) {
                    Canvas(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                // Its own layer, so clearing the scratched path shows the card underneath.
                                compositingStrategy = CompositingStrategy.Offscreen
                                alpha = coat.value
                            }
                            .pointerInput(Unit) {
                                val brush = SCRATCH_WIDTH.toPx() / 2f
                                fun mark(at: Offset): Int {
                                    var fresh = 0
                                    for (row in 0 until SCRATCH_ROWS) {
                                        for (column in 0 until SCRATCH_COLUMNS) {
                                            val cell = row * SCRATCH_COLUMNS + column
                                            if (cleared[cell]) continue
                                            val x = (column + 0.5f) * size.width / SCRATCH_COLUMNS
                                            val y = (row + 0.5f) * size.height / SCRATCH_ROWS
                                            if ((x - at.x) * (x - at.x) + (y - at.y) * (y - at.y) <= brush * brush) {
                                                cleared[cell] = true
                                                fresh++
                                            }
                                        }
                                    }
                                    return fresh
                                }
                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    down.consume()
                                    if (revealed) return@awaitEachGesture
                                    var last = down.position
                                    scratch.moveTo(last.x, last.y)
                                    scratch.lineTo(last.x + 0.5f, last.y)
                                    var sinceTick = mark(last)
                                    strokes++
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        change.consume()
                                        if (!change.pressed) break
                                        val at = change.position
                                        scratch.lineTo(at.x, at.y)
                                        // Marks along the segment, so a quick swipe clears what it crossed.
                                        val steps = ((at - last).getDistance() / (brush / 2f)).toInt().coerceAtLeast(1)
                                        for (step in 1..steps) sinceTick += mark(last + (at - last) * (step / steps.toFloat()))
                                        last = at
                                        strokes++
                                        if (sinceTick >= 4) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            sinceTick = 0
                                        }
                                        if (!revealed && cleared.count { it } >= cleared.size * SCRATCH_ENOUGH) {
                                            revealed = true
                                            onDone()
                                        }
                                    }
                                }
                            },
                    ) {
                        if (strokes < 0) return@Canvas
                        drawRect(palette.accent)
                        // The coat's grain: soft brush strokes in the ink, so it reads as painted.
                        streaks.forEach { (x, y, length, tilt) ->
                            val from = Offset(x * size.width, y * size.height)
                            drawLine(
                                CARD_INK.copy(alpha = 0.07f),
                                from,
                                from + Offset(length * size.width, tilt * size.height),
                                strokeWidth = 14.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                        val band = size.width * 0.35f
                        val at = sheen * size.width
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                                start = Offset(at - band, 0f),
                                end = Offset(at, size.height),
                            ),
                        )
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = hintColor
                            textSize = 15.sp.toPx()
                            textAlign = Paint.Align.CENTER
                        }
                        drawCircle(
                            CARD_INK.copy(alpha = 0.35f),
                            radius = 34.dp.toPx(),
                            center = Offset(size.width / 2f, size.height / 2f - 14.dp.toPx()),
                            style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * density, 7f * density))),
                        )
                        paint.textSize = 30.sp.toPx()
                        drawContext.canvas.nativeCanvas.drawText("?", size.width / 2f, size.height / 2f - 3.dp.toPx(), paint)
                        paint.textSize = 15.sp.toPx()
                        drawContext.canvas.nativeCanvas.drawText(hint, size.width / 2f, size.height / 2f + 44.dp.toPx(), paint)
                        drawPath(
                            scratch,
                            Color.Black,
                            style = Stroke(SCRATCH_WIDTH.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            blendMode = BlendMode.Clear,
                        )
                    }
                }
            }
        }
        if (revealed) {
            Text(
                stringResource(meaning),
                fontSize = 13.5.sp,
                color = palette.accent,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).rise(300),
            )
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                traitsOf(review).forEachIndexed { i, trait ->
                    Text(
                        stringResource(trait),
                        fontSize = 13.5.sp,
                        color = palette.ink,
                        modifier = Modifier
                            .rise(500 + i * 140, distance = 8.dp)
                            .border(1.5.dp, palette.ink.copy(alpha = 0.3f), RoundedCornerShape(17.dp))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
            Text(
                stringResource(personaLine(review.persona)),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = palette.dim,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp).rise(950),
            )
        }
    }
}

private const val SCRATCH_COLUMNS = 10
private const val SCRATCH_ROWS = 8
private const val SCRATCH_ENOUGH = 0.55f
private val SCRATCH_WIDTH = 46.dp

/**
 * The share cards, one per page: who you were as a reader, your top five with their covers, and the
 * year in numbers. Each records its own layer, so Share sends the card that is on screen.
 */
@Composable
private fun Summary(
    review: YearInReview,
    manga: Map<Long, Manga>,
    palette: Palette,
    onDone: () -> Unit,
    onRestart: () -> Unit,
    onShare: (ImageBitmap) -> Unit,
) {
    LaunchedEffect(Unit) { onDone() }
    val layers = List(SHARE_CARDS) { rememberGraphicsLayer() }
    val pager = rememberPagerState(pageCount = { SHARE_CARDS })
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Text(
            stringResource(MR.strings.wr_share_title),
            style = mincho(minchoFace, 30.sp, 35.sp),
            color = palette.ink,
            modifier = Modifier.padding(horizontal = 28.dp).rise(0),
        )
        Text(
            stringResource(MR.strings.wr_share_hint),
            fontSize = 14.sp,
            color = palette.dim,
            modifier = Modifier.padding(horizontal = 28.dp).padding(top = 6.dp).rise(100),
        )
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 40.dp),
            pageSpacing = 12.dp,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(top = 18.dp).fillMaxWidth().weight(1f).rise(200),
        ) { page ->
            // As tall as the page lets it be, in a story card's shape: on a short screen it shrinks
            // instead of pushing the buttons off.
            val recorded = Modifier
                .fillMaxHeight()
                .aspectRatio(0.62f, matchHeightConstraintsFirst = true)
                .graphicsLayer {
                    val away = (pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                    val near = 1f - kotlin.math.abs(away)
                    scaleX = 0.9f + 0.1f * near
                    scaleY = 0.9f + 0.1f * near
                    alpha = 0.6f + 0.4f * near
                }
                .drawWithContent {
                    layers[page].record { this@drawWithContent.drawContent() }
                    drawLayer(layers[page])
                }
                .clip(RoundedCornerShape(26.dp))
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                when (page) {
                    0 -> PersonaCard(review, palette, recorded)
                    1 -> TopCard(review, manga, palette, recorded)
                    else -> NumbersCard(review, palette, recorded)
                }
            }
        }
        Row(
            Modifier.padding(top = 12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            repeat(SHARE_CARDS) { i ->
                val wide by animateFloatAsState(if (pager.currentPage == i) 1f else 0f, tween(220), label = "dot")
                Box(
                    Modifier
                        .height(7.dp)
                        .width(7.dp + 14.dp * wide)
                        .clip(CircleShape)
                        .background(if (pager.currentPage == i) palette.accent else palette.ink.copy(alpha = 0.25f)),
                )
            }
        }
        Row(Modifier.padding(horizontal = 28.dp).padding(top = 16.dp, bottom = 20.dp).fillMaxWidth().rise(700), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(palette.accent)
                    .clickable { scope.launch { runCatching { layers[pager.currentPage].toImageBitmap() }.getOrNull()?.let(onShare) } },
            ) {
                Text(stringResource(MR.strings.share), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = palette.page)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .border(1.5.dp, palette.ink.copy(alpha = 0.3f), RoundedCornerShape(25.dp))
                    .clickable(onClick = onRestart),
            ) {
                Text(stringResource(MR.strings.wr_again), fontSize = 15.sp, color = palette.ink)
            }
        }
    }
}

private const val SHARE_CARDS = 3

/** The card on the theme's paper: the page's ink as paper, the page's colour as text. */
@Composable
private fun PersonaCard(review: YearInReview, palette: Palette, modifier: Modifier) {
    val paper = palette.ink
    val text = palette.page
    val (kanji, meaning) = personaSeal(review.persona)
    Column(modifier.background(paper).padding(22.dp)) {
        Text(stringResource(MR.strings.wr_card_brand, review.year), style = mincho(minchoFace, 15.sp), color = text.copy(alpha = 0.75f))
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BrushEnso(palette.accent, 190.dp, Modifier, delayMs = 100)
            Text(kanji, style = mincho(minchoFace, 92.sp, 96.sp), color = text)
        }
        Spacer(Modifier.weight(1f))
        Text(stringResource(MR.strings.wr_persona_kicker), fontSize = 13.sp, color = text.copy(alpha = 0.65f))
        Text(stringResource(personaName(review.persona)), style = mincho(minchoFace, 34.sp, 38.sp), color = text, modifier = Modifier.padding(top = 2.dp))
        Text(stringResource(meaning), fontSize = 12.5.sp, color = palette.accent, modifier = Modifier.padding(top = 4.dp))
        Text(
            stringResource(personaLine(review.persona)),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = text.copy(alpha = 0.8f),
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** Dark card with the top five, the first one's cover across the top. */
@Composable
private fun TopCard(review: YearInReview, manga: Map<Long, Manga>, palette: Palette, modifier: Modifier) {
    val first = review.top.firstOrNull()
    Column(modifier.background(CARD_INK)) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (first != null) {
                MangaCover(data = manga[first.mangaId], shape = RoundedCornerShape(0.dp), modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to CARD_INK)))
            Text(
                stringResource(MR.strings.wr_card_brand, review.year),
                style = mincho(minchoFace, 15.sp),
                color = CARD_TEXT,
                modifier = Modifier.padding(18.dp),
            )
            Text(
                stringResource(MR.strings.wr_card_top_title),
                style = mincho(minchoFace, 30.sp, 34.sp),
                color = CARD_TEXT,
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp),
            )
        }
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp)) {
            review.top.take(5).forEachIndexed { i, series ->
                Row(Modifier.padding(top = if (i == 0) 0.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        (i + 1).toString(),
                        style = mincho(minchoFace, 22.sp),
                        color = if (i == 0) palette.accent else CARD_TEXT.copy(alpha = 0.6f),
                        modifier = Modifier.width(28.dp),
                    )
                    Text(series.title, fontSize = 15.sp, color = CARD_TEXT, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(count(series.chapters), fontSize = 13.sp, color = CARD_TEXT.copy(alpha = 0.6f), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

/** The year in numbers on the accent colour, the hours big enough to read across a room. */
@Composable
private fun NumbersCard(review: YearInReview, palette: Palette, modifier: Modifier) {
    val text = palette.page
    val dash = stringResource(MR.strings.wr_none)
    val stats = listOf(
        stringResource(MR.strings.wr_stat_chapters) to count(review.chapters),
        stringResource(MR.strings.wr_stat_series) to count(review.seriesRead),
        stringResource(MR.strings.wr_stat_marathon) to (review.marathon?.let { pluralStringResource(MR.plurals.wr_chapters, it.chapters, count(it.chapters)) } ?: dash),
        stringResource(MR.strings.wr_stat_streak) to pluralStringResource(MR.plurals.wr_days, review.streak, review.streak),
        stringResource(MR.strings.wr_stat_genre) to (review.genres.firstOrNull()?.first?.let { genreName(it) } ?: dash),
        stringResource(MR.strings.wr_stat_type) to stringResource(personaName(review.persona)),
    )
    Column(modifier.background(palette.accent).padding(22.dp)) {
        Text(stringResource(MR.strings.wr_card_brand, review.year), style = mincho(minchoFace, 15.sp), color = text.copy(alpha = 0.8f))
        Text(
            count(review.totalMs / HOUR),
            style = mincho(minchoFace, 96.sp, 96.sp),
            color = text,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(stringResource(MR.strings.wr_card_hours_caption), fontSize = 15.sp, color = text, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.weight(1f))
        stats.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.padding(top = if (row == 0) 0.dp else 14.dp).fillMaxWidth()) {
                pair.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label.uppercase(), fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold, color = text.copy(alpha = 0.7f))
                        Text(value, style = mincho(minchoFace, 19.sp), color = text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}

/**
 * The booster pack: it floats sealed, with depth and a foil sheen that follows it; drag to tilt it
 * in your hand. A tap spins it, rips the top off along a torn edge and the cards rise out of it.
 */
@Composable
private fun Booster(year: Int, picks: List<BoosterPick>?, palette: Palette, onDone: () -> Unit, onOpenRelease: (Release) -> Unit) {
    var opened by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    val spin = remember { Animatable(0f) }
    val tear = remember { Animatable(0f) }
    val tiltX = remember { Animatable(0f) }
    val tiltY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val idle = rememberInfiniteTransition(label = "pack")
    val sway by idle.animateFloat(-9f, 9f, infiniteRepeatable(tween(2000, easing = Motion.Standard), RepeatMode.Reverse), label = "sway")
    val bob by idle.animateFloat(-5f, 5f, infiniteRepeatable(tween(1600, easing = Motion.Standard), RepeatMode.Reverse), label = "bob")
    val swayWeight by animateFloatAsState(if (holding || opening) 0f else 1f, tween(300), label = "swayWeight")
    // The 3D pack, cel shaded like a manga panel; the 2D one stands in until it draws, or for good
    // on a device that can't.
    val context = LocalContext.current
    val model = remember { if (hasBoosterModel(context)) BoosterModelState() else null }
    val use3d = model != null && !model.failed
    val show3d = use3d && model?.ready == true
    var torn3d by remember { mutableStateOf<ImageBitmap?>(null) }
    // A tap while the picks are still on their way is kept, and the pack opens as soon as they land.
    var queued by remember { mutableStateOf(false) }
    fun open() {
        if (opening) return
        if (picks == null) {
            if (!queued) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            queued = true
            return
        }
        opening = true
        scope.launch {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            spin.animateTo(1f, tween(900, easing = Motion.EmphasizedDecelerate))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            // The 3D pack tears as a picture of itself, along the same ragged edge as the 2D one.
            model?.takeIf { it.ready && !it.failed }?.let { torn3d = it.snapshot() }
            opened = true
            onDone()
            tear.animateTo(1f, tween(700, easing = Motion.Standard))
        }
    }
    LaunchedEffect(picks) { if (picks != null && queued) open() }
    Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Column(Modifier.padding(horizontal = 28.dp)) {
            Kicker(stringResource(MR.strings.wr_booster_kicker, year + 1), palette.accent)
            Text(stringResource(MR.strings.wr_booster_title), style = mincho(minchoFace, 32.sp, 37.sp), color = palette.ink, modifier = Modifier.padding(top = 10.dp).rise(100))
            Text(stringResource(MR.strings.wr_booster_body), fontSize = 15.sp, lineHeight = 22.sp, color = palette.dim, modifier = Modifier.padding(top = 8.dp).rise(200))
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            if (opened && picks != null) {
                LazyRow(
                    modifier = Modifier.padding(top = 26.dp),
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(picks, key = { _, pick -> pick.release.key }) { i, pick ->
                        BoosterCard(pick, palette, Modifier.dealt(i), onOpenRelease)
                    }
                }
            }
            if (tear.value < 1f) {
                val turn = spin.value * 360f + sway * swayWeight + tiltY.value
                Box(
                    Modifier
                        .padding(top = 30.dp)
                        .width(200.dp)
                        .height(290.dp)
                        .rise(300)
                        .graphicsLayer {
                            cameraDistance = 12f * density
                            // The 3D pack turns inside its own view; only the 2D one is turned here.
                            rotationY = if (show3d) 0f else turn
                            rotationX = if (show3d) 0f else tiltX.value + bob * 0.4f * swayWeight
                            val pop = sin(spin.value * PI.toFloat())
                            scaleX = 1f + 0.12f * pop
                            scaleY = 1f + 0.12f * pop
                            // Once torn, the empty pack drops away below the cards.
                            alpha = 1f - tear.value * tear.value
                            translationY = (bob * swayWeight + tear.value * 160f) * density
                        }
                        .pointerInput(picks) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                if (opening) return@awaitEachGesture
                                holding = true
                                var travelled = 0f
                                var last = down.position
                                while (true) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                    val step = change.position - last
                                    last = change.position
                                    travelled += step.getDistance()
                                    scope.launch {
                                        tiltY.snapTo((tiltY.value + step.x / density * 0.4f).coerceIn(-35f, 35f))
                                        tiltX.snapTo((tiltX.value - step.y / density * 0.3f).coerceIn(-22f, 22f))
                                    }
                                }
                                holding = false
                                scope.launch { tiltY.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow)) }
                                scope.launch { tiltX.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow)) }
                                if (travelled < viewConfiguration.touchSlop) open()
                            }
                        },
                ) {
                    val shot = torn3d
                    if (use3d && shot != null) {
                        TornPack(shot, model!!.packBounds, tear.value, Modifier.requiredSize(BOOSTER_VIEW_WIDTH, BOOSTER_VIEW_HEIGHT))
                    } else {
                        if (use3d) {
                            val facing = ((turn % 360f) + 540f) % 360f - 180f
                            BoosterModel(
                                state = model!!,
                                turn = turn,
                                tilt = tiltX.value + bob * 0.4f * swayWeight,
                                sheen = 0.3f - facing / 90f * 0.6f,
                                modifier = Modifier
                                    .requiredSize(BOOSTER_VIEW_WIDTH, BOOSTER_VIEW_HEIGHT)
                                    .graphicsLayer { alpha = if (model.ready) 1f else 0f },
                            )
                        }
                        if (!show3d) BoosterPack(year + 1, palette, torn = tear.value, turn = turn, loading = picks == null)
                    }
                }
            }
        }
        if (!opened) {
            Text(
                stringResource(if (picks == null) MR.strings.wr_booster_loading else MR.strings.wr_booster_open),
                fontSize = 14.sp,
                color = palette.accent,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 40.dp).rise(500),
            )
        }
    }
}

/** A booster card's cover; the covers are fetched ahead at this size (see YearInReviewController). */
internal val BOOSTER_CARD_WIDTH = 168.dp
internal val BOOSTER_CARD_HEIGHT = 240.dp

/** The 3D pack's view: a little larger than the pack's box, so it has room to turn and tilt. */
private val BOOSTER_VIEW_WIDTH = 260.dp
private val BOOSTER_VIEW_HEIGHT = 330.dp

/** Where the 3D pack tears, down from its top: just under the crimped band. */
private const val BOOSTER_TEAR_LINE = 0.13f

/**
 * The opened 3D pack, from a picture of it: the body stays (and drops with its box) while the
 * strip above the ragged tear line lifts, turns and flies off, as on the 2D pack.
 */
@Composable
private fun TornPack(shot: ImageBitmap, bounds: Rect, torn: Float, modifier: Modifier) {
    val ragged = with(LocalDensity.current) { 7.dp.toPx() }
    fun DrawScope.piece(below: Boolean) {
        clipPath(tornPiece(size, bounds, ragged, below)) {
            drawImage(shot, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        }
    }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) { piece(below = true) }
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(bounds.right, bounds.top + bounds.height * BOOSTER_TEAR_LINE)
                    translationY = -torn * 110f * density
                    translationX = torn * 60f * density
                    rotationZ = torn * 32f
                    alpha = 1f - torn
                },
        ) { piece(below = false) }
    }
}

/** One side of the 3D pack's tear: [below] the ragged line (the body) or above it (the strip). */
private fun tornPiece(size: Size, bounds: Rect, ragged: Float, below: Boolean): Path {
    val y = size.height * (bounds.top + bounds.height * BOOSTER_TEAR_LINE)
    val left = size.width * bounds.left
    val right = size.width * bounds.right
    val steps = TORN_POINTS * 2
    val edge = List(steps + 1) { i ->
        val t = i / steps.toFloat()
        Offset(left + (right - left) * t, y + tornDepth(t) * ragged)
    }
    return Path().apply {
        if (below) {
            moveTo(0f, edge.first().y)
            edge.forEach { lineTo(it.x, it.y) }
            lineTo(size.width, edge.last().y)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
        } else {
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, edge.last().y)
            edge.asReversed().forEach { lineTo(it.x, it.y) }
            lineTo(0f, edge.first().y)
        }
        close()
    }
}

/** How deep a pack's torn edge runs at [x] (0 to 1) across it: one ragged line both halves share. */
private fun tornDepth(x: Float): Float {
    val random = Random(7)
    val points = List(TORN_POINTS + 1) { random.nextFloat() }
    val at = x.coerceIn(0f, 1f) * TORN_POINTS
    val i = at.toInt().coerceAtMost(TORN_POINTS - 1)
    return points[i] + (points[i + 1] - points[i]) * (at - i)
}

/**
 * One piece of the pack: crimped teeth along its top and/or bottom, or the torn edge where the
 * strip comes off ([tornTop] for the body, [tornBottom] for the strip, both [tear] deep).
 */
private fun packShape(teeth: Float, crimpTop: Boolean, crimpBottom: Boolean, tornTop: Boolean, tornBottom: Boolean, tear: Float) =
    GenericShape { size, _ ->
        val count = (size.width / teeth).toInt().coerceAtLeast(4)
        val step = size.width / count
        val depth = teeth * 0.7f
        // Top edge, left to right.
        moveTo(0f, if (crimpTop) depth else if (tornTop) tornDepth(0f) * tear else 0f)
        when {
            crimpTop -> for (i in 0 until count) {
                lineTo(i * step + step / 2f, 0f)
                lineTo((i + 1) * step, depth)
            }
            tornTop -> for (i in 1..TORN_POINTS * 2) {
                val x = i / (TORN_POINTS * 2f)
                lineTo(x * size.width, tornDepth(x) * tear)
            }
            else -> lineTo(size.width, 0f)
        }
        // Bottom edge, right to left.
        val bottom = size.height
        lineTo(size.width, if (crimpBottom) bottom - depth else if (tornBottom) bottom - tear + tornDepth(1f) * tear else bottom)
        when {
            crimpBottom -> for (i in count downTo 1) {
                lineTo(i * step - step / 2f, bottom)
                lineTo((i - 1) * step, bottom - depth)
            }
            tornBottom -> for (i in TORN_POINTS * 2 - 1 downTo 0) {
                val x = i / (TORN_POINTS * 2f)
                lineTo(x * size.width, bottom - tear + tornDepth(x) * tear)
            }
            else -> lineTo(0f, bottom)
        }
        close()
    }

/**
 * The pack: foil in the accent colour with crimped ends, a side that shows as it turns, a sheen
 * that slides with the angle and a strip across the top that rips off along a ragged edge.
 */
@Composable
private fun BoosterPack(nextYear: Int, palette: Palette, torn: Float, turn: Float, loading: Boolean) {
    val density = LocalDensity.current
    val teeth = with(density) { 7.dp.toPx() }
    val ragged = with(density) { 7.dp.toPx() }
    val strip = 40.dp
    // The angle as -180..180, for the side and the sheen.
    val facing = ((turn % 360f) + 540f) % 360f - 180f
    val side = lerp(palette.accent, CARD_INK, 0.45f)
    val bodyShape = remember(teeth, ragged) { packShape(teeth, crimpTop = false, crimpBottom = true, tornTop = true, tornBottom = false, tear = ragged) }
    val stripShape = remember(teeth, ragged) { packShape(teeth, crimpTop = true, crimpBottom = false, tornTop = false, tornBottom = true, tear = ragged) }
    val wholeShape = remember(teeth) { packShape(teeth, crimpTop = true, crimpBottom = true, tornTop = false, tornBottom = false, tear = 0f) }
    fun DrawScope.foil(fullHeight: Float, top: Float) {
        drawRect(
            Brush.linearGradient(
                listOf(palette.accent, lerp(palette.accent, Color.White, 0.18f), palette.accent, lerp(palette.accent, CARD_INK, 0.2f)),
                start = Offset(0f, -top),
                end = Offset(size.width, fullHeight - top),
            ),
        )
        val center = size.width * (0.5f - facing / 70f)
        val band = size.width * 0.32f
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent),
                start = Offset(center - band, -top),
                end = Offset(center + band, fullHeight - top),
            ),
        )
    }
    Box(Modifier.fillMaxSize()) {
        // The pack's thickness: a darker slab that shows on the side it turns away from.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = (-facing / 30f).coerceIn(-1f, 1f) * 7.dp.toPx()
                    translationY = 4.dp.toPx()
                    alpha = 1f - torn
                }
                .clip(wholeShape)
                .background(side),
        )
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val fullHeight = constraints.maxHeight.toFloat()
            val stripPx = with(density) { strip.toPx() }
            Column(
                Modifier
                    .padding(top = strip - 4.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .clip(bodyShape)
                    .drawWithContent {
                        foil(fullHeight, stripPx - 4.dp.toPx())
                        // The crimp's ridges along the bottom.
                        for (i in 1..4) {
                            val y = size.height - teeth - i * 3.dp.toPx()
                            drawLine(CARD_INK.copy(alpha = 0.12f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        }
                        drawContent()
                    }
                    .padding(top = 14.dp, start = 16.dp, end = 16.dp, bottom = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(MR.strings.wr_card_brand, nextYear), style = mincho(minchoFace, 16.sp), color = palette.page)
                Spacer(Modifier.weight(1f))
                Box(contentAlignment = Alignment.Center) {
                    BrushEnso(palette.page, 104.dp, Modifier, delayMs = 400)
                    if (loading) {
                        InkBrushLoading(color = palette.page, size = 40.dp)
                    } else {
                        Text("福", style = mincho(minchoFace, 52.sp, 56.sp), color = palette.page)
                    }
                }
                Text(
                    stringResource(MR.strings.wr_seal_fuku),
                    fontSize = 11.5.sp,
                    color = palette.page.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(stringResource(MR.strings.wr_booster_pack), fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold, color = palette.page)
            }
            // The strip that rips off: it lifts, turns and flies away as the pack opens.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(strip + 3.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(1f, 1f)
                        translationY = -torn * 110f * density.density
                        translationX = torn * 60f * density.density
                        rotationZ = torn * 32f
                        alpha = 1f - torn
                    }
                    .clip(stripShape)
                    .drawBehind {
                        foil(fullHeight, 0f)
                        for (i in 1..4) {
                            val y = teeth + i * 3.dp.toPx()
                            drawLine(CARD_INK.copy(alpha = 0.12f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        }
                        // The perforation to tear along.
                        val dash = 5.dp.toPx()
                        drawLine(
                            palette.page.copy(alpha = 0.6f),
                            Offset(0f, size.height - ragged - 2.dp.toPx()),
                            Offset(size.width, size.height - ragged - 2.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
                        )
                    },
            )
        }
    }
}

private const val TORN_POINTS = 12

/** A card rising out of the opened pack: up from below, turned, then fanned into its place. */
private fun Modifier.dealt(index: Int): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(120L + index * 110L)
        progress.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        val p = progress.value
        translationY = (1f - p) * 240f * density
        translationX = (1f - p) * -30f * index * density
        rotationZ = (1f - p) * (if (index % 2 == 0) -14f else 14f)
        rotationY = (1f - p) * 70f
        cameraDistance = 12f * density
        scaleX = 0.72f + 0.28f * p
        scaleY = 0.72f + 0.28f * p
        alpha = (p * 1.6f).coerceIn(0f, 1f)
    }
}

@Composable
private fun BoosterCard(pick: BoosterPick, palette: Palette, modifier: Modifier, onOpen: (Release) -> Unit) {
    val release = pick.release
    val context = LocalContext.current
    Column(modifier.width(BOOSTER_CARD_WIDTH).clip(RoundedCornerShape(16.dp)).clickable { onOpen(release) }) {
        Box {
            AsyncImage(
                model = release.cover,
                contentDescription = release.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(BOOSTER_CARD_WIDTH).height(BOOSTER_CARD_HEIGHT).clip(RoundedCornerShape(16.dp)).background(palette.ink.copy(alpha = 0.12f)),
            )
            release.type?.let { type ->
                Text(
                    type.replaceFirstChar { it.titlecase() },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.page,
                    modifier = Modifier
                        .padding(8.dp)
                        .rotate(-6f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.accent)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            release.title,
            style = mincho(minchoFace, 17.sp, 21.sp),
            color = palette.ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            pick.because?.let { stringResource(MR.strings.wr_booster_because, it) } ?: stringResource(MR.strings.wr_booster_your_genres),
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            color = palette.dim,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        // The genres it shares with what you read, the reason it was picked.
        val genres = pick.shared.ifEmpty { release.genres }.take(3)
        if (genres.isNotEmpty()) {
            Text(
                genres.joinToString(" · ") { genre -> RELEASE_GENRE_NAMES[genre]?.let { context.getString(it) } ?: genre },
                fontSize = 12.sp,
                color = palette.accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
        }
    }
}
