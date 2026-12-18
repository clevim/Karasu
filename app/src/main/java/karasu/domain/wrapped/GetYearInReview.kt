package karasu.domain.wrapped

import eu.kanade.tachiyomi.data.database.models.MangaChapterHistory
import eu.kanade.tachiyomi.data.database.models.seriesType
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.ReleasesSource
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.model.SManga
import karasu.data.DatabaseHandler
import karasu.domain.manga.interactor.GetLibraryManga
import karasu.domain.releases.Release
import karasu.domain.releases.ReleasesRepository
import uy.kohesive.injekt.injectLazy
import java.util.Calendar

/** The year's reading, read from the history, and the new series picked for its end. */
class GetYearInReview {

    private val handler: DatabaseHandler by injectLazy()
    private val getLibraryManga: GetLibraryManga by injectLazy()
    private val sourceManager: SourceManager by injectLazy()
    private val releases: ReleasesRepository by injectLazy()

    data class Result(val review: YearInReview, val manga: Map<Long, Manga>, val sourceName: String?)

    suspend fun await(year: Int): Result {
        val bounds = YearInReview.yearBounds(year)
        val rows = handler.awaitList {
            historyQueries.getPerPeriod(bounds.first, bounds.last, MangaChapterHistory::mapper)
        }
        val reads = rows.mapNotNull { row ->
            val id = row.manga.id ?: return@mapNotNull null
            val type = runCatching { row.manga.seriesType(sourceManager = sourceManager) }.getOrDefault(Manga.TYPE_MANGA)
            YearRead(
                mangaId = id,
                title = row.manga.title,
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

    /** Never throws: with no network the year simply ends without the booster. */
    suspend fun booster(review: YearInReview): List<BoosterPick> = runCatching {
        val snapshot = releases.snapshot()
        val source = sourceManager.get(ReleasesSource.ID) as? ReleasesSource
        val inLibrary = source?.libraryMatcher() ?: { _: Release -> false }
        pickBooster(snapshot.items, inLibrary, review.top, review.genres)
    }.getOrDefault(emptyList())

    companion object {
        /** Until the end of February the review is of the year before, so January has one to look at. */
        fun currentYear(now: Calendar = Calendar.getInstance()): Int =
            if (now.get(Calendar.MONTH) <= Calendar.FEBRUARY) now.get(Calendar.YEAR) - 1 else now.get(Calendar.YEAR)
    }
}
