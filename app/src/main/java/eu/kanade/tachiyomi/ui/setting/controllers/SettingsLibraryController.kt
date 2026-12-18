package eu.kanade.tachiyomi.ui.setting.controllers

import android.content.Context
import android.text.format.DateFormat
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.library.ReleaseDigestJob
import eu.kanade.tachiyomi.data.preference.DEVICE_BATTERY_NOT_LOW
import eu.kanade.tachiyomi.data.preference.DEVICE_CHARGING
import eu.kanade.tachiyomi.data.preference.DEVICE_ONLY_ON_WIFI
import eu.kanade.tachiyomi.data.preference.DelayedLibrarySuggestionsJob
import eu.kanade.tachiyomi.data.preference.MANGA_HAS_UNREAD
import eu.kanade.tachiyomi.data.preference.MANGA_NON_COMPLETED
import eu.kanade.tachiyomi.data.preference.MANGA_NON_READ
import eu.kanade.tachiyomi.data.preference.changesIn
import eu.kanade.tachiyomi.ui.category.CategoryController
import eu.kanade.tachiyomi.ui.library.LibraryPresenter
import eu.kanade.tachiyomi.ui.library.display.TabbedLibraryDisplaySheet
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.setting.SettingsLegacyController
import eu.kanade.tachiyomi.ui.setting.bindTo
import eu.kanade.tachiyomi.ui.setting.defaultValue
import eu.kanade.tachiyomi.ui.setting.intListPreference
import eu.kanade.tachiyomi.ui.setting.multiSelectListPreferenceMat
import eu.kanade.tachiyomi.ui.setting.onChange
import eu.kanade.tachiyomi.ui.setting.onClick
import eu.kanade.tachiyomi.ui.setting.preference
import eu.kanade.tachiyomi.ui.setting.preferenceCategory
import eu.kanade.tachiyomi.ui.setting.infoPreference
import eu.kanade.tachiyomi.ui.setting.switchPreference
import eu.kanade.tachiyomi.ui.setting.triStateListPreference
import java.util.Calendar
import eu.kanade.tachiyomi.util.system.formatHourOfDay
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.withIOContext
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import kotlinx.coroutines.runBlocking
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import karasu.domain.category.interactor.GetCategories
import karasu.domain.library.LibraryPreferences
import karasu.domain.manga.interactor.GetLibraryManga
import karasu.domain.manga.interval.RecalculateReleaseEstimates
import karasu.domain.ui.UiPreferences
import karasu.i18n.MR
import karasu.util.lang.getString
import eu.kanade.tachiyomi.data.preference.PreferenceKeys as Keys
import eu.kanade.tachiyomi.ui.setting.summaryMRes as summaryRes
import eu.kanade.tachiyomi.ui.setting.titleMRes as titleRes

class SettingsLibraryController : SettingsLegacyController() {

    private val getLibraryManga: GetLibraryManga by injectLazy()
    private val getCategories: GetCategories by injectLazy()

    private val uiPreferences: UiPreferences by injectLazy()
    private val libraryPreferences: LibraryPreferences by injectLazy()
    private val recalculateReleaseEstimates: RecalculateReleaseEstimates by injectLazy()

