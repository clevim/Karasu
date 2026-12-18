package karasu.domain.wrapped

import karasu.domain.releases.Release
import kotlin.math.ln

/** A new series to start, and the year's series it is picked for. */
data class BoosterPick(val release: Release, val because: String?)

/**
 * New series for the year's last story, from the "Releases" window: the ones whose genres the year's
 * reading leaned on most, minus what is already in the library. Popularity and score break ties,
 * so a well-liked match comes before an obscure one.
 */
fun pickBooster(
    releases: List<Release>,
    inLibrary: (Release) -> Boolean,
    top: List<YearInReview.TopSeries>,
    genres: List<Pair<String, Int>>,
    limit: Int = 8,
): List<BoosterPick> {
    val weights = genres.associate { (name, count) -> name.lowercase() to count.toFloat() }
    val heaviest = weights.values.maxOrNull() ?: 1f
    val mostPopular = releases.maxOfOrNull { it.popularity ?: 0 }?.coerceAtLeast(1) ?: 1
    return releases.asSequence()
        .filterNot(inLibrary)
        .filter { it.cover != null }
        .map { release ->
            val wanted = release.genres.map { it.lowercase() }
            val match = wanted.sumOf { (weights[it] ?: 0f).toDouble() }.toFloat() / heaviest
            val popular = ln(1f + (release.popularity ?: 0)) / ln(1f + mostPopular)
            val liked = (release.score ?: 60) / 100f
            release to (match * 2f + popular * 0.6f + liked * 0.4f)
        }
        .filter { (release, _) -> weights.isEmpty() || release.genres.any { it.lowercase() in weights } }
        .sortedByDescending { it.second }
        .take(limit)
        .map { (release, _) ->
            val wanted = release.genres.map { it.lowercase() }.toSet()
            val because = top.maxByOrNull { series -> series.genres.count { it.trim().lowercase() in wanted } }
                ?.takeIf { series -> series.genres.any { it.trim().lowercase() in wanted } }
            BoosterPick(release, because?.title)
        }
        .toList()
}
