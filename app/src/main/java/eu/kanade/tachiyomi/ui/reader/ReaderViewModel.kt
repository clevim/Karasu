package eu.kanade.tachiyomi.ui.reader

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.ColorInt
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.History
import eu.kanade.tachiyomi.data.database.models.create
import eu.kanade.tachiyomi.data.database.models.defaultReaderType
import eu.kanade.tachiyomi.data.database.models.orientationType
import eu.kanade.tachiyomi.data.database.models.readingModeType
import eu.kanade.tachiyomi.data.database.models.updateCoverLastModified
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.track.TrackService
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.manga.chapter.ChapterItem
import eu.kanade.tachiyomi.ui.reader.chapter.ReaderChapterItem
import eu.kanade.tachiyomi.ui.reader.loader.ChapterLoader
import eu.kanade.tachiyomi.ui.reader.loader.HttpPageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters
import eu.kanade.tachiyomi.ui.reader.settings.OrientationType
import eu.kanade.tachiyomi.ui.reader.settings.ReadingModeType
import eu.kanade.tachiyomi.util.chapter.ChapterFilter
import eu.kanade.tachiyomi.util.chapter.ChapterSort
import eu.kanade.tachiyomi.util.shouldDownloadNewChapters
import eu.kanade.tachiyomi.util.chapter.ChapterUtil.Companion.preferredChapterName
import eu.kanade.tachiyomi.util.chapter.syncChaptersWithSource
import eu.kanade.tachiyomi.util.chapter.updateTrackChapterRead
import eu.kanade.tachiyomi.util.isLocal
import eu.kanade.tachiyomi.util.storage.DiskUtil
import eu.kanade.tachiyomi.util.system.ImageUtil
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.launchNonCancellableIO
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.withIOContext
import eu.kanade.tachiyomi.util.system.withUIContext
import java.util.Date
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import karasu.domain.ui.settings.ReaderPreferences
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import karasu.domain.category.interactor.ApplyCategoryRules
import karasu.domain.category.interactor.GetCategories
import karasu.domain.chapter.interactor.GetChapter
import karasu.domain.chapter.interactor.InsertChapter
import karasu.domain.chapter.interactor.UpdateChapter
import karasu.domain.chapter.interactor.withAlternate
import karasu.domain.chapter.models.ChapterUpdate
import karasu.domain.download.DownloadNextUnread
import karasu.domain.download.DownloadPreferences
import karasu.domain.download.readChaptersToRemove
import karasu.domain.history.interactor.GetHistory
import karasu.domain.history.interactor.UpsertHistory
import karasu.domain.library.LibraryPreferences
import karasu.domain.manga.interactor.GetManga
import karasu.domain.manga.interactor.InsertManga
import karasu.domain.manga.interactor.UpdateManga
import karasu.domain.manga.models.MangaUpdate
import karasu.domain.storage.StorageManager
import karasu.domain.track.interactor.GetTrack
import karasu.i18n.MR
import karasu.translation.TranslationManager
import karasu.util.lang.getString
import dev.icerock.moko.resources.StringResource
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.getAndUpdate
import karasu.translation.model.Translation
import karasu.translation.model.TranslationBlock
import karasu.domain.translation.TranslationPreferences

/**
 * Presenter used by the activity to perform background operations.
 */
