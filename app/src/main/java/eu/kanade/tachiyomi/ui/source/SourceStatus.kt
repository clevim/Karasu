package eu.kanade.tachiyomi.ui.source

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.source.browse.NoResultsException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException
import karasu.i18n.MR
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.injectLazy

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
 * - A source with no popular list of its own (its call says "not used" or "unsupported") is judged
 *   by its site's address, where any answer but a server error means the server is up.
 * - An error page that a source returned as if it were one title would count as a list: no rule
 *   can tell it from a real title. Argos Scan throws instead ("Sessão expirada", "Login
 *   necessário", from its client's interceptor), so it reads as down.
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
        val challenge = isChallenge(code, header)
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

    /** Cloudflare's challenge page, which only a WebView gets past. */
    fun isChallenge(code: Int, header: (String) -> String?): Boolean =
        header("cf-mitigated").equals("challenge", ignoreCase = true) ||
            (header("server")?.contains("cloudflare", ignoreCase = true) == true && (code == 403 || code == 503))

    /**
     * What opening the source says (see [SourceStatusChecker.report]): [error] null is a page of
     * titles that arrived, in [millis]. A search that found nothing says nothing against the
     * source. Any other error means it did not list: down, or slow for "too many requests".
     */
    fun fromOutcome(error: Throwable?, millis: Long = 0L, ofList: Boolean = true): SourceStatus? = when (error) {
        null -> if (millis > SLOW_MS) SourceStatus.SLOW else SourceStatus.UP
        // One title's or chapter's page that is gone (404 and the like) says nothing of the source.
        is HttpException -> if (!ofList && error.code in 400..499 && error.code != 429) {
            null
        } else {
            classify(error.code, 0L, ofList = true) { null }
        }
        is NoResultsException -> null
        is UnknownHostException, is ConnectException, is SocketTimeoutException, is SSLException ->
            SourceStatus.DOWN
        else -> SourceStatus.DOWN
    }

    /**
     * What the check's own call for the first page of popular titles says: [listed] titles came
     * back in [millis], or it failed with [error]. Null when the source has no list of its own to
     * ask for (it says "not used" or "unsupported"): its site's answer decides then.
     */
    fun fromProbe(listed: Int?, error: Throwable?, millis: Long): SourceStatus? = when (error) {
        null -> classify(200, millis, ofList = true, listed = listed ?: 0) { null }
        // First: an HttpException is an IllegalStateException too.
        is HttpException -> classify(error.code, millis, ofList = true) { null }
        is UnsupportedOperationException, is NotImplementedError -> null
        is IllegalStateException -> if (error.message == NOT_USED) null else SourceStatus.DOWN
        else -> SourceStatus.DOWN
    }

    /** What the source API throws for a call a source does not make (CatalogueSource). */
    const val NOT_USED = "Not used"
}

/**
 * Asks each source, once every [TTL_MS] at most, whether it lists titles. Round 14: the check makes
 * the very call opening the source makes, [CatalogueSource.getPopularManga] for page 1, so it goes
 * through the source's own client (its login, token, header and rate-limit interceptors) and its
 * own way of building the list (a request and a parse, an API, or extlib 1.6's KeiSource). Round 13
 * rebuilt the request and parse by reflection on the app's client instead: it skipped the source's
 * interceptors, and a source that builds its list another way (Argos Scan is a KeiSource that
 * throws "Sessão expirada" from its client) was only asked at its site's address, which answered,
 * so it read "up" while opening it failed. Only the list comes back: titles and cover addresses,
 * no cover is downloaded.
 *
 * Round 16: a source that builds its list from a request has that list downloaded once per check,
 * at its own address, and read by its own parse; before, the address was asked for a challenge and
 * then the source's call downloaded the same list again (three requests a source, the list twice).
 * Now it is two: the site's address and the list. The source's call is made only for a source with
 * no request (an API of its own, a KeiSource) or one whose parse could not be made.
 *
 * The app's Cloudflare solver opens a hidden WebView, which a check must not do. So the site's
 * address, and the list's own address where the source builds one, are asked first through the
 * source's client without that solver; a challenge on either reads as up (or slow) without asking
 * for the list, as before, and opening the source says what really happens. What is left: a source
 * that calls an API of its own (a KeiSource) behind a challenge the site is not behind would make
 * the source's call meet it, and the solver would open its WebView, once per host at a time. At most [PARALLEL] checks at a time, each within [CALL_MS].
 */
object SourceStatusChecker {
    /** A dot measured less than this long ago, by a check or by real use, is not checked again. */
    private const val TTL_MS = 12 * 60 * 60 * 1000L

    /** A source the check could not judge (no address to ask) is not asked again before this. */
    private const val RETRY_MS = 10 * 60 * 1000L
    private const val PARALLEL = 4
    private const val CALL_MS = 12_000L

    /** Dots older than this are dropped when saving: a source removed long ago. */
    private const val KEEP_MS = 30L * 24 * 60 * 60 * 1000
    private const val SAVE_DELAY_MS = 1_500L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(PARALLEL)

