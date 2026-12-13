package eu.kanade.tachiyomi.ui.source

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.source.browse.NoResultsException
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
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Sumi browse (design A): whether a source's site answers, as the dot on its tile. */
enum class SourceStatus(val color: Int, val label: StringResource) {
    UP(0xFF7FB98A.toInt(), MR.strings.ink_source_up),
    SLOW(0xFFD9A441.toInt(), MR.strings.ink_source_slow),
    DOWN(0xFF6B6862.toInt(), MR.strings.ink_source_down),
}

/**
 * How one answer from a source's site reads. Kept apart from the network so it can be tested.
 *
 * - No answer at all (no address, no connection, timed out) or a server error: the site is down.
 * - Cloudflare's challenge page is an answer: the site is up, and the app's own client gets past
 *   the challenge when the source is opened.
 * - "Too many requests", or an answer that took longer than [SLOW_MS]: the site is slow.
 * - Anything else, a 404 at the site's root included, means the server is up.
 */
object SourceStatusRules {
    const val SLOW_MS = 2_500L

    fun classify(code: Int?, millis: Long, header: (String) -> String?): SourceStatus {
        if (code == null) return SourceStatus.DOWN
        val challenge = header("cf-mitigated").equals("challenge", ignoreCase = true) ||
            (header("server")?.contains("cloudflare", ignoreCase = true) == true && (code == 403 || code == 503))
        return when {
            challenge -> if (millis > SLOW_MS) SourceStatus.SLOW else SourceStatus.UP
            code == 429 -> SourceStatus.SLOW
            code >= 500 -> SourceStatus.DOWN
            millis > SLOW_MS -> SourceStatus.SLOW
            else -> SourceStatus.UP
        }
    }

    /** See [SourceStatusChecker.report]. */
    fun fromOutcome(error: Throwable?): SourceStatus? = when (error) {
        null -> SourceStatus.UP
        is HttpException -> classify(error.code, 0L) { null }
        // Reached the site and found nothing: the site answered.
        is NoResultsException -> SourceStatus.UP
        is UnknownHostException, is ConnectException, is SocketTimeoutException, is SSLException ->
            SourceStatus.DOWN
        else -> null
    }
}

/**
 * Asks each source's site, once every [TTL_MS] at most, whether it answers. The request is the
 * one the source makes for its first page of popular titles, so a site whose home page is up while
 * the address the source lists from is down (an API behind the site, as Azuretoons has) reads as
 * down. Only the status line is read, never the page. The app's Cloudflare solver is left out, so a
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
     * What one attempt to load a source's list says about its site: [error] null is a page that
     * arrived. Errors that say nothing about the site (a page the source could not read, a
     * cancelled load) change nothing.
     */
    fun report(sourceId: Long, error: Throwable?) {
        val status = SourceStatusRules.fromOutcome(error) ?: return
        synchronized(checkedAt) { checkedAt[sourceId] = System.currentTimeMillis() }
        _statuses.update { it + (sourceId to status) }
    }

    /** Null when the source has no address to ask: it gets no dot rather than a wrong one. */
    private fun probe(source: HttpSource): SourceStatus? {
        val request = listRequest(source) ?: try {
            Request.Builder().url(source.baseUrl).headers(source.headers).get().build()
        } catch (e: Exception) {
            return null
        }
        val start = System.nanoTime()
        return try {
            client.newCall(request).execute().use { response ->
                val millis = (System.nanoTime() - start) / 1_000_000
                SourceStatusRules.classify(response.code, millis) { response.header(it) }
            }
        } catch (e: Exception) {
            // No address, no connection, a bad certificate or no answer in time.
            SourceStatusRules.classify(null, 0L) { null }
        }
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
