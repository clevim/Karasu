package karasu.domain.releases

import eu.kanade.tachiyomi.source.model.SManga
import karasu.domain.recommendation.array
import karasu.domain.recommendation.int
import karasu.domain.recommendation.isLatin
import karasu.domain.recommendation.text
import karasu.domain.recommendation.titleKey
import karasu.domain.recommendation.trackerStatusOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.util.Calendar
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * One series that started in the last few months, as the "Releases" window lists it. Not a manga
 * of any source: it has no chapters, only what a catalogue says about it, and [names] is what the
 * reader's own sources are searched by.
 */
@Serializable
data class Release(
    /** [ORIGIN_ANILIST] or [ORIGIN_MANGADEX]: the catalogue [id] belongs to. */
    val origin: String,
    val id: String,
    val title: String,
    /** Every name, [title] first. */
    val names: List<String>,
    val cover: String? = null,
    /** JP, KR, CN or TW, as AniList spells a country; MangaDex's languages are mapped to these. */
    val country: String? = null,
    /** An [SManga] status, or null when the catalogue has none yet. */
    val status: Int? = null,
    /** When it started, as yyyymmdd; a missing day or month counts as the first. */
    val start: Int? = null,
    val genres: List<String> = emptyList(),
    val popularity: Int? = null,
    /** 0–100. */
    val score: Int? = null,
    val url: String,
) {
    /** "manga", "manhwa" or "manhua". */
    val type: String? get() = typeOf(country)
}

/** The last list fetched, on disk. Never two catalogues mixed: [origin] says which one this is. */
@Serializable
data class ReleasesSnapshot(
    val origin: String,
    val fetchedAt: Long,
    val items: List<Release>,
    /** [SNAPSHOT_FORMAT] when saved; an older list is fetched again, whatever its age. */
    val format: Int = 0,
    /** How many series were asked for: a different count in the settings fetches again. */
    val requested: Int = 100,
)

/** 1: an English synonym as the title when AniList has no English one; no one-shots. */
const val SNAPSHOT_FORMAT = 1

const val ORIGIN_ANILIST = "anilist"
const val ORIGIN_MANGADEX = "mangadex"

const val TYPE_MANGA = "manga"
const val TYPE_MANHWA = "manhwa"
const val TYPE_MANHUA = "manhua"

/** The window always covers this many months; the period filter narrows it locally. */
const val RELEASE_WINDOW_MONTHS = 6

fun typeOf(country: String?): String? = when (country?.uppercase()) {
    "JP" -> TYPE_MANGA
    "KR" -> TYPE_MANHWA
    "CN", "TW", "HK" -> TYPE_MANHUA
    else -> null
}

/** [now] minus [months], as yyyymmdd. */
fun monthsAgo(now: Long, months: Int): Int {
    val calendar = Calendar.getInstance().apply {
        timeInMillis = now
        add(Calendar.MONTH, -months)
    }
    return calendar.get(Calendar.YEAR) * 10_000 + (calendar.get(Calendar.MONTH) + 1) * 100 + calendar.get(Calendar.DAY_OF_MONTH)
}

/** What the window shows for a set of filters. Everything here is local: no filter fetches. */
data class ReleaseFilters(
    val months: Int = RELEASE_WINDOW_MONTHS,
    /** Empty for every type. */
    val types: Set<String> = emptySet(),
    /** Every one must be on the series. */
    val genres: Set<String> = emptySet(),
    /** Empty for every status. */
    val statuses: Set<Int> = emptySet(),
    val query: String = "",
)

internal fun filterReleases(
    items: List<Release>,
    filters: ReleaseFilters,
    now: Long,
    inLibrary: (Release) -> Boolean = { false },
): List<Release> {
    val since = monthsAgo(now, filters.months)
    val wantedGenres = filters.genres.map { it.lowercase() }
    return items.filter { item ->
        (item.start ?: 0) >= since &&
            (filters.types.isEmpty() || item.type in filters.types) &&
            (filters.statuses.isEmpty() || item.status in filters.statuses) &&
            item.genres.map { it.lowercase() }.containsAll(wantedGenres) &&
            (filters.query.isBlank() || item.names.any { it.contains(filters.query.trim(), ignoreCase = true) }) &&
            !inLibrary(item)
    }
}

/**
 * The window's order for the sheet's [index] — popularity, start date, score, title — and arrow.
 * As in the recommendations, ↓ is most first and what has no value goes last both ways.
 */
