package eu.kanade.tachiyomi.ui.source

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.source.browse.NoResultsException
import java.lang.reflect.InvocationTargetException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import karasu.i18n.MR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Sumi browse (design A): whether a source's site answers, as the dot on its tile. */
enum class SourceStatus(val color: Int, val label: StringResource) {
    UP(0xFF7FB98A.toInt(), MR.strings.ink_source_up),
    SLOW(0xFFD9A441.toInt(), MR.strings.ink_source_slow),
    DOWN(0xFF6B6862.toInt(), MR.strings.ink_source_down),
}

/**
 * How one check of a source reads. Kept apart from the network so it can be tested.
 *
 * The dot says whether the source lists titles, not only whether its server answers (round 13:
 * Argos Scan answered and read "up" while every list came back "Sessão expirada"):
 * - Down: no answer (no address, no connection, timed out), a server error, an error on the list's
 *   own address, or a list that reads as nothing (empty, or a page the source could not read).
 * - Slow: it lists, but the list took longer than [SLOW_MS] from the request to the parsed titles,
 *   or the site said "too many requests".
 * - Up: it lists within [SLOW_MS].
 * - Cloudflare's challenge page cannot be got past without opening a hidden WebView, which a check
 *   never does: it reads as up (or slow), and opening the source says what really happens.
 * - A source whose list cannot be asked for on its own (it builds the list another way) is asked
 *   at its site's address, where any answer but a server error means the server is up.
 */
object SourceStatusRules {
    /** Three seconds for the first page of the list, request and parse together. */
    const val SLOW_MS = 3_000L

    /**
     * [ofList]: the request was the source's own first page of popular titles, not its site's
     * address. [listed]: how many titles that page parsed to (0 for a page it could not read), or
     * null when it was not parsed.
     */
    fun classify(
        code: Int?,
        millis: Long,
        ofList: Boolean = false,
        listed: Int? = null,
        header: (String) -> String?,
    ): SourceStatus {
        if (code == null) return SourceStatus.DOWN
        val challenge = header("cf-mitigated").equals("challenge", ignoreCase = true) ||
            (header("server")?.contains("cloudflare", ignoreCase = true) == true && (code == 403 || code == 503))
        return when {
            challenge -> if (millis > SLOW_MS) SourceStatus.SLOW else SourceStatus.UP
            code == 429 -> SourceStatus.SLOW
            code >= 500 -> SourceStatus.DOWN
            ofList && code >= 400 -> SourceStatus.DOWN
            listed != null && listed <= 0 -> SourceStatus.DOWN
            millis > SLOW_MS -> SourceStatus.SLOW
            else -> SourceStatus.UP
        }
    }

    /**
     * What opening the source says (see [SourceStatusChecker.report]): [error] null is a page of
     * titles that arrived, in [millis]. A search that found nothing says nothing against the
     * source. Any other error means it did not list: down, or slow for "too many requests".
     */
    fun fromOutcome(error: Throwable?, millis: Long = 0L): SourceStatus? = when (error) {
        null -> if (millis > SLOW_MS) SourceStatus.SLOW else SourceStatus.UP
        is HttpException -> classify(error.code, 0L, ofList = true) { null }
        is NoResultsException -> null
        is UnknownHostException, is ConnectException, is SocketTimeoutException, is SSLException ->
            SourceStatus.DOWN
        else -> SourceStatus.DOWN
    }
}

/**
 * Asks each source, once every [TTL_MS] at most, whether it lists titles: the request the source
 * makes for its first page of popular titles, parsed by the source itself, so a site that answers
 * while its list does not (an API behind the site, as Azuretoons has, or an expired session, as
 * Argos Scan had) reads as down. At most [PARALLEL] at a time, each within 12 seconds. The app's Cloudflare solver is left out, so a
 * check never opens a hidden WebView. What happens when the source is opened is [report]ed too,
 * so the dot never says "up" after the source itself failed to answer.
 */
