package karasu.domain.manga.covers

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.jsonMime
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.smartsearch.SmartSearchEngine
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.ReleasesSource
import eu.kanade.tachiyomi.source.SourceManager
import java.net.URLEncoder
import java.util.Locale
import karasu.domain.manga.failures.ReadFailures
import karasu.domain.migration.MangaAliases
import karasu.domain.recommendation.ExternalIds
import karasu.domain.recommendation.TrackerExtrasStore
import karasu.domain.recommendation.array
import karasu.domain.recommendation.bestMatch
import karasu.domain.recommendation.boundIds
import karasu.domain.recommendation.isLatin
import karasu.domain.recommendation.learnedIds
import karasu.domain.recommendation.matchCatalog
import karasu.domain.recommendation.parseMangaBakaRecord
import karasu.domain.recommendation.parseMangaDexManga
import karasu.domain.recommendation.text
import karasu.domain.recommendation.titleKey
import karasu.domain.track.interactor.GetTrack
import karasu.util.normalizedLevenshteinSimilarity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Headers
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * One cover the reader can pick instead of the source's.
 *
 * @param url the full-size image, what is saved as the entry's cover.
 * @param thumbnailUrl a smaller copy for the grid, the same as [url] when there is none.
 * @param origin where it came from, as the reader knows it ("MangaDex", a source's name).
 * @param detail what tells it apart from the others there ("Vol. 3 · JA"), if anything.
 * @param sourceId the installed source it came from, whose headers the image needs; null for the
 *   catalogues, which serve their images to anyone.
 */
data class CoverCandidate(
    val url: String,
    val thumbnailUrl: String,
    val origin: String,
    val detail: String? = null,
    val sourceId: Long? = null,
    val rank: Int = 0,
)

/**
 * Other covers for a library entry, the way Jellyfin finds artwork: the series is identified once
 * (the ids its trackers and MangaBaka learned, else a careful name match), then every catalogue
 * that keeps covers is asked by id, and the installed sources are searched by every name the
 * series goes by. Everything here answers without a login or a key.
 *
 * Covers stream in as each place answers; a place that fails or is slow is left out, never waited
 * on past [PROVIDER_TIMEOUT_MS].
 */
class FindAlternativeCovers(
    private val network: NetworkHelper,
    private val sourceManager: SourceManager,
    private val preferences: PreferencesHelper,
    private val getTrack: GetTrack,
    private val store: TrackerExtrasStore,
    private val aliases: MangaAliases,
    private val readFailures: ReadFailures,
) {

    /** How many places are asked, so the sheet can say what it is waiting on. */
    fun placeCount(): Int = CATALOGUES + enabledSources().size

    fun search(manga: Manga): Flow<CoverCandidate> = channelFlow {
        val tracks = runCatching { getTrack.awaitAllByMangaId(manga.id) }.getOrDefault(emptyList())
        val extra = store.get(manga.id)
        // The reader's own trackers outrank anything a lookup learned.
        val ids = (learnedIds(extra) + boundIds(tracks)).toMutableMap()
        val names = runCatching { aliases.local(manga) }.getOrDefault(listOf(manga.title)).toMutableList()
        if (ids.keys.none { it in CATALOGUE_KEYS }) {
            // Asked first and on its own, since its answer feeds the others; kept short so a slow
            // MangaBaka never holds the whole search up.
            provider("MangaBaka", IDENTIFY_TIMEOUT_MS) {
                val url = "$MANGABAKA/v1/series/search?limit=5&q=" + URLEncoder.encode(manga.title.take(MAX_QUERY), "UTF-8")
                val candidates = network.client.newCall(GET(url)).awaitSuccess().parseAs<JsonObject>()["data"]
                    .array().mapNotNull { (it as? JsonObject)?.let(::parseMangaBakaRecord) }
                bestMatch(names, manga.author, candidates)?.let { record ->
                    record.ids.forEach { (key, value) -> ids.putIfAbsent(key, value) }
                    names += record.titles.filter { name -> names.none { it.equals(name, ignoreCase = true) } }
                }
            }
        }
        val known = ids.toMap()
        val current = manga.thumbnail_url

        suspend fun offer(candidate: CoverCandidate) {
            if (candidate.url.isBlank() || candidate.url == current) return
            send(candidate)
        }

        launch { provider("MangaDex") { mangaDex(known, names).forEach { offer(it) } } }
        launch { provider("AniList") { aniList(known[ExternalIds.ANILIST], names)?.let { offer(it) } } }
        known[ExternalIds.MAL]?.let { id -> launch { provider("MyAnimeList") { myAnimeList(id).forEach { offer(it) } } } }
        known[ExternalIds.KITSU]?.let { id -> launch { provider("Kitsu") { kitsu(id)?.let { offer(it) } } } }
        known[ExternalIds.MANGA_UPDATES]?.let { id -> launch { provider("MangaUpdates") { mangaUpdates(id)?.let { offer(it) } } } }
        // Sources are searched by the names most of them index (the romanised and English ones),
        // and a hit is checked against every name the series goes by.
        val searchNames = names.filter { it.isLatin() }.ifEmpty { names }.take(NAMES_PER_SOURCE)
        launch { sources(manga, searchNames, names.toList()) { offer(it) } }
    }.flowOn(Dispatchers.IO)

    private suspend fun provider(name: String, timeout: Long = PROVIDER_TIMEOUT_MS, block: suspend () -> Unit) {
        try {
            withTimeoutOrNull(timeout) { block() }
                ?: Logger.w { "Alternative covers: $name took too long" }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(e) { "Alternative covers: $name failed" }
        }
    }

    /** Every cover MangaDex keeps for the series: one per volume, in every language printed. */
    private suspend fun mangaDex(ids: Map<String, String>, names: List<String>): List<CoverCandidate> {
        val id = ids[ExternalIds.MANGADEX] ?: names.take(2).firstNotNullOfOrNull { name ->
            val url = "$MANGADEX/manga?limit=5&title=" + URLEncoder.encode(name.take(MAX_QUERY), "UTF-8")
            val candidates = network.client.newCall(GET(url, userAgent)).awaitSuccess().parseAs<JsonObject>()["data"]
                .array().mapNotNull { (it as? JsonObject)?.let(::parseMangaDexManga) }
            matchCatalog(candidates, ids, names)?.ids?.get(ExternalIds.MANGADEX)
        } ?: return emptyList()
        val url = "$MANGADEX/cover?limit=100&manga[]=$id&order[volume]=asc"
        return network.client.newCall(GET(url, userAgent)).awaitSuccess().parseAs<JsonObject>()["data"]
            .array().mapNotNull { it as? JsonObject }
            .mapNotNull { cover ->
                val attributes = cover["attributes"] as? JsonObject ?: return@mapNotNull null
                val file = attributes["fileName"].text() ?: return@mapNotNull null
                val detail = listOfNotNull(
                    attributes["volume"].text()?.let { "Vol. $it" },
                    attributes["locale"].text()?.uppercase(Locale.ROOT),
                ).joinToString(" · ").ifEmpty { null }
                CoverCandidate(
                    url = "$MANGADEX_UPLOADS/covers/$id/$file",
                    thumbnailUrl = "$MANGADEX_UPLOADS/covers/$id/$file.512.jpg",
                    origin = "MangaDex",
                    detail = detail,
                    rank = 0,
                )
            }
    }

    private suspend fun aniList(id: String?, names: List<String>): CoverCandidate? {
        val media = if (id != null) {
            aniListQuery("query(\$id:Int){Media(id:\$id,type:MANGA){coverImage{extraLarge large}}}") { put("id", id.toInt()) }
                ?.get("Media") as? JsonObject
        } else {
            val query = "query(\$q:String){Page(perPage:5){media(search:\$q,type:MANGA){title{romaji english native} synonyms coverImage{extraLarge large}}}}"
            val search = names.firstOrNull()?.take(MAX_QUERY) ?: return null
            val keys = names.map { it.titleKey() }.filter { it.isNotEmpty() }
            ((aniListQuery(query) { put("q", search) }?.get("Page") as? JsonObject)?.get("media"))
                .array().mapNotNull { it as? JsonObject }
                .firstOrNull { media ->
                    val title = media["title"] as? JsonObject
                    val its = listOfNotNull(title?.get("romaji").text(), title?.get("english").text(), title?.get("native").text()) +
                        media["synonyms"].array().mapNotNull { it.text() }
                    its.any { name -> keys.any { normalizedLevenshteinSimilarity(it, name.titleKey()) >= CONFIDENT } }
                }
        } ?: return null
        val image = media["coverImage"] as? JsonObject
        val url = image?.get("extraLarge").text() ?: image?.get("large").text() ?: return null
        return CoverCandidate(url, image?.get("large").text() ?: url, "AniList", rank = 1)
    }

    private suspend fun aniListQuery(query: String, variables: JsonObjectBuilder.() -> Unit): JsonObject? {
        val payload = buildJsonObject {
            put("query", query)
            putJsonObject("variables", variables)
        }
        return network.client.newCall(POST(ANILIST, body = payload.toString().toRequestBody(jsonMime)))
            .awaitSuccess().parseAs<JsonObject>()["data"] as? JsonObject
    }

    /** MyAnimeList's pictures, through Jikan: the main cover and the older ones it kept. */
    private suspend fun myAnimeList(id: String): List<CoverCandidate> =
        network.client.newCall(GET("$JIKAN/manga/$id/pictures")).awaitSuccess().parseAs<JsonObject>()["data"]
            .array().mapNotNull { it as? JsonObject }
            .mapNotNull { picture ->
                val jpg = picture["jpg"] as? JsonObject ?: return@mapNotNull null
                val url = jpg["large_image_url"].text() ?: jpg["image_url"].text() ?: return@mapNotNull null
                CoverCandidate(url, jpg["image_url"].text() ?: url, "MyAnimeList", rank = 2)
            }

    private suspend fun kitsu(id: String): CoverCandidate? {
        val headers = Headers.headersOf("Accept", "application/vnd.api+json")
        val attributes = (network.client.newCall(GET("$KITSU/manga/$id", headers)).awaitSuccess().parseAs<JsonObject>()["data"] as? JsonObject)
            ?.get("attributes") as? JsonObject
        val poster = attributes?.get("posterImage") as? JsonObject ?: return null
        val url = poster["original"].text() ?: poster["large"].text() ?: return null
        return CoverCandidate(url, poster["medium"].text() ?: url, "Kitsu", rank = 3)
    }

    private suspend fun mangaUpdates(id: String): CoverCandidate? {
        val image = network.client.newCall(GET("$MANGA_UPDATES/v1/series/$id", userAgent)).awaitSuccess().parseAs<JsonObject>()["image"] as? JsonObject
        val url = (image?.get("url") as? JsonObject)?.let { it["original"].text() } ?: return null
        val thumb = (image["url"] as? JsonObject)?.get("thumb").text() ?: url
        return CoverCandidate(url, thumb, "MangaUpdates", rank = 4)
    }

    /**
     * The same series on the reader's other sources, found by name the way merge suggestions find
     * it: only a near-identical title counts, so a lookalike's cover never shows up.
     */
    private suspend fun sources(manga: Manga, names: List<String>, allNames: List<String>, offer: suspend (CoverCandidate) -> Unit) {
        val engine = SmartSearchEngine(Job() + Dispatchers.IO)
        val gate = Semaphore(SOURCE_PARALLELISM)
        val keys = allNames.map { it.titleKey() }.filter { it.isNotEmpty() }
        coroutineScope {
            enabledSources().filterNot { readFailures.isSourceFailing(it.id) }.forEach { source ->
                launch {
                    gate.withPermit {
                        val hit = try {
                            withTimeoutOrNull(SOURCE_TIMEOUT_MS) { engine.normalSearchAliases(source, names) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Logger.d(e) { "Alternative covers: ${source.name} search failed" }
                            null
                        } ?: return@withPermit
                        val confident = keys.any { normalizedLevenshteinSimilarity(it, hit.title.titleKey()) >= CONFIDENT }
                        val url = hit.thumbnail_url?.takeIf { it.isNotBlank() }
                        if (!confident || url == null) return@withPermit
                        val sameEntry = source.id == manga.source && hit.url == manga.url
                        if (sameEntry) return@withPermit
                        val language = source.lang.takeUnless { it == "all" }?.uppercase(Locale.ROOT)
                        offer(CoverCandidate(url, url, source.name, language, source.id, rank = 10))
                    }
                }
            }
        }
    }

    private fun enabledSources(): List<CatalogueSource> {
        val languages = preferences.enabledLanguages().get()
        val hidden = preferences.hiddenSources().get()
        return sourceManager.getCatalogueSources().filter {
            it.lang in languages && it.id.toString() !in hidden && it.id != LocalSource.ID && it.id !in ReleasesSource.WINDOWS
        }
    }

    /** MangaDex and MangaUpdates ask for a User-Agent that names the client. */
    private val userAgent = Headers.headersOf("User-Agent", "clevim/Karasu/${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})")

    companion object {
        private const val MANGABAKA = "https://api.mangabaka.org"
        private const val MANGADEX = "https://api.mangadex.org"
        private const val MANGADEX_UPLOADS = "https://uploads.mangadex.org"
        private const val ANILIST = "https://graphql.anilist.co/"
        private const val JIKAN = "https://api.jikan.moe/v4"
        private const val KITSU = "https://kitsu.app/api/edge"
        private const val MANGA_UPDATES = "https://api.mangaupdates.com"

        private val CATALOGUE_KEYS = setOf(ExternalIds.ANILIST, ExternalIds.MAL, ExternalIds.KITSU, ExternalIds.MANGA_UPDATES, ExternalIds.MANGADEX)
        private const val CATALOGUES = 5

        private const val MAX_QUERY = 120
        private const val NAMES_PER_SOURCE = 2
        private const val SOURCE_PARALLELISM = 4
        private const val CONFIDENT = 0.9
        private const val PROVIDER_TIMEOUT_MS = 20_000L
        private const val SOURCE_TIMEOUT_MS = 15_000L
        private const val IDENTIFY_TIMEOUT_MS = 8_000L
    }
}