internal fun releaseOrder(index: Int, ascending: Boolean): Comparator<Release> = when (index) {
    1 -> by(ascending) { it.start }
    2 -> by(ascending) { it.score }
    3 -> compareBy<Release> { it.title.lowercase() }.let { if (ascending) it else it.reversed() }
    else -> by(ascending) { it.popularity }
}.then(by(false) { it.popularity })

private fun <K : Comparable<K>> by(ascending: Boolean, key: (Release) -> K?): Comparator<Release> = Comparator { a, b ->
    val x = key(a)
    val y = key(b)
    when {
        x == null && y == null -> 0
        x == null -> 1
        y == null -> -1
        ascending -> x.compareTo(y)
        else -> y.compareTo(x)
    }
}

/**
 * What the reader leans to, in the releases' own terms: AniList genre to weight (negative is a
 * genre they are against) and type ("manga", "manhwa", "manhua") to its share of their reading.
 */
data class ReleaseTaste(val genres: Map<String, Float> = emptyMap(), val types: Map<String, Float> = emptyMap()) {
    val isEmpty: Boolean get() = genres.values.none { it > 0f }
}

/**
 * The recommendations' taste profile ([profileTags], canonical tags; [formats], the library's
 * types) folded onto AniList's genres. Tags with no AniList genre ("Murim", "Regression") say
 * nothing here and are left out; several tags that land on one genre add up.
 */
fun releaseTaste(profileTags: Map<String, Float>, formats: Map<String, Float>): ReleaseTaste {
    val genres = profileTags.entries
        .mapNotNull { (tag, weight) -> canonicalGenre(tag)?.let { it to weight } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, weights) -> weights.sum() }
    val top = genres.values.maxOrNull()?.takeIf { it > 0f } ?: return ReleaseTaste()
    val types = formats.entries
        .mapNotNull { (format, weight) ->
            when (format.lowercase()) {
                "manga" -> TYPE_MANGA
                "manhwa", "webtoon" -> TYPE_MANHWA
                "manhua" -> TYPE_MANHUA
                else -> null
            }?.let { it to weight.coerceAtLeast(0f) }
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { it.value.sum() }
    val total = types.values.sum()
    return ReleaseTaste(
        genres = genres.mapValues { it.value / top },
        types = if (total > 0f) types.mapValues { it.value / total } else emptyMap(),
    )
}

/**
 * The window's "for you" order: how well each series fits [taste], then a calibrated pass over
 * the first [calibrate] places so they mirror the reader's mix of genres.
 *
 * The fit is content-based, the way a catalogue with no ratings of its own has to be: the genres
 * a series shares with the reader, each weighted by how much the reader reads it and by how rare
 * it is in this list (TF-IDF's idea: Action on half the list says less about a series than
 * Mystery on a few), divided by the root of its genre count so a series tagged with everything
 * doesn't win by volume. A type the reader barely reads costs up to [TYPE_COST]; popularity and
 * score add a little, so a fit few people read comes after an equal fit many liked.
 *
 * Ranking by fit alone fills the top with the reader's single biggest genre — thirty action
 * series for someone whose reading is half action. The calibrated pass (Steck, "Calibrated
 * Recommendations", RecSys 2018) picks each next place by fit minus how far the list so far
 * drifts from the reader's genre mix, so a reader who is 50% action, 30% romance and 20% mystery
 * sees about that on the first page.
 */
