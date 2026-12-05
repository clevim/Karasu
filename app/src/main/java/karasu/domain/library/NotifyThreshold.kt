package karasu.domain.library

import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Notify this series only once [n] unread chapters have arrived after [since]. */
@Serializable
data class NotifyThreshold(val n: Int, val since: Long)

/** The chapters to announce, or empty while there are still fewer than [NotifyThreshold.n]. */
fun NotifyThreshold.pending(unread: List<Chapter>): List<Chapter> =
    unread.filter { !it.read && it.date_fetch > since }
        .takeIf { it.size >= n }
        ?.sortedBy { it.chapter_number }
        .orEmpty()

// ponytail: a JSON map in one preference, keyed by manga id, so it is left out of
// backups. A column on `mangas` is the upgrade if this should follow restores.
class NotifyThresholdStore(private val preferences: PreferencesHelper) {

    private fun read(): Map<Long, NotifyThreshold> =
        runCatching { Json.decodeFromString<Map<Long, NotifyThreshold>>(preferences.notifyThresholds().get()) }
            .getOrDefault(emptyMap())

    fun get(mangaId: Long): NotifyThreshold? = read()[mangaId]

    /** Null [threshold] goes back to notifying every chapter. */
    fun set(mangaId: Long, threshold: NotifyThreshold?) {
        val map = read().toMutableMap()
        if (threshold == null) map.remove(mangaId) else map[mangaId] = threshold
        preferences.notifyThresholds().set(Json.encodeToString<Map<Long, NotifyThreshold>>(map))
    }
}
