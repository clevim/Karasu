package eu.kanade.tachiyomi.ui.reader.settings

import android.content.Context
import android.util.AttributeSet
import androidx.core.view.isVisible
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.data.database.models.orientationType
import eu.kanade.tachiyomi.data.database.models.readingModeType
import eu.kanade.tachiyomi.databinding.ReaderGeneralLayoutBinding
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.bindToPreference
import eu.kanade.tachiyomi.util.lang.addBetaTag
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.widget.BaseReaderSettingsView
import eu.kanade.tachiyomi.widget.MaterialSpinnerView
import karasu.i18n.MR
import karasu.domain.translation.TranslationPreferences
import karasu.util.lang.getString
import uy.kohesive.injekt.injectLazy

class ReaderGeneralView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    BaseReaderSettingsView<ReaderGeneralLayoutBinding>(context, attrs) {

    lateinit var sheet: TabbedReaderSettingsSheet
    private val translationPreferences: TranslationPreferences by injectLazy()
    override fun inflateBinding() = ReaderGeneralLayoutBinding.bind(this)
    override fun initGeneralPreferences() {
        binding.viewerSeries.onItemSelectedListener = { position ->
            val readingModeType = ReadingModeType.fromSpinner(position)
            (context as ReaderActivity).viewModel.setMangaReadingMode(readingModeType.flagValue)

            val mangaViewer = activity.viewModel.getMangaReadingMode()
            if (mangaViewer == ReadingModeType.LONG_STRIP.flagValue || mangaViewer == ReadingModeType.CONTINUOUS_VERTICAL.flagValue) {
                initWebtoonPreferences()
            } else {
                initPagerPreferences()
            }
        }
        binding.viewerSeries.setSelection(
            (context as? ReaderActivity)?.viewModel?.state?.value?.manga?.readingModeType?.let {
                ReadingModeType.fromPreference(it).prefValue
            } ?: 0,
        )
        binding.rotationMode.onItemSelectedListener = { position ->
            val rotationType = OrientationType.fromSpinner(position)
            (context as ReaderActivity).viewModel.setMangaOrientationType(rotationType.flagValue)
        }
        binding.rotationMode.setSelection(
            (context as ReaderActivity).viewModel.manga?.orientationType?.let {
                OrientationType.fromPreference(it).prefValue
            } ?: 0,
        )

        binding.backgroundColor.setEntries(
            ReaderBackgroundColor.entries
                .map { context.getString(it.stringRes) },
        )
        val selection = ReaderBackgroundColor.indexFromPref(preferences.readerTheme().get())
        binding.backgroundColor.setSelection(selection)
        binding.backgroundColor.onItemSelectedListener = { position ->
            val backgroundColor = ReaderBackgroundColor.entries[position]
            preferences.readerTheme().set(backgroundColor.prefValue)
        }
        binding.showPageNumber.bindToPreference(preferences.showPageNumber())
        binding.fullscreen.bindToPreference(preferences.fullscreen()) {
            updatePrefs()
        }
        binding.cutoutShort.bindToPreference(readerPreferences.cutoutShort())
        binding.cutoutShort.text = binding.cutoutShort.text.toString().addBetaTag(context)
        binding.keepscreen.bindToPreference(preferences.keepScreenOn())
        binding.alwaysShowChapterTransition.bindToPreference(preferences.alwaysShowChapterTransition())
        // Not bound to the preference: it defaults to on, and a switch that already reads "on"
        // over an untranslated chapter is the one thing that cannot start a translation.
        // Through the context, not `activity`: this runs from onFinishInflate, before the sheet
        // gets the chance to assign it.
        binding.translatePages.isChecked = translationPreferences.showTranslations().get() &&
            (context as ReaderActivity).viewModel.currentChapterIsTranslated()
        binding.translatePages.setOnCheckedChangeListener { _, isChecked ->
            translationPreferences.showTranslations().set(isChecked)
            (context as ReaderActivity).viewModel.setTranslationsEnabled(isChecked)
        }

        initAutoScroll()
        updatePrefs()
    }

    private fun initAutoScroll() {
        // Through the context, for the same reason as the translation switch above.
        val reader = context as ReaderActivity
        binding.autoScroll.isChecked = reader.autoScroll.isOn
        binding.autoScroll.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                // The sheet is a window of its own: left open, it holds focus, the pages stay
                // behind it, and the menu it came from would not hide.
                sheet.dismiss()
                reader.autoScroll.start()
            } else {
                reader.autoScroll.stop(userAwake = true)
            }
        }
        binding.autoScrollAdaptive.bindToPreference(readerPreferences.autoScrollAdaptive())
        bindChoices(binding.autoScrollPace, readerPreferences.autoScrollSeconds(), listOf(6, 8, 12, 16, 20, 30)) {
            context.getString(MR.strings.auto_scroll_seconds_format, it)
        }
        bindChoices(binding.autoScrollGrace, readerPreferences.autoScrollGraceSeconds(), listOf(30, 60, 120, 300)) {
            context.getString(MR.strings.auto_scroll_seconds_format, it)
        }
        bindChoices(binding.autoScrollTimer, readerPreferences.autoScrollTimerMinutes(), listOf(0, 15, 30, 45, 60)) {
            if (it == 0) context.getString(MR.strings.auto_scroll_timer_off) else context.getString(MR.strings.auto_scroll_minutes_format, it)
        }
    }

    private fun bindChoices(
        spinner: MaterialSpinnerView,
        preference: Preference<Int>,
        values: List<Int>,
        label: (Int) -> String,
    ) {
        spinner.setEntries(values.map(label))
        spinner.setSelection(values.indexOf(preference.get()).coerceAtLeast(0))
        spinner.onItemSelectedListener = { preference.set(values[it]) }
    }

    /**
     * Init the preferences for the webtoon reader.
     */
    private fun initWebtoonPreferences() {
        sheet.updateTabs(true)
    }

    private fun initPagerPreferences() {
        sheet.updateTabs(false)
    }

    private fun updatePrefs() {
        binding.cutoutShort.isVisible =
            DeviceUtil.hasCutout(context as ReaderActivity).ordinal >= DeviceUtil.CutoutSupport.MODERN.ordinal && preferences.fullscreen().get()
    }
}
