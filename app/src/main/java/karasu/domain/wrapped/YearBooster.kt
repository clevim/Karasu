package karasu.domain.wrapped

import karasu.domain.releases.Release
import karasu.domain.releases.canonicalGenre
import kotlin.math.ln

/**
 * A new series to start: [because] is the year's series it was picked for, and [shared] the
 * genres the two have in common, as AniList names them. [because] is null for a pick that only
 * follows the year's genres as a whole.
 */
data class BoosterPick(val release: Release, val because: String?, val shared: List<String>)

/**
 * New series for the year's last story, from the "Releases" window, minus what is already in the
 * library. Each of the year's top series gets its own picks in turn, best ranked first: new series
 * that share most of its genres, so "because you read X" is true of every card. What is left of
 * [limit] after that follows the year's favourite genres. Popularity and score break ties, so a
 * well-liked match comes before an obscure one.
 *
 * Genres on both sides go through [canonicalGenre]: the library tags in the source's language
 * and the releases in AniList's English, and only a shared name says the two are alike.
 */
fun pickBooster(
    releases: List<Release>,
    inLibrary: (Release) -> Boolean,
    top: List<YearInReview.TopSeries>,
    genres: List<Pair<String, Int>>,
    limit: Int = 8,
    perSeries: Int = 2,
): List<BoosterPick> {
    val mostPopular = releases.maxOfOrNull { it.popularity ?: 0 }?.coerceAtLeast(1) ?: 1
    val candidates = releases
        .filterNot(inLibrary)
        .filter { it.cover != null }
        .map { release ->
            val kinds = release.genres.mapNotNull(::canonicalGenre).toSet()
            val popular = ln(1f + (release.popularity ?: 0)) / ln(1f + mostPopular)
            val liked = (release.score ?: 60) / 100f
            Candidate(release, kinds, popular * 0.6f + liked * 0.4f)
        }
        .filter { it.genres.isNotEmpty() }

    val taken = mutableSetOf<String>()
    val picks = mutableListOf<BoosterPick>()
    val seeds = top.mapNotNull { series ->
        // In the series' own order: its first tags are usually its main ones.
        val wanted = series.genres.mapNotNull(::canonicalGenre).distinct()
        if (wanted.isEmpty()) null else series to wanted
    }
    // Round by round, so the first top series doesn't take every card: its best, then the
    // second's best, and so on, before anyone's second pick.
    repeat(perSeries) {
        seeds.forEach { (series, wanted) ->
            if (picks.size >= limit) return@forEach
            // Most of the series' genres, or all of them when it has few: one shared genre out
            // of five is how "Drama because you read an action series" happens.
            val needed = minOf(2, wanted.size)
            val best = candidates
                .filter { it.release.id !in taken }
                .map { it to it.genres.filter { genre -> genre in wanted } }
                .filter { (_, shared) -> shared.size >= needed }
                .maxByOrNull { (candidate, shared) ->
                    val overlap = shared.size.toFloat() / (candidate.genres + wanted).size
                    overlap * 2f + candidate.appeal
                }
                ?: return@forEach
            taken += best.first.release.id
            picks += BoosterPick(best.first.release, series.title, best.second.sortedBy { wanted.indexOf(it) })
        }
    }

    val weights = genres.mapNotNull { (name, count) -> canonicalGenre(name)?.let { it to count.toFloat() } }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.sum() }
    val heaviest = weights.values.maxOrNull() ?: return picks
    candidates
        .filter { it.release.id !in taken }
        .mapNotNull { candidate ->
            val shared = candidate.genres.filter { it in weights }
            if (shared.size < minOf(2, weights.size)) return@mapNotNull null
            val match = shared.sumOf { (weights[it] ?: 0f).toDouble() }.toFloat() / heaviest
            Triple(candidate, shared.sortedByDescending { weights[it] }, match * 2f + candidate.appeal)
        }
        .sortedByDescending { it.third }
        .take(limit - picks.size)
        .forEach { (candidate, shared, _) -> picks += BoosterPick(candidate.release, null, shared) }
    return picks
}

private class Candidate(val release: Release, val genres: Set<String>, val appeal: Float)
