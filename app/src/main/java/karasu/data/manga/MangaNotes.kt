package karasu.data.manga

import karasu.data.DatabaseHandler

/** The user's own notes about a series. See `manga_notes.sq`. */
class MangaNotes(private val handler: DatabaseHandler) {

    data class Note(val text: String = "", val updatedAt: Long = 0L)

    suspend fun get(mangaId: Long): Note =
        handler.awaitOneOrNull { manga_notesQueries.find(mangaId, ::Note) } ?: Note()

    /** Blank clears it, keeping the row and its date so the deletion syncs. */
    suspend fun set(mangaId: Long, notes: String, updatedAt: Long = System.currentTimeMillis()) {
        handler.await { manga_notesQueries.upsert(mangaId, notes.trim(), updatedAt) }
    }

    /** A copy for a migration or a restore: never over what is already there. */
    suspend fun setIfAbsent(mangaId: Long, notes: String, updatedAt: Long) {
        // A note with no date (another app's backup) gets 1, so it still reaches the sync.
        if ((notes.isBlank() && updatedAt == 0L) || get(mangaId) != Note()) return
        set(mangaId, notes, updatedAt.coerceAtLeast(1L))
    }
}
