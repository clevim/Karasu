package karasu.domain.wrapped

import eu.kanade.tachiyomi.data.database.models.MangaChapterHistory
import eu.kanade.tachiyomi.data.database.models.seriesType
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.model.SManga
import karasu.data.DatabaseHandler
import karasu.domain.manga.duplicates.DuplicateCandidate
import karasu.domain.manga.duplicates.groupDuplicates
import karasu.domain.manga.interactor.GetLibraryManga
import karasu.domain.recommendation.GetReadingFootprint
import karasu.domain.recommendation.TrackerExtrasStore
import karasu.domain.recommendation.boundIds
import karasu.domain.recommendation.learnedIds
import karasu.domain.releases.ReleasesRepository
import karasu.domain.track.interactor.GetTrack
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import uy.kohesive.injekt.injectLazy
import java.util.Calendar

/** The year's reading, read from the history, and the new series picked for its end. */
class GetYearInReview {

    private val handler: DatabaseHandler by injectLazy()
    private val getLibraryManga: GetLibraryManga by injectLazy()
    private val sourceManager: SourceManager by injectLazy()
    private val releases: ReleasesRepository by injectLazy()
    private val getTrack: GetTrack by injectLazy()
    private val extras: TrackerExtrasStore by injectLazy()
    private val footprint: GetReadingFootprint by injectLazy()

    data class Result(val review: YearInReview, val manga: Map<Long, Manga>, val sourceName: String?)

    suspend fun await(year: Int): Result {
        val bounds = YearInReview.yearBounds(year)
        val rows = handler.awaitList {
            historyQueries.getPerPeriod(bounds.first, bounds.last, MangaChapterHistory::mapper)
        }
        val readManga = rows.mapNotNull { row -> row.manga.id?.let { it to row.manga } }.toMap()
        val work = workIds(readManga, rows.groupingBy { it.manga.id ?: -1L }.eachCount())
        val reads = rows.mapNotNull { row ->
            val id = row.manga.id ?: return@mapNotNull null
            val type = runCatching { row.manga.seriesType(sourceManager = sourceManager) }.getOrDefault(Manga.TYPE_MANGA)
            val owner = work[id] ?: id
            YearRead(
                mangaId = owner,
                title = readManga[owner]?.title ?: row.manga.title,
                chapterNumber = row.chapter.chapter_number,
                lastRead = row.history.last_read,
                timeRead = row.history.time_read,
                fetched = row.chapter.date_fetch,
                added = row.manga.date_added,
                pages = if (row.chapter.pages_left > 0 || row.chapter.last_page_read > 0) {
                    row.chapter.last_page_read + 1 + row.chapter.pages_left
                } else {
                    0
                },
                vertical = type == Manga.TYPE_WEBTOON || type == Manga.TYPE_MANHWA || type == Manga.TYPE_MANHUA,
                genres = row.manga.genre?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
                source = row.manga.source,
            )
        }
        val library = getLibraryManga.await().distinctBy { it.manga.id }
        val series = library.mapNotNull { item ->
            val id = item.manga.id ?: return@mapNotNull null
            YearSeries(
                mangaId = id,
                added = item.manga.date_added,
                unread = item.unread,
                total = item.totalChapters,
                finished = item.manga.status == SManga.COMPLETED || item.manga.status == SManga.PUBLISHING_FINISHED,
            )
        }
        val review = YearInReview.compute(year, reads, series)
        val manga = rows.associate { (it.manga.id ?: -1L) to it.manga } + library.associate { (it.manga.id ?: -1L) to it.manga }
        val sourceName = review.topSource?.let { (id, _) -> sourceManager.getOrStub(id).name }
        return Result(review, manga, sourceName)
    }

    /**
     * Each series read this year mapped to the one it is the same work as: a migration's old copy,
     * a second source read alongside. Joined by tracker id or by any name the series goes by (the
     * same rules as the duplicates screen), and kept under the copy in the library, else the one
     * with a cover, else the most read. A series alone maps to itself, so it is left out.
     */
    private suspend fun workIds(manga: Map<Long, Manga>, reads: Map<Long, Int>): Map<Long, Long> = runCatching {
        val known = extras.all()
        val tracks = getTrack.awaitAll().groupBy { it.manga_id }
        val candidates = manga.map { (id, it) ->
            DuplicateCandidate(id, listOf(it.title) + known[id]?.allTitles.orEmpty(), learnedIds(known[id]) + boundIds(tracks[id].orEmpty()))
        }
        groupDuplicates(candidates).flatMap { group ->
            val owner = group.entries.maxWith(
                compareBy<Long> { manga[it]?.favorite == true }
                    .thenBy { !manga[it]?.thumbnail_url.isNullOrBlank() }
                    .thenBy { reads[it] ?: 0 },
            )
            group.entries.map { it to owner }
        }.toMap()
    }.getOrDefault(emptyMap())

    /**
     * Never throws: with no network the year simply ends without the booster.
     *
     * Nothing already read gets in, whatever source it was read on: the library, the history and
     * every name either goes by ([GetReadingFootprint]). The few picks left are then checked once
     * more against the Portuguese names MangaDex lists for them, the names a pt-BR source titles a
     * series by and the one way a series read under its translated name slips past the rest.
     */
    suspend fun booster(review: YearInReview): List<BoosterPick> = runCatching {
        val snapshot = releases.snapshot()
        val read = footprint.await()
        val picks = pickBooster(snapshot.items, { read.has(it) }, review.top, review.genres, limit = BOOSTER_ASK)
        val translated = coroutineScope {
            picks.map { pick ->
                async { withTimeoutOrNull(PT_TIMEOUT_MS) { releases.portugueseNames(pick.release) }.orEmpty() }
            }.awaitAll()
        }
        picks.zip(translated)
            .filterNot { (_, names) -> names.any { read.hasName(it) } }
            .map { it.first }
            .take(BOOSTER_SIZE)
    }.getOrDefault(emptyList())

    companion object {
        /** Cards in the pack, and how many are picked so the Portuguese check can drop a few. */
        private const val BOOSTER_SIZE = 8
        private const val BOOSTER_ASK = 12
        private const val PT_TIMEOUT_MS = 3_500L

        /** The year the review is of: it only opens in November and December, so this one. */
        fun currentYear(now: Calendar = Calendar.getInstance()): Int = now.get(Calendar.YEAR)

        /** The review is a year-end thing: it shows in More from 1 November to 31 December, then goes. */
        fun isInSeason(now: Calendar = Calendar.getInstance()): Boolean = now.get(Calendar.MONTH) >= Calendar.NOVEMBER
    }
}
