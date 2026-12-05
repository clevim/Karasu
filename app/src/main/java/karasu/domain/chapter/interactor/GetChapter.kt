package karasu.domain.chapter.interactor

import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.SourceManager
import karasu.domain.chapter.ChapterRepository
import karasu.domain.manga.ExcludedScanlatorsRepository
import karasu.domain.manga.interactor.GetManga
import karasu.domain.manga.merged.interactor.MergedSources
import karasu.domain.recommendation.TrackerExtrasStore
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map

class GetChapter(
    private val chapterRepository: ChapterRepository,
    private val mergedSources: MergedSources,
    private val getManga: GetManga,
    private val sourceManager: SourceManager,
    private val excludedScanlators: ExcludedScanlatorsRepository,
    private val extrasStore: TrackerExtrasStore,
) {
    /**
     * Chapters belonging to [mangaId] itself, never merged.
     *
     * Syncing must use this. `syncChaptersWithSource` deletes every stored chapter the
     * source didn't return, so handing it a merged list would wipe the other sources'
     * chapters on every library update.
     */
    suspend fun awaitAllRaw(mangaId: Long, filterScanlators: Boolean) =
        chapterRepository.getChapters(mangaId, filterScanlators)

    /** How many chapters are stored for [mangaId]. Never merged, and never reads the rows. */
    suspend fun awaitCountRaw(mangaId: Long) = chapterRepository.countChapters(mangaId)

    /** Every scanlator name in the library, each group of a joint release on its own. */
    suspend fun awaitAllScanlators(): Set<String> = chapterRepository.getAllScanlators()
        .flatMap { it.split('&', ',', '/', '+', '|') }
        .map { it.trim().lowercase() }
        .filter { it.isNotBlank() }
        .toSet()

    /** The reader's preferred scanlators for [mangaId], best first; empty when none was picked. */
    suspend fun scanlatorOrder(mangaId: Long): List<String> = extrasStore.get(mangaId)?.scanlatorOrder.orEmpty()

    suspend fun awaitAll(mangaId: Long, filterScanlators: Boolean): List<Chapter> =
        merge(mangaId, chapterRepository.getChapters(mangaId, filterScanlators).distinctChapters(), filterScanlators)

    private suspend fun merge(mangaId: Long, own: List<Chapter>, filterScanlators: Boolean): List<Chapter> {
        val order = scanlatorOrder(mangaId)
        if (!mergedSources.hasMerges(mangaId)) return mergeChapters(own, "", emptyList(), order)
        return mergeChapters(own, langOf(mangaId), chaptersFromMergedSources(mangaId, filterScanlators), order)
    }

    suspend fun awaitAll(manga: Manga, filterScanlators: Boolean) =
        awaitAll(manga.id!!, filterScanlators)

    /**
     * Both callers re-sort with `ChapterSort`, so the merged path can drop the query's own
     * ordering and reuse [awaitAll] — which is also what makes a merged source's chapters
     * eligible to be the next unread one.
     */
    suspend fun awaitUnread(mangaId: Long, filterScanlators: Boolean): List<Chapter> {
        if (!mergedSources.hasMerges(mangaId) && scanlatorOrder(mangaId).isEmpty()) {
            return chapterRepository.getUnread(mangaId, filterScanlators).distinctChapters()
        }
        return awaitAll(mangaId, filterScanlators).filterNot { it.read }
    }

    suspend fun awaitById(id: Long) = chapterRepository.getChapterById(id)

    /** The library entry [chapterId] is shown under, which is not its own row when it was borrowed. */
    suspend fun awaitOwnerMangaId(chapterId: Long) = chapterRepository.getOwnerMangaId(chapterId)

    suspend fun awaitAllByUrl(chapterUrl: String, filterScanlators: Boolean) =
        chapterRepository.getChaptersByUrl(chapterUrl, filterScanlators)
    suspend fun awaitByUrl(chapterUrl: String, filterScanlators: Boolean) =
        chapterRepository.getChapterByUrl(chapterUrl, filterScanlators)

    suspend fun awaitAllByUrlAndMangaId(chapterUrl: String, mangaId: Long, filterScanlators: Boolean) =
        chapterRepository.getChaptersByUrlAndMangaId(chapterUrl, mangaId, filterScanlators)
    suspend fun awaitByUrlAndMangaId(chapterUrl: String, mangaId: Long, filterScanlators: Boolean) =
        chapterRepository.getChapterByUrlAndMangaId(chapterUrl, mangaId, filterScanlators)

    fun subscribeAll(mangaId: Long, filterScanlators: Boolean) =
        chapterRepository.getChaptersAsFlow(mangaId, filterScanlators).map { raw ->
            merge(mangaId, raw.distinctChapters(), filterScanlators)
        }

    private suspend fun chaptersFromMergedSources(
        mangaId: Long,
        filterScanlators: Boolean,
    ): List<MergedChapters> {
        // Exclusions are saved on the library entry, and the query only matches a row's own manga.
        val excluded = if (filterScanlators) excludedScanlators.getExcludedScanlators(mangaId) else emptySet()
        return mergedSources.await(mangaId).filter { it.updatesEnabled }.mapNotNull { merge ->
            // Each merged source keeps its own manga row, so its chapters sync and download
            // under a real source of their own. Here we only borrow them for the reading list.
            val childId = getManga.awaitByUrlAndSource(merge.url, merge.source)?.id ?: return@mapNotNull null
            MergedChapters(
                priority = merge.priority,
                lang = sourceManager.getOrStub(merge.source).lang,
                chapters = chapterRepository.getChapters(childId, filterScanlators)
                    .filterNot { it.scanlator in excluded },
            )
        }
    }

    private suspend fun langOf(mangaId: Long): String =
        getManga.awaitById(mangaId)?.let { sourceManager.getOrStub(it.source).lang }.orEmpty()
}

