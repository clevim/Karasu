package eu.kanade.tachiyomi.data.backup.create.creators

import karasu.domain.manga.interactor.GetExcludedScanlators
import karasu.domain.recommendation.TrackerExtrasStore
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupMergedSource
import eu.kanade.tachiyomi.data.backup.models.BackupPageBookmark
import eu.kanade.tachiyomi.data.backup.models.BackupReleaseRhythm
import karasu.domain.manga.interval.FetchInterval
import karasu.data.manga.MangaNotes
import karasu.data.manga.PageBookmarks
import eu.kanade.tachiyomi.data.backup.models.BackupTracking
import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import karasu.data.DatabaseHandler
import karasu.domain.category.interactor.GetCategories
import karasu.domain.chapter.interactor.GetChapter
import karasu.domain.history.interactor.GetHistory
import karasu.domain.manga.merged.interactor.MergedSources
import karasu.domain.track.interactor.GetTrack

class MangaBackupCreator(
    private val customMangaManager: CustomMangaManager = Injekt.get(),
    private val handler: DatabaseHandler = Injekt.get(),
    private val getCategories: GetCategories = Injekt.get(),
    private val getChapter: GetChapter = Injekt.get(),
    private val getHistory: GetHistory = Injekt.get(),
    private val getTrack: GetTrack = Injekt.get(),
    private val getExcludedScanlators: GetExcludedScanlators = Injekt.get(),
    private val mergedSources: MergedSources = Injekt.get(),
    private val extrasStore: TrackerExtrasStore = Injekt.get(),
    private val mangaNotes: MangaNotes = Injekt.get(),
    private val pageBookmarks: PageBookmarks = Injekt.get(),
    private val fetchInterval: FetchInterval = Injekt.get(),
) {
    suspend operator fun invoke(mangas: List<Manga>, options: BackupOptions): List<BackupManga> {
        return mangas.map {
            backupManga(it, options)
        }
    }

    /**
     * Convert a manga to Json
     *
     * @param manga manga that gets converted
     * @param options options for the backup
     * @return [BackupManga] containing manga in a serializable form
     */
    private suspend fun backupManga(manga: Manga, options: BackupOptions): BackupManga {
        val excludedScanlators = manga.id?.let { getExcludedScanlators.await(it) }.orEmpty()
        // Entry for this manga
        val mangaObject = BackupManga.copyFrom(manga, excludedScanlators, if (options.customInfo) customMangaManager else null)

        // Check if user wants chapter information in backup
        if (options.chapters) {
            // Backup all the chapters
            val chapters = manga.id?.let {
                handler.awaitList {
                    chaptersQueries.getChaptersByMangaId(
                        it,
                        0,  // We want all chapters, so ignore scanlator filter
                        BackupChapter::mapper)
                }
            }.orEmpty()
            if (chapters.isNotEmpty()) {
                mangaObject.chapters = chapters
            }
        }

        // Check if user wants category information in backup
        if (options.categories) {
            // Backup categories for this manga
            val categoriesForManga = manga.id?.let {
                getCategories.awaitByMangaId(it)
            }.orEmpty()
            if (categoriesForManga.isNotEmpty()) {
                mangaObject.categories = categoriesForManga.mapNotNull { it.order }
            }
        }

        // Check if user wants track information in backup
        if (options.tracking) {
            val tracks = manga.id?.let {
                getTrack.awaitAllByMangaId(it)
            }.orEmpty()
            if (tracks.isNotEmpty()) {
                mangaObject.tracking = tracks.map { BackupTracking.copyFrom(it) }
            }
        }

        // Check if user wants history information in backup
        if (options.history) {
            val historyForManga = manga.id?.let {
                getHistory.awaitAllByMangaId(it)
            }.orEmpty()
            if (historyForManga.isNotEmpty()) {
                val history = historyForManga.mapNotNull { history ->
                    val url = getChapter.awaitById(history.chapter_id)?.url
                    url?.let { BackupHistory(url, history.last_read, history.time_read) }
                }
                if (history.isNotEmpty()) {
                    mangaObject.history = history
                }
            }
        }

        mangaObject.extras = extrasStore.get(manga.id)?.let(extrasStore::encode)

        manga.id?.let { id ->
            val note = mangaNotes.get(id)
            mangaObject.notes = note.text
            mangaObject.notesUpdatedAt = note.updatedAt
            mangaObject.pageBookmarks = pageBookmarks.getByManga(id).map {
                BackupPageBookmark(it.chapterUrl, it.page, it.note, it.createdAt)
            }
            mangaObject.releaseRhythm = fetchInterval.awaitOne(id)?.let { (estimate, manualDays) ->
                BackupReleaseRhythm(estimate.nextRelease, estimate.interval, estimate.spread, manualDays)
            }
        }

        // Merged sources ride along with the chapters they contribute; without them the
        // restored manga would silently lose every chapter its own source doesn't have.
        if (options.chapters) {
            val merges = manga.id?.let { mergedSources.await(it) }.orEmpty()
            if (merges.isNotEmpty()) {
                mangaObject.mergedSources = merges.map {
                    BackupMergedSource(it.source, it.url, it.priority, it.updatesEnabled)
                }
            }
        }

        return mangaObject
    }
}
