package karasu.presentation.theme

import android.content.Context
import androidx.annotation.AttrRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import com.google.accompanist.themeadapter.material3.createMdc3Theme
import eu.kanade.tachiyomi.R

@Composable
fun KarasuTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current

    // Reading the XML theme is not free, and KarasuTheme also runs inside RecyclerView holders,
    // so read it once per context. A theme change recreates the activity, which gives a new context.
    val colourScheme = remember(context) {
        @Suppress("DEPRECATION")
        createMdc3Theme(
            context = context,
            layoutDirection = LayoutDirection.Rtl,
            setTextColors = true,
            readTypography = false,
        ).colorScheme!!
    }
    val typography = remember(context) { context.karasuTypography() }

    MaterialTheme(
        colorScheme = colourScheme,
        typography = typography,
        content = content
    )
}

/**
 * Material type scale, with the display and headline roles switched to the theme's
 * [R.attr.karasuDisplayFont] / [R.attr.karasuTitleFont] when it sets them (the Sumi theme sets
 * Shippori Mincho). Body, label and title roles keep the platform sans for small-size legibility.
 */
private fun Context.karasuTypography(): Typography {
    val base = Typography()
    // Declaring the real weight of each face keeps Compose from faking bold on top of it.
    val display = themeFont(R.attr.karasuDisplayFont, FontWeight.ExtraBold)
    val title = themeFont(R.attr.karasuTitleFont, FontWeight.SemiBold) ?: display
    if (display == null && title == null) return base
    return base.copy(
        displayLarge = base.displayLarge.withFont(display),
        displayMedium = base.displayMedium.withFont(display),
        displaySmall = base.displaySmall.withFont(display),
        headlineLarge = base.headlineLarge.withFont(display),
        headlineMedium = base.headlineMedium.withFont(display),
        headlineSmall = base.headlineSmall.withFont(title),
    )
}

private fun Context.themeFont(@AttrRes attr: Int, weight: FontWeight): FontFamily? {
    val array = obtainStyledAttributes(intArrayOf(attr))
    val resId = try {
        array.getResourceId(0, 0)
    } finally {
        array.recycle()
    }
    return if (resId != 0) FontFamily(Font(resId, weight)) else null
}

private fun TextStyle.withFont(fontFamily: FontFamily?): TextStyle =
    if (fontFamily == null) this else copy(fontFamily = fontFamily)
