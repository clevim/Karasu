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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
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

/** 6h12, the way a clock would say a long stretch. */
private fun hoursMinutes(ms: Long): String = String.format(Locale.getDefault(), "%dh%02d", ms / HOUR, (ms % HOUR) / MINUTE)

/** 3min40, for the time one chapter takes. */
private fun minutesSeconds(ms: Long): String = String.format(Locale.getDefault(), "%dmin%02d", ms / MINUTE, (ms % MINUTE) / 1000)

@Composable
private fun shortWait(ms: Long): String = when {
    ms < HOUR -> stringResource(MR.strings.wr_minutes, max(1L, ms / MINUTE).toInt())
    ms < 2 * DAY -> hoursMinutes(ms)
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
            Kind.NEW_SERIES -> review.newSeries?.let { NewSeries(it, palette) }
            Kind.HOURS -> review.hours?.let { Hours(it, review.topSource?.second, sourceName, palette) }
            Kind.GENRES -> Genres(review.genres, palette, onDone)
            Kind.PERSONA -> Persona(review, palette, onDone)
            Kind.SUMMARY -> Summary(review, palette, onDone, onRestart, onShare)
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
        Text(text, style = mincho(minchoFace, (size.value * 0.4f).sp), color = color)
    }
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
    Box(Modifier.fillMaxSize()) {
        Page {
            Kicker(stringResource(MR.strings.wr_marathon_kicker), palette.accent)
            Text(
                stringResource(MR.strings.wr_marathon_title, marathon.title, chapterLabel(marathon.from), chapterLabel(marathon.to)),
                style = mincho(minchoFace, 34.sp, 39.sp),
                color = palette.ink,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp, end = 70.dp).rise(100),
            )
            Row(Modifier.padding(top = 18.dp).rise(300), verticalAlignment = Alignment.Bottom) {
                Text(count(marathon.days), style = mincho(minchoFace, 88.sp, 88.sp), color = palette.accent)
                Text(
                    pluralStringResource(MR.plurals.wr_days_word, marathon.days),
                    style = mincho(minchoFace, 28.sp),
                    color = palette.ink,
                    modifier = Modifier.padding(start = 10.dp, bottom = 12.dp),
                )
            }
            Row(Modifier.padding(top = 20.dp).fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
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
                modifier = Modifier.padding(top = 22.dp).rise(1800),
            )
        }
        Seal("完", palette.accent, 2100, Modifier.align(Alignment.TopEnd).padding(top = 120.dp, end = 26.dp))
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
    Box(modifier.fillMaxWidth().height((12 + 110 * fraction).dp)) {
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
                Text(hoursMinutes(length), style = mincho(minchoFace, 50.sp), color = palette.ink)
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

@Composable
private fun Top(top: List<YearInReview.TopSeries>, manga: Map<Long, Manga>, palette: Palette, onDone: () -> Unit) {
    var thrown by remember { mutableIntStateOf(0) }
    val last = top.size - 1
    Page {
        Text(stringResource(MR.strings.wr_top_title, top.size), style = mincho(minchoFace, 32.sp, 37.sp), color = palette.ink, modifier = Modifier.rise(0))
        Text(stringResource(MR.strings.wr_top_hint), fontSize = 14.sp, color = palette.dim, modifier = Modifier.padding(top = 8.dp).rise(100))
        Box(
            Modifier
                .padding(top = 24.dp)
                .fillMaxWidth()
                .height(360.dp)
                .rise(250)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (thrown < last) {
                        thrown++
                        if (thrown == last) onDone()
                    }
                },
        ) {
            // Rank 1 at the bottom of the pile, the last place on top: the deck counts down.
            top.forEachIndexed { i, series ->
                val rank = i + 1
                val gone = rank > top.size - thrown
                val away by animateFloatAsState(if (gone) 1f else 0f, tween(550, easing = Motion.Standard), label = "card")
                val side = if (rank % 2 == 0) 1f else -1f
                val rest = (rank - (top.size + 1) / 2f) * 2.5f
                Box(
                    Modifier
                        .padding(horizontal = 30.dp)
                        .fillMaxWidth()
                        .height(320.dp)
                        .graphicsLayer {
                            translationX = away * side * 460.dp.toPx()
                            translationY = (top.size - rank) * 4.dp.toPx()
                            rotationZ = rest + away * side * 24f
                            alpha = 1f - away
                        }
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.ink.copy(alpha = 0.2f)),
                ) {
                    MangaCover(data = manga[series.mangaId], shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxSize())
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xD90A0A0C))),
                    )
                    Text(
                        rank.toString(),
                        style = mincho(minchoFace, 72.sp, 72.sp),
                        color = Color(0xFFF4EFE6),
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                    )
                    Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        Text(series.title, style = mincho(minchoFace, 22.sp, 26.sp), color = Color(0xFFF4EFE6), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            stringResource(MR.strings.wr_top_detail, count(series.chapters), hoursMinutes(series.ms)),
                            fontSize = 13.sp,
                            color = Color(0xFFC9C5BD),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            if (thrown == last) {
                Seal("一", palette.accent, 300, Modifier.align(Alignment.TopEnd).padding(end = 8.dp), size = 64.dp)
            }
        }
        if (thrown < last) {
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
        Text(minutesSeconds(pace.averageMs), style = mincho(minchoFace, 76.sp, 80.sp), color = palette.ink, modifier = Modifier.padding(top = 20.dp).rise(1400))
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
        Text(minutesSeconds(ms), style = mincho(minchoFace, 24.sp), color = palette.ink)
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
                Seal("忠", palette.accent, 1900, Modifier.align(Alignment.BottomEnd).offset(x = 18.dp, y = 14.dp), size = 44.dp)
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

@Composable
private fun NewSeries(new: YearInReview.NewSeries, palette: Palette) {
    val seeds = new.added.coerceAtMost(36)
    Page {
        Text(
            pluralStringResource(MR.plurals.wr_new_title, new.added, count(new.added)),
            style = mincho(minchoFace, 34.sp, 39.sp),
            color = palette.ink,
            modifier = Modifier.rise(0),
        )
        Text(
            stringResource(MR.strings.wr_new_body, count(new.finished)),
            fontSize = 16.sp,
            color = palette.dim,
            modifier = Modifier.padding(top = 8.dp).rise(100),
        )
        FlowRow(
            Modifier.padding(top = 30.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(seeds) { i ->
                val pop = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(300L + i * 40L)
                    pop.animateTo(1f, Motion.stamp())
                }
                Box(
                    Modifier
                        .size(width = 26.dp, height = 38.dp)
                        .graphicsLayer {
                            scaleX = pop.value
                            scaleY = pop.value
                        }
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (i < new.finished) palette.accent else palette.ink.copy(alpha = 0.75f)),
                )
            }
        }
        if (new.quickestTitle != null) {
            Text(
                stringResource(MR.strings.wr_new_quickest, new.quickestTitle, count(new.quickestChapters), shortWait(new.quickestMs)),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = palette.ink,
                modifier = Modifier.padding(top = 28.dp).rise(1900),
            )
        }
    }
}

