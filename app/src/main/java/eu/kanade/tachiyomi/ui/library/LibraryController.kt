package eu.kanade.tachiyomi.ui.library

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewPropertyAnimator
import android.view.ViewTreeObserver
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ActionMode
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HeartBroken
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.animation.doOnEnd
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type.ime
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.marginTop
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.view.updatePaddingRelative
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.bluelinelabs.conductor.ControllerChangeHandler
import com.bluelinelabs.conductor.ControllerChangeType
import com.github.florent37.viewtooltip.ViewTooltip
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.Snackbar
import dev.icerock.moko.resources.StringResource
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.SelectableAdapter
import eu.davidea.flexibleadapter.items.IFlexible
import eu.davidea.flexibleadapter.items.IHeader
import eu.davidea.flexibleadapter.items.ISectionable
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.database.models.LibraryManga
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.notification.NotificationReceiver
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.databinding.LibraryControllerBinding
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.ui.base.MaterialMenuSheet
import eu.kanade.tachiyomi.ui.base.MiniSearchView
import eu.kanade.tachiyomi.ui.base.controller.BaseCoroutineController
import eu.kanade.tachiyomi.ui.category.CategoryController
import eu.kanade.tachiyomi.ui.category.ManageCategoryDialog
import eu.kanade.tachiyomi.ui.category.rule.CategoryRuleController
import eu.kanade.tachiyomi.ui.library.LibraryGroup.BY_AUTHOR
import eu.kanade.tachiyomi.ui.library.LibraryGroup.BY_DEFAULT
import eu.kanade.tachiyomi.ui.library.LibraryGroup.BY_LANGUAGE
import eu.kanade.tachiyomi.ui.library.LibraryGroup.BY_SOURCE
import eu.kanade.tachiyomi.ui.library.LibraryGroup.BY_STATUS
import eu.kanade.tachiyomi.ui.library.LibraryGroup.BY_TAG
import eu.kanade.tachiyomi.ui.library.LibraryGroup.BY_TRACK_STATUS
import eu.kanade.tachiyomi.ui.library.LibraryGroup.UNGROUPED
import eu.kanade.tachiyomi.ui.library.calendar.ReleaseCalendarController
import eu.kanade.tachiyomi.ui.library.display.TabbedLibraryDisplaySheet
import eu.kanade.tachiyomi.ui.library.filter.FilterBottomSheet
import eu.kanade.tachiyomi.ui.main.BottomSheetController
import eu.kanade.tachiyomi.ui.main.FloatingSearchInterface
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.main.RootSearchInterface
import eu.kanade.tachiyomi.ui.manga.MangaDetailsController
import eu.kanade.tachiyomi.ui.migration.manga.design.PreMigrationController
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.source.globalsearch.GlobalSearchController
import eu.kanade.tachiyomi.util.isLocal
import eu.kanade.tachiyomi.util.moveCategories
import eu.kanade.tachiyomi.util.system.contextCompatDrawable
import eu.kanade.tachiyomi.util.system.disableItems
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.getResourceDrawable
import eu.kanade.tachiyomi.util.system.ignoredSystemInsets
import eu.kanade.tachiyomi.util.system.isImeVisible
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.withUIContext
import eu.kanade.tachiyomi.util.view.InkBottomNavigationView
import eu.kanade.tachiyomi.util.view.InkGooView
import eu.kanade.tachiyomi.util.view.InkNavPill
import eu.kanade.tachiyomi.util.view.ink.InkFold
import eu.kanade.tachiyomi.util.view.ink.InkFoldFrame
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.data.database.models.Chapter
import karasu.domain.library.decodeUpdateErrors
import karasu.domain.manga.failures.isConnectionFailure
import karasu.domain.chapter.interactor.GetChapter
import karasu.presentation.library.components.InkCategoryTab
import karasu.presentation.library.components.InkContinue
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.rootWindowInsetsCompat
import eu.kanade.tachiyomi.util.view.activityBinding
import eu.kanade.tachiyomi.util.view.collapse
import eu.kanade.tachiyomi.util.view.compatToolTipText
import eu.kanade.tachiyomi.util.view.expand
import eu.kanade.tachiyomi.util.view.fullAppBarHeight
import eu.kanade.tachiyomi.util.view.getItemView
import eu.kanade.tachiyomi.util.view.hide
import eu.kanade.tachiyomi.util.view.isControllerVisible
import eu.kanade.tachiyomi.util.view.isExpanded
import eu.kanade.tachiyomi.util.view.isHidden
import eu.kanade.tachiyomi.util.view.isSettling
import eu.kanade.tachiyomi.util.view.scrollViewWith
import eu.kanade.tachiyomi.util.view.setAction
import eu.kanade.tachiyomi.util.view.setMessage
import eu.kanade.tachiyomi.util.view.setOnQueryTextChangeListener
import eu.kanade.tachiyomi.util.view.setPositiveButton
import eu.kanade.tachiyomi.util.view.setStyle
import eu.kanade.tachiyomi.util.view.setTitle
import eu.kanade.tachiyomi.util.view.smoothScrollToTop
import eu.kanade.tachiyomi.util.view.snack
import eu.kanade.tachiyomi.util.view.text
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import eu.kanade.tachiyomi.widget.EmptyView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.random.nextInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import karasu.domain.ui.UiPreferences
import karasu.i18n.MR
import karasu.util.lang.getString
import android.R as AR

/** Sumi: how far the category pill floats over the ink it joins (the bar, or the risen sheet). */
// Sumi: how far the category pill sinks into the bar (or the sheet's ink), so the two are one
// piece of ink with no strip of the cards between them.
private const val INK_HOPPER_SINK_DP = 4
private const val HOPPER_DROP_DP = 34

// Sumi: how much deeper than the pill the folded drop sinks into the bar.
private const val HOPPER_DROP_EXTRA_SINK_DP = 8

// Sumi: how far in from the pill's own end the drop stands, so it sits on the bar's straight top
// and not on its rounded corner, and is under the bar for its neck when it is stretched.
private const val HOPPER_DROP_INSET_DP = 24

// Sumi: the pill's side margin, so its ends and their feet stand on the bar's straight top (bar
// sides 16dp + its 32dp corner) and not over its rounded corners.
private const val INK_HOPPER_SIDE_DP = 48

/** Sumi: Z of the category ink and the hopper, over the filter sheet (7dp in the stock layout). */
private const val INK_GOO_Z_DP = 8

private const val HOPPER_UNFOLD_MS = 560L
private const val HOPPER_FOLD_MS = 420L

