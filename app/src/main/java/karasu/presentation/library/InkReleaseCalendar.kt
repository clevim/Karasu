package karasu.presentation.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.domain.manga.models.Manga
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import karasu.domain.manga.interval.ReleaseCalendar
import karasu.domain.manga.interval.ReleaseDay
import karasu.domain.manga.interval.ReleaseMonth
import karasu.domain.manga.interval.ReleaseSchedule
import karasu.domain.manga.interval.ScheduledRelease
import karasu.domain.manga.models.cover
import karasu.i18n.MR
import karasu.presentation.manga.components.MangaCover
import karasu.presentation.manga.components.MangaCoverRatio
import karasu.presentation.theme.inkTitleSmall
import kotlinx.coroutines.launch

/**
 * The release calendar under design A (Sumi).
 *
 * Reads like an almanac: a one-line summary, the week as pills, today as one large card with a
 * hanko stamp, then the coming days on an ink thread with a drop per day. Runs of empty days fold
 * into one quiet line, and the buckets with no date (hiatus, stalled, unknown) close the page as
 * small cards that open on a tap.
 */
@Composable
internal fun InkReleaseCalendar(
    schedule: ReleaseSchedule,
    calendar: ReleaseCalendar,
    month: ReleaseMonth,
    monthView: Boolean,
    listState: LazyListState,
    onMangaClick: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val today = LocalDate.now()
    val scope = rememberCoroutineScope()
    val todayDay = calendar.days.firstOrNull { it.date == today }
    val todayCount = schedule.arrived.size + (todayDay?.releases?.size ?: 0)
    val weekDays = calendar.days.take(7)
    val weekCount = weekDays.sumOf { it.releases.size }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
    ) {
        item(key = "summary") {
            Summary(todayCount = todayCount, weekCount = weekCount)
        }

        if (monthView) {
            item(key = "month") {
                Column(Modifier.inkItem()) {
                    MonthGrid(month = month, onMangaClick = onMangaClick)
                }
            }
        } else {
            item(key = "week") {
                Column(Modifier.inkItem()) {
                    WeekStrip(days = weekDays) { day ->
                        // The day's place on the thread: summary, week, maybe the hero, then the thread.
                        val index = if (day.date == today) 2 else 3
                        scope.launch { listState.animateScrollToItem(index) }
                    }
                }
            }
            if (todayCount > 0) {
                item(key = "today") {
                    Column(Modifier.inkItem()) {
                        TodayHero(
                            arrived = schedule.arrived,
                            releases = todayDay?.releases.orEmpty(),
                            onMangaClick = onMangaClick,
                        )
                    }
                }
            }
            item(key = "thread") {
                Column(Modifier.inkItem()) {
                    InkThread(
                        days = calendar.days.filter { it.date != today || todayCount == 0 },
                        onMangaClick = onMangaClick,
                    )
                }
            }
            if (calendar.later.isNotEmpty()) {
                item(key = "later") {
                    Column(Modifier.inkItem()) {
                        SectionHeader(title = stringResource(MR.strings.release_calendar_later))
                        CoverRow(releases = calendar.later, onMangaClick = onMangaClick)
                    }
                }
            }
        }

        if (schedule.onHiatus.isNotEmpty()) {
            item(key = "hiatus") {
                Column(Modifier.inkItem()) {
                    FoldCard(
                        title = stringResource(MR.strings.release_calendar_hiatus),
                        summary = stringResource(MR.strings.release_calendar_hiatus_summary),
                        manga = schedule.onHiatus,
                        onMangaClick = onMangaClick,
                    )
                }
            }
        }
        if (schedule.stalled.isNotEmpty()) {
            item(key = "stalled") {
                Column(Modifier.inkItem()) {
                    FoldCard(
                        title = stringResource(MR.strings.release_calendar_stalled),
                        summary = stringResource(MR.strings.release_calendar_stalled_summary),
                        manga = schedule.stalled.map { it.manga },
                        onMangaClick = onMangaClick,
                    )
                }
            }
        }
        if (schedule.unknown.isNotEmpty()) {
            item(key = "unknown") {
                Column(Modifier.inkItem()) {
                    FoldCard(
                        title = stringResource(MR.strings.release_calendar_unknown),
                        summary = stringResource(MR.strings.release_calendar_unknown_summary),
                        manga = schedule.unknown,
                        onMangaClick = onMangaClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun Summary(todayCount: Int, weekCount: Int) {
    Row(modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp)) {
        if (todayCount > 0) {
            Text(
                text = "$todayCount ${stringResource(MR.strings.today).lowercase(Locale.getDefault())}, ",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = pluralStringResource(MR.plurals.release_calendar_this_week, weekCount, weekCount),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The next seven days as pills; today filled with the accent, a drop under days with releases. */
@Composable
private fun WeekStrip(days: List<ReleaseDay>, onDayClick: (ReleaseDay) -> Unit) {
    val today = LocalDate.now()
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
    ) {
        days.forEach { day ->
            val isToday = day.date == today
            val text = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onDayClick(day) }
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                        .take(3).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) text else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = day.date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.inkTitleSmall.copy(fontSize = 19.sp),
                    fontWeight = FontWeight.Bold,
                    color = text,
                )
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                day.releases.isEmpty() -> Color.Transparent
                                isToday -> text
                                else -> MaterialTheme.colorScheme.primary
                            },
                        ),
                )
            }
        }
    }
}

