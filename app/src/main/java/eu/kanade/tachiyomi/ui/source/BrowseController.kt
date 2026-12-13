package eu.kanade.tachiyomi.ui.source

import eu.kanade.tachiyomi.util.view.inkOverflowMenus
import eu.kanade.tachiyomi.data.preference.changesIn
import androidx.compose.ui.unit.dp
import karasu.presentation.browse.components.InkExtensionUpdates
import karasu.presentation.browse.components.InkRecentSearches
import eu.kanade.tachiyomi.ui.base.InkComposeHeaderItem
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.recyclerview.widget.GridLayoutManager
import eu.kanade.tachiyomi.util.view.isInkStyle
import android.app.Activity
import android.graphics.RectF
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.coordinatorlayout.widget.CoordinatorLayout
import android.graphics.drawable.GradientDrawable
import eu.kanade.tachiyomi.util.view.InkGooView
import com.google.android.material.math.MathUtils
import androidx.core.view.doOnLayout
import android.os.Build
import android.os.Parcelable
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.RoundedCorner
import android.view.View
import android.view.ViewTreeObserver
import android.view.ViewGroup
import androidx.activity.BackEventCompat
import androidx.appcompat.widget.SearchView
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnNextLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import androidx.recyclerview.widget.RecyclerView
import com.bluelinelabs.conductor.ControllerChangeHandler
import com.bluelinelabs.conductor.ControllerChangeType
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.snackbar.Snackbar
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.IFlexible
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.view.applyInkWordTabs
import eu.kanade.tachiyomi.util.view.setInkTabsChosen
import eu.kanade.tachiyomi.data.preference.PreferenceValues
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.databinding.BrowseControllerBinding
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.pkgName
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.base.controller.BaseLegacyController
import eu.kanade.tachiyomi.ui.extension.ExtensionFilterController
import eu.kanade.tachiyomi.ui.extension.details.ExtensionDetailsController
import eu.kanade.tachiyomi.ui.main.BottomSheetController
import eu.kanade.tachiyomi.ui.main.FloatingSearchInterface
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.main.RootSearchInterface
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsBrowseController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsSourcesController
import eu.kanade.tachiyomi.ui.source.browse.BrowseSourceController
import eu.kanade.tachiyomi.ui.source.globalsearch.GlobalSearchController
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getBottomGestureInsets
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.rootWindowInsetsCompat
import eu.kanade.tachiyomi.util.system.spToPx
import eu.kanade.tachiyomi.util.view.activityBinding
import eu.kanade.tachiyomi.util.view.checkHeightThen
import eu.kanade.tachiyomi.util.view.collapse
import eu.kanade.tachiyomi.util.view.expand
import eu.kanade.tachiyomi.util.view.isCollapsed
import eu.kanade.tachiyomi.util.view.isCompose
import eu.kanade.tachiyomi.util.view.isControllerVisible
import eu.kanade.tachiyomi.util.view.onAnimationsFinished
import eu.kanade.tachiyomi.util.view.scrollViewWith
import eu.kanade.tachiyomi.util.view.setAction
import eu.kanade.tachiyomi.util.view.setOnQueryTextChangeListener
import eu.kanade.tachiyomi.util.view.snack
import eu.kanade.tachiyomi.util.view.toolbarHeight
import eu.kanade.tachiyomi.util.view.updateGradiantBGRadius
import eu.kanade.tachiyomi.util.view.popupMenu
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import eu.kanade.tachiyomi.widget.LinearLayoutManagerAccurateOffset
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.parcelize.Parcelize
import uy.kohesive.injekt.injectLazy
import karasu.domain.base.BasePreferences
import karasu.domain.base.BasePreferences.ExtensionInstaller
import karasu.i18n.MR
import karasu.presentation.extension.repo.ExtensionRepoController
import karasu.util.lang.getString
import java.util.*
import kotlin.math.max

/**
 * This controller shows and manages the different catalogues enabled by the user.
 * This controller should only handle UI actions, IO actions should be done by [SourcePresenter]
 * [SourceAdapter.SourceListener] call function data on browse item click.
 */