@Composable
private fun Hours(hours: YearInReview.Hours, sourceChapters: Int?, sourceName: String?, palette: Palette) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(1400, delayMillis = 200, easing = Motion.EmphasizedDecelerate)) }
    val most = hours.byHour.maxOrNull()?.coerceAtLeast(1) ?: 1
    val labelColor = palette.dim.toArgb()
    val title = when {
        hours.night -> MR.strings.wr_hours_owl
        hours.peakStart in 5..10 -> MR.strings.wr_hours_morning
        hours.peakStart in 11..15 -> MR.strings.wr_hours_afternoon
        else -> MR.strings.wr_hours_evening
    }
    Page {
        Text(stringResource(MR.strings.wr_hours_kicker), fontSize = 15.sp, color = palette.dim, modifier = Modifier.rise(0))
        Box(Modifier.padding(top = 18.dp).size(250.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val inner = size.minDimension * 0.26f
                val outer = size.minDimension * 0.42f
                val peakFrom = hours.peakStart * 15f - 90f
                drawArc(
                    palette.accent.copy(alpha = 0.16f),
                    peakFrom - 7.5f,
                    105f * grow.value,
                    true,
                    Offset(center.x - outer, center.y - outer),
                    Size(outer * 2, outer * 2),
                )
                hours.byHour.forEachIndexed { hour, chapters ->
                    val angle = (hour * 15f - 90f) * PI.toFloat() / 180f
                    val length = (outer - inner) * (0.08f + 0.92f * chapters / most.toFloat()) * grow.value
                    val inPeak = (hour - hours.peakStart + 24) % 24 < 7
                    drawLine(
                        if (inPeak) palette.accent else palette.ink.copy(alpha = 0.55f),
                        center + Offset(cos(angle), sin(angle)) * inner,
                        center + Offset(cos(angle), sin(angle)) * (inner + length),
                        6.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = labelColor
                    textSize = 12.sp.toPx()
                    textAlign = Paint.Align.CENTER
                }
                listOf(0, 6, 12, 18).forEach { hour ->
                    val angle = (hour * 15f - 90f) * PI.toFloat() / 180f
                    val at = center + Offset(cos(angle), sin(angle)) * (size.minDimension * 0.49f)
                    drawContext.canvas.nativeCanvas.drawText(hour.toString(), at.x, at.y + paint.textSize / 3f, paint)
                }
            }
            Icon(
                if (hours.night) Icons.Outlined.Bedtime else Icons.Outlined.WbSunny,
                contentDescription = null,
                tint = palette.ink,
                modifier = Modifier.size(42.dp).rise(1200, distance = 8.dp),
            )
        }
        Text(stringResource(title), style = mincho(minchoFace, 32.sp, 37.sp), color = palette.ink, modifier = Modifier.padding(top = 20.dp).rise(1400))
        val end = (hours.peakStart + 7) % 24
        Text(
            stringResource(MR.strings.wr_hours_body, hours.peakShare, hourLabel(hours.peakStart), hourLabel(end)),
            fontSize = 15.sp,
            lineHeight = 22.sp,
            color = palette.dim,
            modifier = Modifier.padding(top = 8.dp).rise(1600),
        )
        if (sourceName != null && sourceChapters != null) {
            Text(
                stringResource(MR.strings.wr_hours_source, sourceName, count(sourceChapters)),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = palette.dim,
                modifier = Modifier.padding(top = 6.dp).rise(1800),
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

/** Where each genre's drop sits, as fractions of the area, biggest first. */
private val GENRE_SLOTS = listOf(0.30f to 0.30f, 0.72f to 0.22f, 0.66f to 0.66f, 0.24f to 0.74f, 0.50f to 0.95f)

@Composable
private fun Genres(genres: List<Pair<String, Int>>, palette: Palette, onDone: () -> Unit) {
    val most = genres.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val opened = remember { mutableStateOf(setOf<Int>()) }
    Page {
        Text(stringResource(MR.strings.wr_genres_title), style = mincho(minchoFace, 32.sp, 37.sp), color = palette.ink, modifier = Modifier.rise(0))
        Text(stringResource(MR.strings.wr_genres_hint), fontSize = 14.sp, color = palette.dim, modifier = Modifier.padding(top = 8.dp).rise(100))
        BoxWithConstraints(Modifier.padding(top = 20.dp).fillMaxWidth().height(380.dp)) {
            genres.take(GENRE_SLOTS.size).forEachIndexed { i, (genre, chapters) ->
                val diameter = (78 + 92 * sqrt(chapters / most.toFloat())).dp
                val (fx, fy) = GENRE_SLOTS[i]
                val pop = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    delay(250L + i * 160L)
                    pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
                }
                val open = i in opened.value
                val swell by animateFloatAsState(if (open) 1.12f else 1f, spring(dampingRatio = 0.4f), label = "genre")
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(
                            x = (maxWidth - diameter) * fx,
                            y = (maxHeight - diameter) * fy,
                        )
                        .size(diameter)
                        .graphicsLayer {
                            scaleX = pop.value * swell
                            scaleY = pop.value * swell
                        }
                        .clip(InkBlotShape(1f, null, 1.3f + i * 1.7f, closed = true))
                        .background(if (open) palette.page else palette.ink)
                        .clickable {
                            opened.value = opened.value + i
                            onDone()
                        },
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                        Text(
                            genre,
                            style = mincho(minchoFace, (13 + 6 * chapters / most).sp),
                            color = if (open) palette.ink else palette.page,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (open) {
                            Text(
                                pluralStringResource(MR.plurals.wr_chapters, chapters, count(chapters)),
                                fontSize = 12.sp,
                                color = palette.ink,
                                modifier = Modifier.rise(0, distance = 6.dp),
                            )
                        }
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

/** Hold the seal: ink gathers while the finger stays, then pulls back off the name. */
@Composable
private fun Persona(review: YearInReview, palette: Palette, onDone: () -> Unit) {
    val hold = remember { Animatable(0f) }
    var revealed by remember { mutableStateOf(false) }
    val clear = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(revealed) {
        if (revealed) clear.animateTo(1f, tween(700, easing = Motion.Standard))
    }
    Page {
        Text(stringResource(MR.strings.wr_persona_kicker), fontSize = 15.sp, color = palette.dim, modifier = Modifier.rise(0))
        Box(Modifier.padding(top = 26.dp).fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(personaName(review.persona)),
                style = mincho(minchoFace, 44.sp, 50.sp),
                color = palette.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = clear.value },
            )
            val blot = if (revealed) 1f - clear.value else 0.25f + 0.75f * hold.value
            Box(
                Modifier
                    .size(width = 300.dp, height = 220.dp)
                    .graphicsLayer {
                        scaleX = blot
                        scaleY = blot
                        alpha = if (revealed) 1f - clear.value else 1f
                    }
                    .clip(InkBlotShape(1f, null, 2.4f, closed = true))
                    .background(palette.accent),
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().graphicsLayer { alpha = clear.value },
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            traitsOf(review).forEach { trait ->
                Text(
                    stringResource(trait),
                    fontSize = 13.5.sp,
                    color = palette.ink,
                    modifier = Modifier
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
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).graphicsLayer { alpha = clear.value },
        )
        if (!revealed) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .size(92.dp)
                    .align(Alignment.CenterHorizontally)
                    .rise(400)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown().consume()
                            var job: Job? = scope.launch {
                                hold.animateTo(1f, tween(((1f - hold.value) * 1300).toInt(), easing = LinearEasing))
                                revealed = true
                                onDone()
                            }
                            waitForUpOrCancellation()?.consume()
                            if (!revealed) {
                                job?.cancel()
                                job = null
                                scope.launch { hold.animateTo(0f, tween(250)) }
                            }
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 5.dp.toPx()
                    drawCircle(palette.ink.copy(alpha = 0.12f), size.minDimension / 2f)
                    drawArc(
                        palette.accent,
                        -90f,
                        360f * hold.value,
                        false,
                        Offset(stroke, stroke),
                        Size(size.width - stroke * 2, size.height - stroke * 2),
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
                Text(stringResource(MR.strings.wr_persona_hold), fontSize = 12.sp, color = palette.ink)
            }
        }
    }
}

@Composable
private fun Summary(review: YearInReview, palette: Palette, onDone: () -> Unit, onRestart: () -> Unit, onShare: (ImageBitmap) -> Unit) {
    LaunchedEffect(Unit) { onDone() }
    val card = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val dash = stringResource(MR.strings.wr_none)
    val stats = listOf(
        stringResource(MR.strings.wr_stat_hours) to count(review.totalMs / HOUR),
        stringResource(MR.strings.wr_stat_chapters) to count(review.chapters),
        stringResource(MR.strings.wr_stat_series) to count(review.seriesRead),
        stringResource(MR.strings.wr_stat_marathon) to (review.marathon?.let { pluralStringResource(MR.plurals.wr_chapters, it.chapters, count(it.chapters)) } ?: dash),
        stringResource(MR.strings.wr_stat_streak) to pluralStringResource(MR.plurals.wr_days, review.streak, review.streak),
        stringResource(MR.strings.wr_stat_genre) to (review.genres.firstOrNull()?.first ?: dash),
    )
    // The card is the paper colour of the theme: the page's ink, with the page's colour as its text.
    val paper = palette.ink
    val text = palette.page
    Page {
        Column(
            Modifier
                .fillMaxWidth()
                .rise(0)
                .drawWithContent {
                    card.record { this@drawWithContent.drawContent() }
                    drawLayer(card)
                }
                .clip(RoundedCornerShape(26.dp))
                .background(paper)
                .padding(horizontal = 20.dp, vertical = 22.dp),
        ) {
            Box(Modifier.fillMaxWidth()) {
                Column {
                    Text(stringResource(MR.strings.wr_card_brand, review.year), style = mincho(minchoFace, 15.sp), color = text)
                    Text(
                        stringResource(personaName(review.persona)),
                        style = mincho(minchoFace, 30.sp, 34.sp),
                        color = text,
                        modifier = Modifier.padding(top = 10.dp, end = 80.dp),
                    )
                }
                BrushEnso(palette.accent, 96.dp, Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-14).dp), delayMs = 300)
            }
            stats.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.padding(top = if (row == 0) 22.dp else 14.dp).fillMaxWidth()) {
                    pair.forEachIndexed { column, (label, value) ->
                        Column(Modifier.weight(1f).rise(300 + (row * 2 + column) * 90)) {
                            Text(label.uppercase(), fontSize = 11.5.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold, color = text.copy(alpha = 0.6f))
                            Text(value, style = mincho(minchoFace, 22.sp), color = text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(top = 22.dp).fillMaxWidth().rise(900), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(palette.accent)
                    .clickable { scope.launch { runCatching { card.toImageBitmap() }.getOrNull()?.let(onShare) } },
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

@Composable
private fun Booster(year: Int, picks: List<BoosterPick>?, palette: Palette, onDone: () -> Unit, onOpenRelease: (Release) -> Unit) {
    LaunchedEffect(Unit) { onDone() }
    Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
        Column(Modifier.padding(horizontal = 28.dp)) {
            Kicker(stringResource(MR.strings.wr_booster_kicker, year + 1), palette.accent)
            Text(stringResource(MR.strings.wr_booster_title), style = mincho(minchoFace, 32.sp, 37.sp), color = palette.ink, modifier = Modifier.padding(top = 10.dp).rise(100))
            Text(stringResource(MR.strings.wr_booster_body), fontSize = 15.sp, lineHeight = 22.sp, color = palette.dim, modifier = Modifier.padding(top = 8.dp).rise(200))
        }
        if (picks == null) {
            Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                InkBrushLoading(color = palette.accent, size = 56.dp)
            }
        } else {
            LazyRow(
                modifier = Modifier.padding(top = 26.dp),
                contentPadding = PaddingValues(horizontal = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(picks, key = { _, pick -> pick.release.key }) { i, pick ->
                    BoosterCard(pick, palette, Modifier.rise(250 + i * 110), onOpenRelease)
                }
            }
        }
    }
}

@Composable
private fun BoosterCard(pick: BoosterPick, palette: Palette, modifier: Modifier, onOpen: (Release) -> Unit) {
    val release = pick.release
    val context = LocalContext.current
    Column(modifier.width(168.dp).clip(RoundedCornerShape(16.dp)).clickable { onOpen(release) }) {
        Box {
            AsyncImage(
                model = release.cover,
                contentDescription = release.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(168.dp).height(240.dp).clip(RoundedCornerShape(16.dp)).background(palette.ink.copy(alpha = 0.12f)),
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
        pick.because?.let { because ->
            Text(
                stringResource(MR.strings.wr_booster_because, because),
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                color = palette.dim,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (release.genres.isNotEmpty()) {
            Text(
                release.genres.take(2).joinToString(" · ") { genre -> RELEASE_GENRE_NAMES[genre]?.let { context.getString(it) } ?: genre },
                fontSize = 12.sp,
                color = palette.dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
        }
    }
}
