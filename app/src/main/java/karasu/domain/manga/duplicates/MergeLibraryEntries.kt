package karasu.domain.manga.duplicates

import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.data.manga.MangaNotes
import karasu.data.manga.PageBookmarks
import karasu.domain.category.interactor.GetCategories
import karasu.domain.category.interactor.SetMangaCategories
import karasu.domain.manga.interactor.GetExcludedScanlators
import karasu.domain.manga.interactor.SetExcludedScanlators
import karasu.domain.manga.interactor.UpdateManga
import karasu.domain.manga.merged.interactor.MergedSources
import karasu.domain.manga.models.MangaUpdate
import karasu.domain.track.interactor.GetTrack
import karasu.domain.track.interactor.InsertTrack

/**
 * Folds a library entry into another one of the same series. Neither method syncs: the caller runs
 * `MergedSourceSync` and decides what to do when the network fails.
 */
class MergeLibraryEntries(
    private val mergedSources: MergedSources,
    private val getCategories: GetCategories,
    private val setMangaCategories: SetMangaCategories,
    private val getTrack: GetTrack,
    private val insertTrack: InsertTrack,
    private val updateManga: UpdateManga,
    private val mangaNotes: MangaNotes,
    private val pageBookmarks: PageBookmarks,
    private val getExcludedScanlators: GetExcludedScanlators,
    private val setExcludedScanlators: SetExcludedScanlators,
) {
    /**
     * Links [duplicate]'s source to [keeper] and folds it in. False, with nothing changed, when
     * [keeper] already has that source: one link per source, so it can only be removed.
     */
    suspend fun await(keeper: Manga, duplicate: Manga): Boolean {
        if (keeper.id == duplicate.id) return false
        if (!mergedSources.addAtEnd(keeper.id!!, duplicate.source, duplicate.url, ownSource = keeper.source)) return false
        fold(keeper, duplicate)
        return true
    }

    /**
     * What [duplicate] had that [keeper] lacks comes along: merged sources, categories, tracks,
     * notes, saved pages and excluded scanlators.
     * Its read state is on its own rows, which the merged list reads, so nothing is lost by
     * unfavouriting it. [duplicate]'s source must already be linked.
     */
    suspend fun fold(keeper: Manga, duplicate: Manga) {
        val keeperId = keeper.id!!
        val duplicateId = duplicate.id!!
        mergedSources.await(duplicateId).forEach { merge ->
            val added = mergedSources.addAtEnd(keeperId, merge.source, merge.url, ownSource = keeper.source)
            if (added && !merge.updatesEnabled) mergedSources.setReserve(keeperId, merge.source, true)
        }

        val mine = getCategories.awaitByMangaId(keeperId).mapNotNull { it.id?.toLong() }
        val theirs = getCategories.awaitByMangaId(duplicateId).mapNotNull { it.id?.toLong() }
        if ((theirs - mine.toSet()).isNotEmpty()) {
            setMangaCategories.await(keeperId, (mine + theirs).distinct())
        }

        val tracked = getTrack.awaitAllByMangaId(keeperId).map { it.sync_id }.toSet()
        getTrack.awaitAllByMangaId(duplicateId).filterNot { it.sync_id in tracked }.forEach { track ->
            track.id = null
            track.manga_id = keeperId
            insertTrack.await(track)
        }

        val note = mangaNotes.get(duplicateId)
        mangaNotes.setIfAbsent(keeperId, note.text, note.updatedAt)

        pageBookmarks.getByManga(duplicateId).forEach { old ->
            val new = old.copy(mangaId = keeperId)
            pageBookmarks.insert(new)
            val picture = pageBookmarks.thumbnail(old)
            if (picture.exists()) picture.copyTo(pageBookmarks.thumbnail(new), overwrite = true)
            pageBookmarks.delete(old)
        }

        val excluded = getExcludedScanlators.await(duplicateId)
        if (excluded.isNotEmpty()) {
            setExcludedScanlators.await(keeperId, getExcludedScanlators.await(keeperId).toSet() + excluded)
        }

        // Left behind, they would give each of those chapters a second, hidden owner.
        mergedSources.clear(duplicateId)
        updateManga.await(MangaUpdate(id = duplicateId, favorite = false))
    }
}
