package eu.kanade.tachiyomi.data.preference

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.core.preference.PreferenceStore
import eu.kanade.tachiyomi.core.preference.getEnum
import eu.kanade.tachiyomi.core.storage.preference.asDateFormat
import eu.kanade.tachiyomi.data.updater.AppDownloadInstallJob
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.extension.model.InstalledExtensionsOrder
import eu.kanade.tachiyomi.ui.library.LibraryItem
import eu.kanade.tachiyomi.ui.library.filter.FilterBottomSheet
import eu.kanade.tachiyomi.ui.reader.settings.OrientationType
import eu.kanade.tachiyomi.ui.reader.settings.PageLayout
import eu.kanade.tachiyomi.ui.reader.settings.ReaderBottomButton
import eu.kanade.tachiyomi.ui.reader.settings.ReadingModeType
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import eu.kanade.tachiyomi.ui.recents.RecentsPresenter
import eu.kanade.tachiyomi.util.system.Themes
import java.text.DateFormat
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import eu.kanade.tachiyomi.data.preference.PreferenceKeys as Keys
import eu.kanade.tachiyomi.data.preference.PreferenceValues as Values

fun <T> Preference<T>.changesIn(scope: CoroutineScope, block: (value: T) -> Unit): Job {
    block(get())
    return changes()
        .onEach { block(it) }
        .launchIn(scope)
}

fun Preference<Boolean>.toggle() = set(!get())

operator fun <T> Preference<Set<T>>.plusAssign(item: T) {
    set(get() + item)
}

operator fun <T> Preference<Set<T>>.minusAssign(item: T) {
    set(get() - item)
}

operator fun <T> Preference<Set<T>>.plusAssign(item: Collection<T>) {
    set(get() + item)
}

operator fun <T> Preference<Set<T>>.minusAssign(item: Collection<T>) {
    set(get() - item)
}

class PreferencesHelper(val context: Context, val preferenceStore: PreferenceStore) {

    fun getInt(key: String, default: Int) = preferenceStore.getInt(key, default)
    fun getStringPref(key: String, default: String = "") = preferenceStore.getString(key, default)
    fun getStringSet(key: String, default: Set<String>) = preferenceStore.getStringSet(key, default)

    fun startingTab() = preferenceStore.getInt(Keys.startingTab, 0)
    fun backReturnsToStart() = preferenceStore.getBoolean(Keys.backToStart, true)

    fun hasShownNotifPermission() = preferenceStore.getBoolean("has_shown_notification_permission", false)

    fun hasDeniedA11FilePermission() = preferenceStore.getBoolean(Keys.deniedA11FilePermission, false)