    override fun setupPreferenceScreen(screen: PreferenceScreen) = screen.apply {
        titleRes = MR.strings.library
        preferenceCategory {
            titleRes = MR.strings.general
            switchPreference {
                key = Keys.removeArticles
                titleRes = MR.strings.sort_by_ignoring_articles
                summaryRes = MR.strings.when_sorting_ignore_articles
                defaultValue = false
            }

            switchPreference {
                key = Keys.showLibrarySearchSuggestions
                titleRes = MR.strings.search_suggestions
                summaryRes = MR.strings.search_tips_show_periodically

                onChange {
                    it as Boolean
                    if (it) {
                        launchIO {
                            LibraryPresenter.setSearchSuggestion(preferences, getLibraryManga, Injekt.get())
                        }
                    } else {
                        DelayedLibrarySuggestionsJob.setupTask(context, false)
                        preferences.librarySearchSuggestion().set("")
                    }
                    true
                }
            }

            preference {
                key = "library_display_options"
                isPersistent = false
                titleRes = MR.strings.display_options
                summaryRes = MR.strings.can_be_found_in_library_filters

                onClick {
                    TabbedLibraryDisplaySheet(this@SettingsLibraryController).show()
                }
            }
        }

        // FIXME: Don't do blocking
        val dbCategories = runBlocking { getCategories.await() }

        preferenceCategory {
            titleRes = MR.strings.categories
            preference {
                key = "edit_categories"
                isPersistent = false
                val catCount = dbCategories.size
                titleRes = if (catCount > 0) MR.strings.edit_categories else MR.strings.add_categories
                if (catCount > 0) summary = context.getString(MR.plurals.category_plural, catCount, catCount)
                onClick { router.pushController(CategoryController().withFadeTransaction()) }
            }
            intListPreference(activity) {
                key = Keys.defaultCategory
                titleRes = MR.strings.default_category

                val categories = listOf(Category.createDefault(context)) + dbCategories
                entries =
                    listOf(context.getString(MR.strings.last_used), context.getString(MR.strings.always_ask)) +
                        categories.map { it.name }.toTypedArray()
                entryValues = listOf(-2, -1) + categories.mapNotNull { it.id }.toList()
                defaultValue = "-2"

                val categoryName: (Int) -> String = { catId ->
                    when (catId) {
                        -2 -> context.getString(MR.strings.last_used)
                        -1 -> context.getString(MR.strings.always_ask)
                        else -> categories.find { it.id == preferences.defaultCategory().get() }?.name
                            ?: context.getString(MR.strings.last_used)
                    }
                }
                summary = categoryName(preferences.defaultCategory().get())
                onChange { newValue ->
                    summary = categoryName(newValue as Int)
                    true
                }
            }
            multiSelectListPreferenceMat(activity) {
                bindTo(libraryPreferences.hiddenLibraryTabs())
                titleRes = MR.strings.hidden_library_tabs
                val categories = listOf(Category.createDefault(context)) + dbCategories
                entries = categories.map { it.name }
                entryValues = categories.map { it.id.toString() }
                noSelectionRes = MR.strings.none
                isVisible = dbCategories.isNotEmpty()
            }
            if (dbCategories.isNotEmpty()) infoPreference(MR.strings.hidden_library_tabs_info)
        }

        preferenceCategory {
            titleRes = MR.strings.global_updates
            intListPreference(activity) {
                key = Keys.libraryUpdateInterval
                titleRes = MR.strings.library_update_frequency
                entriesRes = arrayOf(
                    MR.strings.manual,
                    MR.strings.every_12_hours,
                    MR.strings.daily,
                    MR.strings.every_2_days,
                    MR.strings.every_3_days,
                    MR.strings.weekly,
                )
                entryValues = listOf(0, 12, 24, 48, 72, 168)
                defaultValue = 24

                onChange { newValue ->
                    // Always cancel the previous task, it seems that sometimes they are not updated.
                    LibraryUpdateJob.setupTask(context, 0)

                    val interval = newValue as Int
                    if (interval > 0) {
                        (activity as? MainActivity)?.showNotificationPermissionPrompt(true)
                        LibraryUpdateJob.setupTask(context, interval)
                    }
                    true
                }
            }
            multiSelectListPreferenceMat(activity) {
                bindTo(preferences.libraryUpdateDeviceRestriction())
                titleRes = MR.strings.library_update_restriction
                entriesRes = arrayOf(MR.strings.wifi, MR.strings.charging, MR.strings.battery_not_low)
                entryValues = listOf(DEVICE_ONLY_ON_WIFI, DEVICE_CHARGING, DEVICE_BATTERY_NOT_LOW)
                preSummaryRes = MR.strings.restrictions_
                noSelectionRes = MR.strings.none

                preferences.libraryUpdateInterval().changesIn(viewScope) {
                    isVisible = it > 0
                }

                onChange {
                    // Post to event looper to allow the preference to be updated.
                    viewScope.launchUI { LibraryUpdateJob.setupTask(context) }
                    true
                }
            }

            // Skipping series with unread chapters is the rule people trip over (a run that
            // "skipped 32" is almost always this), so it gets a switch of its own that says what it
            // does. It still lives in the same set as the other two rules.
            val restriction = preferences.libraryUpdateMangaRestriction()
            val unreadSwitch = switchPreference {
                key = "library_update_series_with_unread"
                isPersistent = false
                titleRes = MR.strings.pref_update_series_with_unread
                isChecked = MANGA_HAS_UNREAD !in restriction.get()
                summaryRes = if (isChecked) MR.strings.pref_update_series_with_unread_on else MR.strings.pref_update_series_with_unread_off
                onChange { newValue ->
                    val update = newValue as Boolean
                    restriction.set(if (update) restriction.get() - MANGA_HAS_UNREAD else restriction.get() + MANGA_HAS_UNREAD)
                    summaryRes = if (update) MR.strings.pref_update_series_with_unread_on else MR.strings.pref_update_series_with_unread_off
                    true
                }
            }

            multiSelectListPreferenceMat(activity) {
                bindTo(restriction)
                titleRes = MR.strings.pref_library_update_manga_restriction
                entriesRes = arrayOf(
                    MR.strings.pref_update_only_started,
                    MR.strings.pref_update_only_non_completed,
                )
                entryValues = listOf(MANGA_NON_READ, MANGA_NON_COMPLETED)
                noSelectionRes = MR.strings.none
                // The dialog only knows these two rules and saves just them: keep the unread one
                // the switch above owns.
                onChange { newValue ->
                    @Suppress("UNCHECKED_CAST")
                    val picked = (newValue as? Set<String>).orEmpty()
                    restriction.set(picked + restriction.get().filter { it == MANGA_HAS_UNREAD })
                    false
                }
            }
            restriction.changesIn(viewScope) { unreadSwitch.isChecked = MANGA_HAS_UNREAD !in it }

            triStateListPreference(activity) {
                preferences.apply {
                    bindTo(libraryUpdateCategories(), libraryUpdateCategoriesExclude())
                }
                titleRes = MR.strings.categories

                val categories = listOf(Category.createDefault(context)) + dbCategories
                entries = categories.map { it.name }
                entryValues = categories.map { it.id.toString() }

                allSelectionRes = MR.strings.all
            }

            switchPreference {
                bindTo(preferences.smartLibraryUpdates())
                titleRes = MR.strings.smart_updates
                summaryRes = MR.strings.smart_updates_summary

                preferences.libraryUpdateInterval().changesIn(viewScope) {
                    isVisible = it > 0
                }

                onChange {
                    viewScope.launchUI { LibraryUpdateJob.setupTask(context) }
                    true
                }
            }

            intListPreference(activity) {
                bindTo(preferences.releaseWatchInterval())
                titleRes = MR.strings.release_watch_frequency
                summaryRes = MR.strings.release_watch_frequency_summary
                entriesRes = arrayOf(
                    MR.strings.disabled,
                    MR.strings.every_hour,
                    MR.strings.every_2_hours,
                    MR.strings.every_3_hours,
                    MR.strings.every_6_hours,
                )
                entryValues = listOf(0, 1, 2, 3, 6)
                defaultValue = 3

                preferences.smartLibraryUpdates().changesIn(viewScope) { smart ->
                    isVisible = smart && preferences.libraryUpdateInterval().get() > 0
                }

                onChange {
                    viewScope.launchUI { LibraryUpdateJob.setupTask(context) }
                    true
                }
            }

            switchPreference {
                key = Keys.refreshCoversToo
                titleRes = MR.strings.auto_refresh_covers
                summaryRes = MR.strings.auto_refresh_covers_summary
                defaultValue = true
            }
        }

        // What the release estimates are for, apart from the updates they steer: the calendar,
        // its notification and its categories. Only there when the estimates are.
        preferenceCategory {
            titleRes = MR.strings.release_calendar
            preferences.smartLibraryUpdates().changesIn(viewScope) { isVisible = it }

            intListPreference(activity) {
                bindTo(preferences.releaseDigestHour())
                titleRes = MR.strings.release_digest
                summaryRes = MR.strings.release_digest_summary
                // Hours are formatted through the platform, so a device set to 12 hour time
                // reads "9:00 AM" without this screen knowing anything about that.
                entries = listOf(context.getString(MR.strings.disabled)) +
                    DIGEST_HOURS.map { context.formatHourOfDay(it) }
                entryValues = listOf(-1) + DIGEST_HOURS
                defaultValue = -1

                preferences.smartLibraryUpdates().changesIn(viewScope) { isVisible = it }

                onChange {
                    // Set up after the preference is written, which is why this reads it back
                    // rather than being handed the new value.
                    viewScope.launchUI { ReleaseDigestJob.setupTask(context) }
                    true
                }
            }

            intListPreference(activity) {
                bindTo(preferences.releaseMissGraceDays())
                titleRes = MR.strings.release_miss_grace
                summaryRes = MR.strings.release_miss_grace_summary
                entries = GRACE_DAYS.map {
                    context.getString(MR.plurals.release_miss_grace_days, it, it)
                }
                entryValues = GRACE_DAYS
                defaultValue = 3

                preferences.smartLibraryUpdates().changesIn(viewScope) { smart ->
                    isVisible = smart && preferences.libraryUpdateInterval().get() > 0
                }
            }

            preference {
                key = "recalculate_release_estimates"
                isPersistent = false
                titleRes = MR.strings.recalculate_release_estimates
                summaryRes = MR.strings.recalculate_release_estimates_summary

                preferences.smartLibraryUpdates().changesIn(viewScope) { smart ->
                    isVisible = smart && preferences.libraryUpdateInterval().get() > 0
                }

                onClick {
                    viewScope.launchUI {
                        // Local pass first: it is instant and free, and it is what fills the
                        // calendar for a library that already has the chapter history on disk.
                        activity?.toast(MR.strings.recalculate_release_estimates_running)
                        val placed = withIOContext { recalculateReleaseEstimates.await() }
                        activity?.toast(
                            context.getString(MR.strings.recalculate_release_estimates_done, placed),
                        )
                        // Then ask the sources, which is the only way to fill in dates the app
                        // never received: syncing rewrites date_upload on chapters it already
                        // has, so a source that started reporting dates backfills the lot. A
                        // manual run also ignores the release windows, so nothing is skipped for
                        // not being due. Runs as the ordinary library update — same progress
                        // notification, same cancel button.
                        LibraryUpdateJob.startNow(context)
                    }
                }
            }

            multiSelectListPreferenceMat(activity) {
                bindTo(preferences.releaseScheduleCategories())
                titleRes = MR.strings.release_schedule_categories
                summaryRes = MR.strings.release_schedule_categories_summary

                val categories = listOf(Category.createDefault(context)) + dbCategories
                entries = categories.map { it.name }
                entryValues = categories.map { it.id.toString() }
                noSelectionRes = MR.strings.all

                preferences.smartLibraryUpdates().changesIn(viewScope) { smart ->
                    isVisible = smart && preferences.libraryUpdateInterval().get() > 0
                }
            }

        }

        preferenceCategory {
            titleRes = MR.strings.pref_behavior

            switchPreference {
                bindTo(uiPreferences.enableChapterSwipeAction())
                titleRes = MR.strings.enable_chapter_swipe_action
            }
            multiSelectListPreferenceMat(activity) {
                bindTo(libraryPreferences.markDuplicateReadChapterAsRead())
                titleRes = MR.strings.pref_mark_as_read_duplicate_read_chapter
                val entries = mapOf(
                    MR.strings.pref_mark_as_read_duplicate_read_chapter_existing to
                        LibraryPreferences.MARK_DUPLICATE_READ_CHAPTER_READ_EXISTING,
                    MR.strings.pref_mark_as_read_duplicate_read_chapter_new to
                        LibraryPreferences.MARK_DUPLICATE_READ_CHAPTER_READ_NEW,
                )
                entriesRes = entries.keys.toTypedArray()
                entryValues = entries.values.toList()
                noSelectionRes = MR.strings.none
            }
        }
    }

    private companion object {
        /** The hours the digest can be scheduled at. Morning-heavy, since that is the point. */
        val DIGEST_HOURS = listOf(6, 8, 9, 12, 18, 21)

        /** How long a late entry may sit on today. A week is already most of a weekly cycle. */
        val GRACE_DAYS = listOf(1, 2, 3, 5, 7)
    }
}
