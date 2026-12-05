package karasu.domain.library

import eu.kanade.tachiyomi.domain.manga.models.Manga

/**
 * The picks worth adding: not in the library by id or by title, each once.
 *
 * ponytail: two picks sharing a title count as one series, as the duplicate check would see them.
 */
internal inline fun List<Manga>.bulkAddable(isDuplicate: (Manga) -> Boolean): List<Manga> =
    distinctBy { it.id }
        .filterNot { it.favorite }
        .distinctBy { it.title.lowercase() }
        .filterNot(isDuplicate)