/** One merged source's contribution to a manga's reading list. */
data class MergedChapters(
    val priority: Int,
    val lang: String,
    val chapters: List<Chapter>,
)

/** The manga's own chapters outrank every merged source. */
private const val OWN_PRIORITY = Int.MIN_VALUE

/**
 * Chapter numbers are Float here but REAL in the database, so two rows for the same chapter
 * can differ in the last bits. Chapters are never a thousandth apart in practice.
 */
internal fun chapterNumberKey(number: Float): Int = (number * 1000f).roundToInt()

private fun Chapter.numberKey(): Int = chapterNumberKey(chapter_number)

/**
 * Folds the [extra] sources' chapter lists into [own], keeping one row per chapter number.
 *
 * The row kept for a number is the one from the highest-priority source that has it, so a manga
 * whose primary covers 1-15 and whose merged source covers 1-20 shows its own 1-15 plus only the
 * new 16-20. The choice is deterministic: the same row keeps being shown, so read state stays
 * attached to it instead of flickering between sources.
 *
 * Sources in different languages collapse into that same single row rather than one row per
 * language — chapter 5 is chapter 5 whoever translated it. The losing languages are not thrown
 * away though: the surviving row lists them in [Chapter.alternates], which is what lets the
 * chapter list show a flag per language and offer the choice when the row is opened.
 *
 * A non-empty [order] (preferred scanlators, best first, exact names) outranks source priority,
 * and the surviving row then lists the whole group in `alternates`, itself first, so read marks
 * reach the hidden rows. Without merged sources, a number no listed group released keeps all its
 * rows, as do unnumbered chapters.
 */
