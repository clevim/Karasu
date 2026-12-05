package karasu.domain.library

import kotlinx.serialization.json.Json

/** Manga id to error message of the last library update, as kept in one preference. */
fun encodeUpdateErrors(errors: Map<Long, String>): String = Json.encodeToString<Map<Long, String>>(errors)

fun decodeUpdateErrors(stored: String): Map<Long, String> =
    runCatching { Json.decodeFromString<Map<Long, String>>(stored) }.getOrDefault(emptyMap())