class ReaderViewModel(
    private val savedState: SavedStateHandle = SavedStateHandle(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val downloadManager: DownloadManager = Injekt.get(),
    private val coverCache: CoverCache = Injekt.get(),
    private val preferences: PreferencesHelper = Injekt.get(),
    private val pageOffsets: PageOffsetStore = PageOffsetStore(Injekt.get()),
    private val chapterFilter: ChapterFilter = Injekt.get(),
    private val storageManager: StorageManager = Injekt.get(),
    private val downloadPreferences: DownloadPreferences = Injekt.get(),
    private val libraryPreferences: LibraryPreferences = Injekt.get(),
    private val applyCategoryRules: ApplyCategoryRules = Injekt.get(),
) : ViewModel() {
    private val getCategories: GetCategories by injectLazy()
    private val getChapter: GetChapter by injectLazy()
    private val insertChapter: InsertChapter by injectLazy()
    private val updateChapter: UpdateChapter by injectLazy()
    private val getManga: GetManga by injectLazy()
    private val insertManga: InsertManga by injectLazy()
    private val updateManga: UpdateManga by injectLazy()
    private val getHistory: GetHistory by injectLazy()
    private val upsertHistory: UpsertHistory by injectLazy()
    private val getTrack: GetTrack by injectLazy()
    private val translationManager: TranslationManager by injectLazy()
    private val translationPreferences: TranslationPreferences by injectLazy()
    private val downloadNextUnread: DownloadNextUnread by injectLazy()
    private val readerPreferences: ReaderPreferences by injectLazy()

    private val mutableState = MutableStateFlow(State())
    val state = mutableState.asStateFlow()

    private val downloadProvider = DownloadProvider(preferences.context)

    private val eventChannel = Channel<Event>()
    val eventFlow = eventChannel.receiveAsFlow()

    /**
     * The manga loaded in the reader. It can be null when instantiated for a short time.
     */
    val manga: Manga?
        get() = state.value.manga

    val source: Source?
        get() = manga?.source?.let { sourceManager.getOrStub(it) }

    /**
     * The chapter id of the currently loaded chapter. Used to restore from process kill.
     */
    private var chapterId = savedState.get<Long>("chapter_id") ?: -1L
        set(value) {
            savedState["chapter_id"] = value
            field = value
        }

    /**
     * The chapter loader for the loaded manga. It'll be null until [manga] is set.
     */
    private var loader: ChapterLoader? = null

    /**
     * The time the chapter was started reading
     */
    private var chapterReadStartTime: Long? = null

    /**
     * Relay used when loading prev/next chapter needed to lock the UI (with a dialog).
     */
    private var finished = false
    private var chapterToDownload: Download? = null

    /** The chapter being translated right now, for the reader's progress dialog. Null when idle. */
    private val _translationInProgress = MutableStateFlow<Translation?>(null)
    val translationInProgress = _translationInProgress.asStateFlow()

    private var translationJob: Job? = null

    /** The chapter the download-ahead buffer was last topped up for, see [downloadNextChapters]. */
    private val downloadedAheadOf = AtomicReference<Long?>(null)

    private val unfilteredChapterList by lazy {
        val manga = manga!!
        runBlocking { getChapter.awaitAll(manga, filterScanlators = false) }
    }

    private lateinit var chapterList: List<ReaderChapter>

    private var chapterItems = emptyList<ReaderChapterItem>()

    /** A saved page being opened: wins over the saved progress for the first chapter shown. */
    private var openAtPage: Int? = null

    /**
     * Chapter id and saved page, while a saved page before it is being looked at. Nothing is
     * written for that chapter until reading reaches that point again.
     */
    private var progressFloor: Pair<Long, Int>? = null

    private var hasTrackers: Boolean = false
    private suspend fun checkTrackers(manga: Manga) = getTrack.awaitAllByMangaId(manga.id).isNotEmpty()

    init {
        var secondRun = false
        // To save state
        state.map { it.viewerChapters?.currChapter }
            .distinctUntilChanged()
            .filterNotNull()
            .onEach { currentChapter ->
                chapterId = currentChapter.chapter.id!!
                val bookmarked = openAtPage
                if (bookmarked != null) {
                    openAtPage = null
                    // The pager indexes with this unclamped, and a source can drop pages.
                    currentChapter.requestedPage =
                        bookmarked.coerceIn(0, currentChapter.pages?.lastIndex?.coerceAtLeast(0) ?: 0)
                    currentChapter.requestedOffset = 0f
                } else if (secondRun || !currentChapter.chapter.read) {
                    currentChapter.requestLastRead()
                }
                secondRun = true
            }
            .launchIn(viewModelScope)
    }

    /**
     * Called when the user pressed the back button and is going to leave the reader. Used to
     * trigger deletion of the downloaded chapters.
     */
    fun onBackPressed() {
        if (finished) return
        finished = true
        deletePendingChapters()
        val currentChapters = state.value.viewerChapters
        if (currentChapters != null) {
            currentChapters.unref()
            chapterToDownload?.let(::requeue)
        }
    }

    /**
     * Whether this presenter is initialized yet.
     */
    fun needsInit(): Boolean {
        return manga == null || !this::chapterList.isInitialized
    }

    /**
     * Initializes this presenter with the given [mangaId] and [initialChapterId]. This method will
     * fetch the manga from the database and initialize the initial chapter.
     */
    suspend fun init(mangaId: Long, initialChapterId: Long, page: Int? = null): Result<Boolean> {
        if (!needsInit()) return Result.success(true)
        return withIOContext {
            try {
                val manga = getManga.awaitById(mangaId)
                if (manga != null) {
                    mutableState.update { it.copy(manga = manga) }
                    if (chapterId == -1L) {
                        chapterId = initialChapterId
                    }

                    hasTrackers = checkTrackers(manga)

                    NotificationReceiver.dismissNotification(
                        preferences.context,
                        manga.id!!.hashCode(),
                        Notifications.ID_NEW_CHAPTERS,
                    )

                    val source = sourceManager.getOrStub(manga.source)
                    val context = Injekt.get<Application>()
                    loader = ChapterLoader(context, downloadManager, downloadProvider, manga, source)

                    chapterList = getChapterList()
                    val initialChapter = chapterList!!.first { chapterId == it.chapter.id }
                    if (page != null) {
                        openAtPage = page
                        val saved = initialChapter.chapter.last_page_read
                        progressFloor = (initialChapterId to saved).takeIf { page < saved }
                    }
                    loadChapter(loader!!, initialChapter)
                    detectLongStrip(initialChapter)
                    Result.success(true)
                } else {
                    // Unlikely but okay
                    Result.success(false)
                }
            } catch (e: Throwable) {
                if (e is CancellationException) {
                    throw e
                }
                Result.failure(e)
            }
        }
    }

    private suspend fun getChapterList(): List<ReaderChapter> {
        val manga = manga!!
        // The requested chapter can be a translation the merged list folded into another row, so
        // swap that row for the one actually asked for before looking it up.
        val dbChapters = getChapter.awaitAll(manga.id!!, true).withAlternate(chapterId)

        val selectedChapter = dbChapters.find { it.id == chapterId }
            ?: error("Requested chapter of id $chapterId not found in chapter list")

        val chaptersForReader =
            chapterFilter.filterChaptersForReader(dbChapters, manga, selectedChapter)
        val chapterSort = ChapterSort(manga, chapterFilter, preferences)
        return chaptersForReader.sortedWith(chapterSort.sortComparator(true)).map(::ReaderChapter)
    }

    suspend fun getChapters(): List<ReaderChapterItem> {
        val manga = manga ?: return emptyList()
        chapterItems = withContext(Dispatchers.IO) {
            val chapterSort = ChapterSort(manga, chapterFilter, preferences)
            val dbChapters = getChapter.awaitAll(manga, true).withAlternate(chapterId)
            chapterSort.getChaptersSorted(
                dbChapters,
                filterForReader = true,
                currentChapter = getCurrentChapter()?.chapter,
            ).map {
                ReaderChapterItem(
                    it,
                    manga,
                    it.id == (getCurrentChapter()?.chapter?.id ?: chapterId),
                )
            }
        }

        return chapterItems
    }

    fun canLoadUrl(uri: Uri): Boolean {
        val host = uri.host ?: return false
        val delegatedSource = sourceManager.getDelegatedSource(host) ?: return false
        return delegatedSource.canOpenUrl(uri)
    }

    fun intentPageNumber(url: Uri): Int? {
        val host = url.host ?: return null
        val delegatedSource = sourceManager.getDelegatedSource(host) ?: error(
            preferences.context.getString(MR.strings.source_not_installed),
        )
        return delegatedSource.pageNumber(url)?.minus(1)
    }

    // FIXME: Unused at the moment, handles J2K's delegated deep link, refactor or remove later
    suspend fun loadChapterURL(url: Uri) {
        val host = url.host ?: return
        val context = Injekt.get<Application>()
        val delegatedSource = sourceManager.getDelegatedSource(host) ?: error(
            context.getString(MR.strings.source_not_installed),
        )
        val chapterUrl = delegatedSource.chapterUrl(url)
        val sourceId = delegatedSource.delegate.id
        if (chapterUrl != null) {
            val dbChapter = getChapter.awaitAllByUrl(chapterUrl, false).find {
                val source = getManga.awaitById(it.manga_id!!)?.source ?: return@find false
                if (source == sourceId) {
                    true
                } else {
                    val httpSource = sourceManager.getOrStub(source) as? HttpSource
                    val domainName = delegatedSource.domainName
                    httpSource?.baseUrl?.contains(domainName) == true
                }
            }
            if (dbChapter?.manga_id?.let { init(it, dbChapter.id!!).isSuccess } == true) {
                return
            }
        }
        val info = delegatedSource.fetchMangaFromChapterUrl(url)
        if (info != null) {
            val (sChapter, sManga, chapters) = info
            val manga = Manga.create(sManga.url, sManga.title, sourceId).apply { copyFrom(sManga) }
            val chapter = Chapter.create().apply { copyFrom(sChapter) }
            val id = insertManga.await(manga)
            manga.id = id ?: manga.id
            chapter.manga_id = manga.id
            val matchingChapterId =
                getChapter.awaitAllRaw(manga.id!!, false).find { it.url == chapter.url }?.id
            if (matchingChapterId != null) {
                withContext(Dispatchers.Main) {
                    this@ReaderViewModel.init(manga.id!!, matchingChapterId)
                }
            } else {
                val chapterId: Long
                if (chapters.isNotEmpty()) {
                    val newChapters = syncChaptersWithSource(
                        chapters,
                        manga,
                        delegatedSource.delegate!!,
                    ).first
                    chapterId = newChapters.find { it.url == chapter.url }?.id
                        ?: error(context.getString(MR.strings.chapter_not_found))
                } else {
                    chapter.date_fetch = Date().time
                    chapterId = insertChapter.await(chapter) ?: error(
                        context.getString(MR.strings.unknown_error),
                    )
                }
                withContext(Dispatchers.Main) {
                    init(manga.id!!, chapterId)
                }
            }
        } else {
            error(context.getString(MR.strings.unknown_error))
        }
    }

    /**
     * Called when the user changed to the given [chapter] when changing pages from the viewer.
     * It's used only to set this chapter as active.
     */
    private fun loadNewChapter(chapter: ReaderChapter) {
        val loader = loader ?: return

        viewModelScope.launchIO {
            Logger.d { "Loading ${chapter.chapter.url}" }

            flushReadTimer()
            restartReadTimer()

            try {
                loadChapter(loader, chapter)
            } catch (e: Throwable) {
                if (e is CancellationException) {
                    throw e
                }
                Logger.e(e) { "Unable to load new chapter" }
            }
        }
    }

    /**
     * Loads the given [chapter] with this [loader] and updates the currently active chapters.
     * Callers must handle errors.
     */
    private suspend fun loadChapter(
        loader: ChapterLoader,
        chapter: ReaderChapter,
    ): ViewerChapters {
        loader.loadChapter(chapter)

        val chapterPos = chapterList.indexOf(chapter) ?: -1
        val newChapters = ViewerChapters(
            chapter,
            chapterList.getOrNull(chapterPos - 1),
            chapterList.getOrNull(chapterPos + 1),
        )

        withUIContext {
            mutableState.update {
                // Add new references first to avoid unnecessary recycling
                newChapters.ref()
                it.viewerChapters?.unref()

                chapterToDownload = deleteChapterFromDownloadQueue(newChapters.currChapter)
                it.copy(viewerChapters = newChapters)
            }
        }
        return newChapters
    }

    /**
     * Called when the user is going to load the prev/next chapter through the menu button.
     */
    suspend fun loadChapter(chapter: ReaderChapter): Int? {
        val loader = loader ?: return -1

        Logger.d { "Loading adjacent ${chapter.chapter.url}" }
        var lastPage: Int? = if (chapter.chapter.pages_left <= 1) 0 else chapter.chapter.last_page_read
        mutableState.update { it.copy(isLoadingAdjacentChapter = true) }
        try {
            withIOContext {
                loadChapter(loader, chapter)
            }
        } catch (e: Throwable) {
            if (e is CancellationException) {
                throw e
            }
            Logger.e(e) { "Unable to load adjacent chapter" }
            lastPage = null
        } finally {
            mutableState.update { it.copy(isLoadingAdjacentChapter = false) }
        }
        return lastPage
    }

    /** The reader fixed one bubble by hand; see [TranslationManager.correctTranslation]. */
    fun correctTranslation(page: ReaderPage, block: TranslationBlock, corrected: String) {
        val manga = manga ?: return
        val source = sourceManager.get(manga.source) ?: return
        val translation = page.translation ?: return
        val key = page.translationKey ?: return
        viewModelScope.launchIO {
            translationManager.correctTranslation(manga, page.chapter.chapter, source, key, translation, block, corrected)
        }
    }

    /** Whether the pages on screen are already carrying a translation. */
    fun currentChapterIsTranslated(): Boolean =
        getCurrentChapter()?.pages?.any { it.translation != null } == true

    /**
     * Turns the translation overlay on or off for the chapter on screen, translating it first if
     * it has never been translated. A downloaded chapter is read from its files; anything else
     * goes through the reader's image cache, so it needs the network for the pages not yet seen.
     */
    fun setTranslationsEnabled(enabled: Boolean) {
        val manga = manga ?: return
        val source = source ?: return
        val chapter = getCurrentChapter() ?: return
        translationJob = viewModelScope.launchIO {
            if (enabled) {
                val translation = translationManager.queueChapter(manga, chapter.chapter, source)
                if (translation != null) {
                    // OCR over a long chapter takes minutes, and until now the only sign of it was
                    // a toast that scrolled away. Publishing the entry lets the reader show what
                    // page it is on, and gives it something to cancel.
                    _translationInProgress.value = translation
                    val reason = try {
                        translationManager.awaitTranslation(translation)
                    } finally {
                        _translationInProgress.value = null
                    }
                    if (reason != null) {
                        eventChannel.send(Event.TranslationFailed(reason))
                        return@launchIO
                    }
                }
            }
            // The overlay is attached to the pages while they load, so the chapter has to go
            // through its loader again for the change to show up.
            val loader = loader ?: return@launchIO
            chapter.pageLoader?.recycle()
            chapter.pageLoader = null
            chapter.state = ReaderChapter.State.Wait
            loadChapter(loader, chapter)
            eventChannel.send(Event.ReloadViewerChapters)
        }
    }

    fun toggleRead(chapter: Chapter) {
        chapter.read = !chapter.read
        val lastPageToSave = if (chapter.read) chapter.last_page_read.toLong() else 0L
        viewModelScope.launchNonCancellableIO {
            updateChapter.await(
                ChapterUpdate(
                    id = chapter.id!!,
                    read = chapter.read,
                    bookmark = chapter.bookmark,
                    lastPageRead = lastPageToSave,
                    pagesLeft = if (chapter.read) 0 else chapter.pages_left.toLong()
                )
            )
            chapter.alternates.mapNotNull { it.id }.filter { it != chapter.id }.forEach {
                updateChapter.await(ChapterUpdate(id = it, read = chapter.read))
            }
        }
    }
    fun toggleBookmark(chapter: Chapter) {
        chapter.bookmark = !chapter.bookmark
        viewModelScope.launchNonCancellableIO {
            updateChapter.await(
                ChapterUpdate(
                    id = chapter.id!!,
                    read = chapter.read,
                    bookmark = chapter.bookmark,
                    lastPageRead = chapter.last_page_read.toLong(),
                    pagesLeft = chapter.pages_left.toLong(),
                )
            )
            chapter.alternates.mapNotNull { it.id }.filter { it != chapter.id }.forEach {
                updateChapter.await(ChapterUpdate(id = it, bookmark = chapter.bookmark))
            }
        }
    }

    /**
     * Called when the viewers decide it's a good time to preload a [chapter] and improve the UX so
     * that the user doesn't have to wait too long to continue reading.
     */
    private suspend fun preload(chapter: ReaderChapter) {
        if (chapter.pageLoader is HttpPageLoader) {
            val manga = manga ?: return
            val isDownloaded = downloadManager.isChapterDownloaded(chapter.chapter, manga)
            if (isDownloaded) {
                chapter.state = ReaderChapter.State.Wait
            }
        }

        if (chapter.state != ReaderChapter.State.Wait && chapter.state !is ReaderChapter.State.Error) {
            return
        }

        Logger.d { "Preloading ${chapter.chapter.url}" }

        val loader = loader ?: return
        withIOContext {
            try {
                loader.loadChapter(chapter)
            } catch (e: Throwable) {
                if (e is CancellationException) {
                    throw e
                }
                return@withIOContext
            }
            eventChannel.trySend(Event.ReloadViewerChapters)
        }
    }

    /**
     * Gives up on the translation the reader is waiting for.
     *
     * The switch that started this is already on, so it is turned back off: leaving it on for a
     * translation that was abandoned would claim the chapter is translated when it is not.
     */
    fun cancelTranslation() {
        val translation = _translationInProgress.getAndUpdate { null } ?: return
        // Job first, worker second. Stopping the worker can move the entry to a terminal status,
        // and an awaiter still alive would read that as a failure and toast one.
        translationJob?.cancel()
        translationJob = null
        translationManager.cancelTranslation(translation.chapter)
        translationPreferences.showTranslations().set(false)
    }

    fun adjacentChapter(next: Boolean): ReaderChapter? {
        val chapters = state.value.viewerChapters
        return if (next) chapters?.nextChapter else chapters?.prevChapter
    }

    /**
     * Called every time a page changes on the reader. Used to mark the flag of chapters being
     * read, update tracking services, enqueue downloaded chapter deletion, and updating the active chapter if this
     * [page]'s chapter is different from the currently active.
     */
    fun onPageSelected(page: ReaderPage, hasExtraPage: Boolean) {
        val currentChapters = state.value.viewerChapters ?: return

        val selectedChapter = page.chapter

        // Save last page read and mark as read if needed
        viewModelScope.launchNonCancellableIO {
            saveChapterProgress(selectedChapter, page, hasExtraPage)
        }

        if (selectedChapter != currentChapters.currChapter) {
            Logger.d { "Setting ${selectedChapter.chapter.url} as active" }
            loadNewChapter(selectedChapter)
        }

        val pages = page.chapter.pages ?: return
        val inDownloadRange = page.number.toDouble() / pages.size > 0.2
        if (inDownloadRange) {
            downloadNextChapters()
        }
    }

    private fun downloadNextChapters() {
        val manga = manga ?: return
        viewModelScope.launchNonCancellableIO {
            val chaptersNumberToDownload = preferences.autoDownloadWhileReading().get()
            if (chaptersNumberToDownload == 0 || !manga.favorite) return@launchNonCancellableIO
            val nextChapter = state.value.viewerChapters?.nextChapter?.chapter ?: return@launchNonCancellableIO
            // Every page turn past the first fifth calls this, so on a long chapter the same
            // answer was recomputed a hundred times — each one a disk check per chapter plus a
            // full sort of the chapter list. Keyed on the chapter that is ahead rather than the
            // one being read, so finishing this chapter arms it again. Set only once a next
            // chapter exists: at 20% in it may not have loaded yet, and claiming the work was
            // done then would mean never doing it for this chapter at all.
            if (downloadedAheadOf.getAndSet(nextChapter.id) == nextChapter.id) {
                return@launchNonCancellableIO
            }

            if (downloadManager.isChapterDownloaded(nextChapter, manga)) {
                // Topping up a buffer that already exists: the next chapter is in hand, so the
                // setting's count is spent on the ones after it.
                downloadAutoNextChapters(chaptersNumberToDownload, nextChapter.id)
            } else {
                // Reading online built no buffer at all before, because this whole method bailed
                // unless the chapter in hand was already downloaded — so the setting only ever
                // maintained a run that was offline already, and never started one. Enqueuing is
                // safe either way: DownloadJob holds the queue until the network matches
                // `downloadOnlyOverWifi`.
                val ahead = listOf(ChapterItem(nextChapter, manga)) +
                    getNextUnreadChaptersSorted(nextChapter.id)
                downloadChapters(ahead.take(chaptersNumberToDownload))
            }
        }
    }

    /**
     * "Download new chapters" keeps only a few unread chapters downloaded ahead, so finishing one
     * is what lets the next one in.
     */
    private fun downloadNextUnreadIfNeeded(readerChapter: ReaderChapter) {
        val manga = manga ?: return
        if (!downloadNextUnread.isLimited()) return
        viewModelScope.launchNonCancellableIO {
            if (!manga.shouldDownloadNewChapters(preferences)) return@launchNonCancellableIO
            downloadNextUnread.await(manga, justRead = readerChapter.chapter.id, toFrontOfQueue = true)
        }
    }

    private suspend fun downloadAutoNextChapters(choice: Int, nextChapterId: Long?) {
        val chaptersToDownload = getNextUnreadChaptersSorted(nextChapterId).take(choice - 1)
        if (chaptersToDownload.isNotEmpty()) {
            downloadChapters(chaptersToDownload)
        }
    }

    private suspend fun getNextUnreadChaptersSorted(nextChapterId: Long?): List<ChapterItem> {
        val chapterSort = ChapterSort(manga!!, chapterFilter, preferences)
        return chapterList.map { ChapterItem(it.chapter, manga!!) }
            .filter { !it.read || it.id == nextChapterId }
            .sortedWith(chapterSort.sortComparator(true))
            .takeLastWhile { it.id != nextChapterId }
    }

    /**
     * Downloads the given list of chapters with the manager.
     * @param chapters the list of chapters to download.
     */
    private fun downloadChapters(chapters: List<ChapterItem>) {
        // Ahead of whatever else is queued. These are chapters the user reaches in minutes, and
        // behind a library update's batch from a slow source they arrive long after that — which
        // is the same as the setting being off, except it also used the data.
        downloadManager.downloadChapters(
            manga!!,
            chapters.filter { !it.isDownloaded },
            toFrontOfQueue = true,
        )
    }

    /**
     * Removes [currentChapter] from download queue
     * if setting is enabled and [currentChapter] is queued for download
     */
    private fun deleteChapterFromDownloadQueue(currentChapter: ReaderChapter): Download? {
        return downloadManager.getChapterDownloadOrNull(currentChapter.chapter)?.apply {
            downloadManager.deletePendingDownloads(this)
        }
    }

    /**
     * If deleting is enabled, enqueues for delete every downloaded read chapter older than the
     * last n read ones, see [readChaptersToRemove].
     * @param currentChapter current chapter, which is going to be marked as read.
     */
    private fun deleteChapterIfNeeded(currentChapter: ReaderChapter) {
        viewModelScope.launchNonCancellableIO {
            val removeAfterReadSlots = preferences.removeAfterReadSlots().get()

            if (removeAfterReadSlots != 0 && chapterToDownload != null) {
                requeue(chapterToDownload!!)
            } else {
                chapterToDownload = null
            }
            // Check if deleting option is enabled
            if (removeAfterReadSlots != -1) {
                val excludedCategories = preferences.removeExcludeCategories().get().map(String::toInt)
                if (excludedCategories.any()) {
                    val categories = getCategories.awaitByMangaId(manga!!.id!!)
                        .mapNotNull { it.id }
                        .ifEmpty { listOf(0) }

                    if (categories.any { it in excludedCategories }) return@launchNonCancellableIO
                }

                // The whole entry, not the reader's list: with "skip read" that list leaves out
                // the very chapters read in earlier sessions that are waiting to be deleted.
                val manga = manga!!
                val sorted = getChapter.awaitAll(manga, true).sortedWith(ChapterSort(manga, chapterFilter, preferences).sortComparator(true))
                val toDelete = readChaptersToRemove(sorted, currentChapter.chapter.id!!, removeAfterReadSlots)
                    .filter { downloadManager.isChapterDownloaded(it, manga) }
                if (toDelete.isNotEmpty()) downloadManager.enqueueDeleteChapters(toDelete, manga)
            }
        }
    }

    /**
     * Puts the chapter being read, taken out of the queue when it was opened, back at the end of
     * it. Not the front: by now download ahead has queued the chapters after it there, and those
     * are the ones the reader is waiting on.
     */
    private fun requeue(download: Download) {
        downloadManager.downloadChapters(download.manga, listOf(download.chapter))
    }

    /**
     * Saves this [readerChapter]'s progress (last read page and whether it's read).
     * If incognito mode isn't on or has at least 1 tracker
     */
    /** Where the reader left this chapter: the page the app always saved, and how far into it. */
    private fun ReaderChapter.requestLastRead() {
        requestedPage = chapter.last_page_read
        requestedOffset = pageOffsets.get(chapter.id)
    }

    /**
     * How far into the current page the screen is, as last reported by the viewer. Kept in
     * memory and written with the page — or on leaving, since a strip several screens tall is
     * read for minutes without the page ever changing.
     */
    private var pageOffset: Pair<Long, Float>? = null

    fun onPageOffsetChanged(page: ReaderPage, fraction: Float) {
        pageOffset = page.chapter.chapter.id!! to fraction
    }

    private fun savePageOffset(chapterId: Long) {
        if (preferences.incognitoMode().get() || progressFloor?.first == chapterId) return
        val (id, fraction) = pageOffset ?: return
        pageOffsets.set(chapterId, if (id == chapterId) fraction else 0f)
    }

    private suspend fun saveChapterProgress(readerChapter: ReaderChapter, page: ReaderPage, hasExtraPage: Boolean) {
        readerChapter.requestLastRead()
        progressFloor?.takeIf { it.first == readerChapter.chapter.id }?.let { (_, saved) ->
            if (page.index < saved) return
            progressFloor = null
        }
        getChapter.awaitById(readerChapter.chapter.id!!)?.let { dbChapter ->
            readerChapter.chapter.bookmark = dbChapter.bookmark
        }

        val shouldTrack = !preferences.incognitoMode().get() || hasTrackers
        if (shouldTrack && page.status !is Page.State.Error) {
            readerChapter.chapter.last_page_read = page.index
            readerChapter.chapter.pages_left = (readerChapter.pages?.size ?: page.index) - page.index
            savePageOffset(readerChapter.chapter.id!!)
            // For double pages, check if the second to last page is doubled up
            if (
                (readerChapter.pages?.lastIndex == page.index && page.firstHalf != true) ||
                (hasExtraPage && readerChapter.pages?.lastIndex?.minus(1) == page.index)
            ) {
                if (holdingReadMark) heldChapter = readerChapter else onChapterReadComplete(readerChapter)
            }

            updateChapter.await(
                ChapterUpdate(
                    id = readerChapter.chapter.id!!,
                    read = readerChapter.chapter.read,
                    bookmark = readerChapter.chapter.bookmark,
                    lastPageRead = readerChapter.chapter.last_page_read.toLong(),
                    pagesLeft = readerChapter.chapter.pages_left.toLong(),
                )
            )
        }
    }

    /** Auto-scroll showing a last page does not mean it was read: wait for the reader to say. */
    var holdingReadMark = false
        private set
    private var heldChapter: ReaderChapter? = null

    fun holdReadMark() {
        holdingReadMark = true
    }

    /** The reader answered: the chapter waiting on them, if any, was read. */
    fun confirmHeldRead() {
        val chapter = heldChapter ?: return
        heldChapter = null
        viewModelScope.launchNonCancellableIO {
            onChapterReadComplete(chapter)
            updateChapter.await(ChapterUpdate(id = chapter.chapter.id!!, read = true))
        }
    }

    fun releaseReadMark(markRead: Boolean) {
        holdingReadMark = false
        if (markRead) confirmHeldRead() else heldChapter = null
    }

    private suspend fun onChapterReadComplete(readerChapter: ReaderChapter) {
        readerChapter.chapter.read = true
        updateTrackChapterAfterReading(readerChapter)
        deleteChapterIfNeeded(readerChapter)
        downloadNextUnreadIfNeeded(readerChapter)
        // Finishing a chapter is the moment "started reading" and "caught up" become true, so
        // let the category rules act on it while the user is still in the reader.
        manga?.id?.let { applyCategoryRules.awaitFor(it) }

        val markDuplicateAsRead = libraryPreferences.markDuplicateReadChapterAsRead().get()
            .contains(LibraryPreferences.MARK_DUPLICATE_READ_CHAPTER_READ_EXISTING)
        if (!markDuplicateAsRead) return

        val duplicateUnreadChapters = unfilteredChapterList
            .mapNotNull { chapter ->
                if (
                    !chapter.read &&
                    chapter.isRecognizedNumber &&
                    chapter.chapter_number == readerChapter.chapter.chapter_number
                ) {
                    ChapterUpdate(id = chapter.id!!, read = true)
                } else {
                    null
                }
            }
        updateChapter.awaitAll(duplicateUnreadChapters)
    }

    fun restartReadTimer() {
        chapterReadStartTime = Date().time
    }

    fun flushReadTimer() {
        getCurrentChapter()?.let {
            it.chapter.id?.let(::savePageOffset)
            viewModelScope.launchNonCancellableIO {
                saveChapterHistory(it)
                // The continue-reading and week widgets draw from this history.
                with(eu.kanade.tachiyomi.appwidget.TachiyomiWidgetManager()) {
                    Injekt.get<Application>().refreshReading()
                }
            }
        }
    }

    /**
     * Saves this [readerChapter] last read history.
     */
    private suspend fun saveChapterHistory(readerChapter: ReaderChapter) {
        if (preferences.incognitoMode().get()) return

        val endTime = Date().time
        val sessionReadDuration = chapterReadStartTime?.let { endTime - it } ?: 0
        val history = History.create(readerChapter.chapter).apply {
            last_read = endTime
            time_read = sessionReadDuration
        }
        upsertHistory.await(history)
        chapterReadStartTime = null
    }

    /**
     * Called from the activity to preload the given [chapter].
     */
    suspend fun preloadChapter(chapter: ReaderChapter) {
        preload(chapter)
    }

    /**
     * Returns the currently active chapter.
     */
    fun getCurrentChapter(): ReaderChapter? {
        return state.value.viewerChapters?.currChapter
    }

    fun getChapterUrl(mainChapter: Chapter? = null): String? {
        val manga = manga ?: return null
        val source = getSource() ?: return null
        val chapter = mainChapter ?: getCurrentChapter()?.chapter ?: return null
        val chapterUrl = try { source.getChapterUrl(chapter) } catch (_: Exception) { null }
        return chapterUrl.takeIf { !it.isNullOrBlank() }
            ?: try { source.getChapterUrl(manga, chapter) } catch (_: Exception) { null }
    }

    fun getSource() = manga?.source?.let { sourceManager.getOrStub(it) } as? HttpSource

    /**
     * Returns the viewer position used by this manga or the default one.
     */
    fun getMangaReadingMode(): Int {
        val default = preferences.defaultReadingMode().get()
        val manga = manga ?: return default
        val readerType = manga.defaultReaderType()
        if (manga.viewer_flags == -1) {
            val cantSwitchToLTR =
                (
                    readerType == ReadingModeType.LEFT_TO_RIGHT.flagValue &&
                        default != ReadingModeType.RIGHT_TO_LEFT.flagValue
                    )
            if (manga.viewer_flags == -1) {
                manga.viewer_flags = 0
            }
            manga.readingModeType = if (cantSwitchToLTR) 0 else readerType
            viewModelScope.launchIO { updateManga.await(MangaUpdate(manga.id!!, viewerFlags = manga.viewer_flags)) }
        }
        return if (manga.readingModeType == 0) default else manga.readingModeType
    }

    /**
     * Opens the series in the long strip when the first pages of [chapter] are strips: much taller
     * than wide. Only for a series that still follows the default reading mode, so a mode the
     * reader picked, or one its tags already chose, is never overridden. Runs once per opening.
     */
    private fun detectLongStrip(chapter: ReaderChapter) {
        val manga = manga ?: return
        if (!readerPreferences.autoWebtoonDetect().get()) return
        if (manga.readingModeType != 0) return
        if (ReadingModeType.isWebtoonType(getMangaReadingMode())) return
        val pages = chapter.pages?.take(LONG_STRIP_SAMPLE).orEmpty()
        if (pages.size < LONG_STRIP_SAMPLE) return
        viewModelScope.launchIO {
            val ratios = pages.map { page ->
                withTimeoutOrNull(LONG_STRIP_WAIT_MS) {
                    page.statusFlow.first { it == Page.State.Ready || it == Page.State.Error }
                }
                if (page.status != Page.State.Ready) return@launchIO
                val stream = page.stream ?: return@launchIO
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                runCatching { stream().use { BitmapFactory.decodeStream(it, null, bounds) } }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@launchIO
                bounds.outHeight.toFloat() / bounds.outWidth
            }
            // Strips are long; a cover or a credits page can be short, so most is enough.
            if (ratios.count { it >= LONG_STRIP_RATIO } < LONG_STRIP_SAMPLE - 1) return@launchIO
            if (this@ReaderViewModel.manga?.readingModeType != 0) return@launchIO
            setMangaReadingMode(ReadingModeType.LONG_STRIP.flagValue)
        }
    }

    /**
     * Updates the viewer position for the open manga.
     */
    fun setMangaReadingMode(readingModeType: Int) {
        val manga = manga ?: return

        viewModelScope.launchIO {
            manga.readingModeType = readingModeType
            updateManga.await(MangaUpdate(manga.id!!, viewerFlags = manga.viewer_flags))
            val currChapters = state.value.viewerChapters
            if (currChapters != null) {
                // Save current page
                val currChapter = currChapters.currChapter
                currChapter.requestLastRead()

                mutableState.update {
                    it.copy(
                        manga = getManga.awaitById(manga.id!!),
                        viewerChapters = currChapters,
                    )
                }
                eventChannel.send(Event.ReloadMangaAndChapters)
            }
        }
    }

    /**
     * Returns the orientation type used by this manga or the default one.
     */
    fun getMangaOrientationType(): Int {
        val default = preferences.defaultOrientationType().get()
        return when (manga?.orientationType) {
            OrientationType.DEFAULT.flagValue -> default
            else -> manga?.orientationType ?: default
        }
    }

    /**
     * Updates the orientation type for the open manga.
     */
    fun setMangaOrientationType(rotationType: Int) {
        val manga = manga ?: return
        this.manga?.orientationType = rotationType

        Logger.i { "Manga orientation is ${manga.orientationType}" }

        viewModelScope.launchIO {
            updateManga.await(MangaUpdate(manga.id!!, viewerFlags = manga.viewer_flags))
            val currChapters = state.value.viewerChapters
            if (currChapters != null) {
                mutableState.update {
                    it.copy(
                        manga = getManga.awaitById(manga.id!!),
                        viewerChapters = currChapters,
                    )
                }
                eventChannel.send(Event.SetOrientation(getMangaOrientationType()))
                eventChannel.send(Event.ReloadViewerChapters)
            }
        }
    }

    /**
     * Saves the image of this [page] in the given [directory] and returns the file location.
     */
    private fun saveImage(page: ReaderPage, directory: UniFile, manga: Manga): UniFile {
        val stream = page.stream!!
        val type = ImageUtil.findImageType(stream) ?: throw Exception("Not an image")
        val context = Injekt.get<Application>()

        val chapter = page.chapter.chapter

        // Build destination file.
        val filename = DiskUtil.buildValidFilename(
            "${manga.title} - ${chapter.preferredChapterName(context, manga, preferences)}".take(225),
        ) + (if (downloadPreferences.downloadWithId().get()) " (${chapter.id})" else "") + " - ${page.number}.${type.extension}"

        val destFile = directory.createFile(filename)!!
        stream().use { input ->
            destFile.openOutputStream().use { output ->
                input.copyTo(output)
            }
        }
        return destFile
    }

    /**
     * Saves the image of [page1] and [page2] in the given [directory] and returns the file location.
     */
    private fun saveImages(page1: ReaderPage, page2: ReaderPage, isLTR: Boolean, @ColorInt bg: Int, directory: UniFile, manga: Manga): UniFile {
        val stream1 = page1.stream!!
        ImageUtil.findImageType(stream1) ?: throw Exception("Not an image")
        val stream2 = page2.stream!!
        ImageUtil.findImageType(stream2) ?: throw Exception("Not an image")
        val imageBytes = stream1().readBytes()
        val imageBitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)

        val imageBytes2 = stream2().readBytes()
        val imageBitmap2 = BitmapFactory.decodeByteArray(imageBytes2, 0, imageBytes2.size)

        val stream = ImageUtil.mergeBitmaps(imageBitmap, imageBitmap2, isLTR, bg).inputStream()

        val chapter = page1.chapter.chapter
        val context = Injekt.get<Application>()

        // Build destination file.
        val filename = DiskUtil.buildValidFilename(
            "${manga.title} - ${chapter.preferredChapterName(context, manga, preferences)}".take(225),
        ) + (if (downloadPreferences.downloadWithId().get()) " (${chapter.id})" else "") + " - ${page1.number}-${page2.number}.jpg"

        val destFile = directory.createFile(filename)!!
        stream.use { input ->
            destFile.openOutputStream().use { output ->
                input.copyTo(output)
            }
        }
        stream.close()
        return destFile
    }

    /**
     * Saves the image of this [page] on the pictures directory and notifies the UI of the result.
     * There's also a notification to allow sharing the image somewhere else or deleting it.
     */
    fun saveImage(page: ReaderPage) {
        if (page.status !is Page.State.Ready) return
        val manga = manga ?: return
        val context = Injekt.get<Application>()

        // Pictures directory.
        val baseDir = storageManager.getPagesDirectory() ?: return
        val destDir = if (preferences.folderPerManga().get()) {
            baseDir.createDirectory(DiskUtil.buildValidFilename(manga.title))
        } else {
            baseDir
        } ?: return

        val notifier = SaveImageNotifier(context.localeContext)
        notifier.onClear()

        // Copy file in background.
        viewModelScope.launchNonCancellableIO {
            try {
                val file = saveImage(page, destDir, manga)
                DiskUtil.scanMedia(context, file)
                notifier.onComplete(file)
                eventChannel.send(Event.SavedImage(SaveImageResult.Success(file)))
            } catch (e: Exception) {
                notifier.onError(e.message)
                eventChannel.send(Event.SavedImage(SaveImageResult.Error(e)))
            }
        }
    }

    fun saveImages(firstPage: ReaderPage, secondPage: ReaderPage, isLTR: Boolean, @ColorInt bg: Int) {
        viewModelScope.launch {
            if (firstPage.status !is Page.State.Ready) return@launch
            if (secondPage.status !is Page.State.Ready) return@launch
            val manga = manga ?: return@launch
            val context = Injekt.get<Application>()

            // Pictures directory.
            val baseDir = storageManager.getPagesDirectory() ?: return@launch
            val destDir = if (preferences.folderPerManga().get()) {
                baseDir.findFile(DiskUtil.buildValidFilename(manga.title))
            } else {
                baseDir
            } ?: return@launch

            val notifier = SaveImageNotifier(context.localeContext)
            notifier.onClear()

            try {
                val file = saveImages(firstPage, secondPage, isLTR, bg, destDir, manga)
                DiskUtil.scanMedia(context, file)
                notifier.onComplete(file)
                eventChannel.send(Event.SavedImage(SaveImageResult.Success(file)))
            } catch (e: Exception) {
                eventChannel.send(Event.SavedImage(SaveImageResult.Error(e)))
            }
        }
    }

    /**
     * Shares the image of this [page] and notifies the UI with the path of the file to share.
     * The image must be first copied to the internal partition because there are many possible
     * formats it can come from, like a zipped chapter, in which case it's not possible to directly
     * get a path to the file and it has to be decompresssed somewhere first. Only the last shared
     * image will be kept so it won't be taking lots of internal disk space.
     */
    fun shareImage(page: ReaderPage) {
        if (page.status !is Page.State.Ready) return
        val manga = manga ?: return
        val context = Injekt.get<Application>()

        val destDir = UniFile.fromFile(context.cacheDir)!!.createDirectory("shared_image")!!

        viewModelScope.launchNonCancellableIO {
            val file = saveImage(page, destDir, manga)
            eventChannel.send(Event.ShareImage(file, page))
        }
    }

    fun shareImages(firstPage: ReaderPage, secondPage: ReaderPage, isLTR: Boolean, @ColorInt bg: Int) {
        viewModelScope.launch {
            if (firstPage.status !is Page.State.Ready) return@launch
            if (secondPage.status !is Page.State.Ready) return@launch
            val manga = manga ?: return@launch
            val context = Injekt.get<Application>()

            try {
                val destDir = UniFile.fromFile(context.cacheDir)!!.findFile("shared_image")!!
                val file = saveImages(firstPage, secondPage, isLTR, bg, destDir, manga)
                eventChannel.send(Event.ShareImage(file, firstPage, secondPage))
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Sets the image of this [page] as cover and notifies the UI of the result.
     */
    fun setAsCover(page: ReaderPage) {
        if (page.status !is Page.State.Ready) return
        val manga = manga ?: return
        val stream = page.stream ?: return

        viewModelScope.launchNonCancellableIO {
            val result = try {
                if (manga.isLocal()) {
                    coverCache.deleteFromCache(manga)
                    LocalSource.updateCover(manga, stream())
                    manga.updateCoverLastModified()
                    MR.strings.cover_updated
                    SetAsCoverResult.Success
                } else {
                    if (manga.favorite) {
                        coverCache.setCustomCoverToCache(manga, stream())
                        manga.updateCoverLastModified()
                        SetAsCoverResult.Success
                    } else {
                        SetAsCoverResult.AddToLibraryFirst
                    }
                }
            } catch (e: Exception) {
                SetAsCoverResult.Error
            }
            eventChannel.send(Event.SetCoverResult(result))
        }
    }

    /**
     * Results of the set as cover feature.
     */
    enum class SetAsCoverResult {
        Success, AddToLibraryFirst, Error
    }

    /**
     * Results of the save image feature.
     */
    sealed class SaveImageResult {
        class Success(val file: UniFile) : SaveImageResult()
        class Error(val error: Throwable) : SaveImageResult()
    }

    /**
     * Starts the service that updates the last chapter read in sync services. This operation
     * will run in a background thread and errors are ignored.
     */
    private fun updateTrackChapterAfterReading(readerChapter: ReaderChapter) {
        if (!preferences.autoUpdateTrack().get()) return

        launchIO {
            val newChapterRead = readerChapter.chapter.chapter_number
            val errors = updateTrackChapterRead(preferences, manga?.id, newChapterRead, true)
            if (errors.isNotEmpty()) {
                eventChannel.send(Event.ShareTrackingError(errors))
            }
        }
    }

    /**
     * Deletes all the pending chapters. This operation will run in a background thread and errors
     * are ignored.
     */
    private fun deletePendingChapters() {
        viewModelScope.launchNonCancellableIO {
            downloadManager.deletePendingChapters()
        }
    }

    data class State(
        val manga: Manga? = null,
        val viewerChapters: ViewerChapters? = null,
        val isLoadingAdjacentChapter: Boolean = false,
        val lastPage: Int? = null,
    )

    sealed class Event {
        object ReloadViewerChapters : Event()
        data class Message(val stringRes: StringResource) : Event()

        /** [reason] is the engine's own words; empty when it did not give any. */
        data class TranslationFailed(val reason: String) : Event()
        object ReloadMangaAndChapters : Event()
        data class SetOrientation(val orientation: Int) : Event()
        data class SetCoverResult(val result: SetAsCoverResult) : Event()

        data class SavedImage(val result: SaveImageResult) : Event()
        data class ShareImage(val file: UniFile, val page: ReaderPage, val extraPage: ReaderPage? = null) : Event()
        data class ShareTrackingError(val errors: List<Pair<TrackService, String?>>) : Event()
    }
}

/** Pages looked at to tell a strip from a page. */
private const val LONG_STRIP_SAMPLE = 3

/** Height over width from which a page counts as a strip. */
private const val LONG_STRIP_RATIO = 2.2f

/** How long to wait for each sampled page before giving up on the check. */
private const val LONG_STRIP_WAIT_MS = 20_000L
