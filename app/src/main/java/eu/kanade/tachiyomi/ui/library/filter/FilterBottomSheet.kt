package eu.kanade.tachiyomi.ui.library.filter

import android.content.Context
import android.os.Parcelable
import android.util.AttributeSet
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.core.view.isVisible
import androidx.core.view.updatePaddingRelative
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.seriesType
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.databinding.FilterBottomSheetBinding
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.ui.library.LibraryController
import eu.kanade.tachiyomi.ui.library.LibraryGroup
import eu.kanade.tachiyomi.ui.library.LibraryMangaItem
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.util.view.InkNavPill
import eu.kanade.tachiyomi.util.view.InkReveal
import eu.kanade.tachiyomi.util.view.InkShapes
import eu.kanade.tachiyomi.util.system.getResourceColor
import androidx.core.view.updateLayoutParams
import android.graphics.drawable.GradientDrawable
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.rootWindowInsetsCompat
import eu.kanade.tachiyomi.util.system.withIOContext
import eu.kanade.tachiyomi.util.system.withUIContext
import eu.kanade.tachiyomi.util.view.activityBinding
import eu.kanade.tachiyomi.util.view.collapse
import eu.kanade.tachiyomi.util.view.hide
import eu.kanade.tachiyomi.util.view.inflate
import eu.kanade.tachiyomi.util.view.isCollapsed
import eu.kanade.tachiyomi.util.view.isExpanded
import eu.kanade.tachiyomi.util.view.isHidden
import eu.kanade.tachiyomi.util.view.setText
import eu.kanade.tachiyomi.util.view.showInk
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import karasu.i18n.MR
import karasu.util.lang.getString

