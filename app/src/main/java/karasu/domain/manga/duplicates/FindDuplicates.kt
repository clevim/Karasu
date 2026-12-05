package karasu.domain.manga.duplicates

import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.domain.manga.interactor.GetManga
import karasu.domain.recommendation.TrackerExtrasStore
import karasu.domain.recommendation.boundIds
import karasu.domain.recommendation.learnedIds
import karasu.domain.recommendation.titleKey
import karasu.domain.track.interactor.GetTrack

/** One library entry as the grouping sees it: every name it goes by and its ids elsewhere. */
internal data class DuplicateCandidate(val id: Long, val titles: List<String>, val ids: Map<String, String>)

/** @param sameId false when at least one entry is only there by its name, the weaker claim. */
data class DuplicateGroup<T>(val entries: List<T>, val sameId: Boolean)

/** Library entries that look like the same series. Only suggests; nothing here merges. */
class FindDuplicates(
    private val getManga: GetManga,
    private val getTrack: GetTrack,
    private val extrasStore: TrackerExtrasStore,
) {
    suspend fun await(): List<DuplicateGroup<Manga>> {
        val favorites = getManga.awaitFavorites().filter { it.id != null }.distinctBy { it.id }
        val tracks = getTrack.awaitAll().groupBy { it.manga_id }
        val extras = extrasStore.all()
        val candidates = favorites.map { manga ->
            val id = manga.id!!
            DuplicateCandidate(
                id = id,
                titles = listOf(manga.title) + extras[id]?.allTitles.orEmpty(),
                ids = learnedIds(extras[id]) + boundIds(tracks[id].orEmpty()),
            )
        }
        val byId = favorites.associateBy { it.id!! }
        return groupDuplicates(candidates).map { group ->
            DuplicateGroup(group.entries.map { byId.getValue(it) }, group.sameId)
        }
    }
}

/**
 * Joins entries sharing an id, then entries sharing a name, unless the two sides have different
 * ids in the same namespace: that is two series with one name.
 */
internal fun groupDuplicates(entries: List<DuplicateCandidate>): List<DuplicateGroup<Long>> {
    val parent = IntArray(entries.size) { it }
    fun root(i: Int): Int = if (parent[i] == i) i else root(parent[i]).also { parent[i] = it }
    val ids = entries.map { entry ->
        entry.ids.mapValuesTo(mutableMapOf<String, MutableSet<String>>()) { mutableSetOf(it.value) }
    }
    val byName = BooleanArray(entries.size)

    fun join(a: Int, b: Int, name: Boolean) {
        val x = root(a)
        val y = root(b)
        if (x == y) return
        val conflict = ids[x].any { (space, values) -> ids[y][space]?.let { other -> values.none { it in other } } == true }
        if (name && conflict) return
        parent[y] = x
        ids[y].forEach { (space, values) -> ids[x].getOrPut(space) { mutableSetOf() }.addAll(values) }
        byName[x] = byName[x] || byName[y] || name
    }

    fun joinSharing(name: Boolean, keys: (DuplicateCandidate) -> Collection<Any>) {
        entries.indices
            .flatMap { i -> keys(entries[i]).map { it to i } }
            .groupBy({ it.first }, { it.second })
            .values
            .forEach { same ->
                same.forEachIndexed { n, a -> same.drop(n + 1).forEach { b -> join(a, b, name) } }
            }
    }

    joinSharing(name = false) { it.ids.toList() }
    // Shorter keys are too common to mean anything.
    joinSharing(name = true) { entry -> entry.titles.map { it.titleKey() }.filter { it.length >= 3 }.toSet() }

    return entries.indices
        .groupBy { root(it) }
        .filterValues { it.size > 1 }
        .map { (root, members) -> DuplicateGroup(members.map { entries[it].id }, sameId = !byName[root]) }
}
