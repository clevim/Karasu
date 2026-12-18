package karasu.domain.ui.settings

import eu.kanade.tachiyomi.core.preference.Preference
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.core.preference.PreferenceStore
import eu.kanade.tachiyomi.core.preference.getEnum
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerConfig
import karasu.i18n.MR

class ReaderPreferences(private val preferenceStore: PreferenceStore) {
    fun cutoutShort() = preferenceStore.getBoolean("cutout_short", true)

    fun pagerCutoutBehavior() = preferenceStore.getEnum(PreferenceKeys.pagerCutoutBehavior, CutoutBehaviour.IGNORE)

    fun landscapeCutoutBehavior() = preferenceStore.getEnum("landscape_cutout_behavior", LandscapeCutoutBehaviour.HIDE)

    enum class CutoutBehaviour(val titleResId: StringResource) {
        HIDE(MR.strings.pad_cutout_areas),  // Similar to CUTOUT_MODE_NEVER / J2K's pad
        SHOW(MR.strings.start_past_cutout), // Similar to CUTOUT_MODE_SHORT_EDGES / J2K's start past
        IGNORE(MR.strings.cutout_ignore),   // Similar to CUTOUT_MODE_DEFAULT / J2K's ignore
        ;

        companion object {
            fun migrate(oldValue: Int) =
                when (oldValue) {
                    PagerConfig.CUTOUT_PAD -> CutoutBehaviour.HIDE
                    PagerConfig.CUTOUT_IGNORE -> CutoutBehaviour.IGNORE
                    else -> CutoutBehaviour.SHOW
                }
        }
    }

    enum class LandscapeCutoutBehaviour(val titleResId: StringResource) {
        HIDE(MR.strings.pad_cutout_areas),  // Similar to CUTOUT_MODE_NEVER / J2K's pad
        DEFAULT(MR.strings.cutout_ignore),  // Similar to CUTOUT_MODE_SHORT_EDGES / J2K's ignore
        ;

        companion object {
            fun migrate(oldValue: Int) =
                when (oldValue) {
                    0 -> LandscapeCutoutBehaviour.HIDE
                    else -> LandscapeCutoutBehaviour.DEFAULT
                }
        }
    }

    /** Opens a chapter in the long strip when its first pages are much taller than wide. */
    fun autoWebtoonDetect() = preferenceStore.getBoolean("auto_webtoon_detect", true)

    /** Preloads ahead only on Wi-Fi; on mobile data the reader fetches one page ahead. */
    fun preloadOnlyOnWifi() = preferenceStore.getBoolean("preload_only_on_wifi", false)

    fun webtoonDoubleTapZoomEnabled() = preferenceStore.getBoolean("pref_enable_double_tap_zoom_webtoon", true)

    /** The reader's own correction of the strip speed, made with the volume keys. */
    fun autoScrollSpeedScale() = preferenceStore.getFloat("auto_scroll_speed_scale", 1f)

    fun autoScrollSeconds() = preferenceStore.getInt("auto_scroll_seconds", 12)

    fun autoScrollAdaptive() = preferenceStore.getBoolean("auto_scroll_adaptive", false)

    fun autoScrollGraceSeconds() = preferenceStore.getInt("auto_scroll_grace_seconds", 60)

    fun autoScrollTimerMinutes() = preferenceStore.getInt("auto_scroll_timer_minutes", 0)

    /** One factor for each pace choice, so picking another pace starts over. */
    fun autoScrollLearned(pace: Int) = preferenceStore.getFloat("auto_scroll_learned_$pace", 1f)

    /** "chapterId:pageIndex" of where a reader who fell asleep was last awake. */
    fun autoScrollSleptAt() = preferenceStore.getString(Preference.appStateKey("auto_scroll_slept_at"), "")

    fun debugMode() = preferenceStore.getBoolean("pref_enable_reader_debug_mode", false)
}
