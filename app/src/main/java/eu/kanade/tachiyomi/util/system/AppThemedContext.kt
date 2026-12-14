package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * A context dressed in one of the app's themes, the way an activity would be: the theme itself,
 * the ink look's overlays and the black overlay when [amoled]. For places that draw outside an
 * activity (widgets, notifications) and still have to follow the chosen theme.
 */
fun Context.appThemed(theme: Themes, dark: Boolean, amoled: Boolean, inkLook: Boolean): Context {
    val configuration = Configuration(resources.configuration).apply {
        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    }
    return createConfigurationContext(configuration).apply {
        setTheme(theme.styleRes)
        if (inkLook) {
            this.theme.applyStyle(R.style.ThemeOverlay_Karasu_Ink, true)
            if (theme != Themes.SUMI) this.theme.applyStyle(R.style.ThemeOverlay_Karasu_Ink_Neutrals, true)
        }
        if (dark && amoled) {
            this.theme.applyStyle(if (inkLook) R.style.ThemeOverlay_Tachiyomi_Amoled_Sumi else R.style.ThemeOverlay_Tachiyomi_Amoled, true)
        }
    }
}

private data class NotificationColorKey(val theme: Themes, val dark: Boolean, val amoled: Boolean, val inkLook: Boolean)

@Volatile
private var notificationColorCache: Pair<NotificationColorKey, Int>? = null

/**
 * The accent of the theme the app is showing right now (light or dark, as the app's own night
 * setting or the system decides), used as the colour of every notification: the circle behind the
 * small icon and the action text. The system picks a contrasting tint for the icon on top of it.
 */
fun Context.notificationColor(): Int {
    val preferences = Injekt.get<PreferencesHelper>()
    val dark = when (preferences.nightMode().get()) {
        AppCompatDelegate.MODE_NIGHT_YES -> true
        AppCompatDelegate.MODE_NIGHT_NO -> false
        else -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
    val key = NotificationColorKey(
        theme = if (dark) preferences.darkTheme().get() else preferences.lightTheme().get(),
        dark = dark,
        amoled = preferences.themeDarkAmoled().get(),
        inkLook = preferences.inkLook().get(),
    )
    notificationColorCache?.let { (cachedKey, color) -> if (cachedKey == key) return color }
    val color = applicationContext.appThemed(key.theme, key.dark, key.amoled, key.inkLook)
        .getResourceColor(R.attr.colorSecondary)
    notificationColorCache = key to color
    return color
}
