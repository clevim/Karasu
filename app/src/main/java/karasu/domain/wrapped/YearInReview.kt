package karasu.domain.wrapped

import karasu.domain.releases.canonicalGenre
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * One chapter read during the year, as the history keeps it: one row per chapter, with when it was
 * last opened and how long it was read in total. Plain values, so the year can be worked out on
 * the JVM without a database.
 */
data class YearRead(
    val mangaId: Long,
    val title: String,
    val chapterNumber: Float,
    val lastRead: Long,
    val timeRead: Long,
    /** When the app first saw the chapter (a library update), 0 if unknown. */
    val fetched: Long,
    /** When the series entered the library. */
    val added: Long,
    val pages: Int,
    val vertical: Boolean,
    val genres: List<String>,
    val source: Long,
)

/** The library side of a series that was read: enough to tell whether it was finished. */
data class YearSeries(val mangaId: Long, val added: Long, val unread: Int, val total: Int, val finished: Boolean)

/** Everything the stories show. Each part is null when the year has too little for it. */
data class YearInReview(
    val year: Int,
    val totalMs: Long,
    val chapters: Int,
    val pages: Int,
    val seriesRead: Int,
    val days: Int,
    val top: List<TopSeries>,
    val marathon: Marathon?,
    val night: Night?,
    val sameDay: SameDay?,
    val pace: Pace?,
    val comeback: Comeback?,
    val newSeries: NewSeries?,
    val faithful: Faithful?,
    val hours: Hours?,
    val genres: List<Pair<String, Int>>,
    val topSource: Pair<Long, Int>?,
    val streak: Int,
    val persona: Persona,
) {
    val isEmpty get() = chapters == 0

    data class TopSeries(val mangaId: Long, val title: String, val chapters: Int, val ms: Long, val genres: List<String>)

    /** The most chapters of one series in at most a week: [perDay] has one entry per day of it. */
    data class Marathon(val mangaId: Long, val title: String, val from: Float, val to: Float, val chapters: Int, val days: Int, val perDay: List<Int>)

    /** The longest run of reading with no break over 45 minutes. */
    data class Night(val start: Long, val end: Long, val title: String, val chapter: Float, val chapters: Int)

    /** Chapters read on the day they came in, and the quickest of them. */
    data class SameDay(val percent: Int, val fastestTitle: String, val fastestChapter: Float, val fastestMs: Long, val arrived: Long)

    data class Pace(val averageMs: Long, val verticalMs: Long?, val pagedMs: Long?)

    data class Comeback(val mangaId: Long, val title: String, val gapDays: Int, val stoppedAt: Float, val leftOn: Long, val cameBack: Long, val chaptersAfter: Int, val daysAfter: Int)

    /** [ids] are the series added, newest first, and [finishedIds] the ones of them read to the end. */
    data class NewSeries(
        val added: Int,
        val finished: Int,
        val quickestTitle: String?,
        val quickestChapters: Int,
        val quickestMs: Long,
        val ids: List<Long> = emptyList(),
        val finishedIds: Set<Long> = emptySet(),
    )

    /** The series read in the most different months: [months] has its chapters for each month. */
    data class Faithful(val mangaId: Long, val title: String, val months: List<Int>, val chapters: Int) {
        val monthsRead get() = months.count { it > 0 }
    }

    /** Chapters by hour of the day, and the seven-hour window with most of them. */
    data class Hours(val byHour: List<Int>, val peakStart: Int, val peakShare: Int, val night: Boolean)

    enum class Persona { MARATHONER, OWL, FIRST_IN_LINE, FAITHFUL, EXPLORER, SPRINTER, STEADY }

    companion object {
        private const val DAY = 24L * 60 * 60 * 1000
        private const val SESSION_GAP = 45L * 60 * 1000
        private const val MARATHON_MIN = 15
        private const val COMEBACK_MIN_DAYS = 60
        private const val NIGHT_MIN = 60L * 60 * 1000

        /** The default page count for a chapter the history kept none for. */
        const val PAGES_GUESS = 20

        fun yearBounds(year: Int, zone: TimeZone = TimeZone.getDefault()): LongRange {
            val calendar = Calendar.getInstance(zone).apply {
                clear()
                set(year, Calendar.JANUARY, 1)
            }
            val start = calendar.timeInMillis
            calendar.add(Calendar.YEAR, 1)
            return start until calendar.timeInMillis
        }

        fun compute(
            year: Int,
            all: List<YearRead>,
            series: List<YearSeries>,
            zone: TimeZone = TimeZone.getDefault(),
        ): YearInReview {
            val bounds = yearBounds(year, zone)
            val reads = all.filter { it.lastRead in bounds }.sortedBy { it.lastRead }
            val calendar = Calendar.getInstance(zone)
            fun dayOf(time: Long): Int {
                calendar.timeInMillis = time
                return calendar.get(Calendar.DAY_OF_YEAR)
            }
            fun monthOf(time: Long): Int {
                calendar.timeInMillis = time
                return calendar.get(Calendar.MONTH)
            }
            fun hourOf(time: Long): Int {
                calendar.timeInMillis = time
                return calendar.get(Calendar.HOUR_OF_DAY)
            }

            val byManga = reads.groupBy { it.mangaId }
            // Chapters, not reads: the same work read on two sources (merged by the caller under one
            // id) has chapter 40 twice, and re-reading it is not reading more of it.
            val top = byManga.values
                .map { list ->
                    val chapters = list.filter { it.chapterNumber >= 0f }.distinctBy { it.chapterNumber }.size + list.count { it.chapterNumber < 0f }
                    TopSeries(list[0].mangaId, list[0].title, chapters, list.sumOf { it.timeRead }, list.flatMap { it.genres }.distinct())
                }
                .sortedWith(compareByDescending<TopSeries> { it.chapters }.thenByDescending { it.ms })
                .take(5)

            val marathon = byManga.values.mapNotNull { list -> marathonOf(list, ::dayOf) }
                .maxByOrNull { it.chapters }
                ?.takeIf { it.chapters >= MARATHON_MIN }

            val night = nightOf(reads)

            val counted = reads.filter { it.fetched > 0 && it.fetched > it.added + DAY && it.lastRead >= it.fetched }
            val sameDay = if (counted.size >= 10) {
                val quick = counted.count { dayOf(it.lastRead) == dayOf(it.fetched) && it.lastRead - it.fetched < DAY }
                val fastest = counted.minBy { it.lastRead - it.fetched }
                SameDay(quick * 100 / counted.size, fastest.title, fastest.chapterNumber, fastest.lastRead - fastest.fetched, fastest.fetched)
            } else {
                null
            }

            val timed = reads.filter { it.timeRead in 20_000L..(3 * 60 * 60 * 1000L) }
            val pace = if (timed.size >= 10) {
                val vertical = timed.filter { it.vertical }
                val paged = timed.filterNot { it.vertical }
                Pace(
                    timed.sumOf { it.timeRead } / timed.size,
                    vertical.takeIf { it.size >= 5 }?.let { v -> v.sumOf { it.timeRead } / v.size },
                    paged.takeIf { it.size >= 5 }?.let { p -> p.sumOf { it.timeRead } / p.size },
                )
            } else {
                null
            }

            val comeback = byManga.values.mapNotNull { list -> comebackOf(list) }.maxByOrNull { it.gapDays }

            val addedThisYear = series.filter { it.added in bounds }
            val finishedThisYear = addedThisYear.filter { it.finished && it.unread == 0 && it.total > 0 }
            val quickest = finishedThisYear.mapNotNull { s ->
                val list = byManga[s.mangaId] ?: return@mapNotNull null
                if (list.size < 10) return@mapNotNull null
                Triple(list[0].title, list.size, list.last().lastRead - list.first().lastRead)
            }.minByOrNull { it.third }
            val newSeries = if (addedThisYear.isNotEmpty()) {
                NewSeries(
                    addedThisYear.size,
                    finishedThisYear.size,
                    quickest?.first,
                    quickest?.second ?: 0,
                    quickest?.third ?: 0,
                    addedThisYear.sortedByDescending { it.added }.map { it.mangaId },
                    finishedThisYear.map { it.mangaId }.toSet(),
                )
            } else {
                null
            }

            val faithful = byManga.values
                .map { list ->
                    val months = IntArray(12)
                    list.forEach { months[monthOf(it.lastRead)]++ }
                    Faithful(list[0].mangaId, list[0].title, months.toList(), list.size)
                }
                .sortedWith(compareByDescending<Faithful> { it.monthsRead }.thenByDescending { it.chapters })
                .firstOrNull()
                ?.takeIf { it.monthsRead >= 4 }

            val hours = if (reads.size >= 20) {
                val byHour = IntArray(24)
                reads.forEach { byHour[hourOf(it.lastRead)]++ }
                val window = 7
                val (start, inWindow) = (0 until 24).map { s -> s to (0 until window).sumOf { byHour[(s + it) % 24] } }
                    .maxBy { it.second }
                val nightHours = (start until start + window).map { it % 24 }
                Hours(
                    byHour.toList(),
                    start,
                    (inWindow * 100f / reads.size).roundToInt(),
                    nightHours.count { it >= 22 || it < 4 } >= 3,
                )
            } else {
                null
            }

            val genres = genresOf(reads)

            val topSource = reads.groupingBy { it.source }.eachCount().maxByOrNull { it.value }?.toPair()

            val dayList = reads.map { dayOf(it.lastRead) }.distinct().sorted()
            var streak = 0
            var run = 0
            var previous = -2
            dayList.forEach { day ->
                run = if (day == previous + 1) run + 1 else 1
                streak = max(streak, run)
                previous = day
            }

            val persona = when {
                (marathon?.chapters ?: 0) >= 100 -> Persona.MARATHONER
                hours?.night == true && (hours.peakShare >= 50) -> Persona.OWL
                (sameDay?.percent ?: 0) >= 50 -> Persona.FIRST_IN_LINE
                (faithful?.monthsRead ?: 0) >= 10 -> Persona.FAITHFUL
                (newSeries?.added ?: 0) >= 15 -> Persona.EXPLORER
                (pace?.averageMs ?: Long.MAX_VALUE) < 3 * 60 * 1000L -> Persona.SPRINTER
                (marathon?.chapters ?: 0) >= 40 -> Persona.MARATHONER
                hours?.night == true -> Persona.OWL
                else -> Persona.STEADY
            }

            return YearInReview(
                year = year,
                totalMs = reads.sumOf { it.timeRead },
                chapters = reads.size,
                pages = reads.sumOf { if (it.pages > 0) it.pages else PAGES_GUESS },
                seriesRead = byManga.size,
                days = dayList.size,
                top = top,
                marathon = marathon,
                night = night,
                sameDay = sameDay,
                pace = pace,
                comeback = comeback,
                newSeries = newSeries,
                faithful = faithful,
                hours = hours,
                genres = genres,
                topSource = topSource,
                streak = streak,
                persona = persona,
            )
        }

        /**
         * The five genres read most, by chapter. Counted as AniList's genres where a tag stands for
         * one ("Ação" and "Action" are the same genre, and the UI names it in the reader's language),
         * so a library tagged in two languages doesn't split its favourite in half. Raw tags only
         * fill in when fewer than three real genres turned up, as with sources that tag nothing else.
         */
        internal fun genresOf(reads: List<YearRead>): List<Pair<String, Int>> {
            val canonical = reads.flatMap { read -> read.genres.mapNotNull(::canonicalGenre).distinct() }
                .groupingBy { it }
                .eachCount()
                .entries.sortedByDescending { it.value }
                .map { it.key to it.value }
            if (canonical.size >= 3) return canonical.take(5)
            val raw = reads.flatMap { read -> read.genres.map { it.trim() }.filter { it.isNotBlank() && canonicalGenre(it) == null } }
                .groupingBy { it.lowercase() }
                .eachCount()
                .entries.sortedByDescending { it.value }
                .map { entry ->
                    val shown = reads.asSequence().flatMap { it.genres.asSequence() }.map { it.trim() }
                        .first { it.lowercase() == entry.key }
                    shown to entry.value
                }
            return (canonical + raw).sortedByDescending { it.second }.take(5)
        }

        private fun marathonOf(list: List<YearRead>, dayOf: (Long) -> Int): Marathon? {
            if (list.size < MARATHON_MIN) return null
            var best: Pair<Int, Int>? = null
            var from = 0
            for (to in list.indices) {
                while (list[to].lastRead - list[from].lastRead >= 7 * DAY) from++
                val size = to - from + 1
                if (best == null || size > best.second - best.first + 1) best = from to to
            }
            val (a, b) = best ?: return null
            val window = list.subList(a, b + 1)
            val firstDay = dayOf(window.first().lastRead)
            val perDay = IntArray(abs(dayOf(window.last().lastRead) - firstDay) + 1)
            window.forEach { read ->
                val index = (dayOf(read.lastRead) - firstDay).coerceIn(0, perDay.lastIndex)
                perDay[index]++
            }
            return Marathon(
                window[0].mangaId,
                window[0].title,
                window.minOf { it.chapterNumber },
                window.maxOf { it.chapterNumber },
                window.size,
                perDay.count { it > 0 },
                perDay.toList(),
            )
        }

        private fun nightOf(reads: List<YearRead>): Night? {
            if (reads.isEmpty()) return null
            var best: Night? = null
            var start = 0
            for (i in reads.indices) {
                if (i > 0 && reads[i].lastRead - reads[i - 1].lastRead > SESSION_GAP) start = i
                val end = reads[i].lastRead
                val length = end - reads[start].lastRead
                if (i - start >= 2 && (best == null || length > best.end - best.start)) {
                    best = Night(reads[start].lastRead, end, reads[i].title, reads[i].chapterNumber, i - start + 1)
                }
            }
            return best?.takeIf { it.end - it.start >= NIGHT_MIN }
        }

        private fun comebackOf(list: List<YearRead>): Comeback? {
            if (list.size < 4) return null
            var bestIndex = -1
            var bestGap = 0L
            for (i in 1 until list.size) {
                val gap = list[i].lastRead - list[i - 1].lastRead
                if (gap > bestGap) {
                    bestGap = gap
                    bestIndex = i
                }
            }
            val days = (bestGap / DAY).toInt()
            if (bestIndex < 1 || days < COMEBACK_MIN_DAYS) return null
            val after = list.subList(bestIndex, list.size)
            if (after.size < 3) return null
            return Comeback(
                list[0].mangaId,
                list[0].title,
                days,
                list[bestIndex - 1].chapterNumber,
                list[bestIndex - 1].lastRead,
                after.first().lastRead,
                after.size,
                ((after.last().lastRead - after.first().lastRead) / DAY).toInt() + 1,
            )
        }
    }
}
