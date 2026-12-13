package eu.kanade.tachiyomi.ui.source.browse

/**
 * The standard name of an HTTP status, as sites and browsers show it ("502 Bad gateway"). Kept in
 * English on purpose: it is the name the code goes by, and what a search for the error finds.
 * Cloudflare's own 52x codes are included, since many sources sit behind it.
 */
object HttpErrorText {
    fun reason(code: Int): String? = when (code) {
        400 -> "Bad request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not found"
        408 -> "Request timeout"
        410 -> "Gone"
        429 -> "Too many requests"
        500 -> "Internal server error"
        502 -> "Bad gateway"
        503 -> "Service unavailable"
        504 -> "Gateway timeout"
        520 -> "Web server returned an unknown error"
        521 -> "Web server is down"
        522 -> "Connection timed out"
        523 -> "Origin is unreachable"
        524 -> "A timeout occurred"
        else -> null
    }
}