object SourceStatusChecker {
    private const val TTL_MS = 10 * 60 * 1000L
    private const val PARALLEL = 4

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(PARALLEL)
    private val checkedAt = HashMap<Long, Long>()
    private val _statuses = MutableStateFlow<Map<Long, SourceStatus>>(emptyMap())
    val statuses: StateFlow<Map<Long, SourceStatus>> = _statuses.asStateFlow()

    private val client: OkHttpClient by lazy {
        Injekt.get<NetworkHelper>().client.newBuilder()
            .apply { interceptors().removeAll { it is CloudflareInterceptor } }
            .cache(null)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    /** Checks the sources not checked in the last ten minutes. Other sources get no dot. */
    fun check(sources: List<CatalogueSource>) {
        val now = System.currentTimeMillis()
        val due = synchronized(checkedAt) {
            sources.filterIsInstance<HttpSource>()
                .filter { now - (checkedAt[it.id] ?: 0L) > TTL_MS }
                .onEach { checkedAt[it.id] = now }
        }
        due.forEach { source ->
            scope.launch {
                val status = gate.withPermit { probe(source) } ?: return@launch
                _statuses.update { it + (source.id to status) }
            }
        }
    }

    /**
     * What one attempt to load a source's list says: [error] null is a page that arrived, in
     * [millis]. A search that found nothing changes nothing.
     */
    fun report(sourceId: Long, error: Throwable?, millis: Long = 0L) {
        val status = SourceStatusRules.fromOutcome(error, millis) ?: return
        synchronized(checkedAt) { checkedAt[sourceId] = System.currentTimeMillis() }
        _statuses.update { it + (sourceId to status) }
    }

    /** Null when the source has no address to ask: it gets no dot rather than a wrong one. */
    private fun probe(source: HttpSource): SourceStatus? {
        val list = listRequest(source)
        val request = list ?: try {
            Request.Builder().url(source.baseUrl).headers(source.headers).get().build()
        } catch (e: Exception) {
            return null
        }
        val start = System.nanoTime()
        return try {
            client.newCall(request).execute().use { response ->
                val challenge = response.header("cf-mitigated").equals("challenge", ignoreCase = true)
                // The page is parsed as opening the source would: titles and cover addresses only,
                // no cover is downloaded.
                val listed = if (list != null && response.isSuccessful && !challenge) listed(source, response) else null
                val millis = (System.nanoTime() - start) / 1_000_000
                SourceStatusRules.classify(response.code, millis, ofList = list != null, listed = listed) { response.header(it) }
            }
        } catch (e: Exception) {
            // No address, no connection, a bad certificate or no answer in time.
            SourceStatusRules.classify(null, 0L) { null }
        }
    }

    /**
     * How many titles the source reads from its first page: 0 when it cannot read it (an error
     * page, an expired session), null when it does not read a page this way (a source that builds
     * its list itself says so with "not used").
     */
    private fun listed(source: HttpSource, response: Response): Int? = try {
        (popularParse.invoke(source, response) as? MangasPage)?.mangas?.size ?: 0
    } catch (e: InvocationTargetException) {
        val cause = e.cause
        if (cause is UnsupportedOperationException || cause is NotImplementedError) null else 0
    } catch (e: Throwable) {
        null
    }

    private val popularParse by lazy {
        HttpSource::class.java.getDeclaredMethod("popularMangaParse", Response::class.java)
            .apply { isAccessible = true }
    }

    /**
     * The request the source sends for its first page of popular titles. It is protected in
     * [HttpSource], so it is reached by reflection; a source that builds its list another way
     * throws, and the site's address is asked instead.
     */
    private fun listRequest(source: HttpSource): Request? = try {
        popularRequest.invoke(source, 1) as? Request
    } catch (e: Throwable) {
        null
    }

    private val popularRequest by lazy {
        HttpSource::class.java.getDeclaredMethod("popularMangaRequest", Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
    }
}