class BrowseController :
    BaseLegacyController<BrowseControllerBinding>(),
    FlexibleAdapter.OnItemClickListener,
    SourceAdapter.SourceListener,
    RootSearchInterface,
    FloatingSearchInterface,
    BottomSheetController {

    private val basePreferences: BasePreferences by injectLazy()

    /**
     * Application preferences.
     */
    private val preferences: PreferencesHelper by injectLazy()

    /**
     * Adapter containing sources.
     */
    private var adapter: SourceAdapter? = null

    var extQuery = ""
        private set

    var headerHeight = 0

    var showingExtensions = false

    var snackbar: Snackbar? = null

    private var ogRadius = 0f
    private var deviceRadius = 0f to 0f
    private var lastScale = 1f

    override val mainRecycler: RecyclerView
        get() = binding.sourceRecycler

    /**
     * Called when controller is initialized.
     */
    init {
        setHasOptionsMenu(true)
    }

    override fun getTitle(): String? = view?.context?.getString(MR.strings.browse)

    override fun getSearchTitle(): String? {
        if (isInk) return view?.context?.getString(MR.strings.ink_browse_search_all)
        return searchTitle(view?.context?.getString(MR.strings.sources)?.lowercase(Locale.ROOT))
    }

    /** Sumi (design A): how many sources a search here goes through, at the end of the bar. */
    override fun getSearchCount(): String? {
        if (!isInk) return null
        val count = presenter.sources.count { it.id != LocalSource.ID }
        // The local source is not counted (a search here does not go through it), so with only
        // that one installed the bar read "0 sources" over a list showing a source. No count then.
        if (count == 0) return null
        return view?.context?.getString(MR.plurals.ink_sources_count, count, count)
    }

    val presenter = SourcePresenter(this)

    override fun createBinding(inflater: LayoutInflater) = BrowseControllerBinding.inflate(inflater)

    override fun onViewCreated(view: View) {
        super.onViewCreated(view)
        val isReturning = adapter != null
        adapter = SourceAdapter(this)
        // Create binding.sourceRecycler and set adapter.
        binding.sourceRecycler.layoutManager = if (isInk) {
            // Sumi (design A): sources as a three-column grid of tiles; headers and cards span it.
            GridLayoutManager(view.context, 3).apply {
                spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                    override fun getSpanSize(position: Int): Int =
                        if (adapter?.getItem(position) is SourceItem) 1 else 3
                }
            }
        } else {
            LinearLayoutManagerAccurateOffset(view.context)
        }
        if (isInk) {
            // With the tiles' own 5dp, they stand 16dp in, as the search field above them.
            binding.sourceRecycler.updatePaddingRelative(start = 11.dpToPx, end = 11.dpToPx)
            binding.sourceRecycler.clipToPadding = false
            preferences.extensionUpdatesCount().changesIn(viewScope) { refreshInkUpdates() }
            preferences.inkRecentSearches().changesIn(viewScope) { refreshInkUpdates() }
            // Each site's answer redraws only its tile's dot.
            SourceStatusChecker.statuses.drop(1).onEach {
                val adapter = adapter ?: return@onEach
                adapter.notifyItemRangeChanged(0, adapter.itemCount, SourceItem.STATUS_PAYLOAD)
            }.launchIn(viewScope)
        }

        binding.sourceRecycler.adapter = adapter
        binding.sourceRecycler.onAnimationsFinished {
            (activity as? MainActivity)?.splashState?.ready = true
        }
        adapter?.isSwipeEnabled = true
        adapter?.stateRestorationPolicy = RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
        scrollViewWith(
            binding.sourceRecycler,
            afterInsets = {
                headerHeight = binding.sourceRecycler.paddingTop
                binding.sourceRecycler.updatePaddingRelative(
                    bottom = (activityBinding?.bottomNav?.height ?: it.getBottomGestureInsets()) + 58.spToPx,
                )
                if (activityBinding?.bottomNav == null) {
                    setBottomPadding()
                }
                deviceRadius = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val wInsets = it.toWindowInsets()
                    val lCorner = wInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)
                    val rCorner = wInsets?.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)
                    (lCorner?.radius?.toFloat() ?: 0f) to (rCorner?.radius?.toFloat() ?: 0f)
                } else {
                    ogRadius to ogRadius
                }
            },
            onBottomNavUpdate = {
                setBottomPadding()
            },
        )
        if (!isReturning) {
            activityBinding?.appBar?.lockYPos = true
        }
        binding.sourceRecycler.post {
            if (!isBindingInitialized) return@post
            setBottomSheetTabs(if (binding.bottomSheet.root.sheetBehavior.isCollapsed()) 0f else 1f)
            binding.sourceRecycler.updatePaddingRelative(
                bottom = (activityBinding?.bottomNav?.height ?: 0) + 58.spToPx,
            )
            updateTitleAndMenu()
        }

        binding.bottomSheet.root.onCreate(this)
        if (isInk) setUpInkSheet()

        basePreferences.extensionInstaller().changes()
            .drop(1)
            .onEach {
                binding.bottomSheet.root.setCanInstallPrivately(it == ExtensionInstaller.PRIVATE)
            }
            .launchIn(viewScope)

        binding.bottomSheet.root.sheetBehavior?.isGestureInsetBottomIgnored = true

        binding.bottomSheet.root.sheetBehavior?.addBottomSheetCallback(
            object : BottomSheetBehavior
            .BottomSheetCallback() {
                override fun onSlide(bottomSheet: View, progress: Float) {
                    val oldShow = showingExtensions
                    showingExtensions = progress > 0.92f
                    if (oldShow != showingExtensions) {
                        updateTitleAndMenu()
                        (activity as? MainActivity)?.reEnableBackPressedCallBack()
                    }
                    binding.bottomSheet.root.apply {
                        if (lastScale != 1f && scaleY != 1f) {
                            val scaleProgress = ((1f - progress) * (1f - lastScale)) + lastScale
                            scaleX = scaleProgress
                            scaleY = scaleProgress
                            for (i in 0 until childCount) {
                                val childView = getChildAt(i)
                                childView.scaleY = scaleProgress
                            }
                        }
                    }
                    binding.bottomSheet.sheetToolbar.isVisible = true
                    setBottomSheetTabs(max(0f, progress))
                }

                override fun onStateChanged(p0: View, state: Int) {
                    if (state == BottomSheetBehavior.STATE_SETTLING) {
                        binding.bottomSheet.root.updatedNestedRecyclers()
                    } else if (state == BottomSheetBehavior.STATE_EXPANDED && binding.bottomSheet.root.isExpanding) {
                        binding.bottomSheet.root.updatedNestedRecyclers()
                        binding.bottomSheet.root.isExpanding = false
                    }

                    binding.bottomSheet.root.apply {
                        if ((
                            state == BottomSheetBehavior.STATE_COLLAPSED ||
                                state == BottomSheetBehavior.STATE_EXPANDED ||
                                state == BottomSheetBehavior.STATE_HIDDEN
                            ) &&
                            scaleY != 1f
                        ) {
                            scaleX = 1f
                            scaleY = 1f
                            pivotY = 0f
                            translationX = 0f
                            for (i in 0 until childCount) {
                                val childView = getChildAt(i)
                                childView.scaleY = 1f
                            }
                            lastScale = 1f
                        }
                    }

                    val extBottomSheet = binding.bottomSheet.root
                    if (state == BottomSheetBehavior.STATE_EXPANDED ||
                        state == BottomSheetBehavior.STATE_COLLAPSED
                    ) {
                        binding.bottomSheet.root.sheetBehavior?.isDraggable = true
                        showingExtensions = state == BottomSheetBehavior.STATE_EXPANDED
                        binding.bottomSheet.sheetToolbar.isVisible = showingExtensions
                        updateTitleAndMenu()
                        if (state == BottomSheetBehavior.STATE_EXPANDED) {
                            extBottomSheet.fetchOnlineExtensionsIfNeeded()
                        } else {
                            extBottomSheet.shouldCallApi = true
                        }
                    }

                    retainViewMode = if (state == BottomSheetBehavior.STATE_EXPANDED) {
                        RetainViewMode.RETAIN_DETACH
                    } else {
                        RetainViewMode.RELEASE_DETACH
                    }
                    binding.bottomSheet.sheetLayout.isClickable = state == BottomSheetBehavior.STATE_COLLAPSED
                    binding.bottomSheet.sheetLayout.isFocusable = state == BottomSheetBehavior.STATE_COLLAPSED
                    if (state == BottomSheetBehavior.STATE_COLLAPSED || state == BottomSheetBehavior.STATE_EXPANDED) {
                        setBottomSheetTabs(if (state == BottomSheetBehavior.STATE_COLLAPSED) 0f else 1f)
                    }
                }
            },
        )

        if (showingExtensions) {
            binding.bottomSheet.root.sheetBehavior?.expand()
        }
        ogRadius = view.resources.getDimension(R.dimen.rounded_radius)

        setSheetToolbar()
        presenter.inkLayout = isInk
        presenter.onCreate()
        if (presenter.sourceItems.isNotEmpty()) {
            setSources(presenter.sourceItems, presenter.lastUsedItem)
        } else {
            binding.sourceRecycler.checkHeightThen {
                binding.sourceRecycler.scrollToPosition(0)
            }
        }
    }

    private fun updateSheetMenu() {
        binding.bottomSheet.sheetToolbar.title =
            if (binding.bottomSheet.tabs.selectedTabPosition != 0) {
                binding.bottomSheet.root.currentSourceTitle
                    ?: view?.context?.getString(MR.strings.source_migration)
            } else {
                view?.context?.getString(MR.strings.extensions)
            }
        val onExtensionTab = binding.bottomSheet.tabs.selectedTabPosition == 0
        if (binding.bottomSheet.sheetToolbar.menu.findItem(if (onExtensionTab) R.id.action_search else R.id.action_migration_guide) != null) {
            return
        }
        val oldSearchView = binding.bottomSheet.sheetToolbar.menu.findItem(R.id.action_search)?.actionView as? SearchView
        oldSearchView?.setOnQueryTextListener(null)
        binding.bottomSheet.sheetToolbar.menu.clear()
        binding.bottomSheet.sheetToolbar.inkOverflowMenus()
        binding.bottomSheet.sheetToolbar.inflateMenu(
            if (binding.bottomSheet.tabs.selectedTabPosition == 0) {
                R.menu.extension_main
            } else {
                R.menu.migration_main
            },
        )

        val id = when (PreferenceValues.MigrationSourceOrder.fromPreference(preferences)) {
            PreferenceValues.MigrationSourceOrder.Alphabetically -> R.id.action_sort_alpha
            PreferenceValues.MigrationSourceOrder.MostEntries -> R.id.action_sort_largest
            PreferenceValues.MigrationSourceOrder.Obsolete -> R.id.action_sort_obsolete
        }
        binding.bottomSheet.sheetToolbar.menu.findItem(id)?.isChecked = true

        // Initialize search option.
        binding.bottomSheet.sheetToolbar.menu.findItem(R.id.action_search)?.let { searchItem ->
            val searchView = searchItem.actionView as SearchView

            // Change hint to show global search.
            searchView.queryHint = view?.context?.getString(MR.strings.search_extensions)
            if (extQuery.isNotEmpty()) {
                searchView.setOnQueryTextListener(null)
                searchItem.expandActionView()
                searchView.setQuery(extQuery, true)
                searchView.clearFocus()
            } else {
                searchItem.collapseActionView()
            }
            // Create query listener which opens the global search view.
            setOnQueryTextChangeListener(searchView) {
                extQuery = it ?: ""
                binding.bottomSheet.root.drawExtensions()
                true
            }
        }
    }

    private fun setSheetToolbar() {
        binding.bottomSheet.sheetToolbar.setOnMenuItemClickListener { item ->
            val sorting = when (item.itemId) {
                R.id.action_sort_alpha -> PreferenceValues.MigrationSourceOrder.Alphabetically
                R.id.action_sort_largest -> PreferenceValues.MigrationSourceOrder.MostEntries
                R.id.action_sort_obsolete -> PreferenceValues.MigrationSourceOrder.Obsolete
                else -> null
            }
            if (sorting != null) {
                preferences.migrationSourceOrder().set(sorting.value)
                binding.bottomSheet.root.presenter.refreshMigrations()
                item.isChecked = true
                return@setOnMenuItemClickListener true
            }
            when (item.itemId) {
                // Initialize option to open catalogue settings.
                R.id.action_filter -> {
                    router.pushController(ExtensionFilterController().withFadeTransaction())
                }
                R.id.action_migration_guide -> {
                    activity?.openInBrowser(HELP_URL)
                }
                R.id.action_sources_settings -> {
                    router.pushController(SettingsBrowseController().withFadeTransaction())
                }
                R.id.action_extension_repos_settings -> {
                    router.pushController(ExtensionRepoController().withFadeTransaction())
                }
            }
            return@setOnMenuItemClickListener true
        }
        binding.bottomSheet.sheetToolbar.setNavigationOnClickListener {
            binding.bottomSheet.root.sheetBehavior?.collapse()
        }
        updateSheetMenu()
    }

    fun updateTitleAndMenu() {
        if (isControllerVisible) {
            val activity = (activity as? MainActivity) ?: return
            activityBinding?.appBar?.isInvisible = showingExtensions
            (activity as? MainActivity)?.setStatusBarColorTransparent(showingExtensions)
            updateSheetMenu()
        }
    }

    private var inkSheetRect: GradientDrawable? = null
    private var inkGoo: InkGooView? = null
    private var inkProgress = 0f
    private val inkCard = RectF()
    private val inkLoc = IntArray(2)
    private val inkGooLoc = IntArray(2)

    /**
     * Sumi: collapsed, the extensions sheet is a small pill of tabs that wells up out of the bottom
     * pill on a liquid neck ([InkGooView]), with the page showing around both; it fills out into the
     * full sheet as it opens.
     */
    private fun setUpInkSheet() {
        val sheet = binding.bottomSheet
        val context = sheet.root.context
        val rect = (sheet.root.background?.mutate() as? GradientDrawable) ?: GradientDrawable().apply {
            setColor(context.getResourceColor(R.attr.colorPrimaryVariant))
        }
        inkSheetRect = rect
        sheet.root.background = rect
        // The layout's background tint would paint the whole sheet, its transparent parts included.
        sheet.root.backgroundTintList = null
        // A flat sheet: the shadow of its full rectangle would show around the floating pill.
        sheet.root.outlineProvider = null
        sheet.sheetLayout.background = null
        sheet.sheetLayout.backgroundTintList = null
        // Word tabs, no grey track or underline. Collapsed they are buttons, not a choice: a tap
        // opens that page, whose own tabs then show which one is chosen. So both words read the
        // same on the pill, in one face and size, and the choice (colour and the red dot inside
        // the sheet, under its word) only comes in as the sheet opens. A word that changed face
        // and size on a tap made the pill jump.
        sheet.tabs.applyInkWordTabs(scrollable = false, dotLift = 11.dpToPx, plain = true)
        sheet.tabs.setInkTabsChosen(0f)
        // Mincho runs wide: at the old size "Migração de fonte" was cut between the icons.
        sheet.toolbarTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 17f)

        val goo = InkGooView(context).apply {
            card = card@{
                if (!isBindingInitialized) return@card null
                val tabs = binding.bottomSheet.tabs
                if (!tabs.isLaidOut) return@card null
                tabs.getLocationOnScreen(inkLoc)
                getLocationOnScreen(inkGooLoc)
                val x = (inkLoc[0] - inkGooLoc[0]).toFloat()
                val y = (inkLoc[1] - inkGooLoc[1]).toFloat()
                inkCard.apply { set(x, y + INK_TABS_TOP.dpToPx, x + tabs.width, y + tabs.height - INK_TABS_CUT.dpToPx) }
            }
            presence = { if (isBindingInitialized) 1f - inkProgress.coerceIn(0f, 1f) else 0f }
            content = listOf(sheet.tabs)
        }
        inkGoo = goo
        // Between the page and the sheet: the sheet's tabs draw on the pill.
        binding.browseLayout.addView(goo, binding.browseLayout.indexOfChild(sheet.root), CoordinatorLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        sheet.root.doOnLayout { updateInkSheet(inkProgress) }
        sheet.root.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.viewTreeObserver.addOnPreDrawListener(inkPeekCheck)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    v.viewTreeObserver.removeOnPreDrawListener(inkPeekCheck)
                }
            },
        )
        if (sheet.root.isAttachedToWindow) sheet.root.viewTreeObserver.addOnPreDrawListener(inkPeekCheck)
    }

    /**
     * Round 14: the collapsed peek is set on events (a controller change, a resume, the bar moving),
     * and one order of them left it short: back from a source's error page, after its WebView
     * activity, the sheet sat 38px low, its pill sunk into the bar. Whatever the order, before each
     * frame the shut sheet's peek is checked against where the bar and the tabs are now, and set
     * again only when it differs, so it cannot loop.
     */
    private val inkPeekCheck = ViewTreeObserver.OnPreDrawListener {
        if (!isBindingInitialized || !isInk) return@OnPreDrawListener true
        val behavior = binding.bottomSheet.root.sheetBehavior ?: return@OnPreDrawListener true
        val tabs = binding.bottomSheet.tabs
        if (behavior.state != BottomSheetBehavior.STATE_COLLAPSED || !tabs.isLaidOut || !binding.bottomSheet.root.isLaidOut) {
            return@OnPreDrawListener true
        }
        val peek = inkPeek(sheetPadding())
        if (peek != behavior.peekHeight) {
            behavior.peekHeight = peek
            inkGoo?.postInvalidateOnAnimation()
        }
        true
    }

    /**
     * Sumi: the collapsed sheet's peek that seats the tabs pill on the bar, sunk [INK_TABS_SINK]
     * into it, the way the library's category drop sits: the ink then flares out to the bar on
     * both sides. It used to float about 20dp above the bar (10dp of extra peek, for a neck), and
     * a neck that long is drained, so its sides curved in under the pill, unlike the drop's.
     * Worked out from where the tabs are in the sheet, so a font scale or a taller tab row still
     * seats it; until the tabs are laid out, the old peek less that room.
     */
    private fun inkPeek(padding: Int): Int {
        val root = binding.bottomSheet.root
        val tabs = binding.bottomSheet.tabs
        if (!tabs.isLaidOut || !root.isLaidOut) {
            tabs.doOnLayout { if (isBindingInitialized) setBottomPadding() }
            return 56.spToPx + padding
        }
        tabs.getLocationInWindow(inkLoc)
        root.getLocationInWindow(inkGooLoc)
        val tabsBottom = inkLoc[1] - inkGooLoc[1] + tabs.height
        return padding + tabsBottom - INK_TABS_CUT.dpToPx - INK_TABS_SINK.dpToPx
    }

    private fun updateInkSheet(progress: Float) {
        inkGoo ?: return
        val sheet = binding.bottomSheet
        inkProgress = progress
        val open = progress.coerceIn(0f, 1f)
        val closed = 1f - open
        val side = (INK_TABS_SIDE.dpToPx * closed).toInt()
        sheet.sheetLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            if (marginStart != side || marginEnd != side) {
                marginStart = side
                marginEnd = side
            }
        }
        sheet.pill.alpha = 0f
        // The lists only show once the sheet opens: collapsed, the page must show around the tabs pill.
        sheet.pager.alpha = (open * 10f).coerceAtMost(1f)
        sheet.pager.isInvisible = open == 0f
        inkSheetRect?.apply {
            alpha = (open * 255).toInt()
            val r = MathUtils.lerp(ogRadius, deviceRadius.first, open)
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        inkGoo?.invalidate()
    }

    fun setBottomSheetTabs(progress: Float) {
        val bottomSheet = binding.bottomSheet.root
        val halfStepProgress = (max(0.5f, progress) - 0.5f) * 2
        binding.bottomSheet.tabs.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = (
                (
                    activityBinding?.appBar?.paddingTop
                        ?.minus(9f.dpToPx)
                        ?.plus(toolbarHeight ?: 0) ?: 0f
                    ) * halfStepProgress
                ).toInt()
        }
        // Sumi: the tabs are the ink pill itself, with no handle: this put the handle back under
        // the "Extensions" tab on every slide, after the ink sheet had hidden it.
        binding.bottomSheet.pill.alpha = if (isInk) 0f else (1 - progress) * 0.25f
        binding.bottomSheet.sheetToolbar.alpha = progress
        if (isControllerVisible) {
            activityBinding?.appBar?.alpha = (1 - progress * 3) + 0.5f
        }

        binding.bottomSheet.root.updateGradiantBGRadius(
            ogRadius,
            deviceRadius,
            progress,
            binding.bottomSheet.sheetLayout,
        )

        val selectedColor = ColorUtils.setAlphaComponent(
            bottomSheet.context.getResourceColor(R.attr.tabBarIconColor),
            (progress * 255).toInt(),
        )
        val unselectedColor = ColorUtils.setAlphaComponent(
            bottomSheet.context.getResourceColor(R.attr.actionBarTintColor),
            153,
        )
        binding.bottomSheet.pager.alpha = progress * 10
        if (isInk) {
            // Settled shut, the ink is shut: a late slide event (or a rounding one) can leave the
            // pill a few pixels wider than at rest after the sheet closed.
            val ink = if (bottomSheet.sheetBehavior.isCollapsed()) 0f else progress
            updateInkSheet(ink)
            // The choice shows only once the sheet is opening: on the pill both words are buttons.
            binding.bottomSheet.tabs.setInkTabsChosen(ink * 2f)
            return
        }
        binding.bottomSheet.tabs.setSelectedTabIndicatorColor(selectedColor)
        binding.bottomSheet.tabs.setTabTextColors(
            ColorUtils.blendARGB(
                bottomSheet.context.getResourceColor(R.attr.actionBarTintColor),
                unselectedColor,
                progress,
            ),
            ColorUtils.blendARGB(
                bottomSheet.context.getResourceColor(R.attr.actionBarTintColor),
                selectedColor,
                progress,
            ),
        )

        /*binding.bottomSheet.sheetLayout.backgroundTintList = ColorStateList.valueOf(
            ColorUtils.blendARGB(
                bottomSheet.context.getResourceColor(R.attr.colorPrimaryVariant),
                bottomSheet.context.getResourceColor(R.attr.colorSurface),
                progress
            )
        )*/
    }

    /** How far the bar and the gesture area reach up from the bottom: the sheet sits above it. */
    private fun sheetPadding(): Int {
        val bottomBar = activityBinding?.bottomNav
        val pad = bottomBar?.translationY?.minus(bottomBar.height) ?: 0f
        return max(
            (-pad).toInt(),
            view?.rootWindowInsetsCompat?.getBottomGestureInsets() ?: 0,
        )
    }

    private fun setBottomPadding() {
        val bottomBar = activityBinding?.bottomNav
        val pad = bottomBar?.translationY?.minus(bottomBar.height) ?: 0f
        val padding = sheetPadding()
        binding.bottomSheet.root.sheetBehavior?.peekHeight = if (isInk) inkPeek(padding) else 56.spToPx + padding
        if (isInk) binding.bottomSheet.root.post { if (isBindingInitialized) updateInkSheet(inkProgress) }
        binding.bottomSheet.root.extensionFrameLayout?.binding?.fastScroller?.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = -pad.toInt()
        }
        binding.bottomSheet.root.migrationFrameLayout?.binding?.fastScroller?.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = -pad.toInt()
        }
        binding.sourceRecycler.updatePaddingRelative(
            bottom = (
                activityBinding?.bottomNav?.height
                    ?: view?.rootWindowInsetsCompat?.getBottomGestureInsets() ?: 0
                ) + 58.spToPx,
        )
    }

    override fun showSheet() {
        if (!isBindingInitialized) return
        binding.bottomSheet.root.sheetBehavior?.expand()
    }

    override fun hideSheet() {
        if (!isBindingInitialized) return
        binding.bottomSheet.root.sheetBehavior?.collapse()
    }

    override fun toggleSheet() {
        if (!binding.bottomSheet.root.sheetBehavior.isCollapsed()) {
            binding.bottomSheet.root.sheetBehavior?.collapse()
        } else {
            binding.bottomSheet.root.sheetBehavior?.expand()
        }
    }

    override fun canStillGoBack(): Boolean = showingExtensions

    override fun handleOnBackStarted(backEvent: BackEventCompat) {
        if (showingExtensions && !binding.bottomSheet.root.canStillGoBack()) {
            binding.bottomSheet.root.sheetBehavior?.startBackProgress(backEvent)
        }
    }

    override fun handleOnBackProgressed(backEvent: BackEventCompat) {
        if (showingExtensions && !binding.bottomSheet.root.canStillGoBack()) {
            binding.bottomSheet.root.sheetBehavior?.updateBackProgress(backEvent)
        } else {
            super.handleOnBackProgressed(backEvent)
        }
    }

    override fun handleOnBackCancelled() {
        if (showingExtensions && !binding.bottomSheet.root.canStillGoBack()) {
            binding.bottomSheet.root.sheetBehavior?.cancelBackProgress()
        } else {
            super.handleOnBackCancelled()
        }
    }

    override fun handleBack(): Boolean {
        if (showingExtensions) {
            if (binding.bottomSheet.root.canGoBack()) {
                lastScale = binding.bottomSheet.root.scaleX
                binding.bottomSheet.root.sheetBehavior?.collapse()
            }
            return true
        }
        return false
    }

    override fun onDestroyView(view: View) {
        inkGoo = null
        inkSheetRect = null
        adapter = null
        snackbar?.dismiss()
        snackbar = null
        binding.bottomSheet.root.onDestroy()
        super.onDestroyView(view)
    }

    override fun onDestroy() {
        super.onDestroy()
        presenter.onDestroy()
    }

    override fun onChangeStarted(handler: ControllerChangeHandler, type: ControllerChangeType) {
        super.onChangeStarted(handler, type)
        if (!type.isPush) {
            binding.bottomSheet.root.updateExtTitle()
            binding.bottomSheet.root.presenter.refreshExtensions()
            presenter.updateSources()
            if (type.isEnter && isControllerVisible) {
                activityBinding?.appBar?.doOnNextLayout {
                    // The app bar outlives this controller's view.
                    if (!isBindingInitialized) return@doOnNextLayout
                    activityBinding?.appBar?.y = 0f
                    activityBinding?.appBar?.updateAppBarAfterY(binding.sourceRecycler)
                }
                updateSheetMenu()
            }
        }
        if (!type.isEnter) {
            binding.bottomSheet.root.canExpand = false
            activityBinding?.appBar?.alpha = 1f
            activityBinding?.appBar?.isInvisible = router.isCompose
            binding.bottomSheet.sheetToolbar.menu.findItem(R.id.action_search)?.let { searchItem ->
                val searchView = searchItem.actionView as SearchView
                searchView.clearFocus()
            }
        } else {
            binding.bottomSheet.root.presenter.refreshMigrations()
            updateTitleAndMenu()
        }
        setBottomPadding()
    }

    override fun onChangeEnded(handler: ControllerChangeHandler, type: ControllerChangeType) {
        super.onChangeEnded(handler, type)
        if (type.isEnter) {
            binding.bottomSheet.root.canExpand = true
            setBottomPadding()
            if (isInk) {
                updateInkSheet(inkProgress)
                if (inkProgress == 0f) inkGoo?.rise()
            }
            updateTitleAndMenu()
        }
    }

    override fun onActivityResumed(activity: Activity) {
        super.onActivityResumed(activity)
        if (!isBindingInitialized) return
        binding.bottomSheet.root.presenter.refreshExtensions()
        binding.bottomSheet.root.presenter.refreshMigrations()
        setBottomPadding()
        if (showingExtensions) {
            updateSheetMenu()
        }
    }

    override fun onItemClick(view: View, position: Int): Boolean {
        val item = adapter?.getItem(position) as? SourceItem ?: return false
        val source = item.source
        // Open the catalogue view.
        openCatalogue(source, BrowseSourceController(source))
        return false
    }

    fun hideCatalogue(position: Int) {
        val source = (adapter?.getItem(position) as? SourceItem)?.source ?: return
        val current = preferences.hiddenSources().get()
        preferences.hiddenSources().set(current + source.id.toString())

        presenter.updateSources()

        snackbar = view?.snack(MR.strings.source_hidden, Snackbar.LENGTH_INDEFINITE) {
            anchorView = binding.bottomSheet.root
            setAction(MR.strings.undo) {
                val newCurrent = preferences.hiddenSources().get()
                preferences.hiddenSources().set(newCurrent - source.id.toString())
                presenter.updateSources()
            }
        }
        (activity as? MainActivity)?.setUndoSnackBar(snackbar)
    }

    private fun pinCatalogue(source: Source, isPinned: Boolean) {
        val current = preferences.pinnedCatalogues().get()
        if (isPinned) {
            preferences.pinnedCatalogues().set(current - source.id.toString())
        } else {
            preferences.pinnedCatalogues().set(current + source.id.toString())
        }

        presenter.updateSources()
    }

    /**
     * Called when browse is clicked in [SourceAdapter]
     */
    override fun onPinClick(position: Int) {
        val item = adapter?.getItem(position) as? SourceItem ?: return
        val isPinned = item.isPinned ?: item.header?.code?.equals(SourcePresenter.PINNED_KEY)
            ?: false
        pinCatalogue(item.source, isPinned)
    }

    /**
     * Called when latest is clicked in [SourceAdapter]
     */
    override fun onLatestClick(position: Int) {
        val item = adapter?.getItem(position) as? SourceItem ?: return
        openCatalogue(item.source, BrowseSourceController(item.source, useLatest = true))
    }

    /**
     * Long-pressing a source offers its extension's settings and uninstall right from the list.
     * Local and stub sources have no package to act on, so they get no menu.
     */
    override fun onSourceLongClick(position: Int, view: View) {
        val source = (adapter?.getItem(position) as? SourceItem)?.source ?: return
        val pkgName = source.pkgName() ?: return
        view.popupMenu(
            items = listOf(
                0 to MR.strings.source_settings,
                1 to MR.strings.uninstall,
            ),
        ) {
            when (itemId) {
                0 -> router.pushController(ExtensionDetailsController(pkgName).withFadeTransaction())
                1 -> presenter.extensionManager.uninstallExtension(pkgName)
            }
        }
    }

    /**
     * Opens a catalogue with the given controller.
     */
    private fun openCatalogue(source: CatalogueSource, controller: BrowseSourceController) {
        if (!preferences.incognitoMode().get()) {
            preferences.lastUsedCatalogueSource().set(source.id)
            if (source !is LocalSource) {
                val list = preferences.lastUsedSources().get().toMutableSet()
                list.removeAll { it.startsWith("${source.id}:") }
                list.add("${source.id}:${Date().time}")
                val sortedList = list.filter { it.split(":").size == 2 }
                    .sortedByDescending { it.split(":").last().toLong() }
                preferences.lastUsedSources()
                    .set(sortedList.take(2).toSet())
            }
        }
        router.pushController(controller.withFadeTransaction())
    }

    override fun expandSearch() {
        if (showingExtensions) {
            binding.bottomSheet.root.sheetBehavior?.collapse()
        } else {
            activityBinding?.searchToolbar?.menu?.findItem(R.id.action_search)?.expandActionView()
        }
    }

    /**
     * Adds items to the options menu.
     *
     * @param menu menu containing options.
     * @param inflater used to load the menu xml.
     */
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        // Inflate menu
        inflater.inflate(R.menu.catalogue_main, menu)

        // Initialize search option.
        val searchView = activityBinding?.searchToolbar?.searchView

        // Change hint to show global search.
        activityBinding?.searchToolbar?.searchQueryHint = view?.context?.getString(MR.strings.global_search)

        // Create query listener which opens the global search view.
        setOnQueryTextChangeListener(searchView, true) {
            if (!it.isNullOrBlank()) performGlobalSearch(it)
            true
        }
    }

    private fun performGlobalSearch(query: String) {
        if (isInk) rememberSearch(query)
        router.pushController(GlobalSearchController(query).withFadeTransaction())
    }

    private val recentSearches: List<String>
        get() = preferences.inkRecentSearches().get().split('\n').filter { it.isNotBlank() }

    /** Keeps the newest searches first, each once, [MAX_RECENT_SEARCHES] at most. */
    private fun rememberSearch(query: String) {
        val trimmed = query.trim().replace('\n', ' ')
        if (trimmed.isEmpty()) return
        val list = (listOf(trimmed) + recentSearches.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(MAX_RECENT_SEARCHES)
        preferences.inkRecentSearches().set(list.joinToString("\n"))
    }

    private fun forgetSearch(query: String) {
        preferences.inkRecentSearches().set(recentSearches.filterNot { it == query }.joinToString("\n"))
    }

    /**
     * Called when an option menu item has been selected by the user.
     *
     * @param item The selected item.
     * @return True if this event has been consumed, false if it has not.
     */
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            // Initialize option to open catalogue settings.
            R.id.action_filter -> {
                router.pushController(SettingsSourcesController().withFadeTransaction())
            }
            R.id.action_migration_guide -> {
                activity?.openInBrowser(HELP_URL)
            }
            R.id.action_sources_settings -> {
                router.pushController(SettingsBrowseController().withFadeTransaction())
            }
            else -> return super.onOptionsItemSelected(item)
        }
        return true
    }

    /**
     * Called to update adapter containing sources.
     */
    fun setSources(sources: List<IFlexible<*>>, lastUsed: SourceItem?) {
        adapter?.updateDataSet(sources, false)
        setLastUsedSource(lastUsed)
        if (isInk) {
            SourceStatusChecker.check(presenter.sources)
            if (isControllerVisible) activityBinding?.searchToolbar?.countText = getSearchCount()
        }
        if (isControllerVisible) {
            activityBinding?.appBar?.lockYPos = false
        }
    }

    /**
     * Called to set the last used catalogue at the top of the view.
     */
    // Read each time: the controller outlives a theme change, its views do not.
    private val isInk: Boolean get() = activity?.isInkStyle() == true

    private var inkUpdateCount by mutableIntStateOf(0)
    private var inkUpdateNames by mutableStateOf<List<String>>(emptyList())
    private var inkRecent by mutableStateOf<List<String>>(emptyList())

    /** Sumi (design A): extensions waiting for an update, as a card above the sources. */
    private val inkUpdatesCard by lazy {
        InkComposeHeaderItem(-400) {
            InkExtensionUpdates(
                count = inkUpdateCount,
                names = inkUpdateNames,
                onOpen = { showSheet() },
                onUpdate = {
                    // The list opens too, so the downloads can be followed there.
                    showSheet()
                    binding.bottomSheet.root.updateAllFromCard()
                },
                // The list is padded 15dp for the tiles; 5dp more keeps the screen's 20dp.
                horizontalInset = 5.dp,
            )
        }
    }

    /** Sumi (design A): the last searches across all sources, right under the search bar. */
    private val inkRecentCard by lazy {
        InkComposeHeaderItem(-401) {
            InkRecentSearches(
                queries = inkRecent,
                onSearch = { performGlobalSearch(it) },
                onRemove = { forgetSearch(it) },
                horizontalInset = 5.dp,
            )
        }
    }

    fun setLastUsedSource(item: SourceItem?) {
        adapter?.removeAllScrollableHeaders()
        // Added bottom-up: the recommendations sit right under "last used", above the languages.
        val windows = listOfNotNull(presenter.recommendationItem, presenter.releasesItem)
        if (windows.isNotEmpty()) {
            windows.asReversed().forEach { adapter?.addScrollableHeader(it) }
            adapter?.addScrollableHeader(LangItem(SourcePresenter.RECOMMENDATIONS_KEY))
        }
        if (item != null) {
            adapter?.addScrollableHeader(item)
            adapter?.addScrollableHeader(LangItem(SourcePresenter.LAST_USED_KEY))
        }
        refreshInkUpdates()
    }

    /**
     * Sumi (design A): the recent searches, then the extension-updates card, sit above the rest,
     * each only while it has something to show. Headers go in at the top, so both are taken out
     * and put back in order whenever either comes or goes.
     */
    private fun refreshInkUpdates() {
        if (!isInk) return
        val adapter = adapter ?: return
        inkUpdateCount = preferences.extensionUpdatesCount().get()
        inkUpdateNames = presenter.extensionManager.installedExtensionsFlow.value
            .filter { it.hasUpdate }.map { it.name }
        inkRecent = recentSearches
        val wantUpdates = inkUpdateCount > 0
        val wantRecent = inkRecent.isNotEmpty()
        val hasUpdates = adapter.scrollableHeaders.contains(inkUpdatesCard)
        val hasRecent = adapter.scrollableHeaders.contains(inkRecentCard)
        if (wantUpdates == hasUpdates && wantRecent == hasRecent) return
        if (hasUpdates) adapter.removeScrollableHeader(inkUpdatesCard)
        if (hasRecent) adapter.removeScrollableHeader(inkRecentCard)
        if (wantUpdates) adapter.addScrollableHeader(inkUpdatesCard)
        if (wantRecent) adapter.addScrollableHeader(inkRecentCard)
    }

    @Parcelize
    data class SmartSearchConfig(val origTitle: String, val origMangaId: Long) : Parcelable

    companion object {
        const val HELP_URL = "https://tachiyomi.org/docs/guides/source-migration"

        /** Sumi: how far in from each side the collapsed tabs pill sits, in dp. */
        private const val INK_TABS_SIDE = 84

        /** Sumi: how far below the top of the tab row the collapsed pill starts, in dp. */
        private const val INK_TABS_TOP = 6

        /** Sumi: how far above the bottom of the tab row the collapsed pill ends, in dp. */
        private const val INK_TABS_CUT = 8

        /** Sumi: how far the collapsed pill sinks into the bar, as the library's drop does, in dp. */
        private const val INK_TABS_SINK = 2

        /** Sumi: how many recent searches the row under the search bar keeps. */
        private const val MAX_RECENT_SEARCHES = 8
    }
}
