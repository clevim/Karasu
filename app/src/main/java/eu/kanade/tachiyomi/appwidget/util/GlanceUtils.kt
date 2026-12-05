package eu.kanade.tachiyomi.appwidget.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.cornerRadius
import androidx.glance.color.ColorProvider
import androidx.glance.color.ColorProviders
import androidx.glance.color.colorProviders
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Scale
import coil3.transform.RoundedCornersTransformation
import com.google.accompanist.themeadapter.material3.createMdc3Theme
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.util.system.Themes
import eu.kanade.tachiyomi.util.system.dpToPx
import karasu.domain.manga.models.cover
import karasu.util.lang.getString

fun GlanceModifier.appWidgetBackgroundRadius(): GlanceModifier {
    return this.cornerRadius(R.dimen.appwidget_background_radius)
}

fun GlanceModifier.appWidgetInnerRadius(): GlanceModifier {
    return this.cornerRadius(R.dimen.appwidget_inner_radius)
}

@Composable
fun stringResource(id: StringResource): String {
    return LocalContext.current.getString(id)
}

@Composable
fun stringResource(id: StringResource, vararg args: Any): String {
    return LocalContext.current.getString(id, *args)
}

@Composable
fun stringResource(@StringRes id: Int): String {
    return LocalContext.current.getString(id)
}

/**
 * Decodes [manga]'s cover for a widget at [size], however large the widget draws it.
 *
 * Software bitmaps only: a hardware one cannot be parcelled to the launcher. Android 12 rounds the
 * corners itself and needs no alpha, so the bitmap can be RGB_565 at half the bytes; older versions
 * get the corners baked in.
 */
suspend fun Context.widgetCover(manga: Manga, size: DpSize = CoverDecodeSize): Bitmap? {
    val request = ImageRequest.Builder(this)
        .data(manga.cover())
        .memoryCachePolicy(CachePolicy.DISABLED)
        .precision(Precision.EXACT)
        .size(size.width.value.toInt().dpToPx, size.height.value.toInt().dpToPx)
        .scale(Scale.FILL)
        .allowHardware(false)
        .apply {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                transformations(RoundedCornersTransformation(resources.getDimension(R.dimen.appwidget_inner_radius)))
            } else {
                allowRgb565(true)
            }
        }
        .build()
    return runCatching { imageLoader.execute(request).image?.asDrawable(resources)?.toBitmap() }.getOrNull()
}

/**
 * The app's own theme as widget colours, or null to keep the system's dynamic colours.
 *
 * The launcher picks day or night by itself, so the light theme becomes the day colours and the dark
 * theme the night ones; an app forced into one mode gives both its colours. AMOLED blacks out the
 * dark surface the same way it does in the app.
 */
fun widgetColors(context: Context, preferences: PreferencesHelper): ColorProviders? {
    val mode = preferences.nightMode().get()
    val amoled = preferences.themeDarkAmoled().get()
    val day = if (mode == AppCompatDelegate.MODE_NIGHT_YES) preferences.darkTheme().get() to true else preferences.lightTheme().get() to false
    val night = if (mode == AppCompatDelegate.MODE_NIGHT_NO) preferences.lightTheme().get() to false else preferences.darkTheme().get() to true
    val blackOut = amoled && (day.second || night.second)
    if (day.first == Themes.MONET && night.first == Themes.MONET && !blackOut && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return null
    }

    val d = context.colorScheme(day.first, day.second, amoled)
    val n = context.colorScheme(night.first, night.second, amoled)
    fun p(color: ColorScheme.() -> Color) = ColorProvider(day = d.color(), night = n.color())
    return colorProviders(
        primary = p { primary },
        onPrimary = p { onPrimary },
        primaryContainer = p { primaryContainer },
        onPrimaryContainer = p { onPrimaryContainer },
        secondary = p { secondary },
        onSecondary = p { onSecondary },
        secondaryContainer = p { secondaryContainer },
        onSecondaryContainer = p { onSecondaryContainer },
        tertiary = p { tertiary },
        onTertiary = p { onTertiary },
        tertiaryContainer = p { tertiaryContainer },
        onTertiaryContainer = p { onTertiaryContainer },
        error = p { error },
        errorContainer = p { errorContainer },
        onError = p { onError },
        onErrorContainer = p { onErrorContainer },
        background = p { background },
        onBackground = p { onBackground },
        surface = p { surface },
        onSurface = p { onSurface },
        surfaceVariant = p { surfaceVariant },
        onSurfaceVariant = p { onSurfaceVariant },
        outline = p { outline },
        inverseOnSurface = p { inverseOnSurface },
        inverseSurface = p { inverseSurface },
        inversePrimary = p { inversePrimary },
        widgetBackground = p { surface },
    )
}

@Suppress("DEPRECATION")
private fun Context.colorScheme(theme: Themes, dark: Boolean, amoled: Boolean): ColorScheme {
    val configuration = Configuration(resources.configuration).apply {
        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    }
    val themed = createConfigurationContext(configuration).apply {
        setTheme(theme.styleRes)
        if (dark && amoled) this.theme.applyStyle(R.style.ThemeOverlay_Tachiyomi_Amoled, true)
    }
    return createMdc3Theme(
        context = themed,
        layoutDirection = LayoutDirection.Ltr,
        setTextColors = true,
        readTypography = false,
    ).colorScheme!!
}