fun forYou(items: List<Release>, taste: ReleaseTaste, calibrate: Int = 60): List<Release> {
    if (taste.isEmpty || items.isEmpty()) return items.sortedWith(releaseOrder(0, false))
    val frequency = items.flatMap { it.genres.distinct() }.groupingBy { it }.eachCount()
    fun rarity(genre: String) = ln(1f + items.size / (1f + (frequency[genre] ?: 0)))
    val mostPopular = items.maxOf { it.popularity ?: 0 }.coerceAtLeast(1)
    val raw = items.associateWith { release ->
        val genres = release.genres.distinct()
        if (genres.isEmpty()) return@associateWith 0f
        genres.sumOf { ((taste.genres[it] ?: 0f) * rarity(it)).toDouble() }.toFloat() / sqrt(genres.size.toFloat())
    }
    val best = raw.values.maxOrNull()?.takeIf { it > 0f } ?: 1f
    val fit = items.associateWith { release ->
        val match = (raw.getValue(release) / best).coerceIn(-1f, 1f)
        val popular = ln(1f + (release.popularity ?: 0)) / ln(1f + mostPopular)
        val liked = (release.score ?: 60) / 100f
        val type = release.type?.let { taste.types[it] }
        val typeFit = if (taste.types.isEmpty() || type == null) 1f else 1f - TYPE_COST * (1f - (type * 2f).coerceAtMost(1f))
        (match * 0.75f + (popular * 0.6f + liked * 0.4f) * 0.25f) * typeFit
    }
    val ranked = items.sortedByDescending { fit.getValue(it) }

    val target = taste.genres.filterValues { it > 0f }.let { liked ->
        val sum = liked.values.sum()
        liked.mapValues { it.value / sum }
    }
    val chosen = mutableListOf<Release>()
    val mix = mutableMapOf<String, Float>()
    val left = ranked.toMutableList()
    repeat(minOf(calibrate, left.size)) {
        val next = left.take(CALIBRATION_POOL).maxBy { candidate ->
            val trial = HashMap(mix)
            val genres = candidate.genres.filter { it in target }
            genres.forEach { trial[it] = (trial[it] ?: 0f) + 1f / genres.size }
            (1f - CALIBRATION) * fit.getValue(candidate) - CALIBRATION * divergence(target, trial)
        }
        left.remove(next)
        chosen += next
        val genres = next.genres.filter { it in target }
        genres.forEach { mix[it] = (mix[it] ?: 0f) + 1f / genres.size }
    }
    return chosen + left
}

/** KL(target ‖ mix), the mix smoothed towards the target so a genre not picked yet isn't infinite. */
private fun divergence(target: Map<String, Float>, mix: Map<String, Float>): Float {
    val total = mix.values.sum()
    return target.entries.sumOf { (genre, p) ->
        val q = (1f - SMOOTHING) * (if (total > 0f) (mix[genre] ?: 0f) / total else 0f) + SMOOTHING * p
        (p * ln(p / q)).toDouble()
    }.toFloat()
}

/** The most a type the reader never reads costs a series' fit. */
private const val TYPE_COST = 0.4f

/** How much the calibrated pass weighs the genre mix against fit (Steck's λ). */
private const val CALIBRATION = 0.5f

/** Candidates the calibrated pass looks at for each place: the best fits, not the whole list. */
private const val CALIBRATION_POOL = 40

private const val SMOOTHING = 0.01f

/**
 * The names the reader's sources are searched by, best first: the one the source most likely
 * uses for a translated release (Portuguese, then English), then romanised, then the rest, and
 * the native script last — few sources in the reader's languages index it.
 */
internal fun searchNames(names: List<String>, portuguese: List<String> = emptyList()): List<String> =
    (portuguese + names.filter { it.isLatin() } + names.filterNot { it.isLatin() })
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.titleKey() }

/** Whether a release is one the library has, by catalogue id or by any name. */
internal fun inLibrary(item: Release, anilistIds: Set<String>, mangaDexIds: Set<String>, titleKeys: Set<String>): Boolean =
    (item.origin == ORIGIN_ANILIST && item.id in anilistIds) ||
        (item.origin == ORIGIN_MANGADEX && item.id in mangaDexIds) ||
        item.names.any { it.titleKey() in titleKeys }

/** One page of AniList's `Page.media`, kept only from [since] (yyyymmdd) on. */
internal fun parseAniListReleases(root: JsonObject, since: Int): List<Release> =
    (((root["data"] as? JsonObject)?.get("Page") as? JsonObject)?.get("media")).array()
        .mapNotNull { (it as? JsonObject)?.let(::parseAniListRelease) }
        // AniList's startDate_greater lets through the odd series dated years back.
        .filter { (it.start ?: 0) >= since }

internal fun parseAniListRelease(media: JsonObject): Release? {
    val id = media["id"].text() ?: return null
    val title = media["title"] as? JsonObject
    val synonyms = media["synonyms"].array().mapNotNull { it.text() }
    val english = title?.get("english").text() ?: englishSynonym(synonyms)
    val names = (listOfNotNull(english, title?.get("romaji").text(), title?.get("native").text()) + synonyms).distinct()
    val cover = media["coverImage"] as? JsonObject
    return Release(
        origin = ORIGIN_ANILIST,
        id = id,
        title = names.firstOrNull() ?: return null,
        names = names,
        cover = cover?.get("extraLarge").text() ?: cover?.get("large").text(),
        country = media["countryOfOrigin"].text(),
        status = trackerStatusOf(media["status"].text()),
        start = fuzzyDate(media["startDate"] as? JsonObject),
        genres = media["genres"].array().mapNotNull { it.text() },
        popularity = media["popularity"].int(),
        score = media["averageScore"].int(),
        url = media["siteUrl"].text() ?: "https://anilist.co/manga/$id",
    )
}