// ponytail: collapses by number only, so multi-part or per-season chapters reusing a number
// hide each other. Opt-in per series; group by name too if that bites.
internal fun mergeChapters(
    own: List<Chapter>,
    ownLang: String,
    extra: List<MergedChapters>,
    order: List<String> = emptyList(),
): List<Chapter> {
    if (extra.isEmpty() && order.isEmpty()) return own

    val rankOf = order.withIndex().associate { it.value to it.index }
    fun Ranked.rank() = rankOf[chapter.scanlator] ?: Int.MAX_VALUE

    val ranked = own.map { Ranked(OWN_PRIORITY, ownLang, it) } +
        extra.flatMap { merged -> merged.chapters.map { Ranked(merged.priority, merged.lang, it) } }

    val (numbered, unnumbered) = ranked.partition { it.chapter.isRecognizedNumber }

    val merged = numbered
        .groupBy { it.chapter.numberKey() }
        .flatMap { (_, group) ->
            if (extra.isEmpty() && group.all { it.rank() == Int.MAX_VALUE }) {
                return@flatMap group.map { it.chapter }
            }
            val ordered = group.sortedWith(compareBy<Ranked> { it.rank() }.thenBy { it.priority })
            // One entry per language: two sources in the same language are the same read, and
            // offering to pick between them would be a choice about nothing. With a scanlator
            // order the hidden rows are all kept, see above.
            val alternates = if (order.isEmpty()) ordered.distinctBy { it.lang } else ordered
            listOf(
                ordered.first().chapter.copy().also { row ->
                    // Read state lives on whichever row the user happened to open. OR it across
                    // the group so that reordering the sources later — which can change the
                    // winning row — never makes finished chapters look unread again.
                    row.read = group.any { it.chapter.read }
                    row.bookmark = group.any { it.chapter.bookmark }
                    if (alternates.size > 1) row.alternates = alternates.map { it.chapter }
                },
            )
        }

    // A single source's own list: nothing to match across, and its order still means something.
    if (extra.isEmpty()) return (merged + unnumbered.map { it.chapter }).sortedBy { it.source_order }

    // An unrecognised number has nothing to be grouped by, so these are matched on their name
    // instead: one row per distinct title, from the highest-priority source that has it. They used
    // to be dropped outright for merged sources, which hid every oneshot, extra and special the
    // merged source carried — and a name is what tells two of those apart anyway.
    val extras = unnumbered
        .groupBy { it.chapter.name.trim().lowercase() }
        .map { (_, group) ->
            val ordered = group.sortedBy { it.priority }
            ordered.first().chapter.copy().apply {
                read = group.any { it.chapter.read }
                bookmark = group.any { it.chapter.bookmark }
            }
        }

    return (merged + extras)
        .sortedByDescending { it.chapter_number }
        // Source order is meaningless across sources, so rebuild it for the merged list.
        // These are copies, so nothing is written back to the database.
        .onEachIndexed { index, chapter -> chapter.source_order = index }
}

/**
 * One row per chapter within a single source's own list.
 *
 * `syncChaptersWithSource` only ever dedupes on url, so a source that lists the same chapter twice
 * — a repost under a new url, the same upload returned by two of its endpoints — stores both rows
 * and the chapter shows up twice. Same name, same number and same scanlator is that duplicate:
 * two scanlators releasing chapter 5, or two chapters a source numbered apart, are real choices
 * and both stay.
 *
 * The first row wins, so the source's own ordering decides and the same row keeps being shown.
 * Read state, bookmark and page progress are folded onto it, since the user may well have read the
 * copy that loses.
 */
internal fun List<Chapter>.distinctChapters(): List<Chapter> {
    val groups = groupBy { it.duplicateKey() }
    if (groups.size == size) return this
    return groups.values.map { group ->
        if (group.size == 1) return@map group.first()
        group.first().copy().apply {
            read = group.any { it.read }
            bookmark = group.any { it.bookmark }
            last_page_read = group.maxOf { it.last_page_read }
            pages_left = group.minOf { it.pages_left }
        }
    }
}

private fun Chapter.duplicateKey() =
    Triple(name.trim().lowercase(), scanlator?.trim()?.lowercase().orEmpty(), chapterNumberKey(chapter_number))

private data class Ranked(val priority: Int, val lang: String, val chapter: Chapter)

/**
 * [this] with the row that stands for [chapterId] replaced by that chapter itself.
 *
 * [mergeChapters] keeps one row per chapter number, so the translations that lost the row exist
 * only inside [Chapter.alternates] — opening one would otherwise not be in the list at all. The
 * row's place in the list is kept, so only the language of that one chapter changes.
 *
 * Returns the list unchanged when [chapterId] is already a row of its own, which is every
 * unmerged manga.
 */
fun List<Chapter>.withAlternate(chapterId: Long): List<Chapter> {
    if (any { it.id == chapterId }) return this
    return map { row ->
        row.alternates.find { it.id == chapterId }
            ?.copy()
            ?.apply { source_order = row.source_order }
            ?: row
    }
}
