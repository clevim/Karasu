package karasu.domain.recommendation

import eu.kanade.tachiyomi.data.track.TrackManager
import karasu.domain.manga.interactor.GetManga
import karasu.domain.releases.ORIGIN_ANILIST
import karasu.domain.releases.ORIGIN_MANGADEX
import karasu.domain.releases.Release
import karasu.domain.track.interactor.GetTrack

/**
 * Every series the reader keeps or has read, as the windows of new things have to know it: none
 * of it is ever a discovery.
 *
 * The library alone is not enough. A series read straight from a source, a migration's old copy
 * and the hidden row of a merged source are not favourites, but the reader has read them, and a
 * suggestion of one of them reads as "you weren't paying attention". Each is known by every id
 * the trackers and lookups found for it and by every name it goes by, compared through
 * [titleKey] so accents, case, punctuation and a catalogue's "(Novel)" never tell two apart.
 */
class ReadingFootprint(
    val anilist: Set<String> = emptySet(),
    val mangaDex: Set<String> = emptySet(),
    val mal: Set<String> = emptySet(),
    val keys: Set<String> = emptySet(),
) {
    /** One name of a series: a hit only on a whole name, and never on one too short to mean anything. */
    fun hasName(name: String): Boolean = name.titleKey().let { it.length >= MIN_KEY && it in keys }

    fun has(release: Release): Boolean =
        (release.origin == ORIGIN_ANILIST && release.id in anilist) ||
            (release.origin == ORIGIN_MANGADEX && release.id in mangaDex) ||
            release.names.any(::hasName)

    companion object {
        /** "Ao", "Ex" and the like are other series' words too often to say anything. */
        const val MIN_KEY = 3
    }
}

class GetReadingFootprint(
    private val getManga: GetManga,
    private val getTrack: GetTrack,
    private val extras: TrackerExtrasStore,
) {
    suspend fun await(): ReadingFootprint {
        val manga = (getManga.awaitFavorites() + getManga.awaitReadNotFavorites()).filter { it.id != null }.distinctBy { it.id }
        val known = extras.all()
        val tracks = runCatching { getTrack.awaitAll() }.getOrDefault(emptyList())
        val ids = manga.mapNotNull { known[it.id]?.ids }
        fun bound(service: Long) = tracks.filter { it.sync_id == service }.map { it.media_id.toString() }
        return ReadingFootprint(
            anilist = (bound(TrackManager.ANILIST) + ids.mapNotNull { it[ExternalIds.ANILIST] }).toSet(),
            mangaDex = ids.mapNotNull { it[ExternalIds.MANGADEX] }.toSet(),
            mal = (bound(TrackManager.MYANIMELIST) + ids.mapNotNull { it[ExternalIds.MAL] }).toSet(),
            keys = manga.flatMap { listOf(it.title) + known[it.id]?.allTitles.orEmpty() }
                .map { it.titleKey() }
                .filter { it.length >= ReadingFootprint.MIN_KEY }
                .toSet(),
        )
    }
}