/**
 * The English name among AniList's synonyms, for the two in three new series whose `english` is
 * still empty: a Latin one with an English word in it, else the first Latin one of a few words
 * (a bare romaji rarely has a space and an English word both). Acronyms ("GSGW") never count.
 */
internal fun englishSynonym(synonyms: List<String>): String? {
    val phrases = synonyms.filter { it.trim().contains(' ') && it.isLatin() }
    return phrases.firstOrNull { name -> name.lowercase().split(Regex("[^a-z]+")).any { it in ENGLISH_WORDS } }
        ?: phrases.firstOrNull()
}

// ponytail: a stopword list, not language detection. Enough to tell a translated title from a
// romanised one; "to" and "no" are left out, romaji particles too. A title of only content words
// falls to the first phrase above.
private val ENGLISH_WORDS = setOf(
    "the", "a", "an", "of", "in", "is", "i", "my", "me", "you", "your", "and", "with", "for", "on",
    "at", "from", "his", "her", "be", "are", "it", "its", "who", "that", "this", "not", "by", "as", "into", "was", "has",
)

/** MangaDex's `/manga` list, the fallback when AniList cannot be reached. */
internal fun parseMangaDexReleases(root: JsonObject): List<Release> = root["data"].array()
    .mapNotNull { (it as? JsonObject)?.let(::parseMangaDexRelease) }

internal fun parseMangaDexRelease(obj: JsonObject): Release? {
    val id = obj["id"].text() ?: return null
    val attributes = obj["attributes"] as? JsonObject ?: return null
    val main = (attributes["title"] as? JsonObject)?.values?.firstNotNullOfOrNull { it.text() } ?: return null
    val alt = attributes["altTitles"].array().flatMap { (it as? JsonObject)?.values.orEmpty() }.mapNotNull { it.text() }
    val english = attributes["altTitles"].array().mapNotNull { (it as? JsonObject)?.get("en").text() }
    val names = (english + main + alt).distinct()
    val cover = obj["relationships"].array().mapNotNull { it as? JsonObject }
        .firstOrNull { it["type"].text() == "cover_art" }
        ?.let { (it["attributes"] as? JsonObject)?.get("fileName").text() }
    // createdAt is when it reached MangaDex, which for a new series is about when it started.
    val created = attributes["createdAt"].text()?.take(10)?.replace("-", "")?.toIntOrNull()
    return Release(
        origin = ORIGIN_MANGADEX,
        id = id,
        title = names.first(),
        names = names,
        cover = cover?.let { "https://uploads.mangadex.org/covers/$id/$it.512.jpg" },
        country = when (attributes["originalLanguage"].text()) {
            "ja" -> "JP"
            "ko" -> "KR"
            "zh", "zh-hk" -> "CN"
            else -> null
        },
        status = trackerStatusOf(attributes["status"].text()),
        start = created,
        genres = attributes["tags"].array().mapNotNull { it as? JsonObject }
            .mapNotNull { it["attributes"] as? JsonObject }
            .filter { it["group"].text() == "genre" }
            .mapNotNull { (it["name"] as? JsonObject)?.get("en").text() },
        url = "https://mangadex.org/title/$id",
    )
}

/** AniList's `GenreCollection`, without Hentai: the list asks for `isAdult: false`. */
val ANILIST_GENRES = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music",
    "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller",
)

/** Ongoing, completed, hiatus, cancelled: the statuses the filter offers, in that order. */
val RELEASE_STATUSES = listOf(SManga.ONGOING, SManga.COMPLETED, SManga.ON_HIATUS, SManga.CANCELLED)

internal fun fuzzyDate(date: JsonObject?): Int? {
    date ?: return null
    val year = date["year"].int() ?: return null
    return year * 10_000 + (date["month"].int() ?: 1) * 100 + (date["day"].int() ?: 1)
}
