package eu.kanade.tachiyomi.data.backup.restore.restorers

import karasu.domain.recommendation.TrackerExtrasStore
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupMergedSource
import karasu.domain.manga.interval.FetchInterval
import karasu.domain.manga.interval.ReleaseEstimate
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.History
import eu.kanade.tachiyomi.data.database.models.create
import eu.kanade.tachiyomi.data.database.models.MangaCategory
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.util.manga.MangaUtil
import eu.kanade.tachiyomi.util.system.launchNow
import kotlin.math.max
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import karasu.data.DatabaseHandler
import karasu.data.manga.MangaNotes
import karasu.data.manga.PageBookmark
import karasu.data.manga.PageBookmarks
import karasu.domain.category.interactor.GetCategories
import karasu.domain.category.interactor.SetMangaCategories
import karasu.domain.chapter.interactor.GetChapter
import karasu.domain.chapter.interactor.InsertChapter
import karasu.domain.chapter.interactor.UpdateChapter
import karasu.domain.history.interactor.GetHistory
import karasu.domain.history.interactor.UpsertHistory
import karasu.domain.library.custom.model.CustomMangaInfo
import karasu.domain.manga.interactor.GetExcludedScanlators
import karasu.domain.manga.interactor.GetManga
import karasu.domain.manga.interactor.InsertManga
import karasu.domain.manga.interactor.UpdateManga
import karasu.domain.manga.merged.interactor.MergedSources
import karasu.domain.track.interactor.GetTrack
import karasu.domain.track.interactor.InsertTrack