    fun nightMode() = preferenceStore.getInt(Keys.nightMode, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    fun themeDarkAmoled() = preferenceStore.getBoolean(Keys.themeDarkAmoled, false)

    /** The new look (ink, design A) on top of the colour theme; off keeps the old Material look. */
    fun inkLook() = preferenceStore.getBoolean(Keys.inkLook, true)

    fun lightTheme() = preferenceStore.getEnum(Keys.lightTheme, Themes.SUMI)
    fun darkTheme() = preferenceStore.getEnum(Keys.darkTheme, Themes.SUMI)

    fun pageTransitions() = preferenceStore.getBoolean(Keys.enableTransitions, true)

    fun doubleTapAnimSpeed() = preferenceStore.getInt(Keys.doubleTapAnimationSpeed, 500)

    fun showPageNumber() = preferenceStore.getBoolean(Keys.showPageNumber, true)

    fun fullscreen() = preferenceStore.getBoolean(Keys.fullscreen, true)

    fun keepScreenOn() = preferenceStore.getBoolean(Keys.keepScreenOn, true)

    fun customBrightness() = preferenceStore.getBoolean(Keys.customBrightness, false)

    fun customBrightnessValue() = preferenceStore.getInt(Keys.customBrightnessValue, 0)

    fun colorFilter() = preferenceStore.getBoolean(Keys.colorFilter, false)

    fun colorFilterValue() = preferenceStore.getInt(Keys.colorFilterValue, 0)

    fun colorFilterMode() = preferenceStore.getInt(Keys.colorFilterMode, 0)

    fun defaultReadingMode() = preferenceStore.getInt(Keys.defaultReadingMode, ReadingModeType.RIGHT_TO_LEFT.flagValue)

    fun defaultOrientationType() = preferenceStore.getInt(Keys.defaultOrientationType, OrientationType.FREE.flagValue)

    fun imageScaleType() = preferenceStore.getInt(Keys.imageScaleType, 1)

    fun zoomStart() = preferenceStore.getInt(Keys.zoomStart, 1)

    fun readerTheme() = preferenceStore.getInt(Keys.readerTheme, 2)

    fun cropBorders() = preferenceStore.getBoolean(Keys.cropBorders, false)

    fun cropBordersWebtoon() = preferenceStore.getBoolean(Keys.cropBordersWebtoon, false)

    fun navigateToPan() = preferenceStore.getBoolean("navigate_pan", true)

    fun landscapeZoom() = preferenceStore.getBoolean("landscape_zoom", false)

    fun grayscale() = preferenceStore.getBoolean("pref_grayscale", false)

    fun invertedColors() = preferenceStore.getBoolean("pref_inverted_colors", false)

    fun webtoonSidePadding() = preferenceStore.getInt(Keys.webtoonSidePadding, 0)

    fun webtoonEnableZoomOut() = preferenceStore.getBoolean(Keys.webtoonEnableZoomOut, false)

    fun readWithLongTap() = preferenceStore.getBoolean(Keys.readWithLongTap, true)

    fun readWithVolumeKeys() = preferenceStore.getBoolean(Keys.readWithVolumeKeys, false)

    fun readWithVolumeKeysInverted() = preferenceStore.getBoolean(Keys.readWithVolumeKeysInverted, false)

    fun navigationModePager() = preferenceStore.getInt(Keys.navigationModePager, 0)

    fun navigationModeWebtoon() = preferenceStore.getInt(Keys.navigationModeWebtoon, 0)

    fun pagerNavInverted() = preferenceStore.getEnum(Keys.pagerNavInverted, ViewerNavigation.TappingInvertMode.NONE)

    fun webtoonNavInverted() = preferenceStore.getEnum(Keys.webtoonNavInverted, ViewerNavigation.TappingInvertMode.NONE)

    fun pageLayout() = preferenceStore.getInt(Keys.pageLayout, PageLayout.AUTOMATIC.value)

    fun automaticSplitsPage() = preferenceStore.getBoolean(Keys.automaticSplitsPage, false)

    fun invertDoublePages() = preferenceStore.getBoolean(Keys.invertDoublePages, false)

    fun webtoonPageLayout() = preferenceStore.getInt(Keys.webtoonPageLayout, PageLayout.SINGLE_PAGE.value)

    fun webtoonReaderHideThreshold() = preferenceStore.getEnum("reader_hide_threshold", Values.ReaderHideThreshold.LOW)

    fun webtoonInvertDoublePages() = preferenceStore.getBoolean(Keys.webtoonInvertDoublePages, false)

    fun readerBottomButtons() = preferenceStore.getStringSet(
        Keys.readerBottomButtons,
        ReaderBottomButton.BUTTONS_DEFAULTS,
    )

    fun showNavigationOverlayNewUser() = preferenceStore.getBoolean(Keys.showNavigationOverlayNewUser, true)

    fun showNavigationOverlayNewUserWebtoon() = preferenceStore.getBoolean(Keys.showNavigationOverlayNewUserWebtoon, true)

    fun preloadSize() = preferenceStore.getInt(Keys.preloadSize, 6)

    fun autoUpdateTrack() = preferenceStore.getBoolean(Keys.autoUpdateTrack, true)

    fun trackMarkedAsRead() = preferenceStore.getBoolean(Keys.trackMarkedAsRead, false)

    fun trackingsToAddOnline() = preferenceStore.getStringSet(Keys.trackingsToAddOnline, emptySet())

    // TODO: SourcePref
    fun lastUsedCatalogueSource() = preferenceStore.getLong(Keys.lastUsedCatalogueSource, -1)

    fun lastUsedCategory() = preferenceStore.getInt(Keys.lastUsedCategory, 0)

    // TODO: SourcePref
    fun lastUsedSources() = preferenceStore.getStringSet("last_used_sources", emptySet())

    fun lastVersionCode() = preferenceStore.getInt("last_version_code", 0)

    fun browseAsList() = preferenceStore.getBoolean(Keys.catalogueAsList, false)

    // TODO: SourcePref
    fun enabledLanguages() = preferenceStore.getStringSet(
        Keys.enabledLanguages,
        setOfNotNull("all", "en", Locale.getDefault().language.takeIf { !it.startsWith("en") }),
    )

    /** Extension list groups the user rolled up, by header name. */
    fun collapsedExtensionGroups() = preferenceStore.getStringSet("collapsed_extension_groups", emptySet())

    // TODO: SourcePref
    fun sourceSorting() = preferenceStore.getInt(Keys.sourcesSort, 0)

    fun anilistScoreType() = preferenceStore.getString("anilist_score_type", "POINT_10")

    fun dateFormatRaw() = preferenceStore.getString(Keys.dateFormat, "")

    @Deprecated("Use dateFormatRaw().get().asDateFormat() instead")
    fun dateFormat(format: String = dateFormatRaw().get()): DateFormat = format.asDateFormat()

    fun appLanguage() = preferenceStore.getString("app_language", "")

    fun downloadOnlyOverWifi() = preferenceStore.getBoolean(Keys.downloadOnlyOverWifi, true)

    fun folderPerManga() = preferenceStore.getBoolean("create_folder_per_manga", false)

    fun librarySearchSuggestion() = preferenceStore.getString(Keys.librarySearchSuggestion, "")

    fun showLibrarySearchSuggestions() = preferenceStore.getBoolean(Keys.showLibrarySearchSuggestions, false)

    fun lastLibrarySuggestion() = preferenceStore.getLong("last_library_suggestion", 0L)

    /**
     * How many of the last read chapters stay downloaded; older read ones are deleted on finishing
     * a chapter (see ReaderViewModel.deleteChapterIfNeeded). -1 never. Keeps two by default.
     */
    fun removeAfterReadSlots() = preferenceStore.getInt(Keys.removeAfterReadSlots, 2)

    fun removeAfterMarkedAsRead() = preferenceStore.getBoolean(Keys.removeAfterMarkedAsRead, false)

    fun libraryUpdateInterval() = preferenceStore.getInt(Keys.libraryUpdateInterval, 24)

    fun libraryUpdateLastTimestamp() = preferenceStore.getLong("library_update_last_timestamp", 0L)

    fun libraryUpdateDeviceRestriction() = preferenceStore.getStringSet("library_update_restriction", setOf(DEVICE_ONLY_ON_WIFI))

    /** Let the scheduled update skip manga that are not due yet. Manual updates always ask. */
    fun smartLibraryUpdates() = preferenceStore.getBoolean("smart_library_updates", true)

    /** How often to look for manga whose release window is open, in hours. 0 disables it. */
    fun releaseWatchInterval() = preferenceStore.getInt("release_watch_interval", 3)

    /**
     * Hour of the day to post the summary of what releases today. Negative disables it.
     *
     * Off by default: a notification nobody asked for is one the user meets by being interrupted.
     * Midnight is a valid hour, which is why "off" is -1 rather than the 0 used elsewhere.
     */
    fun releaseDigestHour() = preferenceStore.getInt("release_digest_hour", -1)

    /**
     * Days an entry stays on today after missing its window before the calendar rolls it on to
     * the next cycle. Short for readers who want the calendar to reflect the source's actual
     * pace, long for those who would rather keep a late chapter in sight.
     */
    fun releaseMissGraceDays() = preferenceStore.getInt("release_miss_grace_days", 3)

    /**
     * Categories the release schedule covers: what the calendar lists, what gets the extra
     * in-window checks, and what the scheduled update is allowed to skip. Empty means all of
     * them. Anything outside keeps the plain behaviour of being checked on every scheduled run.
     */
    fun releaseScheduleCategories() = preferenceStore.getStringSet("release_schedule_categories", emptySet())

    /** Calendar as a month grid rather than the list of days. */
    fun releaseCalendarMonthView() = preferenceStore.getBoolean("release_calendar_month_view", false)

    /** Calendar, widget and digest leave out entries the reader is behind on. */
    fun releaseCalendarOnlyCaughtUp() = preferenceStore.getBoolean("release_calendar_only_caught_up", false)

    /** The estimator whose output the stored estimates came from; a newer one recalculates once. */
    fun releaseEstimateVersion() = preferenceStore.getInt(Preference.appStateKey("release_estimate_version"), 0)

    /** JSON object of chapter id to how far into its last read page the reader was (0..1). */
    fun readerPageOffsets() = preferenceStore.getString("reader_page_offsets", "{}")

    /** JSON object of manga id to how many new chapters it takes to be notified. */
    fun notifyThresholds() = preferenceStore.getString(Preference.appStateKey("notify_thresholds"), "{}")

    /** JSON object of manga id to error message, from the last chapter update run. */
    fun lastUpdateErrors() = preferenceStore.getString(Preference.appStateKey("last_update_errors"), "{}")

    /** Hour of the day the recommendations are rebuilt, or -1 for never. */
    fun recommendationHour() = preferenceStore.getInt("recommendation_hour", 3)

    /** Library categories the taste profile is learned from. Empty means the whole library. */
    fun recommendationCategories() = preferenceStore.getStringSet("recommendation_categories", emptySet())

    /** How many recommendations to build up to. Bigger takes more nights; the job resumes itself. */
    fun recommendationTarget() = preferenceStore.getInt("recommendation_target", 150)

    /** How far back a series may have started to count as a recent start in the catalogue pass. */
    fun recommendationRecentYears() = preferenceStore.getInt("recommendation_recent_years", 3)

    /** Days between rebuilds. */
    fun recommendationIntervalDays() = preferenceStore.getInt("recommendation_interval_days", 15)

    fun recommendationOnlyOnWifi() = preferenceStore.getBoolean("recommendation_only_on_wifi", true)

    /** How many series the releases list holds, most popular first: AniList pages of fifty. */
    fun releasesCount() = preferenceStore.getInt("releases_count", 100)

    /** Days before the releases list is fetched again when the window opens. */
    fun releasesIntervalDays() = preferenceStore.getInt("releases_interval_days", 7)

    /** Whether the releases window opens with "Hide what is in my library" already on. */
    fun releasesHideLibrary() = preferenceStore.getBoolean("releases_hide_library", false)

    /** JSON object of lowercase canonical tag to the name of the group the reader merged it into. */
    fun recommendationTagMerges() = preferenceStore.getString("recommendation_tag_merges", "{}")

    /** JSON list of the reader's verdicts on recommendations. A preference so it is backed up. */
    fun recommendationFeedback() = preferenceStore.getString("recommendation_feedback", "[]")

    /** JSON object of manga id to what its trackers know (tags, other names). Backed up with the rest. */
    fun recommendationTrackerExtras() = preferenceStore.getString("recommendation_tracker_extras", "{}")

    /** Tags the reader struck from the profile for good: things a source called a genre that are not one. */
    /** `mangaId:count` pairs the reader already waved "the source is behind" away for. */
    fun sourceBehindDismissed() = preferenceStore.getStringSet("source_behind_dismissed", emptySet())

    fun recommendationBannedTags() = preferenceStore.getStringSet("recommendation_banned_tags", emptySet())

    /** JSON object of tag to weight (-1..1): the reader's overrides on the learned taste profile. */
    fun recommendationTagWeights() = preferenceStore.getString("recommendation_tag_weights", "{}")

    fun libraryUpdateMangaRestriction() = preferenceStore.getStringSet("library_update_manga_restriction", setOf(MANGA_HAS_UNREAD, MANGA_NON_COMPLETED, MANGA_NON_READ))

    fun libraryUpdateCategories() = preferenceStore.getStringSet("library_update_categories", emptySet())
    fun libraryUpdateCategoriesExclude() = preferenceStore.getStringSet("library_update_categories_exclude", emptySet())

    fun libraryLayout() = preferenceStore.getInt(Keys.libraryLayout, LibraryItem.LAYOUT_COMFORTABLE_GRID)

    fun gridSize() = preferenceStore.getFloat(Keys.gridSize, 1f)

    fun downloadBadge() = preferenceStore.getBoolean(Keys.downloadBadge, false)

    fun languageBadge() = preferenceStore.getBoolean(Keys.languageBadge, false)

    fun filterDownloaded() = preferenceStore.getInt(Keys.filterDownloaded, 0)

    fun filterUnread() = preferenceStore.getInt(Keys.filterUnread, 0)

    fun filterCompleted() = preferenceStore.getInt(Keys.filterCompleted, 0)

    fun filterBookmarked() = preferenceStore.getInt("pref_filter_bookmarked_key", 0)

    fun filterTracked() = preferenceStore.getInt(Keys.filterTracked, 0)

    fun filterMangaType() = preferenceStore.getInt(Keys.filterMangaType, 0)

    fun filterContentType() = preferenceStore.getInt("pref_filter_content_type_key", 0)

    fun showEmptyCategoriesWhileFiltering() = preferenceStore.getBoolean(Keys.showEmptyCategoriesFiltering, false)

    fun librarySortingMode() = preferenceStore.getInt("library_sorting_mode", 0)

    fun librarySortingAscending() = preferenceStore.getBoolean("library_sorting_ascending", true)

    fun automaticExtUpdates() = preferenceStore.getBoolean(Keys.automaticExtUpdates, true)

    // TODO: SourcePref
    fun installedExtensionsOrder() = preferenceStore.getInt(Keys.installedExtensionsOrder, InstalledExtensionsOrder.Name.value)

    // TODO: SourcePref
    fun migrationSourceOrder() = preferenceStore.getInt("migration_source_order", Values.MigrationSourceOrder.Alphabetically.value)

    fun collapsedCategories() = preferenceStore.getStringSet("collapsed_categories", mutableSetOf())

    fun collapsedDynamicCategories() = preferenceStore.getStringSet("collapsed_dynamic_categories", mutableSetOf())

    fun collapsedDynamicAtBottom() = preferenceStore.getBoolean("collapsed_dynamic_at_bottom", false)

    // TODO: SourcePref
    fun hiddenSources() = preferenceStore.getStringSet("hidden_catalogues", mutableSetOf())

    // TODO: SourcePref
    fun pinnedCatalogues() = preferenceStore.getStringSet("pinned_catalogues", mutableSetOf())

    fun saveChaptersAsCBZ() = preferenceStore.getBoolean("save_chapter_as_cbz", true)

    fun splitTallImages() = preferenceStore.getBoolean("split_tall_images", true)

    fun downloadNewChapters() = preferenceStore.getBoolean(Keys.downloadNew, false)

    fun downloadNewChaptersInCategories() = preferenceStore.getStringSet("download_new_categories", emptySet())
    fun excludeCategoriesInDownloadNew() = preferenceStore.getStringSet("download_new_categories_exclude", emptySet())

    fun autoDownloadWhileReading() = preferenceStore.getInt("auto_download_while_reading", 0)

    fun defaultCategory() = preferenceStore.getInt(Keys.defaultCategory, -2)

    fun skipRead() = preferenceStore.getBoolean(Keys.skipRead, false)

    fun skipFiltered() = preferenceStore.getBoolean(Keys.skipFiltered, true)

    fun skipDupe() = preferenceStore.getBoolean("skip_dupe", false)

    fun lockAfter() = preferenceStore.getInt(Keys.lockAfter, 0)

    fun lastUnlock() = preferenceStore.getLong(Keys.lastUnlock, 0)

    fun secureScreen() = preferenceStore.getEnum("secure_screen_v2", Values.SecureScreenMode.INCOGNITO)

    fun hideNotificationContent() = preferenceStore.getBoolean(Keys.hideNotificationContent, false)

    fun removeArticles() = preferenceStore.getBoolean(Keys.removeArticles, false)

    fun migrateFlags() = preferenceStore.getInt("migrate_flags", Int.MAX_VALUE)

    // using string instead of set so it is ordered
    // TODO: SourcePref
    fun migrationSources() = preferenceStore.getString("migrate_sources", "")

    fun skipPreMigration() = preferenceStore.getBoolean(Keys.skipPreMigration, false)

    /** Hour of day the unattended migration pass runs, or -1 for off. */
    fun autoMigrateHour() = preferenceStore.getInt("auto_migrate_hour", -1)

    /**
     * Day of week for the pass, as [java.time.DayOfWeek.getValue] (1 = Monday), or -1 for daily.
     *
     * A weekly slot is the sane default for this: a source that vanished is still gone tomorrow,
     * and every run costs a search against every candidate source for every stranded entry.
     */
    fun autoMigrateDay() = preferenceStore.getInt("auto_migrate_day", -1)

    /**
     * Languages to look for a replacement in, as source lang codes.
     *
     * Two ordered slots rather than a set: a hit in the primary language wins over an equally
     * good one in the secondary, and a set could not say which was which. Empty secondary just
     * means only the primary is searched.
     */
    fun autoMigratePrimaryLang() = preferenceStore.getString("auto_migrate_lang_primary", "")

    fun autoMigrateSecondaryLang() = preferenceStore.getString("auto_migrate_lang_secondary", "")

    /**
     * Targets the pass found but would not apply on its own, as `mangaId:candidateMangaId` pairs.
     *
     * A preference rather than a table because it is a handful of ids that exist only until the
     * review screen is opened, and a schema migration is a lot of ceremony for that.
     * ponytail: move to its own table if this ever needs to survive more than the next review.
     */
    fun autoMigratePending() = preferenceStore.getString("auto_migrate_pending", "")

    fun defaultMangaOrder() = preferenceStore.getString("default_manga_order", "")

    fun refreshCoversToo() = preferenceStore.getBoolean(Keys.refreshCoversToo, true)

    // TODO: SourcePref
    fun extensionUpdatesCount() = preferenceStore.getInt("ext_updates_count", 0)

    /** Sumi browse: the last global searches, newest first, one per line. */
    fun inkRecentSearches() = preferenceStore.getString("ink_recent_global_searches", "")

    /** Navegar's status dots: each source's last status and when it was measured (app state). */
    fun sourceStatuses() = preferenceStore.getString(Preference.appStateKey("source_statuses"), "")

    fun showUpdatedTime() = preferenceStore.getBoolean(Keys.showUpdatedTime, false)

    fun sortFetchedTime() = preferenceStore.getBoolean("sort_fetched_time", false)

    fun collapseGroupedUpdates() = preferenceStore.getBoolean("group_chapters_updates", false)

    fun groupChaptersHistory() = preferenceStore.getEnum("group_chapters_history_type", RecentsPresenter.GroupType.ByWeek)

    fun collapseGroupedHistory() = preferenceStore.getBoolean("collapse_group_history", true)

    fun lastExtCheck() = preferenceStore.getLong("last_ext_check", 0)

    fun lastAppCheck() = preferenceStore.getLong("last_app_check", 0)

    fun checkForBetas() = preferenceStore.getBoolean("check_for_betas", BuildConfig.BETA)

    fun unreadBadgeType() = preferenceStore.getInt("unread_badge_type", 2)

    fun categoryNumberOfItems() = preferenceStore.getBoolean(Keys.categoryNumberOfItems, false)

    fun hideStartReadingButton() = preferenceStore.getBoolean("hide_reading_button", false)

    fun alwaysShowChapterTransition() = preferenceStore.getBoolean(Keys.alwaysShowChapterTransition, true)

    fun deleteRemovedChapters() = preferenceStore.getInt(Keys.deleteRemovedChapters, 0)

    fun removeBookmarkedChapters() = preferenceStore.getBoolean("pref_remove_bookmarked", false)

    /** Downloaded chapters read more than this many days ago are deleted; 0 never. See CleanOldDownloads. */
    fun removeReadOlderThanDays() = preferenceStore.getInt("remove_read_older_than_days", 0)

    fun lastOldDownloadsCleanup() = preferenceStore.getLong(Preference.appStateKey("last_old_downloads_cleanup"), 0L)

    /** Categories whose sources are checked once a week (SourceHealthJob); empty = off. */
    fun sourceCheckCategories() = preferenceStore.getStringSet("source_check_categories", emptySet())

    fun removeExcludeCategories() = preferenceStore.getStringSet("remove_exclude_categories", emptySet())

    fun showAllCategories() = preferenceStore.getBoolean("show_all_categories", true)

    fun showAllCategoriesWhenSearchingSingleCategory() = preferenceStore.getBoolean("show_all_categories_when_searching_single_category", false)

    fun hopperGravity() = preferenceStore.getInt("hopper_gravity", 1)

    fun filterOrder() = preferenceStore.getString("filter_order", FilterBottomSheet.Filters.DEFAULT_ORDER)

    fun hopperLongPressAction() = preferenceStore.getInt(Keys.hopperLongPress, 0)

    fun hideHopper() = preferenceStore.getBoolean("hide_hopper", false)

    fun autohideHopper() = preferenceStore.getBoolean(Keys.autoHideHopper, true)

    fun groupLibraryBy() = preferenceStore.getInt("group_library_by", 0)

    fun showCategoryInTitle() = preferenceStore.getBoolean("category_in_title", false)

    fun onlySearchPinned() = preferenceStore.getBoolean(Keys.onlySearchPinned, false)

    fun hideInLibraryItems() = preferenceStore.getBoolean("browse_hide_in_library_items", true)

    // Tutorial preferences
    fun shownFilterTutorial() = preferenceStore.getBoolean("shown_filter_tutorial", false)

    fun shownChapterSwipeTutorial() = preferenceStore.getBoolean("shown_swipe_tutorial", false)

    fun shownDownloadQueueTutorial() = preferenceStore.getBoolean("shown_download_queue", false)

    fun shownLongPressCategoryTutorial() = preferenceStore.getBoolean("shown_long_press_category", false)

    fun shownHopperSwipeTutorial() = preferenceStore.getBoolean("shown_hopper_swipe", false)

    fun shownDownloadSwipeTutorial() = preferenceStore.getBoolean("shown_download_tutorial", false)

    fun hideBottomNavOnScroll() = preferenceStore.getBoolean(Keys.hideBottomNavOnScroll, true)

    fun sideNavIconAlignment() = preferenceStore.getInt(Keys.sideNavIconAlignment, 1)

    // TODO: SourcePref
    fun showNsfwSources() = preferenceStore.getBoolean(Keys.showNsfwSource, true)

    fun themeMangaDetails() = preferenceStore.getBoolean(Keys.themeMangaDetails, true)

    fun useLargeToolbar() = preferenceStore.getBoolean("use_large_toolbar", true)

    fun showSeriesInShortcuts() = preferenceStore.getBoolean(Keys.showSeriesInShortcuts, true)
    fun showSourcesInShortcuts() = preferenceStore.getBoolean(Keys.showSourcesInShortcuts, true)
    fun openChapterInShortcuts() = preferenceStore.getBoolean(Keys.openChapterInShortcuts, true)

    fun incognitoMode() = preferenceStore.getBoolean(Keys.incognitoMode, false)

    fun hasPromptedBeforeUpdateAll() = preferenceStore.getBoolean("has_prompted_update_all", false)

    fun sideNavMode() = preferenceStore.getInt(Keys.sideNavMode, 0)

    fun appShouldAutoUpdate() = preferenceStore.getInt(Keys.shouldAutoUpdate, AppDownloadInstallJob.ONLY_ON_UNMETERED)

    // TODO: SourcePref
    fun autoUpdateExtensions() = preferenceStore.getInt(Keys.autoUpdateExtensions, AppDownloadInstallJob.ONLY_ON_UNMETERED)

    fun filterChapterByRead() = preferenceStore.getInt(Keys.defaultChapterFilterByRead, Manga.SHOW_ALL)

    fun filterChapterByDownloaded() = preferenceStore.getInt(Keys.defaultChapterFilterByDownloaded, Manga.SHOW_ALL)

    fun filterChapterByBookmarked() = preferenceStore.getInt(Keys.defaultChapterFilterByBookmarked, Manga.SHOW_ALL)

    fun sortChapterOrder() = preferenceStore.getInt(Keys.defaultChapterSortBySourceOrNumber, Manga.CHAPTER_SORTING_SOURCE)

    fun hideChapterTitlesByDefault() = preferenceStore.getBoolean(Keys.hideChapterTitles, false)

    fun chaptersDescAsDefault() = preferenceStore.getBoolean(Keys.chaptersDescAsDefault, true)

    fun sortChapterByAscendingOrDescending() = preferenceStore.getInt(Keys.defaultChapterSortByAscendingOrDescending, Manga.CHAPTER_SORT_DESC)

    fun coverRatios() = preferenceStore.getStringSet(Keys.coverRatios, emptySet())

    fun coverColors() = preferenceStore.getStringSet(Keys.coverColors, emptySet())

    fun useStaggeredGrid() = preferenceStore.getBoolean("use_staggered_grid", false)
}