    private class Measured(val status: SourceStatus, val at: Long)

    private val lock = Any()

    /** Each source's last status and when it was measured; saved, so it outlives the app. */
    private val measured = HashMap<Long, Measured>()

    /** When the check last started on a source (memory only), and the ones it is on now. */
    private val tried = HashMap<Long, Long>()
    private val running = HashSet<Long>()
    private val saving = AtomicBoolean(false)

    private val preferences: PreferencesHelper by injectLazy()

    private val _statuses = MutableStateFlow<Map<Long, SourceStatus>>(emptyMap())
    val statuses: StateFlow<Map<Long, SourceStatus>> = _statuses.asStateFlow()

    init {
        load()
    }

    /** Each source's own client, less the Cloudflare solver, with the check's timeouts. */
    private val clients = ConcurrentHashMap<Long, OkHttpClient>()

    private fun clientFor(source: HttpSource): OkHttpClient = clients.getOrPut(source.id) {
        source.client.newBuilder()
            .apply {
                interceptors().removeAll { it is CloudflareInterceptor }
                networkInterceptors().removeAll { it is CloudflareInterceptor }
            }
            .cache(null)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(CALL_MS, TimeUnit.MILLISECONDS)
            .build()
    }

    /**
     * Checks the sources whose dot is older than [TTL_MS] (about twice a day), [PARALLEL] at a time.
     * Saved dots show at once; a source used since (see [track]) is not asked again.
     */
    fun check(sources: List<CatalogueSource>) {
        val now = System.currentTimeMillis()
        val due = synchronized(lock) {
            sources.filterIsInstance<HttpSource>()
                .filter { it.id !in running && isStale(it.id, now) && now - (tried[it.id] ?: 0L) > RETRY_MS }
                .onEach {
                    running += it.id
                    tried[it.id] = now
                }
        }
        due.forEach { source ->
            scope.launch {
                try {
                    val status = gate.withPermit {
                        // Used while it waited for a slot: real use already says how it is.
                        if (!synchronized(lock) { isStale(source.id, System.currentTimeMillis()) }) {
                            null
                        } else {
                            probe(source)
                        }
                    } ?: return@launch
                    record(source.id, status)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // A source's own code failing in an unexpected way leaves its dot as it was.
                } finally {
                    synchronized(lock) { running -= source.id }
                }
            }
        }
    }

    private fun isStale(sourceId: Long, now: Long): Boolean =
        now - (measured[sourceId]?.at ?: 0L) > TTL_MS

    /**
     * What one attempt to load a source's list says: [error] null is a page that arrived, in
     * [millis]. A search that found nothing changes nothing. [ofList]: false for a call about one
     * title (details, chapters, pages), where a missing page says nothing of the source.
     */
    fun report(sourceId: Long, error: Throwable?, millis: Long = 0L, ofList: Boolean = true) {
        if (error is CancellationException) return
        val status = SourceStatusRules.fromOutcome(error, millis, ofList) ?: return
        record(sourceId, status)
    }

    /**
     * Runs one real call to a source (a list, a search, details, chapters, pages) and lets its
     * outcome and time set the source's dot. Costs nothing more than the call itself; a cancelled
     * call says nothing.
     */
    inline fun <T> track(sourceId: Long, ofList: Boolean = false, block: () -> T): T {
        val start = System.nanoTime()
        val result = try {
            block()
        } catch (e: Throwable) {
            report(sourceId, e, ofList = ofList)
            throw e
        }
        report(sourceId, null, (System.nanoTime() - start) / 1_000_000, ofList)
        return result
    }

    private fun record(sourceId: Long, status: SourceStatus) {
        synchronized(lock) { measured[sourceId] = Measured(status, System.currentTimeMillis()) }
        // An unchanged map does not emit, so the tiles redraw only when a dot changes.
        _statuses.update { if (it[sourceId] == status) it else it + (sourceId to status) }
        scheduleSave()
    }

    /** Many reports in a row (a library update) are written once, a moment after the first. */
    private fun scheduleSave() {
        if (!saving.compareAndSet(false, true)) return
        scope.launch {
            delay(SAVE_DELAY_MS)
            saving.set(false)
            runCatching { save() }
        }
    }

    /** Compact: "id:status:millis" for each source, comma separated. */
    private fun save() {
        val now = System.currentTimeMillis()
        val text = synchronized(lock) {
            measured.entries
                .filter { now - it.value.at < KEEP_MS }
                .joinToString(",") { (id, m) -> "$id:${m.status.ordinal}:${m.at}" }
        }
        preferences.sourceStatuses().set(text)
    }