open class LibraryController(
    bundle: Bundle? = null,
    val uiPreferences: UiPreferences = Injekt.get(),
    val preferences: PreferencesHelper = Injekt.get(),
) : BaseCoroutineController<LibraryControllerBinding, LibraryPresenter>(bundle),
    ActionMode.Callback,
    FlexibleAdapter.OnItemClickListener,
    FlexibleAdapter.OnItemLongClickListener,
    FlexibleAdapter.OnItemMoveListener,
    LibraryCategoryAdapter.LibraryListener,
    BottomSheetController,
    RootSearchInterface,
    FloatingSearchInterface {

    init {
        setHasOptionsMenu(true)
        retainViewMode = RetainViewMode.RETAIN_DETACH
    }

    /**
     * Position of the active category.
     */
    private var activeCategory: Int = preferences.lastUsedCategory().get()
    private var lastUsedCategory: Int = preferences.lastUsedCategory().get()

    private var justStarted = true

    /**
     * Action mode for selections.
     */
    private var actionMode: ActionMode? = null

    private var libraryLayout: Int = preferences.libraryLayout().get()

    var singleCategory: Boolean = false
        private set
    var hopperAnimation: ValueAnimator? = null
    var catGestureDetector: GestureDetector? = null

    /**
     * Library search query.
     */
    private var query = ""

    val isSubClass: Boolean
        get() = this is FilteredLibraryController

    /**
     * Currently selected mangas.
     */
    private val selectedMangas = mutableSetOf<Manga>()

    private var mAdapter: LibraryCategoryAdapter? = null
    private val adapter: LibraryCategoryAdapter
        get() = mAdapter!!

    private var lastClickPosition = -1

    private var lastItemPosition: Int? = null
    private var lastItem: IFlexible<*>? = null

    override var presenter = LibraryPresenter()

    private var observeLater: Boolean = false
    var searchItem = SearchGlobalItem()
    // Only under Sumi, checked each time: the controller outlives a theme change, its views do not.
    private val inkHeader: LibraryInkHeaderItem?
        get() = if (isSubClass || activity?.isInkStyle() != true) null else inkHeaderItem
    private val inkHeaderItem: LibraryInkHeaderItem by lazy {
        LibraryInkHeaderItem(
            onOpenManga = { manga ->
                manga.id?.let { router.pushController(MangaDetailsController(it).withFadeTransaction()) }
            },
            onContinue = { manga -> continueInkReading(manga) },
            onTab = { order ->
                presenter.categories.find { it.order == order }?.let { scrollToCategory(it) }
            },
        )
    }

    var snack: Snackbar? = null
    var displaySheet: TabbedLibraryDisplaySheet? = null

    private var scrollDistance = 0f
    private val scrollDistanceTilHidden = 1000.dpToPx
    private var textAnim: ViewPropertyAnimator? = null
    private var hasExpanded = false

    val hasActiveFilters: Boolean
        get() = presenter.hasActiveFilters

    var hopperGravity: Int = preferences.hopperGravity().get()
        @SuppressLint("RtlHardcoded")
        set(value) {
            field = value
            binding.jumperCategoryText.updateLayoutParams<CoordinatorLayout.LayoutParams> {
                anchorGravity = when (value) {
                    0 -> Gravity.RIGHT or Gravity.CENTER_VERTICAL
                    2 -> Gravity.LEFT or Gravity.CENTER_VERTICAL
                    else -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
                }
                gravity = anchorGravity
            }
        }

    private var filterTooltip: ViewTooltip? = null
    private var isAnimatingHopper: Boolean? = null
    private var animatorSet: AnimatorSet? = null
    var hasMovedHopper = preferences.shownHopperSwipeTutorial().get()
    private var shouldScrollToTop = false
    private val showCategoryInTitle
        get() = preferences.showCategoryInTitle().get() && presenter.showAllCategories
    private lateinit var elevateAppBar: ((Boolean) -> Unit)
    private var hopperOffset = 0f

    /** Sumi: where the category pill rests, taken while the filter sheet is in the bar. */
    private var hopperRestWhileSheetOut: Float? = null
    private val maxHopperOffset: Float
        get() = if (activityBinding?.bottomNav != null && !isSubClass) {
            55f.dpToPx
        } else {
            (
                view?.rootWindowInsetsCompat?.getInsets(systemBars())?.bottom?.toFloat()
                    ?: 0f
                ) + 55f.dpToPx
        }

    override val mainRecycler: RecyclerView
        get() = binding.libraryGridRecycler.recycler
    private var staggeredBundle: Parcelable? = null
    private var staggeredObserver: ViewTreeObserver.OnGlobalLayoutListener? = null
    var isPoppingIn = false
    var tempItems: List<LibraryItem>? = null

    // Dynamically injected into the search bar, controls category visibility during search
    private var showAllCategoriesView: ImageView? = null
    override fun getTitle(): String? {
        setSubtitle()
        return view?.context?.getString(MR.strings.library)
    }

    override fun getSearchTitle(): String? {
        setSubtitle()
        return searchTitle(
            if (preferences.showLibrarySearchSuggestions().get() &&
                preferences.librarySearchSuggestion().get().isNotBlank()
            ) {
                "\"${preferences.librarySearchSuggestion().get()}\""
            } else {
                view?.context?.getString(MR.strings.your_library)?.lowercase(Locale.ROOT)
            },
        )
    }

    val cb = object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {
        override fun onStart(
            animation: WindowInsetsAnimationCompat,
            bounds: WindowInsetsAnimationCompat.BoundsCompat,
        ): WindowInsetsAnimationCompat.BoundsCompat {
            hopperOffset = 0f
            updateHopperY()
            return bounds
        }

        override fun onProgress(
            insets: WindowInsetsCompat,
            runningAnimations: List<WindowInsetsAnimationCompat>,
        ): WindowInsetsCompat {
            updateHopperY(insets)
            return insets
        }

        override fun onEnd(animation: WindowInsetsAnimationCompat) {
            updateHopperY()
        }
    }

    private var scrollListener = object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            super.onScrolled(recyclerView, dx, dy)
            val recyclerCover = binding.recyclerCover
            if (!recyclerCover.isClickable && isAnimatingHopper != true) {
                if (preferences.autohideHopper().get()) {
                    hopperOffset += dy
                    hopperOffset = hopperOffset.coerceIn(0f, maxHopperOffset)
                }
                if (!preferences.hideBottomNavOnScroll().get() || activityBinding?.bottomNav == null ||
                    isSubClass
                ) {
                    updateFilterSheetY()
                }
                if (!binding.fastScroller.isFastScrolling) {
                    updateSmallerViewsTopMargins()
                }
                updateHopperAlpha()
            }
            if (!binding.filterBottomSheet.filterBottomSheet.sheetBehavior.isHidden()) {
                scrollDistance += abs(dy)
                if (scrollDistance > scrollDistanceTilHidden) {
                    binding.filterBottomSheet.filterBottomSheet.sheetBehavior?.hide()
                    scrollDistance = 0f
                }
            } else {
                scrollDistance = 0f
            }
            val currentCategory = getHeader()?.category ?: return
            if (currentCategory.order != activeCategory) {
                saveActiveCategory(currentCategory)
                if (!showCategoryInTitle && presenter.categories.size > 1 && dy != 0 && recyclerView.translationY == 0f) {
                    showCategoryText(currentCategory.name)
                }
            }
            val savedCurrentCategory = getHeader(true)?.category ?: return
            if (savedCurrentCategory.order != lastUsedCategory) {
                lastUsedCategory = savedCurrentCategory.order
                if (!isSubClass) {
                    preferences.lastUsedCategory().set(savedCurrentCategory.order)
                }
            }
        }

        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
            super.onScrollStateChanged(recyclerView, newState)
            when (newState) {
                RecyclerView.SCROLL_STATE_DRAGGING -> {
                    binding.fastScroller.showScrollbar()
                    // Sumi: the open pill hides with the rest when the list is dragged, and comes
                    // back folded. Only a drag: the pill's own arrows scroll the list too.
                    foldInkHopper()
                }
                RecyclerView.SCROLL_STATE_IDLE -> {
                    updateHopperPosition()
                }
            }
            if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                removeStaggeredObserver()
            }
        }
    }

    fun updateHopperAlpha() {
        binding.roundedCategoryHopper.upCategory.alpha = if (isAtTop()) 0.25f else 1f
        binding.roundedCategoryHopper.downCategory.alpha = if (isAtBottom()) 0.25f else 1f
    }

    private fun removeStaggeredObserver() {
        if (staggeredObserver != null) {
            binding.libraryGridRecycler.recycler.viewTreeObserver.removeOnGlobalLayoutListener(
                staggeredObserver,
            )
            staggeredObserver = null
        }
    }

    fun updateFilterSheetY() {
        val bottomBar = if (!isSubClass) activityBinding?.bottomNav else null
        val systemInsets = view?.rootWindowInsetsCompat?.getInsets(systemBars())
        val bottomSheet = binding.filterBottomSheet.filterBottomSheet
        if (bottomBar != null) {
            // Under Sumi the bar floats with nothing behind it, so a hidden sheet stays below the screen
            // instead of waiting behind the bar.
            bottomSheet.translationY = if (bottomSheet.sheetBehavior.isHidden() && !bottomSheet.context.isInkStyle()) {
                bottomBar.translationY - bottomBar.height
            } else {
                0f
            }
            val pad = bottomBar.translationY - bottomBar.height
            val padding = max((-pad).toInt(), systemInsets?.bottom ?: 0)
            bottomSheet.updatePaddingRelative(bottom = padding)

            bottomSheet.sheetBehavior?.peekHeight = 60.dpToPx + padding
            updateHopperY()
            binding.fastScroller.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = -pad.toInt()
            }
        } else {
            bottomSheet.updatePaddingRelative(bottom = systemInsets?.bottom ?: 0)
            updateHopperY()
            bottomSheet.sheetBehavior?.peekHeight = 60.dpToPx + (systemInsets?.bottom ?: 0)
        }
    }

    fun updateHopperPosition() {
        val shortAnimationDuration = resources?.getInteger(
            AR.integer.config_shortAnimTime,
        ) ?: 0
        if (preferences.autohideHopper().get()) {
            val bottomBar = if (isSubClass) null else activityBinding?.bottomNav
            // Flow same snap rules as bottom nav
            val closerToHopperBottom = hopperOffset > maxHopperOffset / 2
            val halfWayBottom = bottomBar?.height?.toFloat()?.div(2) ?: 0f
            val closerToBottom = (bottomBar?.translationY ?: 0f) > halfWayBottom
            val atTop = !binding.libraryGridRecycler.recycler.canScrollVertically(-1)
            val closerToEdge =
                if (preferences.hideBottomNavOnScroll().get() && bottomBar != null) {
                    closerToBottom && !atTop
                } else {
                    closerToHopperBottom
                }
            val end = if (closerToEdge) maxHopperOffset else 0f
            hopperAnimation?.cancel()
            val alphaAnimation = ValueAnimator.ofFloat(hopperOffset, end)
            alphaAnimation.addUpdateListener { valueAnimator ->
                hopperOffset = valueAnimator.animatedValue as Float
                updateHopperY()
            }
            alphaAnimation.doOnEnd {
                hopperOffset = end
                updateHopperY()
            }
            alphaAnimation.duration = shortAnimationDuration.toLong()
            hopperAnimation = alphaAnimation
            alphaAnimation.start()
        }
    }

    private fun showInkHeader() {
        val header = inkHeader ?: return
        if (query.isBlank() && !adapter.scrollableHeaders.contains(header)) {
            adapter.addScrollableHeader(header)
        }
    }

    /** Fills the Sumi header from the library, then the "continue" card from the reading history. */
    private fun updateInkHeader(items: List<LibraryItem>) {
        val header = inkHeader ?: return
        // Collapsed categories keep their series in a placeholder: count those too, or a library
        // with every category folded reads "0 series".
        val hidden = items.filterIsInstance<LibraryPlaceholderItem>()
            .flatMap { (it.type as? LibraryPlaceholderItem.Type.Hidden)?.hiddenItems.orEmpty() }
        val manga = (items.filterIsInstance<LibraryMangaItem>() + hidden).map { it.manga }.distinctBy { it.manga.id }
        header.seriesCount = manga.size
        header.newChapters = manga.sumOf { it.unread.coerceAtLeast(0) }
        // Categories show one way at a time: as tabs over a single category, or, with "show all
        // categories" on, as the headers down the list. Never both.
        header.tabs = if (presenter.categories.size > 1 && presenter.groupType == BY_DEFAULT && !presenter.showAllCategories) {
            presenter.categories.map { category ->
                InkCategoryTab(
                    order = category.order,
                    name = category.name,
                    count = presenter.getItemCountInCategories(category.id ?: 0),
                )
            }
        } else {
            emptyList()
        }
        header.activeTab = presenter.categories.find {
            if (presenter.showAllCategories) it.order == activeCategory else presenter.currentCategoryId == it.id
        }?.order ?: presenter.categories.firstOrNull()?.order ?: -1
        showInkHeader()
        val last = manga.filter { it.lastRead > 0 }.maxByOrNull { it.lastRead }?.manga
        if (last?.id == null) {
            header.continueReading = null
            return
        }
        viewScope.launchIO {
            val chapter = inkNextChapter(last)
            withUIContext {
                header.continueReading = chapter?.let {
                    val pages = it.last_page_read + it.pages_left
                    InkContinue(
                        manga = last,
                        chapterNumber = it.chapter_number.toInkNumber(),
                        page = if (it.last_page_read > 0) it.last_page_read + 1 else 0,
                        pageCount = if (it.last_page_read > 0 && pages > 1) pages else 0,
                    )
                }
            }
        }
    }

    /** The chapter being read, or else the first unread one, in reading order. */
    private suspend fun inkNextChapter(manga: Manga): Chapter? {
        val chapters = Injekt.get<GetChapter>().awaitAll(manga.id!!, true)
            .sortedBy { it.chapter_number }
        return chapters.firstOrNull { !it.read && it.last_page_read > 0 }
            ?: chapters.firstOrNull { !it.read }
    }

    private fun continueInkReading(manga: Manga) {
        val activity = activity ?: return
        viewScope.launchIO {
            val chapter = inkNextChapter(manga) ?: return@launchIO
            withUIContext { activity.startActivity(ReaderActivity.newIntent(activity, manga, chapter)) }
        }
    }

    private fun Float.toInkNumber(): String =
        if (this % 1f == 0f) toInt().toString() else toString()

    fun saveActiveCategory(category: Category) {
        activeCategory = category.order
        val headerItem = getHeader() ?: return
        binding.headerTitle.text = headerItem.category.name
        setActiveCategory()
    }

    private fun setActiveCategory() {
        val currentCategory = presenter.categories.indexOfFirst {
            if (presenter.showAllCategories) it.order == activeCategory else presenter.currentCategoryId == it.id
        }
        if (currentCategory > -1) {
            inkHeader?.activeTab = presenter.categories[currentCategory].order
            binding.categoryRecycler.setCategories(currentCategory)
            binding.headerTitle.text = presenter.categories[currentCategory].name
            setSubtitle()
        }
    }

    fun showMiniBar() {
        binding.headerCard.isVisible = showCategoryInTitle
        setSubtitle()
    }

    private fun setSubtitle() {
        if (isBindingInitialized && !singleCategory && presenter.showAllCategories &&
            !binding.headerTitle.text.isNullOrBlank() && !binding.recyclerCover.isClickable &&
            isControllerVisible
        ) {
            activityBinding?.searchToolbar?.subtitle = binding.headerTitle.text.toString()
        } else {
            activityBinding?.searchToolbar?.subtitle = null
        }
    }

    fun showCategoryText(name: String) {
        textAnim?.cancel()
        binding.jumperCategoryText.alpha = 1f
        binding.jumperCategoryText.text = name
        textAnim = binding.jumperCategoryText.animate().alpha(0f).setDuration(250L).setStartDelay(
            2000,
        )
        textAnim?.start()
    }

    fun isAtTop(): Boolean {
        return if (presenter.showAllCategories) {
            !binding.libraryGridRecycler.recycler.canScrollVertically(-1)
        } else {
            getVisibleHeader()?.category?.order == presenter.categories.minOfOrNull { it.order }
        }
    }

    fun isAtBottom(): Boolean {
        return if (presenter.showAllCategories) {
            !binding.libraryGridRecycler.recycler.canScrollVertically(1)
        } else {
            getVisibleHeader()?.category?.order == presenter.categories.maxOfOrNull { it.order }
        }
    }

    private fun showFilterTip() {
        if (preferences.shownFilterTutorial().get() || !hasExpanded) return
        if (filterTooltip != null) return
        val activityBinding = activityBinding ?: return
        val activity = activity ?: return
        val icon = (activityBinding.bottomNav ?: activityBinding.sideNav)?.getItemView(R.id.nav_library) ?: return
        filterTooltip =
            ViewTooltip.on(activity, icon).autoHide(false, 0L).align(ViewTooltip.ALIGN.START)
                .position(ViewTooltip.Position.TOP)
                .text(MR.strings.tap_library_to_show_filters)
                .textColor(activity.getResourceColor(R.attr.colorOnSecondary))
                .color(activity.getResourceColor(R.attr.colorSecondary))
                .textSize(TypedValue.COMPLEX_UNIT_SP, 15f).withShadow(false)
                .corner(30).arrowWidth(15).arrowHeight(15).distanceWithView(0)

        filterTooltip?.show()
    }

    private fun openRandomManga(global: Boolean) {
        val items =
            if (global) { presenter.currentLibraryItems } else { adapter.currentItems }
                .filterIsInstance<LibraryMangaItem>()
                .filter { !it.manga.manga.initialized || it.manga.unread > 0 }
        if (items.isNotEmpty()) {
            val item = items.random() as LibraryMangaItem
            openManga(item.manga.manga)
        }
    }

    internal fun showGroupOptions() {
        val groupItems = mutableListOf(BY_DEFAULT, BY_TAG, BY_SOURCE, BY_STATUS, BY_AUTHOR)
        if (presenter.isLoggedIntoTracking) {
            groupItems.add(BY_TRACK_STATUS)
        }
        groupItems.add(BY_LANGUAGE)
        if (presenter.isCategoryMoreThanOne()) {
            groupItems.add(UNGROUPED)
        }
        val items = groupItems.map { id ->
            MaterialMenuSheet.MenuSheetItem(
                id,
                LibraryGroup.groupTypeDrawableRes(id),
                LibraryGroup.groupTypeStringRes(id, presenter.isCategoryMoreThanOne()),
            )
        }
        MaterialMenuSheet(
            activity!!,
            items,
            activity!!.getString(MR.strings.group_library_by),
            presenter.groupType,
        ) { _, item ->
            if (!isSubClass) {
                preferences.groupLibraryBy().set(item)
            }
            presenter.groupType = item
            shouldScrollToTop = true
            presenter.updateLibrary()
            true
        }.show()
    }

    internal fun showDisplayOptions() {
        if (displaySheet == null) {
            displaySheet = TabbedLibraryDisplaySheet(this)
            displaySheet?.show()
        }
    }

    internal fun closeTip() {
        if (filterTooltip != null) {
            filterTooltip?.close()
            filterTooltip = null
            if (!isSubClass) {
                preferences.shownFilterTutorial().set(true)
            }
        }
    }

    override fun createBinding(inflater: LayoutInflater) = LibraryControllerBinding.inflate(inflater)

    @SuppressLint("ClickableViewAccessibility")
    override fun onViewCreated(view: View) {
        super.onViewCreated(view)
        mAdapter = LibraryCategoryAdapter(this)
        adapter.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
        setRecyclerLayout()
        binding.libraryGridRecycler.recycler.setHasFixedSize(true)
        binding.libraryGridRecycler.recycler.adapter = adapter

        adapter.fastScroller = binding.fastScroller
        binding.fastScroller.controller = this
        binding.libraryGridRecycler.recycler.addOnScrollListener(scrollListener)

        binding.swipeRefresh.setStyle()

        binding.recyclerCover.setOnClickListener {
            showCategories(false)
        }
        binding.categoryRecycler.onCategoryClicked = {
            showCategories(show = false, closeSearch = true, category = it)
            scrollToHeader(it)
        }
        binding.categoryRecycler.setOnTouchListener { _, _ ->
            val searchView = activityBinding?.searchToolbar?.menu?.findItem(R.id.action_search)?.actionView
                ?: return@setOnTouchListener false
            val imm = activity?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm!!.hideSoftInputFromWindow(searchView.windowToken, 0)
            false
        }
        setupFilterSheet()
        // Design A: the shelf sits on the page itself, not on a raised sheet of another grey.
        if (view.context.isInkStyle()) binding.libraryGridRecycler.recycler.background = null
        setUpHopper()
        setPreferenceFlows()
        LibraryUpdateJob.updateFlow.onEach(::onUpdateManga).launchIn(viewScope)
        viewScope.launchUI {
            LibraryUpdateJob.isRunningFlow(view.context).collect {
                adapter.getHeaderPositions().forEach {
                    val holder = (binding.libraryGridRecycler.recycler.findViewHolderForAdapterPosition(it) as? LibraryHeaderHolder) ?: return@forEach
                    val category = holder.category ?: return@forEach
                    holder.notifyStatus(LibraryUpdateJob.categoryInQueue(category.id), category)
                }
            }
        }

        elevateAppBar =
            scrollViewWith(
                binding.libraryGridRecycler.recycler,
                swipeRefreshLayout = binding.swipeRefresh,
                ignoreInsetVisibility = true,
                afterInsets = { insets ->
                    val systemInsets = insets.ignoredSystemInsets
                    binding.categoryRecycler.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                        topMargin = systemInsets.top + (activityBinding?.searchToolbar?.height ?: 0) + 12.dpToPx
                    }
                    updateSmallerViewsTopMargins()
                    binding.headerCard.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                        topMargin = systemInsets.top + 4.dpToPx
                    }
                    updateFilterSheetY()
                },
                onLeavingController = {
                    binding.headerCard.isVisible = false
                },
                onBottomNavUpdate = {
                    updateFilterSheetY()
                },
            )

        viewScope.launchUI {
            delay(50)
            updateHopperY()
        }
        setSwipeRefresh()

        ViewCompat.setWindowInsetsAnimationCallback(view, cb)

        if (selectedMangas.isNotEmpty()) {
            createActionModeIfNeeded()
        }

        if (presenter.libraryItemsToDisplay.isNotEmpty() && !isSubClass) {
            presenter.restoreLibrary()
            if (justStarted) {
                val activityBinding = activityBinding ?: return
                val bigToolbarHeight = fullAppBarHeight ?: return
                if (lastUsedCategory > 0) {
                    activityBinding.appBar.y =
                        -bigToolbarHeight + activityBinding.cardFrame.height.toFloat()
                    activityBinding.appBar.useSearchToolbarForMenu(true)
                }
                activityBinding.appBar.lockYPos = true
            }
        } else {
            binding.recyclerLayout.alpha = 0f
        }
    }

    private fun updateSmallerViewsTopMargins() {
        val activityBinding = activityBinding ?: return
        val bigToolbarHeight = fullAppBarHeight ?: return
        val value = max(
            0,
            bigToolbarHeight + activityBinding.appBar.y.roundToInt(),
        ) + activityBinding.appBar.paddingTop
        if (value != binding.fastScroller.marginTop) {
            binding.fastScroller.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = value
            }
            binding.emptyView.updatePadding(
                top = bigToolbarHeight + activityBinding.appBar.paddingTop,
                bottom = binding.libraryGridRecycler.recycler.paddingBottom,
            )
            binding.progress.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = (bigToolbarHeight + activityBinding.appBar.paddingTop) / 2
            }
        }
    }

    private fun setSwipeRefresh() = with(binding.swipeRefresh) {
        setOnRefreshListener {
            isRefreshing = false
            if (!LibraryUpdateJob.isRunning(context)) {
                when {
                    !presenter.showAllCategories && presenter.groupType == BY_DEFAULT -> {
                        presenter.currentCategory?.let {
                            updateLibrary(it)
                        }
                    }
                    !presenter.showAllCategories -> updateCategory(0)
                    else -> updateLibrary()
                }
            }
        }
    }

    private fun setupFilterSheet() {
        binding.filterBottomSheet.filterBottomSheet.onCreate(this)

        binding.filterBottomSheet.filterBottomSheet.onGroupClicked = {
            when (it) {
                FilterBottomSheet.ACTION_REFRESH -> onRefresh()
                FilterBottomSheet.ACTION_FILTER -> onFilterChanged()
                FilterBottomSheet.ACTION_HIDE_FILTER_TIP -> showFilterTip()
                FilterBottomSheet.ACTION_DISPLAY -> showDisplayOptions()
                FilterBottomSheet.ACTION_EXPAND_COLLAPSE_ALL -> presenter.toggleAllCategoryVisibility()
                FilterBottomSheet.ACTION_GROUP_BY -> showGroupOptions()
                FilterBottomSheet.ACTION_NEW_CATEGORY -> ManageCategoryDialog(
                    category = null,
                    updateLibrary = { presenter.updateLibrary() },
                    onCreateRule = ::openRuleEditor,
                ).showDialog(router)
            }
        }
    }

    /** Sumi: the hopper is a raised pill with a hairline, its arrows in ink rather than on red. */
    private var inkGoo: InkGooView? = null

    /**
     * Sumi: the hopper is a pill of liquid ink joined to the bottom pill ([InkGooView]): its neck
     * stretches as the hopper is dragged, comes unstuck when it goes too far and joins up again
     * when it comes back. Its arrows are in ink rather than on red.
     */
    private fun styleInkHopper() {
        val context = binding.root.context
        val hopper = binding.roundedCategoryHopper
        // The goo view draws the pill; the card only holds the buttons.
        hopper.root.cardElevation = 0f
        hopper.root.strokeWidth = 0
        hopper.root.setCardBackgroundColor(android.graphics.Color.TRANSPARENT)
        hopper.categoryHopperLayout.background = null
        // Close over the bar, so its neck is a short bridge and not a stalk across the titles
        // of the cards behind it.
        hopper.root.updateLayoutParams<ViewGroup.MarginLayoutParams> { bottomMargin = 0 }
        val ink = android.content.res.ColorStateList.valueOf(context.getResourceColor(R.attr.colorOnBackground))
        val ripple = android.util.TypedValue().also {
            context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true)
        }.resourceId
        listOf(hopper.upCategory, hopper.downCategory, hopper.categoryButton).forEach {
            it.imageTintList = ink
            it.setBackgroundResource(ripple)
        }

        val rect = android.graphics.RectF()
        val cardLoc = IntArray(2)
        val gooLoc = IntArray(2)
        val goo = InkGooView(context).apply {
            card = card@{
                if (!isBindingInitialized) return@card null
                val view = binding.roundedCategoryHopper.root
                if (!view.isLaidOut) return@card null
                view.getLocationOnScreen(cardLoc)
                getLocationOnScreen(gooLoc)
                val x = (cardLoc[0] - gooLoc[0]).toFloat()
                val y = (cardLoc[1] - gooLoc[1]).toFloat()
                rect.apply { set(x, y, x + view.width * view.scaleX, y + view.height * view.scaleY) }
            }
            presence = {
                if (!isBindingInitialized || !binding.categoryHopperFrame.isVisible) {
                    0f
                } else {
                    val card = binding.roundedCategoryHopper.root
                    binding.categoryHopperFrame.alpha * if (card.isVisible) card.alpha else 0f
                }
            }
            accent = { hopperAccent }
            glyph = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.ic_label_outline_24dp)
                ?.mutate()
                ?.apply { setTint(context.getResourceColor(R.attr.colorOnSecondary)) }
            // The fold below owns the content's alpha: the rise would show the arrows on the drop.
            content = emptyList()
            surface = surface@{
                if (!isBindingInitialized) return@surface null
                binding.filterBottomSheet.filterBottomSheet.inkSurface()
            }
        }
        inkGoo = goo
        // The drop sinks into the bar, which sits above it: a tap on the drop's lower part went
        // to the bar and opened Browse. The bar lets through touches on the drop.
        (activityBinding?.bottomNav as? InkBottomNavigationView)?.addPassThrough(hopperDropTouch)
        binding.categoryHopperFrame.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.viewTreeObserver.addOnPreDrawListener(hopperPreDraw)
                }
                override fun onViewDetachedFromWindow(v: View) {
                    v.viewTreeObserver.removeOnPreDrawListener(hopperPreDraw)
                }
            },
        )
        if (binding.categoryHopperFrame.isAttachedToWindow) {
            binding.categoryHopperFrame.viewTreeObserver.addOnPreDrawListener(hopperPreDraw)
        }
        // Drawn above the filter sheet, so the pill and its neck lie on the sheet's ink when it is
        // out, and below the hopper, which keeps its buttons on top. Drawn above by its Z, not by
        // its place among the children: the sheet's drag helper takes the topmost child under the
        // finger by child order and bounds alone, so a full-size ink view placed after the sheet
        // was the child it found, and the open sheet could not be swiped down at all.
        val hopperFrame = binding.categoryHopperFrame
        binding.libraryLayout.removeView(hopperFrame)
        val sheetRoot = binding.filterBottomSheet.root
        binding.libraryLayout.addView(
            goo,
            binding.libraryLayout.indexOfChild(sheetRoot),
            androidx.coordinatorlayout.widget.CoordinatorLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        binding.libraryLayout.addView(hopperFrame)
        // Above the sheet (flat in Sumi, 7dp in the stock layout); the hopper takes the same Z and,
        // later among the children, still draws over the ink. No outline, so neither casts a shadow.
        val inkZ = INK_GOO_Z_DP.dpToPx.toFloat()
        goo.outlineProvider = null
        goo.translationZ = inkZ
        hopperFrame.translationZ = inkZ
        hopper.root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) applyHopperFold(hopperFold)
        }
        hopper.root.setOnClickListener { if (hopperFolded) unfoldInkHopper() }
        // Kept in from the bar's ends: at the stock 20dp the open pill's end stood over the bar's
        // rounded corner, so its foot ran past the bar's edge into the cards.
        hopper.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginStart = INK_HOPPER_SIDE_DP.dpToPx
            marginEnd = INK_HOPPER_SIDE_DP.dpToPx
        }
        inkFoldEnabled = true
        applyHopperFold(1f)
    }

    /**
     * Sumi: at rest the category pill is folded into a drop of ink standing on the bottom bar,
     * so it never covers the cards. A tap wells it up out of the drop and spreads it back into
     * the pill, the same motion as the pill's rise; a fling down, or scrolling the list, folds it
     * back toward its own end ("cantinho"). Open, it may lie over the cards.
     *
     * The fold is drawn by the card's own scale and translation, so its touch area is the drop's,
     * and [InkGooView] draws the ink from the card's bounds, with its neck to the bar.
     */
    private var inkFoldEnabled = false
    private var hopperFold = 1f
    var hopperFolded = true
        private set
    private var foldAnimator: android.animation.ValueAnimator? = null

    /** Which way the fold is going, since closing has a shape of its own and not opening run back. */
    private var hopperFolding = false

    /** 1 while the pill is the red drop, 0 once it has spread into the paper pill. */
    private var hopperAccent = 1f

    fun unfoldInkHopper() = animateHopperFold(false)

    fun foldInkHopper() = animateHopperFold(true)

    private fun animateHopperFold(fold: Boolean) {
        if (!inkFoldEnabled || !isBindingInitialized || hopperFolded == fold) return
        hopperFolded = fold
        // Turned around halfway, it runs the same shape back, so it never jumps between the two.
        if (hopperFold <= 0f || hopperFold >= 1f) hopperFolding = fold
        foldAnimator?.cancel()
        val to = if (fold) 1f else 0f
        foldAnimator = android.animation.ValueAnimator.ofFloat(hopperFold, to).apply {
            // Linear: the eases live in the two phases of the shape, as in the pill's rise.
            interpolator = android.view.animation.LinearInterpolator()
            duration = ((if (fold) HOPPER_FOLD_MS else HOPPER_UNFOLD_MS) * abs(to - hopperFold)).toLong()
            addUpdateListener { applyHopperFold(it.animatedValue as Float) }
            start()
        }
        updateHopperFoldAccessibility()
        syncInkDropVisibility()
    }

    private fun updateHopperFoldAccessibility() {
        val hopper = binding.roundedCategoryHopper
        hopper.categoryHopperLayout.importantForAccessibility = if (hopperFolded) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }
        hopper.root.contentDescription = if (hopperFolded) {
            hopper.root.context.getString(MR.strings.categories)
        } else {
            null
        }
    }

    /**
     * [fold] 0 is the open pill, 1 the drop on the bar.
     *
     * Opening is the pill's own rise: the drop wells up to the pill's height, then spreads into
     * it. Closing is not that run backwards, which stood still for a fifth of a second before
     * anything moved: it draws in sideways at once, and only then settles down into the drop.
     * The arrows are kept at their own size, the ink uncovering them as it spreads.
     */
    fun applyHopperFold(fold: Float) {
        if (!inkFoldEnabled || !isBindingInitialized) return
        hopperFold = fold.coerceIn(0f, 1f)
        val card = binding.roundedCategoryHopper.root
        val content = binding.roundedCategoryHopper.categoryHopperLayout
        val w0 = card.width.toFloat()
        val h0 = card.height.toFloat()
        if (w0 <= 0f || h0 <= 0f) return
        val drop = min(HOPPER_DROP_DP.dpToPx.toFloat(), h0)
        // Counted from the stock 20dp margin, so the drop keeps its place on the bar.
        val inset = (HOPPER_DROP_INSET_DP - (INK_HOPPER_SIDE_DP - 20)).dpToPx.toFloat()
        // The drop stands toward the pill's own end, under its first arrow at the left, its last
        // at the right, in the middle when the pill is centred.
        val dropX = when (hopperGravity) {
            0 -> min(w0 / 2f, h0 / 2f + inset)
            2 -> max(w0 / 2f, w0 - h0 / 2f - inset)
            else -> w0 / 2f
        }
        val f = InkFold.frame(
            hopperFold,
            hopperFolding,
            w0,
            h0,
            drop,
            dropX,
            HOPPER_DROP_EXTRA_SINK_DP.dpToPx.toFloat(),
            foldFrame,
        )
        hopperAccent = f.accent
        card.pivotX = 0f
        card.pivotY = 0f
        card.scaleX = f.w / w0
        card.scaleY = f.h / h0
        card.translationX = f.cx - f.w / 2f
        // The bottom stays put, sunk in the bar, so the drop stands in it and never leaves it.
        card.translationY = f.drop
        // Held at their own size: scaled back by the card's own scale, so they are neither
        // squeezed nor sliding, and uncovered from the middle out by the spreading ink.
        content.alpha = f.shown
        content.pivotX = content.width / 2f
        content.pivotY = content.height / 2f
        content.scaleX = 1f / card.scaleX
        content.scaleY = 1f / card.scaleY
        // Clipped by the ink's own shape: the stadium InkGooView draws, in the content's own
        // coordinates (its net scale is 1, so the radius carries over as it is). A rectangle
        // here showed the arrows' square cut on the round ink.
        val px = content.pivotX
        val py = content.pivotY
        foldClip.set(
            px - (px + content.left) * card.scaleX,
            py - (py + content.top) * card.scaleY,
            px + (w0 - content.left - px) * card.scaleX,
            py + (h0 - content.top - py) * card.scaleY,
        )
        foldClipRadius = f.radius
        if (content.outlineProvider !== foldOutline) content.outlineProvider = foldOutline
        content.clipToOutline = hopperFold > 0f
        content.clipBounds = null
        content.invalidateOutline()
        inkGoo?.invalidate()
        // At rest, open or folded, the list's end clears whichever shape stands over the bar.
        if (hopperFold == 0f || hopperFold == 1f) card.post { updateRecyclerBottom() }
    }

    /**
     * The list's bottom padding: the bar, plus room for what floats above it. It was a fixed
     * 50dp, lower than the open category pill, which then covered the last row's titles and
     * buttons at the end of the list. With the pill shown, the end of the list stops 8dp above
     * its top (the pill or the drop, whichever stands now), and never less than 50dp.
     */
    private fun updateRecyclerBottom() {
        if (!isBindingInitialized) return
        val recycler = binding.libraryGridRecycler.recycler
        val bottomNav = if (isSubClass) null else activityBinding?.bottomNav
        val barHeight = bottomNav?.height ?: 0
        var above = 50.dpToPx
        val card = binding.roundedCategoryHopper.root
        val pillShown = binding.categoryHopperFrame.isVisible && card.isVisible && card.isLaidOut
        if (bottomNav != null && pillShown) {
            card.getLocationOnScreen(hopperDropLoc)
            val barLoc = IntArray(2)
            bottomNav.getLocationOnScreen(barLoc)
            // The card is scaled from its top-left corner, so its location is its drawn top.
            above = max(above, barLoc[1] - hopperDropLoc[1] + 8.dpToPx)
        }
        val bottom = above + barHeight
        if (recycler.paddingBottom != bottom) recycler.updatePaddingRelative(bottom = bottom)
    }

    private val hopperDropLoc = IntArray(2)
    private val hopperDropTouch: (Float, Float) -> Boolean = { x, y -> touchOnHopperDrop(x, y) }

    /** Whether a touch at these screen coordinates lands on the category pill or its drop. */
    private fun touchOnHopperDrop(rawX: Float, rawY: Float): Boolean {
        if (!isBindingInitialized || !binding.categoryHopperFrame.isShown) return false
        val card = binding.roundedCategoryHopper.root
        if (!card.isShown || card.alpha <= 0f || binding.categoryHopperFrame.alpha <= 0f) return false
        card.getLocationOnScreen(hopperDropLoc)
        val slop = 4.dpToPx
        val left = hopperDropLoc[0] - slop
        val top = hopperDropLoc[1] - slop
        return rawX >= left && rawX <= hopperDropLoc[0] + card.width * card.scaleX + slop &&
            rawY >= top && rawY <= hopperDropLoc[1] + card.height * card.scaleY + slop
    }

    private val foldFrame = InkFoldFrame()
    private val foldClip = android.graphics.RectF()
    private var foldClipRadius = 0f
    private val foldOutline = object : android.view.ViewOutlineProvider() {
        override fun getOutline(view: View, outline: android.graphics.Outline) {
            // setRoundRect clips on every Android version (a path only from 13 on).
            outline.setRoundRect(
                foldClip.left.roundToInt(),
                foldClip.top.roundToInt(),
                foldClip.right.roundToInt(),
                foldClip.bottom.roundToInt(),
                foldClipRadius,
            )
        }
    }

    /**
     * Sumi: with the filter sheet out the folded drop has nothing to stand on (its bar is under
     * the sheet), and over the covers it read as an empty bubble: it fades away until the sheet
     * is back. An open pill stays and rides on the sheet's ink.
     */
    private fun syncInkDropVisibility() {
        if (!inkFoldEnabled || !isBindingInitialized) return
        val card = binding.roundedCategoryHopper.root
        val show = !(hopperFolded && hopperSheetOut)
        val target = if (show) 1f else 0f
        if (inkDropTarget == target) return
        val settled = inkDropTarget == null && card.alpha == target && card.isVisible == show
        inkDropTarget = target
        if (settled) return
        if (show) card.isVisible = true
        card.animate().cancel()
        card.animate()
            .alpha(target)
            .setDuration(160)
            .setUpdateListener { inkGoo?.invalidate() }
            .withEndAction {
                if (!show) card.isInvisible = true
                inkGoo?.invalidate()
            }
            .start()
    }

    private var inkDropTarget: Float? = null

    @SuppressLint("RtlHardcoded", "ClickableViewAccessibility")
    private fun setUpHopper() {
        binding.categoryHopperFrame.isVisible = false
        if (binding.root.context.isInkStyle()) styleInkHopper()
        binding.roundedCategoryHopper.downCategory.setOnClickListener {
            jumpToNextCategory(true)
        }
        binding.roundedCategoryHopper.upCategory.setOnClickListener {
            jumpToNextCategory(false)
        }
        binding.roundedCategoryHopper.downCategory.setOnLongClickListener {
            binding.libraryGridRecycler.recycler.scrollToPosition(adapter.itemCount - 1)
            true
        }
        binding.roundedCategoryHopper.upCategory.setOnLongClickListener {
            binding.libraryGridRecycler.recycler.smoothScrollToTop()
            true
        }
        binding.roundedCategoryHopper.categoryButton.setOnClickListener {
            val items = presenter.categories.map { category ->
                MaterialMenuSheet.MenuSheetItem(
                    category.order,
                    text = category.name +
                        if (adapter.showNumber && adapter.itemsPerCategory[category.id] != null) {
                            " (${adapter.itemsPerCategory[category.id]})"
                        } else {
                            ""
                        },
                )
            }
            if (items.isEmpty()) return@setOnClickListener
            MaterialMenuSheet(
                activity!!,
                items,
                it.context.getString(MR.strings.jump_to_category),
                activeCategory,
                300.dpToPx,
            ) { _, item ->
                scrollToHeader(item)
                true
            }.show()
        }
        catGestureDetector = GestureDetector(binding.root.context, LibraryCategoryGestureDetector(this))

        binding.roundedCategoryHopper.categoryButton.setOnLongClickListener {
            when (preferences.hopperLongPressAction().get()) {
                5 -> openRandomManga(true)
                4 -> openRandomManga(false)
                3 -> showGroupOptions()
                2 -> showDisplayOptions()
                1 -> if (canCollapseOrExpandCategory() != null) presenter.toggleAllCategoryVisibility()
                else -> if (!isSubClass) {
                    activityBinding?.searchToolbar?.menu?.performIdentifierAction(
                        R.id.action_search,
                        0,
                    )
                }
            }
            true
        }

        val gravityPref = if (!hasMovedHopper) {
            // Sumi: the drop stands at the right end, by the thumb, until it is moved: a random
            // end put it somewhere else on every visit.
            if (binding.root.context.isInkStyle()) 2 else Random.nextInt(0..2)
        } else {
            preferences.hopperGravity().get()
        }
        hideHopper(preferences.hideHopper().get())
        binding.categoryHopperFrame.updateLayoutParams<CoordinatorLayout.LayoutParams> {
            gravity = Gravity.TOP or when (gravityPref) {
                0 -> Gravity.LEFT
                2 -> Gravity.RIGHT
                else -> Gravity.CENTER
            }
        }
        hopperGravity = gravityPref

        val gestureDetector = GestureDetector(binding.root.context, LibraryGestureDetector(this))
        with(binding.roundedCategoryHopper) {
            listOf(categoryHopperLayout, upCategory, downCategory, categoryButton).forEach {
                it.setOnTouchListener { _, event ->
                    if (event?.action == MotionEvent.ACTION_DOWN) {
                        animatorSet?.end()
                    }
                    if (hopperFolded && inkFoldEnabled && event != null) {
                        // Folded, the drop only opens: the arrows under it take nothing.
                        val flung = gestureDetector.onTouchEvent(event)
                        if (event.action == MotionEvent.ACTION_UP && !flung) {
                            binding.categoryHopperFrame.animate().setDuration(150L).translationX(0f).start()
                            if (binding.categoryHopperFrame.translationX.let { x -> abs(x) < 8.dpToPx }) {
                                unfoldInkHopper()
                            }
                        }
                        return@setOnTouchListener true
                    }
                    if (event?.action == MotionEvent.ACTION_UP) {
                        val result = gestureDetector.onTouchEvent(event)
                        if (!result) {
                            binding.categoryHopperFrame.animate().setDuration(150L).translationX(0f)
                                .start()
                        }
                        result
                    } else {
                        gestureDetector.onTouchEvent(event)
                    }
                }
            }
        }
    }

    fun handleGeneralEvent(event: MotionEvent) {
        if (presenter.showAllCategories) return
        if (event.action == MotionEvent.ACTION_UP || event.action == MotionEvent.ACTION_CANCEL) {
            val result = catGestureDetector?.onTouchEvent(event) ?: false
            if (!result && binding.libraryGridRecycler.recycler.translationX != 0f) {
                binding.libraryGridRecycler.recycler.animate().setDuration(150L)
                    .translationX(0f)
                    .start()
            }
        } else {
            catGestureDetector?.onTouchEvent(event)
        }
    }

    open fun updateHopperY(windowInsets: WindowInsetsCompat? = null) {
        val view = view ?: return
        val insets = windowInsets ?: view.rootWindowInsetsCompat
        val bottomNav = if (isSubClass) null else activityBinding?.bottomNav
        // Sumi: the pill's rest comes from the bar alone. The sheet's own y can't be trusted for
        // it: on the first frame after a tap the sheet is already at its peek while its state
        // still says hidden, and a rest taken then sat the pill a pill's height above the sheet,
        // about 17dp low, for one frame. The ink edge below is what lifts it with the sheet.
        val restFromBarOnly = bottomNav != null && view.context.isInkStyle()
        val listOfYs = if (restFromBarOnly) {
            mutableListOf(bottomNav!!.y)
        } else {
            mutableListOf(
                binding.filterBottomSheet.filterBottomSheet.y,
                bottomNav?.y ?: binding.filterBottomSheet.filterBottomSheet.y,
            )
        }
        val insetBottom = insets?.getInsets(systemBars())?.bottom ?: 0
        if (!preferences.autohideHopper().get() || bottomNav == null) {
            listOfYs.add(view.height - (insetBottom).toFloat())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && insets?.isImeVisible() == true) {
            val insetKey = insets.getInsets(ime() or systemBars()).bottom
            listOfYs.add(view.height - (insetKey).toFloat())
        }
        // Sumi: with the sheet out of the bar, the category pill rides on its ink, whole, a
        // little above it, so its neck joins it to the sheet.
        // It only ever goes up with the ink: until the ink passes it, it stays where it was, so it
        // never drops for a frame when the sheet starts.
        val lowestY = listOfYs.minOrNull() ?: binding.filterBottomSheet.filterBottomSheet.y
        // Sumi: the bar's pill is drawn inset from the bar's top; the category pill sinks a little
        // into it, so the two are one piece of ink: a gap left a strip of the cards' titles
        // between them, cut through by the neck.
        val navPill = bottomNav?.background as? InkNavPill
        val inkRest = if (navPill != null && lowestY == bottomNav?.y) {
            (navPill.pillTop + INK_HOPPER_SINK_DP.dpToPx).toFloat()
        } else {
            0f
        }
        val restY = -binding.categoryHopperFrame.height +
            lowestY +
            inkRest +
            hopperOffset +
            binding.libraryGridRecycler.recycler.translationY
        val sheet = binding.filterBottomSheet.filterBottomSheet
        val inkSurface = sheet.inkSurface()
        // The pill only ever rises from where it rests. Its rest is taken while the sheet is fully
        // in the bar; from the moment the sheet starts out (settling included) it is frozen, so
        // the sheet's own settle, or an ink edge still under the bar, can never pull it down.
        val behavior = sheet.sheetBehavior
        val sheetIn = behavior.isHidden() && behavior?.state != BottomSheetBehavior.STATE_SETTLING
        val ink = sheet.context.isInkStyle() && !isSubClass
        if (!ink || (sheetIn && inkSurface == null)) hopperRestWhileSheetOut = restY
        val base = if (ink) hopperRestWhileSheetOut ?: restY else restY
        binding.categoryHopperFrame.y = if (inkSurface != null) {
            // Sunk into the sheet's ink as into the bar, so the pill does not jump when the
            // sheet's ink takes over from the bar.
            min(base, inkSurface.top - binding.categoryHopperFrame.height + INK_HOPPER_SINK_DP.dpToPx)
        } else {
            base
        }
        hopperSheetOut = ink && !sheetIn
        syncInkDropVisibility()
        if (!hopperSheetOut) hopperShownWhileSheetIn = binding.categoryHopperFrame.y
        clampHopperWhileSheetOut()
        if (view.height - insetBottom < binding.categoryHopperFrame.y) {
            binding.jumperCategoryText.translationY =
                -(binding.categoryHopperFrame.y - (view.height - insetBottom)) +
                binding.libraryGridRecycler.recycler.translationY
        } else {
            binding.jumperCategoryText.translationY = binding.libraryGridRecycler.recycler.translationY
        }
    }

    /**
     * Sumi: the pill only ever rises while the filter sheet is out. Holding its rest value in
     * [updateHopperY] was not enough: on the sheet's first frame it still showed about 10dp lower
     * and came back on the next. So the rule is kept on what is drawn: before every frame, while
     * the sheet is out, the pill is never lower than where it stood when the sheet started out,
     * whatever moved it.
     */
    private var hopperSheetOut = false
    private var hopperShownWhileSheetIn = Float.NaN

    private fun clampHopperWhileSheetOut() {
        if (!hopperSheetOut || hopperShownWhileSheetIn.isNaN()) return
        val frame = binding.categoryHopperFrame
        if (frame.y > hopperShownWhileSheetIn + 0.5f) frame.y = hopperShownWhileSheetIn
    }

    private val hopperPreDraw = ViewTreeObserver.OnPreDrawListener {
        if (isBindingInitialized) clampHopperWhileSheetOut()
        true
    }

    fun resetHopperY() {
        hopperOffset = 0f
    }

    fun hideHopper(hide: Boolean) {
        binding.categoryHopperFrame.isVisible = !singleCategory && !hide
        binding.jumperCategoryText.isVisible = !hide
    }

    fun jumpToNextCategory(next: Boolean): Boolean {
        val category = getVisibleHeader() ?: return false
        if (presenter.showAllCategories) {
            if (!next) {
                val fPosition = binding.libraryGridRecycler.recycler.findFirstVisibleItemPosition()
                if (fPosition > adapter.currentItems.indexOf(category)) {
                    scrollToHeader(category.category.order)
                    return true
                }
            }
            val newOffset = adapter.headerItems.indexOf(category) + (if (next) 1 else -1)
            return if (if (!next) newOffset > -1 else newOffset < adapter.headerItems.size) {
                val newCategory = (adapter.headerItems[newOffset] as LibraryHeaderItem).category
                val newOrder = newCategory.order
                scrollToHeader(newOrder)
                showCategoryText(newCategory.name)
                true
            } else {
                binding.libraryGridRecycler.recycler.scrollToPosition(if (next) adapter.itemCount - 1 else 0)
                true
            }
        } else {
            val newOffset =
                presenter.categories.indexOfFirst { presenter.currentCategoryId == it.id } +
                    (if (next) 1 else -1)
            if (if (!next) {
                newOffset > -1
            } else {
                    newOffset < presenter.categories.size
                }
            ) {
                val newCategory = presenter.categories[newOffset]
                val newOrder = newCategory.order
                scrollToHeader(newOrder)
                showCategoryText(newCategory.name)
                hopperAnimation?.cancel()
                hopperOffset = 0f
                updateHopperY()
                return true
            }
        }
        return false
    }

    fun visibleHeaderHolder(): LibraryHeaderHolder? {
        return adapter.getHeaderPositions().firstOrNull()?.let {
            binding.libraryGridRecycler.recycler.findViewHolderForAdapterPosition(it) as? LibraryHeaderHolder
        }
    }

    private fun getHeader(firstCompletelyVisible: Boolean = false): LibraryHeaderItem? {
        val position = if (firstCompletelyVisible) {
            binding.libraryGridRecycler.recycler.findFirstCompletelyVisibleItemPosition()
        } else {
            -1
        }
        if (position > 0) {
            when (val item = adapter.getItem(position)) {
                is LibraryHeaderItem -> return item
                is LibraryItem -> return item.header
            }
        } else {
            val fPosition = binding.libraryGridRecycler.recycler.findFirstVisibleItemPosition()
            when (val item = adapter.getItem(fPosition)) {
                is LibraryHeaderItem -> return item
                is LibraryItem -> return item.header
            }
        }
        return null
    }

    private fun getVisibleHeader(): LibraryHeaderItem? {
        val fPosition = binding.libraryGridRecycler.recycler.findFirstVisibleItemPosition()
        when (val item = adapter.getItem(fPosition)) {
            is LibraryHeaderItem -> return item
            is LibraryItem -> return item.header
        }
        return adapter.headerItems.firstOrNull() as? LibraryHeaderItem
    }

    private fun anchorView(): View {
        return if (binding.categoryHopperFrame.isVisible) {
            binding.categoryHopperFrame
        } else {
            binding.filterBottomSheet.filterBottomSheet
        }
    }

    private fun updateLibrary(category: Category? = null) {
        val view = view ?: return
        LibraryUpdateJob.startNow(view.context, category)
        snack = view.snack(MR.strings.updating_library) {
            anchorView = anchorView()
            this.view.elevation = 15f.dpToPx
            setAction(MR.strings.cancel) {
                LibraryUpdateJob.stop(context)
                viewScope.launchUI {
                    NotificationReceiver.dismissNotification(
                        context,
                        Notifications.ID_LIBRARY_PROGRESS,
                    )
                }
            }
        }
    }

    private fun setRecyclerLayout() {
        with(binding.libraryGridRecycler.recycler) {
            val bottomNav = if (isSubClass) null else activityBinding?.bottomNav
            viewScope.launchUI {
                updatePaddingRelative(
                    bottom = 50.dpToPx + (bottomNav?.height ?: 0),
                )
                updateRecyclerBottom()
            }
            useStaggered(preferences, uiPreferences)
            // Design A: the covers stand 16dp from the edges (10dp here plus their own 6dp), in line with the
            // search field and the header; at 5dp they stood at 11dp.
            val gridInset = if (context.isInkStyle()) 10 else 5
            if (libraryLayout == LibraryItem.LAYOUT_LIST) {
                spanCount = 1
                updatePaddingRelative(
                    start = 0,
                    end = 0,
                )
            } else {
                setGridSize(preferences)
                updatePaddingRelative(
                    start = gridInset.dpToPx,
                    end = gridInset.dpToPx,
                )
            }
            if (!isSubClass) inkHeaderItem.listInsetDp = if (libraryLayout == LibraryItem.LAYOUT_LIST) 0 else gridInset
            (manager as? GridLayoutManager)?.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    if (libraryLayout == LibraryItem.LAYOUT_LIST) return managerSpanCount
                    val item = this@LibraryController.mAdapter?.getItem(position)
                    return if (item is LibraryHeaderItem || item is SearchGlobalItem || item is LibraryPlaceholderItem ||
                        item is LibraryInkHeaderItem) {
                        managerSpanCount
                    } else {
                        1
                    }
                }
            }
        }
    }

    private fun setPreferenceFlows() {
        listOf(
            preferences.libraryLayout(),
            uiPreferences.uniformGrid(),
            preferences.gridSize(),
            preferences.useStaggeredGrid(),
        ).forEach {
            it.changes()
                .drop(1)
                .onEach {
                    reattachAdapter()
                }
                .launchIn(viewScope)
        }
        preferences.hideStartReadingButton().register()
        uiPreferences.outlineOnCovers().register { adapter.showOutline = it }
        preferences.categoryNumberOfItems().register { adapter.showNumber = it }
        preferences.lastUpdateErrors().register { adapter.failedIds = decodeUpdateErrors(it).filterValues { !isConnectionFailure(it) }.keys }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun <T> Preference<T>.register(onChanged: ((T) -> Unit)? = null) {
        changes()
            .drop(1)
            .onEach {
                onChanged?.invoke(it)
                adapter.notifyDataSetChanged()
            }
            .launchIn(viewScope)
    }

    override fun onChangeStarted(handler: ControllerChangeHandler, type: ControllerChangeType) {
        super.onChangeStarted(handler, type)
        if (type.isEnter) {
            binding.filterBottomSheet.filterBottomSheet.isVisible = true
            if (type == ControllerChangeType.POP_ENTER) {
                presenter.updateLibrary()
                isPoppingIn = true
            }
            binding.recyclerCover.isClickable = false
            binding.recyclerCover.isFocusable = false
            singleCategory = presenter.categories.size <= 1

            if (binding.libraryGridRecycler.recycler.manager is StaggeredGridLayoutManager && staggeredBundle != null) {
                binding.libraryGridRecycler.recycler.manager.onRestoreInstanceState(staggeredBundle)
                staggeredBundle = null
            }
        } else {
            saveStaggeredState()
            updateFilterSheetY()
            closeTip()
            if (binding.filterBottomSheet.filterBottomSheet.sheetBehavior.isHidden()) {
                binding.filterBottomSheet.filterBottomSheet.isInvisible = true
            }
            activityBinding?.searchToolbar?.setOnLongClickListener(null)
        }
    }

    override fun onChangeEnded(
        changeHandler: ControllerChangeHandler,
        changeType: ControllerChangeType,
    ) {
        super.onChangeEnded(changeHandler, changeType)
        if (changeType.isEnter && inkGoo != null) {
            foldAnimator?.cancel()
            hopperFolded = true
            hopperFolding = true
            applyHopperFold(1f)
            updateHopperFoldAccessibility()
            inkGoo?.rise()
        }
        if (isPoppingIn) {
            isPoppingIn = false
            tempItems?.let { onNextLibraryUpdate(it) }
            tempItems = null
        }
    }

    override fun onActivityResumed(activity: Activity) {
        super.onActivityResumed(activity)
        if (!isBindingInitialized) return
        updateFilterSheetY()
        if (observeLater) {
            presenter.updateLibrary()
        }
    }

    override fun onActivityPaused(activity: Activity) {
        super.onActivityPaused(activity)
        observeLater = true
    }

    override fun onDestroyView(view: View) {
        inkGoo = null
        (activityBinding?.bottomNav as? InkBottomNavigationView)?.removePassThrough(hopperDropTouch)
        foldAnimator?.cancel()
        foldAnimator = null
        inkFoldEnabled = false
        destroyActionModeIfNeeded()
        if (isBindingInitialized) {
            binding.libraryGridRecycler.recycler.removeOnScrollListener(scrollListener)
            binding.fastScroller.controller = null
        }
        displaySheet?.dismiss()
        displaySheet = null
        mAdapter = null
        saveStaggeredState()

        showAllCategoriesView?.let {
            (activityBinding?.searchToolbar?.searchView as? MiniSearchView)?.removeSearchModifierIcon(it)
        }
        // Everything below belongs to the activity's views; keeping it would leak the activity
        // while this controller waits in the backstack.
        showAllCategoriesView = null
        removeStaggeredObserver()
        filterTooltip?.close()
        filterTooltip = null
        snack?.dismiss()
        snack = null
        hopperAnimation?.cancel()
        hopperAnimation = null
        textAnim?.cancel()
        textAnim = null
        animatorSet?.cancel()
        animatorSet = null
        super.onDestroyView(view)
    }

    open fun onNextLibraryUpdate(mangaMap: List<LibraryItem>, freshStart: Boolean = false) {
        if (isPoppingIn) {
            tempItems = mangaMap
            return
        }
        view ?: return
        destroyActionModeIfNeeded()
        if (mangaMap.isNotEmpty()) {
            if (!binding.progress.isVisible) {
                (activity as? MainActivity)?.showNotificationPermissionPrompt()
            }
            binding.emptyView.hide()
        } else {
            binding.emptyView.show(
                Icons.Filled.HeartBroken,
                if (hasActiveFilters) {
                    MR.strings.no_matches_for_filters
                } else {
                    MR.strings.library_is_empty_add_from_browse
                },
                if (!hasActiveFilters) {
                    listOf(
                        EmptyView.Action(MR.strings.getting_started_guide) {
                            activity?.openInBrowser("https://tachiyomi.org/docs/guides/getting-started#_2-adding-sources")
                        },
                    )
                } else {
                    emptyList()
                },
            )
        }
        adapter.setItems(mangaMap)
        updateInkHeader(mangaMap)
        if (binding.libraryGridRecycler.recycler.translationX != 0f) {
            val time = binding.root.resources.getInteger(
                AR.integer.config_shortAnimTime,
            ).toLong()
            viewScope.launchUI {
                delay(time / 2)
                binding.libraryGridRecycler.recycler.translationX = 0f
            }
        }
        singleCategory = presenter.categories.size <= 1

        binding.progress.isVisible = false
        (activity as? MainActivity)?.splashState?.ready = true

        if (!freshStart) {
            justStarted = false
        } // else binding.recyclerLayout.alpha = 1f
        if (binding.recyclerLayout.alpha == 0f) {
            binding.recyclerLayout.animate().alpha(1f).setDuration(500).start()
        }
        if (justStarted && freshStart && !isSubClass) {
            val activeC = activeCategory
            scrollToHeader(activeCategory)
            binding.libraryGridRecycler.recycler.post {
                if (!isBindingInitialized) return@post
                if (isControllerVisible) {
                    activityBinding?.appBar?.y = 0f
                    activityBinding?.appBar?.updateAppBarAfterY(binding.libraryGridRecycler.recycler)
                    if (activeC > 0) {
                        activityBinding?.appBar?.useSearchToolbarForMenu(true)
                    }
                }
            }

            if (binding.libraryGridRecycler.recycler.manager is StaggeredGridLayoutManager && isControllerVisible) {
                staggeredObserver = ViewTreeObserver.OnGlobalLayoutListener {
                    binding.libraryGridRecycler.recycler.postOnAnimation {
                        if (!isBindingInitialized || !isControllerVisible) return@postOnAnimation
                        scrollToHeader(activeC, false)
                        activityBinding?.appBar?.y = 0f
                        activityBinding?.appBar?.updateAppBarAfterY(binding.libraryGridRecycler.recycler)
                        if (activeC > 0) {
                            activityBinding?.appBar?.useSearchToolbarForMenu(true)
                        }
                    }
                }
                binding.libraryGridRecycler.recycler.viewTreeObserver.addOnGlobalLayoutListener(staggeredObserver)
                viewScope.launchUI {
                    delay(500)
                    removeStaggeredObserver()
                    if (!isControllerVisible) return@launchUI
                    if (activeC > 0) {
                        activityBinding?.appBar?.useSearchToolbarForMenu(true)
                    }
                }
            }
        }
        if (isControllerVisible) {
            activityBinding?.appBar?.lockYPos = false
        }
        binding.libraryGridRecycler.recycler.post {
            if (!isBindingInitialized) return@post
            elevateAppBar(binding.libraryGridRecycler.recycler.canScrollVertically(-1))
            setActiveCategory()
        }

        binding.categoryHopperFrame.isVisible = !singleCategory && !preferences.hideHopper().get()
        if (binding.root.context.isInkStyle() && binding.filterBottomSheet.filterBottomSheet.sheetBehavior.isHidden()) {
            // The list's bottom room counts the category pill, which may have just come or gone.
            binding.categoryHopperFrame.post { binding.filterBottomSheet.filterBottomSheet.updateRootPadding(-1f) }
        }
        adapter.isLongPressDragEnabled = canDrag()
        binding.categoryRecycler.setCategories(
            presenter.categories,
            if (adapter.showNumber) {
                adapter.itemsPerCategory
            } else {
                emptyMap()
            },
        )
        with(binding.filterBottomSheet.root) {
            viewScope.launch {
                checkForManhwa(presenter.sourceManager)
            }
            updateGroupTypeButton(presenter.groupType)
            setExpandText(canCollapseOrExpandCategory())
        }
        if (shouldScrollToTop) {
            binding.libraryGridRecycler.recycler.scrollToPosition(0)
            shouldScrollToTop = false
        }
        if (isControllerVisible) {
            binding.headerTitle.setOnClickListener {
                val recycler = binding.libraryGridRecycler.recycler
                if (!singleCategory) {
                    showCategories(recycler.translationY == 0f)
                }
            }
            if (!hasMovedHopper && isAnimatingHopper == null) {
                showSlideAnimation()
            }
            setSubtitle()
            showMiniBar()
        }
        updateHopperAlpha()
        val isSingleCategory = !presenter.showAllCategories && !presenter.forceShowAllCategories
        val context = binding.roundedCategoryHopper.root.context
        binding.roundedCategoryHopper.upCategory.setImageDrawable(
            context.contextCompatDrawable(
                if (isSingleCategory) {
                    R.drawable.ic_arrow_start_24dp
                } else {
                    R.drawable.ic_expand_less_24dp
                },
            ),
        )
        binding.roundedCategoryHopper.downCategory.setImageDrawable(
            context.contextCompatDrawable(
                if (isSingleCategory) {
                    R.drawable.ic_arrow_end_24dp
                } else {
                    R.drawable.ic_expand_more_24dp
                },
            ),
        )
        binding.roundedCategoryHopper.categoryButton.setImageDrawable(
            context.contextCompatDrawable(
                LibraryGroup.groupTypeDrawableRes(presenter.groupType),
            ),
        )
    }

    private fun showSlideAnimation() {
        isAnimatingHopper = true
        val slide = 25f.dpToPx
        val animatorSet = AnimatorSet()
        this.animatorSet = animatorSet
        val animations = listOf(
            slideAnimation(0f, slide, 200),
            slideAnimation(slide, -slide),
            slideAnimation(-slide, slide),
            slideAnimation(slide, -slide),
            slideAnimation(-slide, 0f, 233),
        )
        animatorSet.playSequentially(animations)
        animatorSet.startDelay = 1250
        animatorSet.doOnEnd {
            // The animator keeps running after the view is gone.
            if (!isBindingInitialized) return@doOnEnd
            binding.categoryHopperFrame.translationX = 0f
            isAnimatingHopper = false
            this.animatorSet = null
        }
        animatorSet.start()
    }

    private fun slideAnimation(from: Float, to: Float, duration: Long = 400): ObjectAnimator {
        return ObjectAnimator.ofFloat(binding.categoryHopperFrame, View.TRANSLATION_X, from, to)
            .setDuration(duration)
    }

    open fun showCategories(show: Boolean, closeSearch: Boolean = false, category: Int = -1) {
        binding.recyclerCover.isClickable = show
        binding.recyclerCover.isFocusable = show
        (activity as? MainActivity)?.apply {
            reEnableBackPressedCallBack()
            if (show && !binding.appBar.compactSearchMode && binding.appBar.useLargeToolbar) {
                binding.appBar.compactSearchMode = binding.appBar.useLargeToolbar && show
                if (binding.appBar.compactSearchMode) {
                    setFloatingToolbar(true)
                    mainRecycler.requestApplyInsets()
                    binding.appBar.y = 0f
                    binding.appBar.updateAppBarAfterY(mainRecycler)
                }
            } else if (!show && binding.appBar.compactSearchMode && binding.appBar.useLargeToolbar &&
                resources.configuration.screenHeightDp >= 600
            ) {
                binding.appBar.compactSearchMode = false
                mainRecycler.requestApplyInsets()
            }
        }
        if (closeSearch) {
            activityBinding?.searchToolbar?.searchItem?.collapseActionView()
        }
        val full = binding.categoryRecycler.height.toFloat() + binding.categoryRecycler.marginTop
        val translateY = if (show) full else 0f
        binding.libraryGridRecycler.recycler.animate().translationY(translateY).apply {
            setUpdateListener {
                activityBinding?.appBar?.updateAppBarAfterY(binding.libraryGridRecycler.recycler)
                updateHopperY()
            }
        }.start()
        binding.recyclerShadow.animate().translationY(translateY - 8.dpToPx).start()
        binding.recyclerCover.animate().translationY(translateY).start()
        binding.recyclerCover.animate().alpha(if (show) 0.75f else 0f).start()
        activityBinding?.appBar?.updateAppBarAfterY(binding.libraryGridRecycler.recycler)
        binding.swipeRefresh.isEnabled = !show
        setSubtitle()
        binding.categoryRecycler.isInvisible = !show
        if (show) {
            binding.categoryRecycler.post {
                if (!isBindingInitialized) return@post
                binding.categoryRecycler.scrollToCategory(activeCategory)
            }
            binding.fastScroller.hideScrollbar()
            elevateAppBar(false)
            binding.filterBottomSheet.filterBottomSheet.sheetBehavior?.hide()
        } else {
            val notAtTop = binding.libraryGridRecycler.recycler.canScrollVertically(-1)
            elevateAppBar((notAtTop || category > 0) && category != 0)
        }
    }

    fun scrollToCategory(category: Category?) {
        if (category != null && activeCategory != category.order) {
            scrollToHeader(category.order)
        }
    }

    private fun scrollToHeader(pos: Int, removeObserver: Boolean = true) {
        if (removeObserver) {
            removeStaggeredObserver()
        }
        if (!presenter.showAllCategories) {
            shouldScrollToTop = true
            presenter.switchSection(pos)
            activeCategory = pos
            setActiveCategory()
            return
        }
        val headerPosition = mAdapter?.indexOf(pos) ?: return
        if (headerPosition > -1) {
            val activityBinding = activityBinding ?: return
            val index = adapter.headerItems.indexOf(adapter.getItem(headerPosition))
            val appbarOffset = if (index <= 0) 0 else -fullAppBarHeight!! + activityBinding.cardFrame.height
            val previousHeader = adapter.headerItems.getOrNull(index - 1) as? LibraryHeaderItem
            binding.libraryGridRecycler.recycler.scrollToPositionWithOffset(
                headerPosition,
                (
                    when {
                        headerPosition == 0 -> 0
                        previousHeader?.category?.isHidden == true -> (-3).dpToPx
                        else -> (-30).dpToPx
                    }
                    ) + appbarOffset,
            )
            (adapter.getItem(headerPosition) as? LibraryHeaderItem)?.category?.let {
                saveActiveCategory(it)
            }
            activeCategory = pos
            if (!isSubClass) {
                preferences.lastUsedCategory().set(pos)
            }
            binding.libraryGridRecycler.recycler.post {
                if (!isBindingInitialized) return@post
                if (isControllerVisible) {
                    activityBinding.appBar.y = 0f
                    activityBinding.appBar.updateAppBarAfterY(binding.libraryGridRecycler.recycler)
                }
            }
        }
    }

    private fun onRefresh() {
        showCategories(false)
        presenter.updateLibrary()
        destroyActionModeIfNeeded()
    }

    /**
     * Called when a filter is changed.
     */
    private fun onFilterChanged() {
        presenter.requestFilterUpdate()
        destroyActionModeIfNeeded()
    }

    private fun reattachAdapter() {
        libraryLayout = preferences.libraryLayout().get()
        setRecyclerLayout()
        val position = binding.libraryGridRecycler.recycler.findFirstVisibleItemPosition()
        binding.libraryGridRecycler.recycler.adapter = adapter
        binding.libraryGridRecycler.recycler.scrollToPositionWithOffset(position, 0)
    }

    fun search(query: String?): Boolean {
        val isShowAllCategoriesSet = preferences.showAllCategories().get()
        if (!query.isNullOrBlank() && this.query.isBlank() && !isShowAllCategoriesSet) {
            presenter.forceShowAllCategories = preferences.showAllCategoriesWhenSearchingSingleCategory().get()
            presenter.updateLibrary()
        } else if (query.isNullOrBlank() && this.query.isNotBlank() && !isShowAllCategoriesSet) {
            if (!isSubClass) {
                preferences.showAllCategoriesWhenSearchingSingleCategory()
                    .set(presenter.forceShowAllCategories)
            }
            presenter.forceShowAllCategories = false
            presenter.updateLibrary()
        }

        if (query != this.query && !query.isNullOrBlank()) {
            binding.libraryGridRecycler.recycler.scrollToPosition(0)
        }
        this.query = query ?: ""
        showAllCategoriesView?.isGone = isShowAllCategoriesSet || presenter.groupType != BY_DEFAULT || this.query.isBlank()
        showAllCategoriesView?.isSelected = presenter.forceShowAllCategories
        if (this.query.isNotBlank()) {
            searchItem.string = this.query
            inkHeader?.let { adapter.removeScrollableHeader(it) }
            if (!adapter.scrollableHeaders.contains(searchItem) && !isSubClass) {
                adapter.addScrollableHeader(searchItem)
            }
        } else if (this.query.isBlank()) {
            if (adapter.scrollableHeaders.contains(searchItem)) adapter.removeScrollableHeader(searchItem)
            showInkHeader()
        }
        adapter.setFilter(query)
        if (presenter.currentLibraryItems.isEmpty()) return true
        viewScope.launchUI {
            adapter.performFilterAsync()
        }
        return true
    }

    @SuppressLint("NotifyDataSetChanged")
    override fun onDestroyActionMode(mode: ActionMode?) {
        selectedMangas.clear()
        actionMode = null
        adapter.mode = SelectableAdapter.Mode.SINGLE
        adapter.clearSelection()
        adapter.notifyDataSetChanged()
        lastClickPosition = -1
        adapter.isLongPressDragEnabled = canDrag()
    }

    private fun setSelection(manga: Manga, selected: Boolean) {
        val currentMode = adapter.mode
        if (selected) {
            if (selectedMangas.add(manga)) {
                val positions = adapter.allIndexOf(manga)
                if (adapter.mode != SelectableAdapter.Mode.MULTI) {
                    adapter.mode = SelectableAdapter.Mode.MULTI
                }
                launchUI {
                    delay(100)
                    adapter.isLongPressDragEnabled = false
                }
                positions.forEach { position ->
                    adapter.addSelection(position)
                    (binding.libraryGridRecycler.recycler.findViewHolderForAdapterPosition(position) as? LibraryHolder)?.toggleActivation()
                }
            }
        } else {
            if (selectedMangas.remove(manga)) {
                val positions = adapter.allIndexOf(manga)
                lastClickPosition = -1
                if (selectedMangas.isEmpty()) {
                    adapter.mode = SelectableAdapter.Mode.SINGLE
                    adapter.isLongPressDragEnabled = canDrag()
                }
                positions.forEach { position ->
                    adapter.removeSelection(position)
                    (binding.libraryGridRecycler.recycler.findViewHolderForAdapterPosition(position) as? LibraryHolder)?.toggleActivation()
                }
            }
        }
        updateHeaders(currentMode != adapter.mode)
    }

    private fun updateHeaders(changedMode: Boolean = false) {
        val headerPositions = adapter.getHeaderPositions()
        headerPositions.forEach {
            if (changedMode) {
                adapter.notifyItemChanged(it)
            } else {
                (binding.libraryGridRecycler.recycler.findViewHolderForAdapterPosition(it) as? LibraryHeaderHolder)?.setSelection()
            }
        }
    }

    override fun startReading(position: Int, view: View?) {
        if (adapter.mode == SelectableAdapter.Mode.MULTI) {
            toggleSelection(position)
            return
        }
        val manga = (adapter.getItem(position) as? LibraryMangaItem)?.manga?.manga ?: return
        val activity = activity ?: return
        val chapter = presenter.getFirstUnread(manga) ?: return
        activity.apply {
            if (view != null) {
                val (intent, bundle) = ReaderActivity
                    .newIntentWithTransitionOptions(activity, manga, chapter, view)
                startActivity(intent, bundle)
            } else {
                startActivity(ReaderActivity.newIntent(activity, manga, chapter))
            }
        }
        destroyActionModeIfNeeded()
    }

    private fun toggleSelection(position: Int) {
        val item = adapter.getItem(position) as? LibraryMangaItem ?: return
        setSelection(item.manga.manga, !adapter.isSelected(position))
        invalidateActionMode()
    }

    override fun canDrag(): Boolean {
        val filterOff = !hasActiveFilters && presenter.groupType == BY_DEFAULT
        return filterOff && adapter.mode != SelectableAdapter.Mode.MULTI
    }

    /**
     * Called when a manga is clicked.
     *
     * @param position the position of the element clicked.
     * @return true if the item should be selected, false otherwise.
     */
    override fun onItemClick(view: View?, position: Int): Boolean {
        val item = adapter.getItem(position) as? LibraryMangaItem ?: return false
        return if (adapter.mode == SelectableAdapter.Mode.MULTI) {
            snack?.dismiss()
            lastClickPosition = position
            toggleSelection(position)
            false
        } else {
            openManga(item.manga.manga)
            false
        }
    }

    private fun saveStaggeredState() {
        if (binding.libraryGridRecycler.recycler.manager is StaggeredGridLayoutManager) {
            staggeredBundle = binding.libraryGridRecycler.recycler.manager.onSaveInstanceState()
        }
    }

    private fun openManga(manga: Manga) {
        router.pushController(MangaDetailsController(manga).withFadeTransaction())
    }

    /**
     * Called when a manga is long clicked.
     *
     * @param position the position of the element clicked.
     */
    override fun onItemLongClick(position: Int) {
        val item = adapter.getItem(position)
        if (item !is LibraryMangaItem) return
        snack?.dismiss()
        if (libraryLayout == LibraryItem.LAYOUT_COVER_ONLY_GRID && actionMode == null) {
            snack = view?.snack(item.manga.manga.title) {
                anchorView = activityBinding?.bottomNav
                view.elevation = 15f.dpToPx
            }
        }
        createActionModeIfNeeded()
        when {
            lastClickPosition == -1 -> setSelection(position)
            lastClickPosition > position -> for (i in position until lastClickPosition) setSelection(
                i,
            )
            lastClickPosition < position -> for (i in lastClickPosition + 1..position) setSelection(
                i,
            )
            else -> setSelection(position)
        }
        lastClickPosition = position
    }

    override fun globalSearch(query: String) {
        router.pushController(GlobalSearchController(query).withFadeTransaction())
    }

    override fun onActionStateChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        val position = viewHolder?.bindingAdapterPosition ?: return
        binding.swipeRefresh.isEnabled = actionState != ItemTouchHelper.ACTION_STATE_DRAG
        if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
            if (lastItemPosition != null &&
                position != lastItemPosition &&
                lastItem == adapter.getItem(position)
            ) {
                // because for whatever reason you can repeatedly tap on a currently dragging manga
                adapter.removeSelection(position)
                (binding.libraryGridRecycler.recycler.findViewHolderForAdapterPosition(position) as? LibraryHolder)?.toggleActivation()
                adapter.moveItem(position, lastItemPosition!!)
            } else {
                isDragging = true
                lastItem = adapter.getItem(position)
                lastItemPosition = position
                onItemLongClick(position)
            }
        }
    }

    private fun onUpdateManga(mangaId: Long?) {
        if (mangaId == LibraryUpdateJob.STARTING_UPDATE_SOURCE) return
        if (mangaId == null) {
            adapter.getHeaderPositions().forEach { adapter.notifyItemChanged(it) }
        } else {
            presenter.updateLibrary()
        }
    }

    private fun setSelection(position: Int, selected: Boolean = true) {
        val item = adapter.getItem(position) as? LibraryMangaItem ?: return

        setSelection(item.manga.manga, selected)
        invalidateActionMode()
    }

    override fun onItemMove(fromPosition: Int, toPosition: Int) {
        // Because padding a recycler causes it to scroll up we have to scroll it back down... wild
        val fromItem = adapter.getItem(fromPosition)
        val toItem = adapter.getItem(toPosition)
        if (binding.libraryGridRecycler.recycler.layoutManager !is StaggeredGridLayoutManager && (
            (fromItem is LibraryItem && toItem is LibraryItem) || fromItem == null
            )
        ) {
            binding.libraryGridRecycler.recycler.scrollBy(
                0,
                binding.libraryGridRecycler.recycler.paddingTop,
            )
        }
        if (lastItemPosition == toPosition) {
            lastItemPosition = null
        } else if (lastItemPosition == null) lastItemPosition = fromPosition
    }

    override fun shouldMoveItem(fromPosition: Int, toPosition: Int): Boolean {
        if (adapter.isSelected(fromPosition)) toggleSelection(fromPosition)
        val item = adapter.getItem(fromPosition) as? LibraryMangaItem ?: return false
        val newHeader = adapter.getSectionHeader(toPosition) as? LibraryHeaderItem
        if (toPosition < 1) return false
        return (adapter.getItem(toPosition) !is LibraryHeaderItem) && (
            newHeader?.category?.id == item.manga.category || !presenter.mangaIsInCategory(
                item.manga,
                newHeader?.category?.id,
            )
            )
    }

    override fun onItemReleased(position: Int) {
        lastItem = null
        isDragging = false
        binding.swipeRefresh.isEnabled = true
        if (mAdapter == null || adapter.selectedItemCount > 0) {
            lastItemPosition = null
            return
        }
        destroyActionModeIfNeeded()
        // if nothing moved
        if (lastItemPosition == null) return
        val item = adapter.getItem(position) as? LibraryMangaItem ?: return
        val newHeader = adapter.getSectionHeader(position) as? LibraryHeaderItem
        val libraryItems = getSectionItems(adapter.getSectionHeader(position), item)
            .filterIsInstance<LibraryMangaItem>()
        val mangaIds = libraryItems.mapNotNull { (it as? LibraryMangaItem)?.manga?.manga?.id }
        if (newHeader?.category?.id == item.manga.category) {
            presenter.rearrangeCategory(item.manga.category, mangaIds)
        } else {
            if (presenter.mangaIsInCategory(item.manga, newHeader?.category?.id)) {
                adapter.moveItem(position, lastItemPosition!!)
                snack = view?.snack(MR.strings.already_in_category) {
                    anchorView = anchorView()
                    view.elevation = 15f.dpToPx
                }
                return
            }
            if (newHeader?.category != null) {
                moveMangaToCategory(
                    item.manga,
                    newHeader.category,
                    mangaIds,
                )
            }
        }
        lastItemPosition = null
    }

    private fun getSectionItems(header: IHeader<*>, skipItem: ISectionable<*, *>): List<ISectionable<*, *>> {
        val sectionItems: MutableList<ISectionable<*, *>> = ArrayList()
        var startPosition: Int = adapter.getGlobalPositionOf(header)
        var item = adapter.getItem(++startPosition) as? LibraryItem
        while (item?.header == header || item == skipItem) {
            sectionItems.add(item as ISectionable<*, *>)
            item = adapter.getItem(++startPosition) as? LibraryItem
        }
        return sectionItems
    }

    private fun moveMangaToCategory(
        manga: LibraryManga,
        category: Category?,
        mangaIds: List<Long>,
    ) {
        if (category?.id == null) return
        val oldCatId = manga.category
        presenter.moveMangaToCategory(manga, category.id, mangaIds)
        snack?.dismiss()
        snack = view?.snack(
            view!!.context!!.getString(MR.strings.moved_to_, category.name),
        ) {
            anchorView = anchorView()
            view.elevation = 15f.dpToPx
            setAction(MR.strings.undo) {
                manga.category = category.id!!
                presenter.moveMangaToCategory(manga, oldCatId, mangaIds)
            }
        }
    }

    override fun updateCategory(position: Int): Boolean {
        val category = (adapter.getItem(position) as? LibraryHeaderItem)?.category ?: return false
        val inQueue = LibraryUpdateJob.categoryInQueue(category.id)
        snack?.dismiss()
        snack = view?.snack(
            view!!.context!!.getString(
                when {
                    inQueue -> MR.strings._already_in_queue
                    LibraryUpdateJob.isRunning(view!!.context) -> MR.strings.adding_category_to_queue
                    else -> MR.strings.updating_
                },
                category.name,
            ),
            Snackbar.LENGTH_LONG,
        ) {
            anchorView = anchorView()
            view.elevation = 15f.dpToPx
            setAction(MR.strings.cancel) {
                LibraryUpdateJob.stop(context)
                viewScope.launchUI {
                    NotificationReceiver.dismissNotification(
                        context,
                        Notifications.ID_LIBRARY_PROGRESS,
                    )
                }
            }
        }
        if (!inQueue) {
            LibraryUpdateJob.startNow(
                view!!.context,
                category,
                mangaToUse = if (category.isDynamic) {
                    presenter.getMangaInCategories(category.id)
                } else {
                    null
                },
            )
        }
        return true
    }

    override fun toggleCategoryVisibility(position: Int) {
        if (!presenter.showAllCategories) {
            showCategories(true)
            return
        }
        val catId = (adapter.getItem(position) as? LibraryHeaderItem)?.category?.id ?: return
        presenter.toggleCategoryVisibility(catId)
    }

    /**
     * Nullable Boolean to tell is all is collapsed/expanded/applicable
     * true = all categories are expanded
     * false = all or some categories are collapsed
     * null = is in single category mode
     */
    fun canCollapseOrExpandCategory(): Boolean? {
        if (singleCategory || !presenter.showAllCategories || isSubClass) {
            return null
        }
        return presenter.allCategoriesExpanded()
    }

    override fun manageCategory(position: Int) {
        val category = (adapter.getItem(position) as? LibraryHeaderItem)?.category ?: return
        if (!category.isDynamic) {
            ManageCategoryDialog(
                category = category,
                updateLibrary = { presenter.updateLibrary() },
                onCreateRule = ::openRuleEditor,
            ).showDialog(router)
        }
    }

    /**
     * Posted rather than pushed inline: this runs from the dialog's positive button, before the
     * dialog has popped itself off the router, and pushing under it leaves the two fighting over
     * the top of the backstack.
     */
    private fun openRuleEditor(category: Category) {
        val id = category.id ?: return
        val name = category.name
        viewScope.launchUI {
            router.pushController(CategoryRuleController(id.toLong(), name).withFadeTransaction())
        }
    }

    override fun sortCategory(catId: Int, sortBy: Char) {
        val category = presenter.categories.find { it.id == catId }
        if (category?.isDynamic == false && sortBy == LibrarySort.DragAndDrop.categoryValue) {
            val item = adapter.findCategoryHeader(catId) ?: return
            val libraryItems = adapter.getSectionItems(item)
                .filterIsInstance<LibraryMangaItem>()
            val mangaIds = libraryItems.mapNotNull { (it as? LibraryMangaItem)?.manga?.manga?.id }
            presenter.rearrangeCategory(catId, mangaIds)
        } else {
            presenter.sortCategory(catId, sortBy)
        }
    }

    override fun selectAll(position: Int) {
        val header = adapter.getSectionHeader(position) ?: return
        val items = adapter.getSectionItemPositions(header)
        val allSelected = allSelected(position)
        for (i in items) setSelection(i, !allSelected)
    }

    override fun allSelected(position: Int): Boolean {
        val header = adapter.getSectionHeader(position) ?: return false
        val items = adapter.getSectionItemPositions(header)
        return items.all { adapter.isSelected(it) }
    }

    //region sheet methods
    override fun showSheet() {
        closeTip()
        val sheetBehavior = binding.filterBottomSheet.filterBottomSheet.sheetBehavior
        when {
            sheetBehavior.isHidden() -> sheetBehavior?.collapse()
            !sheetBehavior.isExpanded() -> sheetBehavior?.expand()
            else -> showDisplayOptions()
        }
    }

    override fun hideSheet() {
        val sheetBehavior = binding.filterBottomSheet.filterBottomSheet.sheetBehavior
        when {
            sheetBehavior.isExpanded() -> sheetBehavior?.collapse()
            !sheetBehavior.isHidden() -> binding.filterBottomSheet.filterBottomSheet.sheetBehavior?.hide()
        }
    }

    override fun toggleSheet() {
        closeTip()
        when {
            binding.filterBottomSheet.filterBottomSheet.sheetBehavior.isHidden() -> binding.filterBottomSheet.filterBottomSheet.sheetBehavior?.collapse()
            !binding.filterBottomSheet.filterBottomSheet.sheetBehavior.isExpanded() -> binding.filterBottomSheet.filterBottomSheet.sheetBehavior?.expand()
            else -> binding.filterBottomSheet.filterBottomSheet.sheetBehavior?.hide()
        }
    }

    override fun canStillGoBack(): Boolean {
        return isBindingInitialized && (
            binding.recyclerCover.isClickable ||
                binding.filterBottomSheet.filterBottomSheet.sheetBehavior.isExpanded()
            )
    }

    override fun handleBack(): Boolean {
        if (binding.recyclerCover.isClickable) {
            showCategories(false)
            return true
        }
        if (binding.filterBottomSheet.filterBottomSheet.sheetBehavior.isExpanded()) {
            binding.filterBottomSheet.filterBottomSheet.sheetBehavior?.collapse()
            return true
        }
        return false
    }
    //endregion

    //region Toolbar options methods
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.library, menu)

        val searchItem = activityBinding?.searchToolbar?.searchItem
        val searchView = activityBinding?.searchToolbar?.searchView
        activityBinding?.searchToolbar?.setQueryHint(view?.context?.getString(MR.strings.library_search_hint), query.isEmpty())

        showAllCategoriesView = showAllCategoriesView ?: (searchView as? MiniSearchView)?.addSearchModifierIcon { context ->
            ImageView(context).apply {
                isSelected = presenter.forceShowAllCategories
                isGone = true
                setOnClickListener {
                    presenter.forceShowAllCategories = !presenter.forceShowAllCategories
                    presenter.updateLibrary()
                    isSelected = presenter.forceShowAllCategories
                }
                val pad = 12.dpToPx
                setPadding(pad, 0, pad, 0)
                setImageResource(R.drawable.ic_show_all_categories_24dp)
                background = context.getResourceDrawable(R.attr.selectableItemBackgroundBorderless)
                imageTintList = ColorStateList.valueOf(context.getResourceColor(R.attr.actionBarTintColor))
                compatToolTipText = view?.context?.getString(MR.strings.show_all_categories)
            }
        }!!

        if (query.isNotEmpty()) {
            if (activityBinding?.searchToolbar?.isSearchExpanded != true) {
                searchItem?.expandActionView()
                searchView?.setQuery(query, true)
                searchView?.clearFocus()
            } else {
                searchView?.setQuery(query, false)
            }
            search(query)
        } else if (activityBinding?.searchToolbar?.isSearchExpanded == true) {
            searchItem?.collapseActionView()
        }

        setOnQueryTextChangeListener(activityBinding?.searchToolbar?.searchView) {
            if (!it.isNullOrEmpty() && binding.recyclerCover.isClickable) {
                showCategories(false)
            }
            search(it)
        }
    }

    override fun onActionViewExpand(item: MenuItem?) {
        if (!binding.recyclerCover.isClickable && query.isBlank() &&
            !singleCategory && presenter.showAllCategories
        ) {
            showCategories(true)
        }
    }

    override fun onActionViewCollapse(item: MenuItem?) {
        if (binding.recyclerCover.isClickable) {
            showCategories(false)
        }
    }

    override fun onSearchActionViewLongClickQuery(): String? {
        if (preferences.showLibrarySearchSuggestions().get()) {
            val suggestion = preferences.librarySearchSuggestion().get().takeIf { it.isNotBlank() }
            return suggestion?.removeSuffix("…")
        }
        return null
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_search -> expandActionViewFromInteraction = true
            R.id.action_release_calendar -> {
                router.pushController(ReleaseCalendarController().withFadeTransaction())
            }
            R.id.action_filter -> {
                hasExpanded = true
                val sheetBehavior = binding.filterBottomSheet.filterBottomSheet.sheetBehavior
                if (!sheetBehavior.isExpanded() && !sheetBehavior.isSettling()) {
                    sheetBehavior?.expand()
                } else {
                    showDisplayOptions()
                }
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }
    //endregion

    //region Action Mode Methods
    /**
     * Creates the action mode if it's not created already.
     */
    private fun createActionModeIfNeeded() {
        if (actionMode == null) {
            actionMode = (activity as AppCompatActivity).startSupportActionMode(this)
            val view = activity?.window?.currentFocus ?: return
            val imm =
                activity?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    ?: return
            imm.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    fun showCategoriesController() {
        router.pushController(CategoryController().withFadeTransaction())
        displaySheet?.dismiss()
    }

    /**
     * Destroys the action mode.
     */
    private fun destroyActionModeIfNeeded() {
        actionMode?.finish()
    }

    /**
     * Invalidates the action mode, forcing it to refresh its content.
     */
    private fun invalidateActionMode() {
        actionMode?.invalidate()
    }

    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        mode.menuInflater.inflate(R.menu.library_selection, menu)
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
        val count = selectedMangas.size
        // Destroy action mode if there are no items selected.
        val migrationItem = menu.findItem(R.id.action_migrate)
        val shareItem = menu.findItem(R.id.action_share)
        val categoryItem = menu.findItem(R.id.action_move_to_category)
        categoryItem.isVisible = presenter.isCategoryMoreThanOne()
        migrationItem.isVisible = selectedMangas.any { it.source != LocalSource.ID }
        shareItem.isVisible = migrationItem.isVisible
        if (count == 0) {
            destroyActionModeIfNeeded()
        } else {
            mode.title = view?.context?.getString(MR.strings.selected_, count)
        }
        return false
    }
    //endregion

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_move_to_category -> showChangeMangaCategoriesSheet()
            R.id.action_share -> shareManga()
            R.id.action_delete -> {
                val options = arrayOf(
                    MR.strings.remove_downloads,
                    MR.strings.remove_from_library,
                )
                    .map { activity!!.getString(it) }
                activity!!.materialAlertDialog()
                    .setTitle(MR.strings.remove)
                    .setMultiChoiceItems(
                        options.toTypedArray(),
                        options.map { true }.toBooleanArray(),
                    ) { dialog, position, _ ->
                        if (position == 0) {
                            val listView = (dialog as AlertDialog).listView
                            listView.setItemChecked(position, true)
                        }
                    }
                    .setPositiveButton(MR.strings.remove) { dialog, _ ->
                        val listView = (dialog as AlertDialog).listView
                        if (listView.isItemChecked(1)) {
                            deleteMangasFromLibrary()
                        } else {
                            val mangas = selectedMangas.toList()
                            presenter.confirmDeletion(mangas, false)
                        }
                    }
                    .setNegativeButton(AR.string.cancel, null)
                    .show().apply {
                        disableItems(arrayOf(options.first()))
                    }
            }
            R.id.action_download_unread -> {
                presenter.downloadUnread(selectedMangas.toList())
            }
            R.id.action_mark_as_read -> {
                activity!!.materialAlertDialog()
                    .setMessage(MR.strings.mark_all_chapters_as_read)
                    .setPositiveButton(MR.strings.mark_as_read) { _, _ ->
                        markReadStatus(MR.strings.marked_as_read, true)
                    }
                    .setNegativeButton(AR.string.cancel, null)
                    .show()
            }
            R.id.action_mark_as_unread -> {
                activity!!.materialAlertDialog()
                    .setMessage(MR.strings.mark_all_chapters_as_unread)
                    .setPositiveButton(MR.strings.mark_as_unread) { _, _ ->
                        markReadStatus(MR.strings.marked_as_unread, false)
                    }
                    .setNegativeButton(AR.string.cancel, null)
                    .show()
            }
            R.id.action_migrate -> {
                val skipPre = preferences.skipPreMigration().get()
                PreMigrationController.navigateToMigration(
                    skipPre,
                    router,
                    selectedMangas.filter { !it.isLocal() }.mapNotNull { it.id },
                )
                destroyActionModeIfNeeded()
            }
            else -> return false
        }
        return true
    }

    private fun markReadStatus(resource: StringResource, markRead: Boolean) {
        val mapMangaChapters = presenter.markReadStatus(selectedMangas.toList(), markRead)
        destroyActionModeIfNeeded()
        snack?.dismiss()
        snack = view?.snack(resource, Snackbar.LENGTH_INDEFINITE) {
            anchorView = anchorView()
            view.elevation = 15f.dpToPx
            var undoing = false
            setAction(MR.strings.undo) {
                presenter.undoMarkReadStatus(mapMangaChapters)
                undoing = true
            }
            addCallback(
                object : BaseTransientBottomBar.BaseCallback<Snackbar>() {
                    override fun onDismissed(
                        transientBottomBar: Snackbar?,
                        event: Int,
                    ) {
                        super.onDismissed(transientBottomBar, event)
                        if (!undoing) {
                            presenter.confirmMarkReadStatus(
                                mapMangaChapters,
                                markRead,
                            )
                        }
                    }
                },
            )
        }
        (activity as? MainActivity)?.setUndoSnackBar(snack)
    }

    private fun shareManga() {
        val context = view?.context ?: return
        val mangas = selectedMangas.toList()
        val urlList = presenter.getMangaUrls(mangas)
        if (urlList.isEmpty()) return
        val urls = presenter.getMangaUrls(mangas).joinToString("\n")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/*"
            putExtra(Intent.EXTRA_TEXT, urls)
        }
        startActivity(Intent.createChooser(intent, context.getString(MR.strings.share)))
    }

    open fun deleteMangasFromLibrary() {
        val mangas = selectedMangas.toList()
        presenter.removeMangaFromLibrary(mangas)
        destroyActionModeIfNeeded()
        snack?.dismiss()
        snack = view?.snack(
            activity?.getString(MR.strings.removed_from_library) ?: "",
            Snackbar.LENGTH_INDEFINITE,
        ) {
            anchorView = anchorView()
            view.elevation = 15f.dpToPx
            var undoing = false
            setAction(MR.strings.undo) {
                presenter.reAddMangas(mangas)
                undoing = true
            }
            addCallback(
                object : BaseTransientBottomBar.BaseCallback<Snackbar>() {
                    override fun onDismissed(transientBottomBar: Snackbar?, event: Int) {
                        super.onDismissed(transientBottomBar, event)
                        if (!undoing) presenter.confirmDeletion(mangas)
                    }
                },
            )
        }
        (activity as? MainActivity)?.setUndoSnackBar(snack)
    }

    /**
     * Move the selected manga to a list of categories.
     */
    private fun showChangeMangaCategoriesSheet() {
        val activity = activity ?: return
        viewScope.launchIO {
            selectedMangas.toList().moveCategories(activity) {
                presenter.updateLibrary()
                destroyActionModeIfNeeded()
            }
        }
    }
}