class MangaBackupRestorer(
    private val customMangaManager: CustomMangaManager = Injekt.get(),
    private val handler: DatabaseHandler = Injekt.get(),
    private val getCategories: GetCategories = Injekt.get(),
    private val setMangaCategories: SetMangaCategories = Injekt.get(),
    private val getChapter: GetChapter = Injekt.get(),
    private val insertChapter: InsertChapter = Injekt.get(),
    private val updateChapter: UpdateChapter = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val insertManga: InsertManga = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val getHistory: GetHistory = Injekt.get(),
    private val upsertHistory: UpsertHistory = Injekt.get(),
    private val getTrack: GetTrack = Injekt.get(),
    private val insertTrack: InsertTrack = Injekt.get(),
    private val getExcludedScanlators: GetExcludedScanlators = Injekt.get(),
    private val mergedSources: MergedSources = Injekt.get(),
    private val extrasStore: TrackerExtrasStore = Injekt.get(),
    private val mangaNotes: MangaNotes = Injekt.get(),
    private val pageBookmarks: PageBookmarks = Injekt.get(),
    private val fetchInterval: FetchInterval = Injekt.get(),
) {
    suspend fun restoreManga(
        backupManga: BackupManga,
        backupCategories: List<BackupCategory>,
        onComplete: (Manga) -> Unit,
        onError: (Manga, Throwable) -> Unit,
    ) {
        val manga = backupManga.getMangaImpl()
        val chapters = backupManga.getChaptersImpl()
        val categories = backupManga.categories
        val history =
            backupManga.brokenHistory.map { BackupHistory(it.url, it.lastRead, it.readDuration) } + backupManga.history
        val tracks = backupManga.getTrackingImpl()
        val customManga = backupManga.getCustomMangaInfo()
        val filteredScanlators = backupManga.excludedScanlators

        try {
            val dbManga = getManga.awaitByUrlAndSource(manga.url, manga.source)
            if (dbManga == null) {
                // Manga not in database
                restoreNewManga(manga, chapters, categories, history, tracks, backupCategories, filteredScanlators, customManga)
            } else {
                // Manga in database
                // Copy information from manga already in database
                manga.id = dbManga.id
                manga.copyFrom(dbManga)
                updateManga.await(manga.toMangaUpdate())
                // Fetch rest of manga information
                restoreExistingManga(manga, chapters, categories, history, tracks, backupCategories, filteredScanlators, customManga)
            }
            manga.id?.let { restoreMergedSources(it, manga.title, backupManga.mergedSources) }
            // Only where this install knows nothing yet: a fresher lookup here beats an old one.
            val extra = backupManga.extras?.let(extrasStore::decode)
            val id = manga.id
            if (extra != null && id != null) {
                val local = extrasStore.get(id)
                if (local == null) {
                    extrasStore.putAll(mapOf(id to extra))
                } else if (local.scanlatorOrder.isEmpty() && extra.scanlatorOrder.isNotEmpty()) {
                    // The reader's own choice, not a lookup: it comes back even where lookups exist.
                    extrasStore.update(id) { it.copy(scanlatorOrder = extra.scanlatorOrder) }
                }
            }
            if (id != null) {
                mangaNotes.setIfAbsent(id, backupManga.notes, backupManga.notesUpdatedAt)
                backupManga.pageBookmarks.forEach {
                    pageBookmarks.insert(PageBookmark(id, it.chapterUrl, it.page, it.note, it.createdAt))
                }
                backupManga.releaseRhythm?.takeIf { it.interval > 0 }?.let { rhythm ->
                    fetchInterval.restore(
                        id,
                        ReleaseEstimate(rhythm.nextRelease, rhythm.interval, rhythm.spread),
                        rhythm.manualIntervalDays,
                        chapters = { getChapter.awaitAll(id, false) },
                    )
                }
            }
        } catch (e: Exception) {
            onError(manga, e)
        }

        onComplete(manga)
        LibraryUpdateJob.updateMutableFlow.tryEmit(manga.id)
    }

    /**
     * Fetches manga information
     *
     * @param manga manga that needs updating
     * @param chapters chapters of manga that needs updating
     * @param categories categories that need updating
     */
    private suspend fun restoreNewManga(
        manga: Manga,
        chapters: List<Chapter>,
        categories: List<Int>,
        history: List<BackupHistory>,
        tracks: List<Track>,
        backupCategories: List<BackupCategory>,
        filteredScanlators: List<String>,
        customManga: CustomMangaInfo?,
    ) {
        val fetchedManga = manga.also {
            it.initialized = it.description != null
            it.id = insertManga.await(it)
        }
        fetchedManga.id ?: return

        restoreChapters(fetchedManga, chapters)
        restoreExtras(fetchedManga, categories, history, tracks, backupCategories, filteredScanlators, customManga)
    }

    /**
     * Relinks the sources merged into this manga.
     *
     * A merged source's manga row isn't a favourite, so the backup doesn't carry it. The bare
     * row created here is enough for the merge to resolve; the next refresh fills in the
     * details and the chapters.
     */
    private suspend fun restoreMergedSources(
        mangaId: Long,
        title: String,
        merges: List<BackupMergedSource>,
    ) {
        if (merges.isEmpty()) return
        val alreadyMerged = mergedSources.await(mangaId).map { it.source }.toSet()
        merges.filterNot { it.source in alreadyMerged }.forEach { merge ->
            if (getManga.awaitByUrlAndSource(merge.url, merge.source) == null) {
                insertManga.await(Manga.create(merge.url, title, merge.source))
            }
            mergedSources.add(mangaId, merge.source, merge.url, merge.priority)
            if (!merge.updatesEnabled) mergedSources.setReserve(mangaId, merge.source, true)
        }
    }

    private suspend fun restoreExistingManga(
        backupManga: Manga,
        chapters: List<Chapter>,
        categories: List<Int>,
        history: List<BackupHistory>,
        tracks: List<Track>,
        backupCategories: List<BackupCategory>,
        filteredScanlators: List<String>,
        customManga: CustomMangaInfo?,
    ) {
        restoreChapters(backupManga, chapters)
        restoreExtras(backupManga, categories, history, tracks, backupCategories, filteredScanlators, customManga)
    }

    private suspend fun restoreChapters(manga: Manga, chapters: List<Chapter>) {
        // Unmerged: chapters are matched by url below and have their ids copied over, so a
        // merged list could hand this manga an id belonging to another source's manga row.
        val dbChapters = getChapter.awaitAllRaw(manga.id!!, false)

        chapters.forEach { chapter ->
            val dbChapter = dbChapters.find { it.url == chapter.url }
            if (dbChapter != null) {
                chapter.id = dbChapter.id
                chapter.copyFrom(dbChapter as SChapter)
                if (dbChapter.read && !chapter.read) {
                    chapter.read = dbChapter.read
                    chapter.last_page_read = dbChapter.last_page_read
                } else if (chapter.last_page_read == 0 && dbChapter.last_page_read != 0) {
                    chapter.last_page_read = dbChapter.last_page_read
                }
                if (!chapter.bookmark && dbChapter.bookmark) {
                    chapter.bookmark = dbChapter.bookmark
                }
            }

            chapter.manga_id = manga.id
        }

        val newChapters = chapters.groupBy { it.id != null }
        newChapters[true]?.let { updateChapter.awaitAll(it.map(Chapter::toProgressUpdate)) }
        newChapters[false]?.let { insertChapter.awaitBulk(it) }
    }

    private suspend fun restoreExtras(
        manga: Manga,
        categories: List<Int>,
        history: List<BackupHistory>,
        tracks: List<Track>,
        backupCategories: List<BackupCategory>,
        filteredScanlators: List<String>,
        customManga: CustomMangaInfo?,
    ) {
        restoreCategories(manga, categories, backupCategories)
        restoreHistoryForManga(history)
        restoreTrackForManga(manga, tracks)
        restoreFilteredScanlatorsForManga(manga, filteredScanlators)
        customManga?.let {
            it.mangaId = manga.id!!
            launchNow {
                customMangaManager.saveMangaInfo(it)
            }
        }
    }

    /**
     * Restores the categories a manga is in.
     *
     * @param manga the manga whose categories have to be restored.
     * @param categories the categories to restore.
     */
    private suspend fun restoreCategories(manga: Manga, categories: List<Int>, backupCategories: List<BackupCategory>) {
        val dbCategories = getCategories.await()
        val mangaCategoriesToUpdate = ArrayList<MangaCategory>(categories.size)
        categories.forEach { backupCategoryOrder ->
            backupCategories.firstOrNull {
                it.order == backupCategoryOrder
            }?.let { backupCategory ->
                dbCategories.firstOrNull { dbCategory ->
                    dbCategory.name == backupCategory.name
                }?.let { dbCategory ->
                    mangaCategoriesToUpdate += MangaCategory.create(manga, dbCategory)
                }
            }
        }

        // Update database
        if (mangaCategoriesToUpdate.isNotEmpty()) {
            setMangaCategories.awaitAll(listOf(manga.id!!), mangaCategoriesToUpdate)
        }
    }

    /**
     * Restore history from Json
     *
     * @param history list containing history to be restored
     */
    internal suspend fun restoreHistoryForManga(history: List<BackupHistory>) {
        // List containing history to be updated
        val historyToBeUpdated = ArrayList<History>(history.size)
        for ((url, lastRead, readDuration) in history) {
            val dbHistory = handler.awaitOneOrNull { historyQueries.getByChapterUrl(url, History::mapper) }
            // Check if history already in database and update
            if (dbHistory != null) {
                dbHistory.apply {
                    last_read = max(lastRead, dbHistory.last_read)
                    time_read = max(readDuration, dbHistory.time_read)
                }
                historyToBeUpdated.add(dbHistory)
            } else {
                // If not in database create
                getChapter.awaitByUrl(url, false)?.let {
                    val historyToAdd = History.create(it).apply {
                        last_read = lastRead
                        time_read = readDuration
                    }
                    historyToBeUpdated.add(historyToAdd)
                }
            }
        }
        upsertHistory.awaitBulk(historyToBeUpdated)
    }

    /**
     * Restores the sync of a manga.
     *
     * @param manga the manga whose sync have to be restored.
     * @param tracks the track list to restore.
     */
    private suspend fun restoreTrackForManga(manga: Manga, tracks: List<Track>) {
        // Fix foreign keys with the current manga id
        tracks.map { it.manga_id = manga.id!! }

        // Get tracks from database
        val dbTracks = getTrack.awaitAllByMangaId(manga.id!!)
        val trackToUpdate = mutableListOf<Track>()

        tracks.forEach { track ->
            var isInDatabase = false
            for (dbTrack in dbTracks) {
                if (track.sync_id == dbTrack.sync_id) {
                    // The sync is already in the db, only update its fields
                    if (track.media_id != dbTrack.media_id) {
                        dbTrack.media_id = track.media_id
                    }
                    if (track.library_id != dbTrack.library_id) {
                        dbTrack.library_id = track.library_id
                    }
                    dbTrack.last_chapter_read = max(dbTrack.last_chapter_read, track.last_chapter_read)
                    isInDatabase = true
                    trackToUpdate.add(dbTrack)
                    break
                }
            }
            if (!isInDatabase) {
                // Insert new sync. Let the db assign the id
                track.id = null
                trackToUpdate.add(track)
            }
        }
        // Update database
        if (trackToUpdate.isNotEmpty()) {
            insertTrack.awaitBulk(trackToUpdate)
        }
    }

    private suspend fun restoreFilteredScanlatorsForManga(manga: Manga, filteredScanlators: List<String>) {
        val currentExcluded = manga.id?.let { getExcludedScanlators.await(it) }.orEmpty()
        val actualList = currentExcluded + filteredScanlators
        MangaUtil.setScanlatorFilter(manga, actualList.toSet())
    }
}
