package eu.kanade.tachiyomi.ui.setting.controllers

import android.app.ActivityManager
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import androidx.core.content.getSystemService
import androidx.preference.PreferenceScreen
import com.bluelinelabs.conductor.Controller
import com.bluelinelabs.conductor.RouterTransaction
import com.bluelinelabs.conductor.changehandler.SimpleSwapChangeHandler
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.library.broken.BrokenSourcesController
import eu.kanade.tachiyomi.ui.library.errors.UpdateErrorsController
import eu.kanade.tachiyomi.ui.main.FloatingSearchInterface
import eu.kanade.tachiyomi.ui.more.AboutController
import eu.kanade.tachiyomi.ui.setting.SettingsLegacyController
import eu.kanade.tachiyomi.ui.setting.controllers.legacy.SettingsAdvancedLegacyController
import eu.kanade.tachiyomi.ui.setting.controllers.legacy.SettingsDataLegacyController
import eu.kanade.tachiyomi.ui.setting.controllers.search.SettingsSearchController
import eu.kanade.tachiyomi.ui.setting.iconRes
import eu.kanade.tachiyomi.ui.setting.iconTint
import eu.kanade.tachiyomi.ui.setting.onClick
import eu.kanade.tachiyomi.ui.setting.onLongClick
import eu.kanade.tachiyomi.ui.setting.preference
import eu.kanade.tachiyomi.ui.setting.preferenceLongClickable
import eu.kanade.tachiyomi.ui.setting.summaryMRes as summaryRes
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.view.activityBinding
import eu.kanade.tachiyomi.util.view.fadeTransactionHandler
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.util.view.openInBrowser
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import karasu.i18n.MR
import karasu.util.lang.getString
import eu.kanade.tachiyomi.ui.setting.titleMRes as titleRes

class SettingsMainController : SettingsLegacyController(), FloatingSearchInterface {

    init {
        setHasOptionsMenu(true)
    }

    // Sumi: the rows sit in small cards of related settings, as in design A.
    override val inkGroupEnds = setOf(
        "ink_group_end_library",
        "ink_group_end_downloads",
        "ink_group_end_update_errors",
        "ink_group_end_koreader",
        "ink_group_end_advanced",
    )

    override fun setupPreferenceScreen(screen: PreferenceScreen) = with(screen) {
        titleRes = MR.strings.settings

        // Sumi draws its icons in ink, as design A does; the accent is kept for what is new.
        val tintColor = context.getResourceColor(if (context.isInkStyle()) R.attr.colorOnBackground else R.attr.colorSecondary)

        preference {
            iconRes = R.drawable.ic_tune_24dp
            iconTint = tintColor
            titleRes = MR.strings.general
            onClick { navigateTo(SettingsGeneralController()) }
        }
        preference {
            iconRes = R.drawable.ic_appearance_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.appearance
            onClick { navigateTo(SettingsAppearanceController()) }
        }
        preference {
            iconRes = R.drawable.ic_library_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.library
            key = "ink_group_end_library"
            onClick { navigateTo(SettingsLibraryController()) }
        }
        preference {
            iconRes = R.drawable.ic_read_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.reader
            onClick { navigateTo(SettingsReaderController()) }
        }
        preference {
            iconRes = R.drawable.ic_translate_24dp
            iconTint = tintColor
            titleRes = MR.strings.translation
            onClick { navigateTo(SettingsTranslationController()) }
        }
        preference {
            iconRes = R.drawable.ic_file_download_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.downloads
            key = "ink_group_end_downloads"
            onClick { navigateTo(SettingsDownloadController()) }
        }
        preference {
            iconRes = R.drawable.ic_browse_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.browse
            onClick { navigateTo(SettingsBrowseController()) }
        }
        preference {
            iconRes = R.drawable.ic_broken_image_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.broken_sources
            onClick { navigateTo(BrokenSourcesController()) }
        }
        preference {
            iconRes = R.drawable.ic_content_copy_24dp
            iconTint = tintColor
            titleRes = MR.strings.duplicates
            onClick { navigateTo(eu.kanade.tachiyomi.ui.library.duplicates.DuplicatesController()) }
        }
        preference {
            iconRes = R.drawable.ic_warning_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.update_errors
            key = "ink_group_end_update_errors"
            onClick { navigateTo(UpdateErrorsController()) }
        }
        preference {
            iconRes = R.drawable.ic_sync_24dp
            iconTint = tintColor
            titleRes = MR.strings.tracking
            onClick { navigateTo(SettingsTrackingController()) }
        }
        preference {
            iconRes = R.drawable.ic_cloud_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.koreader
            key = "ink_group_end_koreader"
            summaryRes = MR.strings.koreader_summary
            onClick { navigateTo(SettingsKoreaderController()) }
        }
        preferenceLongClickable {
            iconRes = R.drawable.ic_storage_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.data_and_storage
            onClick { navigateTo(SettingsDataController()) }
            onLongClick {
                navigateTo(SettingsDataLegacyController())
                context.toast(context.getString(MR.strings.settings_opening_legacy_data))
            }
        }
        preference {
            iconRes = R.drawable.ic_security_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.security
            onClick { navigateTo(SettingsSecurityController()) }
        }
        preferenceLongClickable {
            iconRes = R.drawable.ic_code_24dp
            iconTint = tintColor
            titleRes = MR.strings.advanced
            key = "ink_group_end_advanced"
            onClick { navigateTo(SettingsAdvancedLegacyController()) }
            onLongClick {
                navigateTo(SettingsAdvancedController())
                context.toast(context.getString(MR.strings.settings_opening_experimental_advanced))
            }
        }
        preference {
            iconRes = R.drawable.ic_info_outline_24dp
            iconTint = tintColor
            titleRes = MR.strings.about
            onClick { navigateTo(AboutController()) }
        }
        this
    }
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.settings_main, menu)
        // Change hint to show global search.
        activityBinding?.searchToolbar?.searchQueryHint = applicationContext?.getString(MR.strings.search_settings)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_help -> openInBrowser(URL_HELP)
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onActionViewExpand(item: MenuItem?) {
        val isLowRam = activity?.getSystemService<ActivityManager>()?.isLowRamDevice == true
        router.pushController(
            RouterTransaction.with(SettingsSearchController())
                .pushChangeHandler(SimpleSwapChangeHandler(removesFromViewOnPush = isLowRam))
                .popChangeHandler(fadeTransactionHandler()),
        )
    }

    private fun navigateTo(controller: Controller) {
        router.pushController(controller.withFadeTransaction())
    }

    private companion object {
        private const val URL_HELP = "https://tachiyomi.org/docs/guides/troubleshooting/"
    }
}