/** Today as one large card: the first cover big, the rest small beside it, a hanko on the corner. */
@Composable
private fun TodayHero(arrived: List<Manga>, releases: List<ScheduledRelease>, onMangaClick: (Manga) -> Unit) {
    val all = arrived.map { it to null } + releases.map { it.manga to it }
    val (lead, leadRelease) = all.first()
    val leadArrived = leadRelease == null
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 18.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { onMangaClick(lead) }
            .padding(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MangaCover(
                data = lead.cover(),
                ratio = MangaCoverRatio.BOOK,
                contentDescription = lead.title,
                modifier = Modifier.width(104.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(end = 40.dp)) {
                Text(
                    text = if (leadArrived) stringResource(MR.strings.release_calendar_arrived) else LocalDate.now().label(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = lead.title,
                    style = MaterialTheme.typography.inkTitleSmall.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                val hint = when {
                    leadRelease == null -> null
                    leadRelease.guessed -> stringResource(MR.strings.release_calendar_probably)
                    else -> leadRelease.estimate.accuracyLabel()
                }
                if (hint != null) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (all.size > 1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        all.drop(1).take(4).forEach { (manga, _) ->
                            MangaCover(
                                data = manga.cover(),
                                ratio = MangaCoverRatio.BOOK,
                                contentDescription = manga.title,
                                onClick = { onMangaClick(manga) },
                                modifier = Modifier.width(34.dp),
                            )
                        }
                    }
                }
            }
        }
        Hanko(
            text = stringResource(MR.strings.today).lowercase(Locale.getDefault()),
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

/** A red round seal, tilted like one pressed by hand. */
@Composable
internal fun Hanko(
    text: String,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 46.dp,
    fontSize: androidx.compose.ui.unit.TextUnit = 12.sp,
) {
    val red = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .rotate(-12f)
            .border(2.dp, red, CircleShape),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.inkTitleSmall.copy(fontSize = fontSize),
            fontWeight = FontWeight.Bold,
            color = red,
            maxLines = 1,
        )
    }
}

/** The coming days on one ink thread; consecutive empty days fold into a single line. */
@Composable
private fun InkThread(days: List<ReleaseDay>, onMangaClick: (Manga) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val groups = remember(days) {
        days.fold(mutableListOf<List<ReleaseDay>>()) { acc, day ->
            val last = acc.lastOrNull()
            if (day.releases.isEmpty() && last != null && last.first().releases.isEmpty()) {
                acc[acc.lastIndex] = last + day
            } else {
                acc += listOf(day)
            }
            acc
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 0.dp, bottom = 8.dp)
            .drawBehind {
                // The thread: dark at the top and fading out, like a brush running dry.
                val x = 11.dp.toPx()
                drawLine(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(ink.copy(alpha = 0.55f), ink.copy(alpha = 0.3f), Color.Transparent),
                    ),
                    start = Offset(x, 10.dp.toPx()),
                    end = Offset(x, size.height - 10.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            },
    ) {
        groups.forEach { group ->
            if (group.first().releases.isEmpty()) {
                EmptyDays(group)
            } else {
                val day = group.first()
                InkTimelineDay(
                    title = day.date.label(),
                    releases = day.releases,
                    onMangaClick = onMangaClick,
                    date = day.date,
                    onThread = true,
                )
            }
        }
    }
}

@Composable
private fun EmptyDays(days: List<ReleaseDay>) {
    val first = days.first().date
    val last = days.last().date
    val names = if (first == last) {
        first.label().substringBefore(',')
    } else {
        // Day names as they read inside a sentence ("de hoje a sexta-feira"), then the first letter up.
        stringResource(
            MR.strings.release_calendar_days_range,
            first.dayName(),
            last.dayName(),
        ).replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 16.dp),
    ) {
        InkDrop(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), size = 9.dp, start = 7.dp)
        Text(
            text = "$names: ${stringResource(MR.strings.release_calendar_nothing_expected).lowercase(Locale.getDefault())}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/**
 * One day of the thread: a drop, the day in Mincho with its name beside it, and the covers.
 * Also used for a day picked in the month grid and for the dateless buckets of the old list.
 */
@Composable
internal fun InkTimelineDay(
    title: String,
    releases: List<ScheduledRelease>,
    onMangaClick: (Manga) -> Unit,
    subtitle: String? = null,
    date: LocalDate? = null,
    onThread: Boolean = false,
) {
    Column(modifier = Modifier.padding(bottom = 16.dp, start = if (onThread) 0.dp else 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkDrop(color = MaterialTheme.colorScheme.onSurface, size = 13.dp, start = 5.dp)
            if (date != null) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.inkTitleSmall.copy(fontSize = 18.sp),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Text(
                text = if (date != null) title.substringBefore(',') else title,
                style = if (date != null) {
                    MaterialTheme.typography.bodySmall
                } else {
                    MaterialTheme.typography.inkTitleSmall.copy(fontSize = 18.sp)
                },
                color = if (date != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = if (date != null) 8.dp else 12.dp),
            )
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 30.dp, top = 2.dp),
            )
        }
        if (releases.isEmpty()) {
            Text(
                text = stringResource(MR.strings.release_calendar_nothing_expected),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 30.dp, top = 6.dp),
            )
        } else {
            LazyRow(
                contentPadding = PaddingValues(start = 30.dp, end = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                items(releases, key = { it.manga.id ?: it.manga.url }) { release ->
                    MangaCard(
                        manga = release.manga,
                        hint = if (release.guessed) stringResource(MR.strings.release_calendar_probably) else release.estimate.accuracyLabel(),
                        onClick = { onMangaClick(release.manga) },
                    )
                }
            }
        }
    }
}

/** A drop of ink: a square with three round corners, turned so the point is up. */
@Composable
private fun InkDrop(color: Color, size: androidx.compose.ui.unit.Dp, start: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .padding(start = start)
            .size(size)
            .rotate(45f)
            .clip(RoundedCornerShape(topStartPercent = 0, topEndPercent = 50, bottomEndPercent = 50, bottomStartPercent = 50))
            .background(color),
    )
}

@Composable
private fun CoverRow(releases: List<ScheduledRelease>, onMangaClick: (Manga) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(bottom = 16.dp),
    ) {
        items(releases, key = { "later-" + (it.manga.id ?: it.manga.url) }) { release ->
            MangaCard(
                manga = release.manga,
                hint = if (release.guessed) stringResource(MR.strings.release_calendar_probably) else release.estimate.accuracyLabel(),
                onClick = { onMangaClick(release.manga) },
            )
        }
    }
}

