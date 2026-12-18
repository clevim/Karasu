package eu.kanade.tachiyomi.ui.source.globalsearch

import eu.kanade.tachiyomi.source.ReleasesSource
import eu.kanade.tachiyomi.ui.source.SourceStatusChecker
import karasu.domain.recommendation.mangaBakaNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.database.models.adoptCoverFrom
import eu.kanade.tachiyomi.data.database.models.create
import eu.kanade.tachiyomi.data.database.models.removeCover
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.base.presenter.BaseCoroutinePresenter
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.withUIContext
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import karasu.domain.manga.failures.ReadFailures
import karasu.domain.manga.interactor.GetManga
import karasu.domain.manga.interactor.InsertManga
import karasu.domain.manga.interactor.UpdateManga

/**
 * Presenter of [GlobalSearchController]
 * Function calls should be done from here. UI calls should be done from the controller.
 *
 * @param sourceManager manages the different sources.
 * @param preferences manages the preference calls.
 */
open class GlobalSearchPresenter(
    private val initialQuery: String? = "",
    private val initialExtensionFilter: String? = null,
    private val sourcesToUse: List<CatalogueSource>? = null,
    /** Sources that make no sense to search: for a merge, the ones the series is already on. */
    private val excludedSources: Set<Long> = emptySet(),
    /** Other names the series goes by, tried on a source in turn when the query found nothing. */
    private val fallbackQueries: List<String> = emptyList(),
    val sourceManager: SourceManager = Injekt.get(),
    private val preferences: PreferencesHelper = Injekt.get(),
    private val coverCache: CoverCache = Injekt.get(),
) : BaseCoroutinePresenter<GlobalSearchController>() {
    private val getManga: GetManga by injectLazy()
    private val insertManga: InsertManga by injectLazy()
    private val updateManga: UpdateManga by injectLazy()
    private val readFailures: ReadFailures by injectLazy()

    /**
     * Enabled sources.
     */
    val sources by lazy { getSourcesToQuery() }

    private var fetchSourcesJob: Job? = null

    private var loadTime = hashMapOf<Long, Long>()

    var query = ""

    private val fetchImageFlow = MutableSharedFlow<Pair<List<Manga>, Source>>()

    private var fetchImageJob: Job? = null

    private val extensionManager: ExtensionManager by injectLazy()

    private var extensionFilter: String? = null

    var items: List<GlobalSearchItem> = emptyList()

    private val semaphore = Semaphore(5)

    override fun onCreate() {
        super.onCreate()

        extensionFilter = initialExtensionFilter

        if (items.isEmpty()) {
            // Perform a search with previous or initial state
            search(initialQuery.orEmpty())
        }
        presenterScope.launchUI {
            view?.setItems(items)
        }
    }

    /**
     * Returns a list of enabled sources ordered by language and name.
     *
     * @return list containing enabled sources.
     */
    protected open fun getEnabledSources(): List<CatalogueSource> {
        val languages = preferences.enabledLanguages().get()
        val hiddenCatalogues = preferences.hiddenSources().get()
        val pinnedCatalogues = preferences.pinnedCatalogues().get()

        val list = sourceManager.getCatalogueSources()
            .filter { it.lang in languages }
            .filterNot { it.id.toString() in hiddenCatalogues }
            // The recommendations and releases windows are not catalogues: a hit from one would be filed under its id.
            .filterNot { it.id in ReleasesSource.WINDOWS }
            .sortedBy { "(${it.lang}) ${it.name}" }

        return if (preferences.onlySearchPinned().get()) {
            list.filter { it.id.toString() in pinnedCatalogues }
        } else {
            list.sortedBy { it.id.toString() !in pinnedCatalogues }
        }
    }

    /**
     * Puts the sources known to be down at the back of the queue.
     *
     * Search runs behind a semaphore, so a source that will time out doesn't just fail — it holds
     * a permit for the whole timeout while sources that would have answered wait behind it. They
     * are still queried, just last: dropping them would silently hide a source that has recovered,
     * and the results list re-sorts as answers arrive anyway, so this only changes what is asked
     * first, never what is shown.
     */
    private fun List<CatalogueSource>.healthyFirst(): List<CatalogueSource> =
        sortedBy { readFailures.isSourceFailing(it.id) }

    private fun getSourcesToQuery(): List<CatalogueSource> = pickSourcesToQuery().filterNot { it.id in excludedSources }

    private companion object {
        const val MAX_FALLBACKS = 4
    }

    private fun pickSourcesToQuery(): List<CatalogueSource> {
        if (sourcesToUse != null) return sourcesToUse.healthyFirst()
        val filter = extensionFilter
        val enabledSources = getEnabledSources().healthyFirst()
        if (filter.isNullOrEmpty()) {
            return enabledSources
        }

        val languages = preferences.enabledLanguages().get()
        val filterSources = extensionManager.installedExtensionsFlow.value
            .filter { it.pkgName == filter }
            .flatMap { it.sources }
            .filterIsInstance<CatalogueSource>()

        val result = filterSources.filter { it in enabledSources }

        if (result.isEmpty()) {
            return enabledSources
        }

        return result
    }

    /**
     * Creates a catalogue search item
     */
    protected open fun createCatalogueSearchItem(
        source: CatalogueSource,
        results: List<GlobalSearchMangaItem>?,
    ): GlobalSearchItem {
        return GlobalSearchItem(source, results)
    }

    fun confirmDeletion(manga: Manga) {
        manga.removeCover(coverCache)
        val downloadManager: DownloadManager = Injekt.get()
        sourceManager.get(manga.source)?.let { source ->
            downloadManager.deleteManga(manga, source)
        }
    }

    /**
     * Initiates a search for manga per catalogue.
     *
     * @param query query on which to search.
     */
    /**
     * The query, then each fallback name until one finds something. A pt-BR source lists the
     * series under the group's own title; a tracker's romaji or English name is what finds it.
     */
    private suspend fun searchWithFallbacks(source: CatalogueSource, query: String): MangasPage {
        var last = SourceStatusChecker.track(source.id, ofList = true) {
            source.getSearchManga(1, query, source.getFilterList())
        }
        if (last.mangas.isNotEmpty()) return last
        // Only now, and once per query however many sources came back empty: a plain search
        // has no series behind it, so the other names are asked of MangaBaka.
        val others = fallbackQueries.ifEmpty { namesFor(query).await() }
        // Every extra name is another request on every source that came back empty.
        for (name in others.filter { !it.equals(query, ignoreCase = true) }.take(MAX_FALLBACKS)) {
            last = source.getSearchManga(1, name, source.getFilterList())
            if (last.mangas.isNotEmpty()) return last
        }
        return last
    }

    private var names: Pair<String, Deferred<List<String>>>? = null

    @Synchronized
    private fun namesFor(query: String): Deferred<List<String>> {
        names?.takeIf { it.first == query }?.let { return it.second }
        val lookup = presenterScope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
            mangaBakaNames(Injekt.get(), query)
        }
        names = query to lookup
        return lookup
    }

    fun search(query: String) {
        // Return if there's nothing to do
        if (this.query == query) return

        // Update query
        this.query = query

        // Create image fetch subscription
        initializeFetchImageSubscription()

        // Create items with the initial state
        val initialItems = sources.map { createCatalogueSearchItem(it, null) }
        items = initialItems
        presenterScope.launchUI { view?.setItems(items) }
        val pinnedSourceIds = preferences.pinnedCatalogues().get()

        fetchSourcesJob?.cancel()
        fetchSourcesJob = presenterScope.launch {
            sources.map { source ->
                launch mainLaunch@{
                    semaphore.withPermit {
                        if (this@GlobalSearchPresenter.items.find { it.source == source }?.results != null) {
                            return@mainLaunch
                        }
                        val mangas = try {
                            searchWithFallbacks(source, query)
                                .also { readFailures.clearSource(source.id) }
                        } catch (error: Throwable) {
                            // A new query cancelling this one is not the source's failure; a
                            // timeout thrown inside the extension is, so only a cancelled
                            // search passes on.
                            if (error is CancellationException) currentCoroutineContext().ensureActive()
                            // Throwable: an extension can throw an Error (NoSuchMethodError when
                            // built against another API), and an uncaught one failed the parent
                            // job, which cancelled every other source and left their rows
                            // spinning. One source's failure stays its own empty row.
                            //
                            // Remembering this is what makes the ordering above self-correcting:
                            // the next search puts whatever just timed out at the back instead of
                            // making the user wait through it again.
                            readFailures.recordSource(source.id)
                            MangasPage(emptyList(), false)
                        }
                            .mangas.take(10)
                            .mapNotNull { networkToLocalManga(it, source.id) }
                        fetchImage(mangas, source)
                        if (mangas.isNotEmpty() && !loadTime.containsKey(source.id)) {
                            loadTime[source.id] = Date().time
                        }
                        val result = createCatalogueSearchItem(
                            source,
                            mangas.map {
                                GlobalSearchMangaItem(
                                    it,
                                    getManga.subscribeByUrlAndSource(it.url, it.source),
                                )
                            },
                        )
                        items = items
                            .map { item -> if (item.source == result.source) result else item }
                            .sortedWith(
                                compareBy(
                                    // Bubble up sources that actually have results
                                    { it.results.isNullOrEmpty() },
                                    // Same as initial sort, i.e. pinned first then alphabetically
                                    { it.source.id.toString() !in pinnedSourceIds },
                                    { loadTime[it.source.id] ?: 0L },
                                    { "${it.source.name.lowercase(Locale.getDefault())} (${it.source.lang})" },
                                ),
                            )
                        withUIContext { view?.setItems(items) }
                    }
                }
            }
        }
    }

    /**
     * Initialize a list of manga.
     *
     * @param manga the list of manga to initialize.
     */
    private fun fetchImage(manga: List<Manga>, source: Source) {
        presenterScope.launch {
            fetchImageFlow.emit(Pair(manga, source))
        }
    }

    /**
     * Subscribes to the initializer of manga details and updates the view if needed.
     */
    private fun initializeFetchImageSubscription() {
        fetchImageJob?.cancel()
        fetchImageJob = fetchImageFlow.onEach { (mangaList, source) ->
            mangaList
                .filter { it.thumbnail_url == null && !it.initialized }
                .forEach {
                    presenterScope.launchIO {
                        try {
                            val manga = getMangaDetails(it, source)
                            withUIContext {
                                view?.onMangaInitialized(source as CatalogueSource, manga)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            withUIContext {
                                view?.onMangaInitialized(source as CatalogueSource, it)
                            }
                        }
                    }
                }
        }.launchIn(presenterScope)
    }

    /**
     * Initializes the given manga.
     *
     * @param manga the manga to initialize.
     * @return The initialized manga.
     */
    private suspend fun getMangaDetails(manga: Manga, source: Source): Manga {
        val update = source.getMangaUpdate(manga.copy(), listOf(), fetchDetails = true, fetchChapters = false)
        manga.copyFrom(update.manga)
        manga.initialized = true
        updateManga.await(manga.toMangaUpdate())
        return manga
    }

    /**
     * Returns a manga from the database for the given manga from network. It creates a new entry
     * if the manga is not yet in the database.
     *
     * @param sManga the manga from the source.
     * @return a manga from the database.
     */
    protected open suspend fun networkToLocalManga(sManga: SManga, sourceId: Long): Manga? {
        var localManga = getManga.awaitByUrlAndSource(sManga.url, sourceId)
        if (localManga == null) {
            val newManga =
                try {
                    Manga.create(sManga.url, sManga.title, sourceId)
                } catch (_: UninitializedPropertyAccessException) {
                    return null
                }
            newManga.copyFrom(sManga)
            newManga.id = insertManga.await(newManga)
            localManga = newManga
        } else if (!localManga.favorite) {
            // if the manga isn't a favorite, set its display title from source
            // if it later becomes a favorite, updated title will go to db
            localManga.title =
                try {
                    sManga.title
                } catch (_: UninitializedPropertyAccessException) {
                    return localManga
                }
        }
        localManga.adoptCoverFrom(sManga, coverCache, updateManga)
        return localManga
    }
}