class FilterBottomSheet @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs),
    FilterTagGroupListener {

    /**
     * Preferences helper.
     */
    private val preferences: PreferencesHelper by injectLazy()

    private lateinit var binding: FilterBottomSheetBinding

    private val trackManager: TrackManager by injectLazy()

    private val hasTracking
        get() = trackManager.hasLoggedServices()

    private lateinit var downloaded: FilterTagGroup

    private lateinit var unreadProgress: FilterTagGroup

    private lateinit var unread: FilterTagGroup

    private lateinit var completed: FilterTagGroup

    private lateinit var bookmarked: FilterTagGroup

    private lateinit var contentType: FilterTagGroup

    private var tracked: FilterTagGroup? = null

    private var trackers: FilterTagGroup? = null

    private var mangaType: FilterTagGroup? = null

    var sheetBehavior: BottomSheetBehavior<View>? = null

    private var expandedFilterSheet: ExpandedFilterSheet? = null

    private var filterOrder = preferences.filterOrder().get()

    private lateinit var clearButton: Button
    private lateinit var fullFilterButton: ImageView

    private val filterItems: MutableList<FilterTagGroup> by lazy {
        val list = mutableListOf<FilterTagGroup>()
        list.add(unreadProgress)
        list.add(unread)
        list.add(downloaded)
        list.add(completed)
        list.add(bookmarked)
        if (hasTracking) {
            tracked?.let { list.add(it) }
        }
        list.add(contentType)
        list
    }

    var onGroupClicked: (Int) -> Unit = { _ -> }
    private var libraryRecycler: View? = null
    var controller: LibraryController? = null
    private var bottomBarHeight = 0
    private val inkStyle = context.isInkStyle()
    private var lastState = BottomSheetBehavior.STATE_HIDDEN
    private var draggedFromOpen = false

    /** Sumi: where the ink's top edge is while the sheet rises, from the sheet's top (0 at rest). */
    var inkTop = 0f
        private set

    private val barLoc = IntArray(2)
    private val sheetLoc = IntArray(2)

    /** Sumi: the bottom pill and its view, when this sheet comes out of it. */
    private fun barPill(): Pair<View, InkNavPill>? {
        if (!inkStyle || controller?.isSubClass != false) return null
        val nav = controller?.activityBinding?.bottomNav ?: return null
        val pill = nav.background as? InkNavPill ?: return null
        if (!nav.isShown || nav.width == 0) return null
        return nav to pill
    }

    /** Sumi: the top of the bottom pill, in this sheet's coordinates, or null when there is none. */
    private fun barTop(): Float? {
        val (nav, pill) = barPill() ?: return null
        nav.getLocationOnScreen(barLoc)
        getLocationOnScreen(sheetLoc)
        return (barLoc[1] + pill.pillTop - sheetLoc[1]).toFloat()
    }

    /**
     * Sumi: the sheet is drawn only down into the bar, never below it, so it reads as ink that
     * comes out of the bar and goes back into it.
     */
    override fun draw(canvas: android.graphics.Canvas) {
        val top = barTop()
        if (top == null) {
            super.draw(canvas)
            return
        }
        // While the ink rises its shape is the whole sheet: before it has any size, nothing.
        if (revealing && revealClip.isEmpty) return
        val save = canvas.save()
        // Down into the bar only as far as the bar's top corners are still round, so the sheet
        // covers them while they square off, and never the bar's icons.
        val join = barPill()?.second?.join ?: 1f
        val into = max(2.dpToPx.toFloat(), InkShapes.BAR * (1f - join))
        // Nor above the ink while it rises.
        canvas.clipRect(0f, max(0f, inkTop), width.toFloat(), top + into)
        // The reveal clips by outline, which some renderers skip: then the sheet showed for a
        // frame as a dark block with square corners over the cards. The canvas clip always holds.
        if (revealing) canvas.clipPath(revealClip)
        super.draw(canvas)
        canvas.restoreToCount(save)
    }

    /** Sumi: the rising ink's outline, kept to clip the drawing by, while the sheet comes out. */
    private var revealing = false
    private val revealClip = android.graphics.Path()
    private val revealBounds = android.graphics.RectF()

    /**
     * Sumi: while the ink rises, the bar's top hairline opens under its feet, so the ink flows
     * out of the bar and does not stand on a line. Once it is out, [syncInk]'s join opens it.
     */
    private fun openBarUnderInk() {
        val (nav, pill) = barPill() ?: return
        if (!revealing || revealClip.isEmpty) {
            pill.sheetOpening = null
            return
        }
        revealClip.computeBounds(revealBounds, true)
        nav.getLocationOnScreen(barLoc)
        getLocationOnScreen(sheetLoc)
        val shift = (sheetLoc[0] - barLoc[0]).toFloat()
        pill.sheetOpening = revealBounds.left + shift to revealBounds.right + shift
    }

    /**
     * Sumi: joins the bottom pill to the sheet as much as the sheet stands above it, and tells
     * the library, so the category pill rides on the ink.
     */
    fun syncInk() {
        if (!inkStyle) return
        val bar = barPill()
        val top = barTop()
        val hidden = sheetBehavior.isHidden() && sheetBehavior?.state != BottomSheetBehavior.STATE_SETTLING
        val above = if (top == null || !isShown || hidden) 0f else top - inkTop
        bar?.second?.join = (above / InkShapes.BAR).coerceIn(0f, 1f)
        invalidate()
        controller?.updateHopperY()
    }

    /**
     * Sumi: the risen ink as a surface for the category pill to sit on, in the parent's
     * coordinates, or null while the sheet is hidden or still inside the bar.
     */
    fun inkSurface(): android.graphics.RectF? {
        if (!inkStyle || !isShown || sheetBehavior.isHidden()) return null
        // Before the ink has any shape, or while its top is still measured from a sheet that
        // has not come on screen (above the sheet's own top), there is nothing to sit on.
        if ((revealing && revealClip.isEmpty) || inkTop < 0f) return null
        val top = barTop() ?: return null
        if (top - inkTop < 40.dpToPx) return null
        return android.graphics.RectF(x, y + inkTop, x + width, y + top)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (inkStyle) post { syncInk() }
    }

    override fun onDetachedFromWindow() {
        // The bar outlives the library: give it back its round corners.
        barPill()?.second?.join = 0f
        barPill()?.second?.sheetOpening = null
        controller?.activityBinding?.bottomNav?.background?.let { (it as? InkNavPill)?.join = 0f }
        super.onDetachedFromWindow()
    }

    /** Sumi: a raised ink card with a hairline, as wide as the bottom pill, in place of the flat sheet. */
    private fun inkShape() {
        val radius = InkShapes.BAR_SHEET
        background = GradientDrawable().apply {
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
            setColor(context.getResourceColor(R.attr.colorPrimaryVariant))
            setStroke(1.dpToPx, context.getResourceColor(R.attr.colorOutlineVariant))
        }
        elevation = 0f
        updateLayoutParams<MarginLayoutParams> {
            marginStart = 16.dpToPx
            marginEnd = 16.dpToPx
        }
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = FilterBottomSheetBinding.bind(this)
    }

    fun onCreate(controller: LibraryController) {
        clearButton = binding.clearFiltersButton
        binding.filterLayout.removeView(clearButton)
        fullFilterButton = binding.filterButton
        sheetBehavior = BottomSheetBehavior.from(this)
        sheetBehavior?.isHideable = true
        if (inkStyle) inkShape()
        this.controller = controller
        libraryRecycler = controller.binding.libraryGridRecycler.recycler
        libraryRecycler?.post {
            bottomBarHeight =
                controller.activityBinding?.bottomNav?.height
                    ?: controller.activityBinding?.root?.rootWindowInsetsCompat?.getInsets(systemBars())?.bottom
                    ?: 0
        }
        sheetBehavior?.addBottomSheetCallback(
            object : BottomSheetBehavior.BottomSheetCallback() {
                override fun onSlide(bottomSheet: View, progress: Float) {
                    this@FilterBottomSheet.controller?.updateFilterSheetY()
                    binding.pill.alpha = (1 - max(0f, progress)) * 0.25f
                    updateRootPadding(progress)
                    syncInk()
                }

                override fun onStateChanged(p0: View, state: Int) {
                    // Sumi: coming out of hiding, the sheet rises as ink instead of sliding in whole.
                    if (inkStyle && lastState == BottomSheetBehavior.STATE_HIDDEN &&
                        state != BottomSheetBehavior.STATE_HIDDEN
                    ) {
                        // The ink starts inside the bar, so nothing rides on it yet.
                        inkTop = barTop() ?: 0f
                        InkReveal.sheet(
                            this@FilterBottomSheet,
                            binding.root.getChildAt(0),
                            null,
                            opening = true,
                            onEnd = { syncInk() },
                            base = { barTop() },
                            onInkTop = { top ->
                                inkTop = top
                                post { syncInk() }
                            },
                            onShape = { shape ->
                                revealing = shape != null
                                if (shape != null) revealClip.set(shape) else revealClip.reset()
                                openBarUnderInk()
                                invalidate()
                            },
                            hairline = true,
                            cornerRadius = InkShapes.BAR_SHEET,
                        )
                    }
                    if (inkStyle) {
                        // Sumi: the open menu closes in one swipe, back into the bar's drop. A
                        // swipe down from the open menu used to stop at the first row (the
                        // collapsed state, the filters alone), so the menu looked like it would
                        // not close. While it is open, a downward fling or a drag let go low
                        // hides it; a drag let go high goes back up. Tapping the bar still steps
                        // through the row first.
                        when (state) {
                            BottomSheetBehavior.STATE_EXPANDED -> sheetBehavior?.skipCollapsed = true
                            BottomSheetBehavior.STATE_COLLAPSED, BottomSheetBehavior.STATE_HIDDEN ->
                                sheetBehavior?.skipCollapsed = false
                        }
                        // Should the drag still end on the row, it goes on into the drop.
                        if (state == BottomSheetBehavior.STATE_DRAGGING) {
                            draggedFromOpen = lastState == BottomSheetBehavior.STATE_EXPANDED
                        } else if (state == BottomSheetBehavior.STATE_COLLAPSED && draggedFromOpen) {
                            draggedFromOpen = false
                            post { sheetBehavior?.hide() }
                        } else if (state != BottomSheetBehavior.STATE_SETTLING) {
                            draggedFromOpen = false
                        }
                    }
                    lastState = state
                    this@FilterBottomSheet.controller?.updateFilterSheetY()
                    (this@FilterBottomSheet.controller?.activity as? MainActivity)?.reEnableBackPressedCallBack()
                    stateChanged(state)
                    syncInk()
                }
            },
        )

        sheetBehavior?.hide()
        binding.expandCategories.setOnClickListener {
            onGroupClicked(ACTION_EXPAND_COLLAPSE_ALL)
        }
        binding.groupBy.setOnClickListener {
            onGroupClicked(ACTION_GROUP_BY)
        }
        binding.viewOptions.setOnClickListener {
            onGroupClicked(ACTION_DISPLAY)
        }
        binding.newCategory.setOnClickListener {
            onGroupClicked(ACTION_NEW_CATEGORY)
        }
        // Sumi: categories show one way at a time, tabs across the top or one list down the
        // page, and the choice sits here in plain sight.
        if (inkStyle && !controller.isSubClass) {
            binding.categoryLayout.isVisible = true
            updateCategoryLayoutText()
            binding.categoryLayout.setOnClickListener { showCategoryLayoutMenu(it) }
            preferences.showAllCategories().changes()
                .drop(1)
                .onEach { updateCategoryLayoutText() }
                .launchIn(controller.viewScope)
        }

        sheetBehavior?.isGestureInsetBottomIgnored = true

        val activeFilters = hasActiveFiltersFromPref() && !controller.isSubClass
        if (activeFilters && sheetBehavior.isHidden() && sheetBehavior?.skipCollapsed == false) {
            sheetBehavior?.collapse()
            controller.viewScope.launchUI {
                var hasScrolled = false
                binding.filterScroll.setOnScrollChangeListener { _, _, _, _, _ ->
                    hasScrolled = true
                }
                delay(2000)
                if (sheetBehavior.isCollapsed() && !hasScrolled) {
                    sheetBehavior?.hide()
                }
                binding.filterScroll.setOnScrollChangeListener(null)
            }
        }

        post {
            libraryRecycler ?: return@post
            updateRootPadding(
                when (sheetBehavior?.state) {
                    BottomSheetBehavior.STATE_HIDDEN -> -1f
                    BottomSheetBehavior.STATE_EXPANDED -> 1f
                    else -> 0f
                },
            )

            if (binding.secondLayout.width + (binding.groupBy.width * 2) + 20.dpToPx < width) {
                binding.secondLayout.removeView(binding.viewOptions)
                binding.firstLayout.addView(binding.viewOptions)
            } else if (binding.viewOptions.parent == binding.firstLayout) {
                binding.firstLayout.removeView(binding.viewOptions)
                binding.secondLayout.addView(binding.viewOptions, 0)
            }
        }

        createTags()
        clearButton.setOnClickListener { clearFilters() }
        fullFilterButton.setOnLongClickListener {
            val hadFilters = hasActiveFilters()
            if (hadFilters) {
                clearFilters()
            }
            hadFilters
        }
        fullFilterButton.setOnClickListener { showFullFilterSheet() }

        setExpandText(controller.canCollapseOrExpandCategory(), false)

        preferences.filterOrder().changes()
            .drop(1)
            .onEach {
                filterOrder = it
                clearFilters()
            }
            .launchIn(controller.viewScope)
    }

    private fun updateCategoryLayoutText() {
        binding.categoryLayout.text = context.getString(
            if (preferences.showAllCategories().get()) {
                MR.strings.category_layout_vertical
            } else {
                MR.strings.category_layout_horizontal
            },
        )
    }

    private fun showCategoryLayoutMenu(anchor: View) {
        val vertical = preferences.showAllCategories().get()
        val popup = androidx.appcompat.widget.PopupMenu(context, anchor)
        popup.menu.add(0, CATEGORY_TABS, 0, context.getString(MR.strings.category_layout_tabs)).apply {
            isCheckable = true
            isChecked = !vertical
        }
        popup.menu.add(0, CATEGORY_LIST, 1, context.getString(MR.strings.category_layout_list)).apply {
            isCheckable = true
            isChecked = vertical
        }
        popup.menu.setGroupCheckable(0, true, true)
        popup.setOnMenuItemClickListener { item ->
            val wantVertical = item.itemId == CATEGORY_LIST
            if (wantVertical != preferences.showAllCategories().get()) {
                preferences.showAllCategories().set(wantVertical)
                controller?.presenter?.updateLibrary()
            }
            true
        }
        popup.showInk(anchor)
    }

    private fun showFullFilterSheet() {
        if (expandedFilterSheet != null) return
        val activity = controller?.activity ?: return
        expandedFilterSheet = ExpandedFilterSheet(
            activity,
            filterOrder.toCharArray().distinct().mapNotNull { c ->
                val filter = Filters.filterOf(c)
                val filterTagGroup = mapOfFilters(c)
                if (filter != null && filterTagGroup != null) {
                    return@mapNotNull LibraryFilter(
                        activity.getString(filter.stringRes),
                        filterTagGroup.items,
                        filterTagGroup,
                        filterTagGroup.state + 1,
                    )
                }
                return@mapNotNull null
            },
            trackers?.let {
                LibraryFilter(
                    activity.getString(MR.strings.trackers),
                    it.items,
                    it,
                    it.state + 1,
                )
            },
            filterCallback = { massUpdateFilters(filterItems) },
            clearFilterCallback = { clearFilters() },
        )
        expandedFilterSheet?.setOnDismissListener {
            expandedFilterSheet = null
        }
        expandedFilterSheet?.show()
    }

    private fun stateChanged(state: Int) {
        controller?.updateHopperY()
        if (state == BottomSheetBehavior.STATE_COLLAPSED) {
            libraryRecycler?.updatePaddingRelative(bottom = sheetBehavior?.peekHeight ?: 0 + 10.dpToPx + bottomBarHeight)
        }
        if (state == BottomSheetBehavior.STATE_EXPANDED) {
            binding.pill.alpha = 0f
        }
        if (state == BottomSheetBehavior.STATE_HIDDEN) {
            onGroupClicked(ACTION_HIDE_FILTER_TIP)
            reSortViews()
            libraryRecycler?.updatePaddingRelative(bottom = 10.dpToPx + bottomBarHeight)
        }
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        super.onRestoreInstanceState(state)
        val sheetBehavior = BottomSheetBehavior.from(this)
        stateChanged(sheetBehavior.state)
    }

    fun updateRootPadding(progress: Float? = null) {
        val minHeight = sheetBehavior?.peekHeight ?: 0
        val maxHeight = height
        val trueProgress = progress
            ?: if (sheetBehavior.isExpanded()) 1f else 0f
        val percent = (trueProgress * 100).roundToInt()
        val value = (percent * (maxHeight - minHeight) / 100) + minHeight
        // Sumi: room for the floating category pill too, sheet in or out, so the last row's
        // titles and buttons can be scrolled clear of it.
        val hopperRoom = controller?.binding?.categoryHopperFrame
            ?.takeIf { inkStyle && controller?.isSubClass == false && it.isVisible }
            ?.let { it.height + 6.dpToPx } ?: 0
        if (trueProgress >= 0) {
            libraryRecycler?.updatePaddingRelative(bottom = value + 10.dpToPx + bottomBarHeight + hopperRoom)
        } else {
            libraryRecycler?.updatePaddingRelative(
                bottom = (minHeight * (1 + trueProgress)).toInt() + bottomBarHeight + hopperRoom,
            )
        }
    }

    fun setExpandText(allExpanded: Boolean?, animated: Boolean = true) {
        binding.expandCategories.isVisible = controller?.isSubClass != true && allExpanded != null
        allExpanded ?: return
        binding.expandCategories.setText(
            if (!allExpanded) {
                MR.strings.expand_all_categories
            } else {
                MR.strings.collapse_all_categories
            },
        )
        if (animated) {
            binding.expandCategories.icon = AnimatedVectorDrawableCompat.create(
                binding.expandCategories.context,
                if (!allExpanded) {
                    R.drawable.anim_expand_less_to_more
                } else {
                    R.drawable.anim_expand_more_to_less
                },
            )
            (binding.expandCategories.icon as? AnimatedVectorDrawableCompat)?.start()
        } else {
            binding.expandCategories.setIconResource(
                if (!allExpanded) {
                    R.drawable.ic_expand_more_24dp
                } else {
                    R.drawable.ic_expand_less_24dp
                },
            )
        }
    }

    private fun hasActiveFilters() = filterItems.any { it.isActivated }

    private fun hasActiveFiltersFromPref(): Boolean {
        return preferences.filterDownloaded().get() > 0 ||
            preferences.filterUnread().get() > 0 ||
            preferences.filterCompleted().get() > 0 ||
            preferences.filterTracked().get() > 0 ||
            preferences.filterMangaType().get() > 0 ||
            preferences.filterBookmarked().get() > 0 ||
            FILTER_TRACKER.isNotEmpty()
    }

    private fun createTags() {
        downloaded = inflate(R.layout.filter_tag_group) as FilterTagGroup
        downloaded.setup(this, MR.strings.downloaded, MR.strings.not_downloaded)

        completed = inflate(R.layout.filter_tag_group) as FilterTagGroup
        completed.setup(this, MR.strings.completed, MR.strings.ongoing)

        unreadProgress = inflate(R.layout.filter_tag_group) as FilterTagGroup
        unreadProgress.setup(this, MR.strings.not_started, MR.strings.in_progress)

        unread = inflate(R.layout.filter_tag_group) as FilterTagGroup
        unread.setup(this, MR.strings.unread, MR.strings.read)

        bookmarked = inflate(R.layout.filter_tag_group) as FilterTagGroup
        bookmarked.setup(this, MR.strings.bookmarked, MR.strings.not_bookmarked)

        if (hasTracking) {
            tracked = inflate(R.layout.filter_tag_group) as FilterTagGroup
            tracked?.setup(this, MR.strings.tracked, MR.strings.not_tracked)
        }

        contentType = inflate(R.layout.filter_tag_group) as FilterTagGroup
        contentType.setup(this, MR.strings.sfw, MR.strings.nsfw)

        reSortViews()

        controller?.viewScope?.launch {
            setFilterStates()
        }
    }

    var checked = false
    suspend fun checkForManhwa(sourceManager: SourceManager) {
        if (checked) return
        withIOContext {
            val libraryManga = controller?.presenter?.currentLibraryItems ?: return@withIOContext
            checked = true
            var types = mutableSetOf<StringResource>()
            libraryManga.forEach {
                if (it !is LibraryMangaItem) return@forEach
                when (it.manga.manga.seriesType(sourceManager = sourceManager)) {
                    Manga.TYPE_MANHWA, Manga.TYPE_WEBTOON -> types.add(MR.strings.manhwa)
                    Manga.TYPE_MANHUA -> types.add(MR.strings.manhua)
                    Manga.TYPE_COMIC -> types.add(MR.strings.comic)
                }
                if (types.size == 3) return@forEach
            }
            val sortedTypes = arrayOf(MR.strings.manhwa, MR.strings.manhua, MR.strings.comic)
            types = types.sortedBy { sortedTypes.indexOf(it) }.toMutableSet()
            if (types.isNotEmpty()) {
                launchUI {
                    val mangaType = inflate(R.layout.filter_tag_group) as FilterTagGroup
                    mangaType.setup(
                        this@FilterBottomSheet,
                        MR.strings.manga,
                        *types.toTypedArray(),
                    )
                    this@FilterBottomSheet.mangaType = mangaType
                    reorderFilters()
                    reSortViews()
                }
            }
            withUIContext {
                mangaType?.setState(
                    when (preferences.filterMangaType().get()) {
                        Manga.TYPE_MANGA -> context.getString(MR.strings.manga)
                        Manga.TYPE_MANHUA -> context.getString(MR.strings.manhua)
                        Manga.TYPE_MANHWA -> context.getString(MR.strings.manhwa)
                        Manga.TYPE_COMIC -> context.getString(MR.strings.comic)
                        else -> ""
                    },
                )
                reorderFilters()
                reSortViews()
            }

            if (filterItems.contains(tracked)) {
                val loggedServices = Injekt.get<TrackManager>().services.filter { it.isLogged }
                if (loggedServices.size > 1) {
                    val serviceNames = loggedServices.map { context.getString(it.nameRes()) }
                    withUIContext {
                        trackers = inflate(R.layout.filter_tag_group) as FilterTagGroup
                        trackers?.setup(
                            this@FilterBottomSheet,
                            serviceNames.first(),
                            serviceNames.getOrNull(1),
                            serviceNames.getOrNull(2),
                            serviceNames.getOrNull(3),
                            serviceNames.getOrNull(4),
                        )
                        if (tracked?.isActivated == true) {
                            binding.filterLayout.addView(trackers)
                            filterItems.add(trackers!!)
                            trackers?.setState(FILTER_TRACKER)
                            reSortViews()
                        }
                    }
                }
            }
        }
    }

    private suspend fun setFilterStates() {
        withContext(Dispatchers.Main) {
            downloaded.setState(preferences.filterDownloaded())
            completed.setState(preferences.filterCompleted())
            bookmarked.setState(preferences.filterBookmarked())
            val unreadP = preferences.filterUnread().get()
            if (unreadP <= 2) {
                unread.state = unreadP - 1
            } else {
                unreadProgress.state = unreadP - 3
            }
            tracked?.setState(preferences.filterTracked())
            contentType.setState(preferences.filterContentType())
            reorderFilters()
            reSortViews()
        }
    }

    private fun reorderFilters() {
        val array = filterOrder.toCharArray().distinct()
        filterItems.clear()
        for (c in array) {
            mapOfFilters(c)?.let {
                filterItems.add(it)
            }
        }
        listOfNotNull(unreadProgress, unread, downloaded, completed, mangaType, bookmarked, tracked, contentType)
            .forEach {
                if (!filterItems.contains(it)) {
                    filterItems.add(it)
                }
            }
    }

    private fun addForClear(): Int {
        return if (clearButton.parent != null) 1 else 0
    }

    private fun mapOfFilters(char: Char): FilterTagGroup? {
        return when (Filters.filterOf(char)) {
            Filters.UnreadProgress -> unreadProgress
            Filters.Unread -> unread
            Filters.Downloaded -> downloaded
            Filters.Completed -> completed
            Filters.SeriesType -> mangaType
            Filters.Bookmarked -> bookmarked
            Filters.Tracked -> if (hasTracking) tracked else null
            Filters.ContentType -> contentType
            else -> null
        }
    }

    override fun onFilterClicked(view: FilterTagGroup, index: Int, updatePreference: Boolean) {
        if (updatePreference && controller?.isSubClass != true) {
            setFilterPreference(view, index)
            onGroupClicked(ACTION_FILTER)
        }
        val hasFilters = hasActiveFilters()
        if (tracked?.isActivated == true && trackers != null && trackers?.parent == null) {
            binding.filterLayout.addView(trackers, filterItems.indexOf(tracked!!) + 2)
            filterItems.add(filterItems.indexOf(tracked!!) + 1, trackers!!)
        } else if (tracked?.isActivated == false && trackers?.parent != null) {
            binding.filterLayout.removeView(trackers)
            trackers?.reset()
            FILTER_TRACKER = ""
            filterItems.remove(trackers!!)
        }
        if (hasFilters && clearButton.parent == null) {
            binding.filterLayout.addView(clearButton)
        } else if (!hasFilters && clearButton.parent != null) {
            binding.filterLayout.removeView(clearButton)
        }
    }

    private fun setFilterPreference(view: FilterTagGroup, index: Int) {
        when (view) {
            trackers -> {
                FILTER_TRACKER = view.nameOf(index) ?: ""
                null
            }
            unreadProgress -> {
                unread.reset()
                preferences.filterUnread().set(
                    when (index) {
                        in 0..1 -> index + 3
                        else -> 0
                    },
                )
                null
            }
            unread -> {
                unreadProgress.reset()
                preferences.filterUnread()
            }
            downloaded -> preferences.filterDownloaded()
            completed -> preferences.filterCompleted()
            bookmarked -> preferences.filterBookmarked()
            tracked -> preferences.filterTracked()
            mangaType -> {
                val newIndex = when (view.nameOf(index)) {
                    context.getString(MR.strings.manga) -> Manga.TYPE_MANGA
                    context.getString(MR.strings.manhua) -> Manga.TYPE_MANHUA
                    context.getString(MR.strings.manhwa) -> Manga.TYPE_MANHWA
                    context.getString(MR.strings.comic) -> Manga.TYPE_COMIC
                    else -> 0
                }
                preferences.filterMangaType().set(newIndex)
                null
            }
            contentType -> preferences.filterContentType()
            else -> null
        }?.set(index + 1)
    }

    private fun massUpdateFilters(views: List<FilterTagGroup>) {
        if (controller?.isSubClass != true) {
            var setUnread = false
            views.forEach { view ->
                val index = view.state
                if ((view == unreadProgress || view == unread) && !setUnread && view.isActivated) {
                    (if (view == unreadProgress) unread else unreadProgress).reset()
                    setUnread = true
                    setFilterPreference(view, index)
                } else if (!(view == unreadProgress || view == unread)) {
                    setFilterPreference(view, index)
                }
            }
            if (tracked?.isActivated == false && trackers?.parent != null) {
                binding.filterLayout.removeView(trackers)
                trackers?.reset()
                FILTER_TRACKER = ""
                filterItems.remove(trackers!!)
            }
            reSortViews()
            onGroupClicked(ACTION_FILTER)
        }
    }

    fun updateGroupTypeButton(groupType: Int) {
        binding.groupBy.setIconResource(LibraryGroup.groupTypeDrawableRes(groupType))
    }

    private fun clearFilters() {
        preferences.filterDownloaded().set(0)
        preferences.filterUnread().set(0)
        preferences.filterCompleted().set(0)
        preferences.filterBookmarked().set(0)
        preferences.filterTracked().set(0)
        preferences.filterMangaType().set(0)
        FILTER_TRACKER = ""

        val transition = androidx.transition.AutoTransition()
        transition.duration = 150
        androidx.transition.TransitionManager.beginDelayedTransition(binding.filterLayout, transition)
        reorderFilters()
        filterItems.forEach {
            it.reset()
        }
        trackers?.let {
            filterItems.remove(it)
        }
        reSortViews()
        onGroupClicked(ACTION_FILTER)
    }

    private fun reSortViews() {
        binding.filterLayout.removeAllViews()
        binding.filterLayout.addView(fullFilterButton)
        filterItems.filter { it.isActivated }.forEach {
            binding.filterLayout.addView(it)
        }
        filterItems.filterNot { it.isActivated }.forEach {
            binding.filterLayout.addView(it)
        }
        if (filterItems.any { it.isActivated }) {
            binding.filterLayout.addView(clearButton)
        }
        binding.filterScroll.scrollTo(0, 0)
    }

    companion object {
        const val ACTION_REFRESH = 0
        const val ACTION_FILTER = 1
        const val ACTION_HIDE_FILTER_TIP = 2
        const val ACTION_DISPLAY = 3
        const val ACTION_EXPAND_COLLAPSE_ALL = 4
        const val ACTION_GROUP_BY = 5
        const val ACTION_NEW_CATEGORY = 6

        private const val CATEGORY_TABS = 1
        private const val CATEGORY_LIST = 2

        const val STATE_IGNORE = 0
        const val STATE_INCLUDE = 1
        const val STATE_EXCLUDE = 2

        var FILTER_TRACKER = ""
    }

    enum class Filters(val value: Char, val stringRes: StringResource) {
        UnreadProgress('u', MR.strings.read_progress),
        Unread('r', MR.strings.unread),
        Downloaded('d', MR.strings.downloaded),
        Completed('c', MR.strings.status),
        SeriesType('m', MR.strings.series_type),
        Bookmarked('b', MR.strings.bookmarked),
        Tracked('t', MR.strings.tracking),
        ContentType('s', MR.strings.content_type)
        ;

        companion object {
            val DEFAULT_ORDER = listOf(
                UnreadProgress,
                Unread,
                Downloaded,
                Completed,
                SeriesType,
                Bookmarked,
                Tracked,
                ContentType,
            ).joinToString("") { it.value.toString() }

            fun filterOf(char: Char) = entries.find { it.value == char }
        }
    }
}