/** A bucket with no date: a small card with a stack of covers that opens on a tap. */
@Composable
private fun FoldCard(title: String, summary: String, manga: List<Manga>, onMangaClick: (Manga) -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { open = !open }
            .padding(vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.inkTitleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (open) summary else pluralStringResource(MR.plurals.release_calendar_series, manga.size, manga.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!open) {
                Row {
                    manga.take(3).forEachIndexed { index, m ->
                        MangaCover(
                            data = m.cover(),
                            ratio = MangaCoverRatio.BOOK,
                            contentDescription = "",
                            modifier = Modifier
                                .offset(x = (-8 * index).dp)
                                .width(26.dp)
                                .border(2.dp, MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(4.dp)),
                        )
                    }
                }
            }
        }
        if (open) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 10.dp),
            ) {
                items(manga, key = { title + (it.id ?: it.url) }) { m ->
                    MangaCard(manga = m, hint = null, onClick = { onMangaClick(m) })
                }
            }
        }
    }
}

/** Today, tomorrow or the weekday, in the case the language uses inside a sentence. */
@Composable
private fun LocalDate.dayName(): String {
    val today = LocalDate.now()
    return when (this) {
        today -> stringResource(MR.strings.today).lowercase(Locale.getDefault())
        today.plusDays(1) -> stringResource(MR.strings.tomorrow).lowercase(Locale.getDefault())
        else -> dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
}

/** Items that come and go when the view changes (week to month) fade and slide into place. */
private fun LazyItemScope.inkItem(): Modifier = Modifier.animateItem(
    fadeInSpec = tween(durationMillis = 260, delayMillis = 60),
    placementSpec = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset.VisibilityThreshold),
    fadeOutSpec = tween(durationMillis = 140),
)
