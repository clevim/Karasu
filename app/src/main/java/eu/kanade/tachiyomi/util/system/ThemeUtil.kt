package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.content.res.Resources
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import androidx.core.view.WindowInsetsControllerCompat
import androidx.preference.PreferenceManager
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.reader.settings.ReaderBackgroundColor
import uy.kohesive.injekt.injectLazy
import android.graphics.Color as AColor

object ThemeUtil {

    /** Migration method */
    fun convertNewThemes(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val lightTheme = prefs.getString(PreferenceKeys.lightTheme, "DEFAULT")
        val darkTheme = prefs.getString(PreferenceKeys.darkTheme, "DEFAULT")

        prefs.edit {
            putString(
                PreferenceKeys.lightTheme,
                when (lightTheme) {
                    "SPRING" -> Themes.SPRING_AND_DUSK
                    "STRAWBERRY_DAIQUIRI" -> Themes.STRAWBERRIES
                    else -> null
                }?.name,
            )
            putString(
                PreferenceKeys.darkTheme,
                when (darkTheme) {
                    "DUSK" -> Themes.SPRING_AND_DUSK
                    "CHOCOLATE_STRAWBERRIES" -> Themes.STRAWBERRIES
                    else -> null
                }?.name,
            )
        }
    }

    fun isPitchBlack(context: Context): Boolean {
        val preferences: PreferencesHelper by injectLazy()
        return context.isInNightMode() && preferences.themeDarkAmoled().get()
    }

    fun readerBackgroundColor(theme: Int, default: Int = AColor.WHITE): Int {
        return when (ReaderBackgroundColor.fromPreference(theme)) {
            ReaderBackgroundColor.GRAY -> AColor.rgb(32, 33, 37)
            ReaderBackgroundColor.BLACK -> AColor.BLACK
            ReaderBackgroundColor.WHITE -> AColor.WHITE
            else -> default
        }
    }

    @Composable
    fun readerContentColor(theme: Int, default: Color = Color.Black): Color {
        return when (ReaderBackgroundColor.fromPreference(theme)) {
            ReaderBackgroundColor.GRAY -> Color.White
            ReaderBackgroundColor.BLACK -> Color.White
            ReaderBackgroundColor.WHITE -> Color.Black
            else -> default
        }
    }
}

fun AppCompatActivity.setThemeByPref(preferences: PreferencesHelper) {
    val colorTheme = getPrefTheme(preferences)
    setTheme(colorTheme.styleRes)
    theme.applyKarasuLook(preferences) { colorTheme }
    val wic = WindowInsetsControllerCompat(window, window.decorView)
    wic.isAppearanceLightStatusBars = !isDarkMode(preferences)
    wic.isAppearanceLightNavigationBars = !isDarkMode(preferences)
}

fun AppCompatActivity.getThemeWithExtras(theme: Resources.Theme, preferences: PreferencesHelper, oldTheme: Resources.Theme?): Resources.Theme {
    // The look goes on first: a setTheme() since the last call may have reset it, and the pure
    // black overlay below picks its variant from it.
    theme.applyKarasuLook(preferences) { getPrefTheme(preferences) }
    val useAmoled = isDarkMode(preferences) && preferences.themeDarkAmoled().get()
    if (oldTheme != null && useAmoled) {
        val array = oldTheme.obtainStyledAttributes(intArrayOf(R.attr.background))
        val bg = array.getColor(0, 0)
        if (bg == AColor.BLACK) {
            return oldTheme
        }
    }
    if (useAmoled) {
        val ink = theme.obtainStyledAttributes(intArrayOf(R.attr.karasuInkStyle)).run {
            getBoolean(0, false).also { recycle() }
        }
        theme.applyStyle(if (ink) R.style.ThemeOverlay_Tachiyomi_Amoled_Sumi else R.style.ThemeOverlay_Tachiyomi_Amoled, true)
    }
    return theme
}

/**
 * Puts the new look (ThemeOverlay.Karasu.Ink) on top of the colour theme while the preference
 * [PreferencesHelper.inkLook] is on. The look holds no colours of its own, so it works on every
 * colour theme; on the themes other than Washi/Sumi it also brings neutral hairlines and
 * secondary text (ThemeOverlay.Karasu.Ink.Neutrals), as those themes set none.
 *
 * Safe to call on every getTheme(): it does nothing when the look is off or already on. A later
 * setTheme() with a colour theme resets karasuInkStyle to false (Theme.Base sets it), and the
 * next call puts the look back on top. [colorTheme] is only read when the look goes on, as
 * getTheme() runs often.
 */
fun Resources.Theme.applyKarasuLook(preferences: PreferencesHelper, colorTheme: () -> Themes) {
    if (!preferences.inkLook().get()) return
    val alreadyInk = obtainStyledAttributes(intArrayOf(R.attr.karasuInkStyle)).run {
        getBoolean(0, false).also { recycle() }
    }
    if (alreadyInk) return
    applyStyle(R.style.ThemeOverlay_Karasu_Ink, true)
    if (colorTheme() != Themes.SUMI) applyStyle(R.style.ThemeOverlay_Karasu_Ink_Neutrals, true)
}

fun Context.isDarkMode(preferences: PreferencesHelper) =
    applicationContext.isInNightMode() || preferences.nightMode().get() == AppCompatDelegate.MODE_NIGHT_YES

fun Context.getPrefTheme(preferences: PreferencesHelper): Themes {
    // Using a try catch in case I start to remove themes
    return try {
        (
            if (isDarkMode(preferences) && preferences.nightMode().get() != AppCompatDelegate.MODE_NIGHT_NO) {
                preferences.darkTheme()
            } else {
                preferences.lightTheme()
            }
            ).get()
    } catch (e: Exception) {
        ThemeUtil.convertNewThemes(preferences.context)
        getPrefTheme(preferences)
    }
}
