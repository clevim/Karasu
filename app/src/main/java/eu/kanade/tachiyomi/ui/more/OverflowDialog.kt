package eu.kanade.tachiyomi.ui.more

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updateLayoutParams
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import karasu.i18n.MR
import karasu.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.preference.toggle
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.databinding.TachiOverflowLayoutBinding
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.lang.addBetaTag
import eu.kanade.tachiyomi.util.lang.withSubtitle
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.openInBrowser
import androidx.core.view.doOnPreDraw
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.util.view.InkReveal
import eu.kanade.tachiyomi.util.view.InkShapes
import uy.kohesive.injekt.injectLazy
import androidx.core.view.isVisible
import karasu.domain.library.decodeUpdateErrors
import karasu.domain.library.editUpdateErrors
import karasu.domain.manga.interactor.GetManga
import eu.kanade.tachiyomi.util.system.withIOContext
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import karasu.domain.wrapped.GetYearInReview
import android.R as AR

class OverflowDialog(activity: MainActivity) : Dialog(activity, R.style.OverflowDialogTheme) {

    val binding = TachiOverflowLayoutBinding.inflate(activity.layoutInflater, null, false)
    val preferences: PreferencesHelper by injectLazy()
    private val getManga: GetManga by injectLazy()
    private val inkStyle = activity.isInkStyle()

    init {
        setContentView(binding.root)

        binding.overflowCardView.backgroundTintList = ColorStateList.valueOf(
            if (inkStyle) {
                // Sumi: the raised ink surface with a hairline, like the other menus and sheets.
                activity.getResourceColor(R.attr.colorPrimaryVariant)
            } else {
                ColorUtils.blendARGB(
                    activity.getResourceColor(R.attr.background),
                    activity.getResourceColor(R.attr.colorSecondary),
                    0.075f,
                )
            },
        )
        if (inkStyle) {
            binding.overflowCardView.strokeColor = activity.getResourceColor(R.attr.colorOutlineVariant)
            binding.overflowCardView.strokeWidth = 1.dpToPx
            // The paper keeps the ink's corners, so they never change when the ink settles.
            binding.overflowCardView.radius = InkShapes.MENU
            window?.setWindowAnimations(R.style.Theme_Widget_Animation_Ink)
        }
        binding.touchOutside.setOnClickListener {
            cancel()
        }
        val incogText = context.getString(MR.strings.incognito_mode)
        with(binding.incognitoModeItem) {
            val titleText = context.getString(
                if (preferences.incognitoMode().get()) {
                    MR.strings.turn_off_
                } else {
                    MR.strings.turn_on_
                },
                incogText,
            )
            val subtitleText = context.getString(MR.strings.pauses_reading_history)
            text = titleText.withSubtitle(context, subtitleText)
            setIcon(
                if (preferences.incognitoMode().get()) {
                    R.drawable.ic_incognito_24dp
                } else {
                    R.drawable.ic_glasses_24dp
                },
            )
            setOnClickListener {
                preferences.incognitoMode().toggle()
                val incog = preferences.incognitoMode().get()
                val newTitle = context.getString(
                    if (incog) {
                        MR.strings.turn_off_
                    } else {
                        MR.strings.turn_on_
                    },
                    incogText,
                )
                text = newTitle.withSubtitle(context, subtitleText)
                val drawable = AnimatedVectorDrawableCompat.create(
                    context,
                    if (incog) {
                        R.drawable.anim_read_to_incog
                    } else {
                        R.drawable.anim_incog_to_read
                    },
                )
                setIcon(drawable)
                (getIcon() as? AnimatedVectorDrawableCompat)?.start()
            }
        }
        binding.settingsItem.setOnClickListener {
            activity.showSettings()
            dismiss()
        }

        binding.helpItem.setOnClickListener {
            activity.openInBrowser(URL_HELP)
            dismiss()
        }

        val vName = "v${BuildConfig.VERSION_NAME}".substringBefore("-")
        val newVName = buildSpannedString {
            color(context.getResourceColor(AR.attr.textColorSecondary)) {
                append(vName)
            }
            if (BuildConfig.BETA) {
                append("".addBetaTag(context, false))
            }
        }

        binding.aboutItem.text = context.getString(MR.strings.about).withSubtitle(newVName)

        binding.aboutItem.setOnClickListener {
            activity.showAbout()
            dismiss()
        }

        binding.statsItem.setOnClickListener {
            activity.showStats()
            dismiss()
        }

        binding.yearReviewItem.isVisible = GetYearInReview.isInSeason()
        binding.yearReviewItem.setOnClickListener {
            activity.showYearInReview()
            dismiss()
        }

        binding.savedPagesItem.setOnClickListener {
            activity.showSavedPages()
            dismiss()
        }

        binding.duplicatesItem.setOnClickListener {
            activity.showDuplicates()
            dismiss()
        }

        // Only there when the last library update left something to look at, with the count, so
        // the errors are one tap away from anywhere without a banner sitting on the library.
        // Read fresh every time the menu opens. The stored list is kept current where series get
        // fixed or leave the library, and is checked against the library right after, so a
        // series dealt with some other way (migrated, removed, updated fine) is never counted.
        val updateErrors = runCatching { decodeUpdateErrors(preferences.lastUpdateErrors().get()).size }
            .getOrDefault(0)
        showUpdateErrorsCount(activity, updateErrors)
        if (updateErrors > 0) {
            activity.lifecycleScope.launch {
                val current = runCatching {
                    withIOContext {
                        preferences.lastUpdateErrors().editUpdateErrors { stored ->
                            stored.filterKeys { getManga.awaitById(it)?.favorite == true }
                        }.size
                    }
                }.getOrDefault(updateErrors)
                if (current != updateErrors) showUpdateErrorsCount(activity, current)
            }
        }

        binding.overflowCardView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = activity.toolbarHeight - 2.dpToPx
        }
        window?.let { window ->
            window.navigationBarColor = Color.TRANSPARENT
            window.decorView.fitsSystemWindows = true
            val wic = WindowInsetsControllerCompat(window, window.decorView)
            wic.isAppearanceLightStatusBars = false
            wic.isAppearanceLightNavigationBars = false
        }
    }

    override fun onStart() {
        super.onStart()
        if (inkStyle) {
            val card = binding.overflowCardView
            card.doOnPreDraw { InkReveal.menu(card, card.getChildAt(0)) }
        }
    }

    private fun showUpdateErrorsCount(activity: MainActivity, count: Int) {
        binding.updateErrorsItem.isVisible = count > 0
        if (count <= 0) return
        binding.updateErrorsItem.text = context.getString(MR.strings.update_errors)
            .withSubtitle(context, context.getString(MR.plurals.appwidget_series_count, count, count))
        binding.updateErrorsItem.setOnClickListener {
            activity.showUpdateErrors()
            dismiss()
        }
    }

    private companion object {
        private const val URL_HELP = "https://tachiyomi.org/docs/guides/troubleshooting/"
    }
}
