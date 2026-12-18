package karasu.domain.library

import eu.kanade.tachiyomi.core.preference.Preference
import kotlinx.serialization.json.Json

/** Manga id to error message of the last library update, as kept in one preference. */
fun encodeUpdateErrors(errors: Map<Long, String>): String = Json.encodeToString<Map<Long, String>>(errors)

fun decodeUpdateErrors(stored: String): Map<Long, String> =
    runCatching { Json.decodeFromString<Map<Long, String>>(stored) }.getOrDefault(emptyMap())

/**
 * Rewrites the stored errors through [transform] and returns what is kept.
 *
 * Errors are only current while the series is still failing and still in the library, so every
 * place that learns otherwise (a later update that worked, a series that left the library) edits
 * them here. Written back only when something changed, so listeners don't fire for nothing.
 * Inline so the transform can ask the database.
 */
inline fun Preference<String>.editUpdateErrors(transform: (Map<Long, String>) -> Map<Long, String>): Map<Long, String> {
    val current = decodeUpdateErrors(get())
    val next = transform(current)
    if (next != current) set(encodeUpdateErrors(next))
    return next
}
