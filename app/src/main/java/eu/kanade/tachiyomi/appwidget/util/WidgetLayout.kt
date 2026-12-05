package eu.kanade.tachiyomi.appwidget.util

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * Size maths for the widgets, kept free of Android so it runs in plain unit tests. Every size here
 * is the widget's inner area unless it says otherwise.
 */

/** Padding between the widget's edge and its content. */
val WidgetPadding = 12.dp

/** Space between two covers. */
val CoverGap = 6.dp

/**
 * Cap on the covers one widget holds. RemoteViews ship their bitmaps to the launcher in one parcel
 * capped at about 1.5 screens of pixels: 30 covers decoded at [CoverDecodeSize] stay under a fifth of
 * that on a 1080p phone, which leaves room for both orientations' layouts.
 */
const val MaxCovers = 30

/** Covers are decoded at this size whatever size they are drawn at, which keeps the bitmap memory bounded. */
val CoverDecodeSize = DpSize(58.dp, 87.dp)

/** The one big cover the continue-reading widget shows. */
val HeroDecodeSize = DpSize(132.dp, 198.dp)

fun DpSize.inner() = DpSize(
    (width - WidgetPadding * 2).coerceAtLeast(0.dp),
    (height - WidgetPadding * 2).coerceAtLeast(0.dp),
)

data class CoverGrid(val rows: Int, val columns: Int, val coverWidth: Dp, val coverHeight: Dp) {
    val count get() = rows * columns
}

/**
 * Fills [width] × [height] with 2:3 covers at least [minCoverWidth] wide. Covers shrink to fit a
 * short widget rather than being clipped, and no row or column goes past 10, which is as many
 * children as a Glance row or column takes.
 */
fun coverGrid(width: Dp, height: Dp, minCoverWidth: Dp = 56.dp, maxCovers: Int = MaxCovers): CoverGrid {
    val columns = ((width + CoverGap) / (minCoverWidth + CoverGap)).toInt().coerceIn(1, 10)
    val fitWidth = ((width - CoverGap * (columns - 1)) / columns).coerceAtLeast(1.dp)
    val coverHeight = min(fitWidth * 1.5f, height.coerceAtLeast(1.dp))
    val rows = ((height + CoverGap) / (coverHeight + CoverGap)).toInt()
        .coerceIn(1, 10)
        .coerceAtMost((maxCovers / columns).coerceAtLeast(1))
    return CoverGrid(rows, columns, coverHeight / 1.5f, coverHeight)
}

enum class ContinueLayout {
    /** 1×1: the cover and a play badge. */
    COVER,

    /** 4×1: one row with a small cover, the title and a resume button. */
    ROW,

    /** 2×2: cover beside the title, progress and resume button below. */
    COMPACT,

    /** 4×2 and up: hero cover, details and a strip of other recent series. */
    WIDE,

    /** Tablet: the wide layout with a full row of recent series under it. */
    TABLET,
}

fun continueLayoutFor(size: DpSize): ContinueLayout = when {
    size.width <= 120.dp -> ContinueLayout.COVER
    size.height < 150.dp -> ContinueLayout.ROW
    size.width < 250.dp -> ContinueLayout.COMPACT
    size.width >= 480.dp && size.height >= 300.dp -> ContinueLayout.TABLET
    else -> ContinueLayout.WIDE
}

/** A title row above the covers, its gap included. */
val HeaderHeight = 28.dp

/** The week strip's day labels, gap included. */
val DayLabelHeight = 24.dp

/** The release widget's week: 7 columns, as many covers under each day as fit [inner] below the header. */
fun weekColumns(inner: DpSize): CoverGrid {
    val coverWidth = ((inner.width - CoverGap * 6) / 7).coerceAtLeast(1.dp)
    val height = inner.height - HeaderHeight - DayLabelHeight
    val rows = ((height + CoverGap) / (coverWidth * 1.5f + CoverGap)).toInt().coerceIn(1, MaxCovers / 7)
    return CoverGrid(rows, 7, coverWidth, coverWidth * 1.5f)
}

/** Wide enough for the release widget to lay the whole week out side by side. */
fun isWeekLayout(size: DpSize) = size.width >= 480.dp && size.height >= 200.dp

/** Whether a grid widget has room for a header row above its covers. */
fun hasHeader(size: DpSize) = size.height >= 150.dp

/**
 * Counts [lastReads] per day over the 7 days ending [today]: index 6 is today, 0 is six days ago.
 * Anything outside that window is dropped.
 */
fun weekBuckets(lastReads: List<Long>, today: LocalDate, zone: ZoneId): IntArray {
    val days = IntArray(7)
    lastReads.forEach {
        val ago = ChronoUnit.DAYS.between(Instant.ofEpochMilli(it).atZone(zone).toLocalDate(), today)
        if (ago in 0..6) days[6 - ago.toInt()]++
    }
    return days
}