    private fun load() {
        val text = runCatching { preferences.sourceStatuses().get() }.getOrNull().orEmpty()
        if (text.isEmpty()) return
        val loaded = HashMap<Long, Measured>()
        text.split(',').forEach { entry ->
            val parts = entry.split(':')
            if (parts.size != 3) return@forEach
            val id = parts[0].toLongOrNull() ?: return@forEach
            val status = parts[1].toIntOrNull()?.let { SourceStatus.entries.getOrNull(it) } ?: return@forEach
            val at = parts[2].toLongOrNull() ?: return@forEach
            loaded[id] = Measured(status, at)
        }
        synchronized(lock) { measured.putAll(loaded) }
        _statuses.value = loaded.mapValues { it.value.status }
    }

    /** Null when the source has no address to ask: it gets no dot rather than a wrong one. */
    private suspend fun probe(source: HttpSource): SourceStatus? {
        val site = ask(source, siteRequest(source) ?: return null)
        // A challenge would make the source's own call open the WebView: the answer says it.
        if (site.challenge) return site.status
        // The list's own address too, where the source builds it from a request (most sources):
        // an API on another host can be behind a challenge that the site's address is not.
        // Round 16: that one download is also the list. Before, it was asked here and then the
        // source's call downloaded it again; now the same answer is parsed by the source's own
        // parse, and its call is made only where there is no request, or the parse failed.
        listRequest(source)?.let { askList(source, it) }?.let { return it }
        val start = System.nanoTime()
        // Round 15: the call runs apart and is waited on with the time limit. A source that makes
        // its call with a blocking execute() (the Rx path of most sources) never reaches a point
        // where withTimeoutOrNull can cut it, so before this it held its slot past the 12 seconds.
        // Now the check gives up at 12 seconds and lets the slot go. The abandoned call is
        // cancelled; a blocking one only ends at its own client's timeouts, off the slot.
        val call = scope.async {
            try {
                Result.success(source.getPopularManga(1).mangas.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }
        val outcome = try {
            withTimeoutOrNull(CALL_MS) { call.await() }
        } finally {
            // Timed out, or the check itself was cancelled: the call is not left running.
            if (!call.isCompleted) call.cancel()
        }
        val millis = (System.nanoTime() - start) / 1_000_000
        if (outcome == null) return SourceStatus.DOWN // no list within the time a check allows
        return SourceStatusRules.fromProbe(outcome.getOrNull(), outcome.exceptionOrNull(), millis)
            ?: site.status
    }

    private class Site(val status: SourceStatus, val challenge: Boolean)

    private fun siteRequest(source: HttpSource): Request? = try {
        Request.Builder().url(source.baseUrl).headers(source.headers).get().build()
    } catch (e: Exception) {
        null
    }

    /**
     * The source's request for its first page of popular titles, where it builds one. It is
     * protected in [HttpSource], so it is reached by reflection; a source that builds its list
     * another way (an API call of its own, a KeiSource) throws, and null is returned.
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

    private val popularParse by lazy {
        HttpSource::class.java.getDeclaredMethod("popularMangaParse", Response::class.java)
            .apply { isAccessible = true }
    }

    /**
     * The list's own address, downloaded once, through the source's client without the Cloudflare
     * solver: a challenge (read as up or slow, as for the site), an error, or the titles the
     * source's own parse finds in it. Null when the parse could not be made (a source that builds
     * its list some other way despite having a request): the source's own call decides then.
     */
    private fun askList(source: HttpSource, request: Request): SourceStatus? {
        val start = System.nanoTime()
        fun elapsed() = (System.nanoTime() - start) / 1_000_000
        return try {
            clientFor(source).newCall(request).execute().use { response ->
                val header: (String) -> String? = { response.header(it) }
                if (SourceStatusRules.isChallenge(response.code, header)) {
                    return SourceStatusRules.classify(response.code, elapsed(), header = header)
                }
                if (!response.isSuccessful) {
                    return SourceStatusRules.fromProbe(null, HttpException(response.code), elapsed())
                }
                val listed = try {
                    (popularParse.invoke(source, response) as MangasPage).mangas.size
                } catch (e: Throwable) {
                    return null
                }
                SourceStatusRules.fromProbe(listed, null, elapsed())
            }
        } catch (e: Exception) {
            // No connection, no answer in time, or the source's own client refusing (a login it
            // lacks, "Sessão expirada"): the list did not come.
            SourceStatusRules.fromProbe(null, e, elapsed())
        }
    }

    /** One address, through the source's client without the Cloudflare solver. */
    private fun ask(source: HttpSource, request: Request): Site {
        val start = System.nanoTime()
        return try {
            clientFor(source).newCall(request).execute().use { response ->
                val millis = (System.nanoTime() - start) / 1_000_000
                val header: (String) -> String? = { response.header(it) }
                val challenge = SourceStatusRules.isChallenge(response.code, header)
                Site(SourceStatusRules.classify(response.code, millis, header = header), challenge)
            }
        } catch (e: Exception) {
            // No connection, a bad certificate, no answer in time, or the source's own client
            // refusing (a login it lacks): the list is still asked, it says what is true.
            Site(SourceStatus.DOWN, challenge = false)
        }
    }
}
