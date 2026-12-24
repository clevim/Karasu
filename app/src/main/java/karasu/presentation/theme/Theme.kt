package karasu.presentation.theme

import android.content.Context
import androidx.annotation.AttrRes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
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
        ).colorScheme!!.let { if (context.isInkTheme()) it.withInkSurfaces() else it }
    }
    val typography = remember(context) { context.karasuTypography() }
    val shapes = remember(context) { context.karasuShapes() }

    val ink = remember(context) { context.isInkTheme() }

    CompositionLocalProvider(LocalInkStyle provides ink) {
        MaterialTheme(
            colorScheme = colourScheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}

/** True under the ink (Sumi) theme, for the pieces of design A that are more than colours. */
val LocalInkStyle = staticCompositionLocalOf { false }

/**
 * Switch colours with the readable "off" outline (rounds 19 and 20), the same colour the XML
 * MaterialSwitch gets through Widget.Karasu.MaterialSwitch, in every theme and both looks.
 */
@Composable
fun karasuSwitchColors(base: SwitchColors = SwitchDefaults.colors()): SwitchColors {
    // Round 22: one source for both toolkits. The XML switch reads this same colour resource
    // (ThemeOverlay.Karasu.SwitchOutline), so a theme can no longer give Compose one colour and
    // the XML switch another, as the old theme attribute allowed.
    val outline = colorResource(R.color.ink_switch_outline)
    return base.copy(uncheckedThumbColor = outline, uncheckedBorderColor = outline)
}

/**
 * Material type scale under the ink look: display and headline roles in the theme's
 * [R.attr.karasuDisplayFont] / [R.attr.karasuTitleFont] (Zen Kaku Gothic New), and every other
 * role (body, label, title) in its [R.attr.karasuBodyFont] (Zen Maru Gothic, 2.0.2). Themes that
 * set none of them keep the Material defaults.
 */
private fun Context.karasuTypography(): Typography {
    val base = Typography()
    // Declaring the real weight of each face keeps Compose from faking bold on top of it.
    val display = themeFont(R.attr.karasuDisplayFont, FontWeight.Bold)
    val title = themeFont(R.attr.karasuTitleFont, FontWeight.Bold) ?: display
    val body = if (themeFont(R.attr.karasuBodyFont, FontWeight.Normal) != null) zenMaruGothic else null
    if (display == null && title == null && body == null) return base
    return base.copy(
        displayLarge = base.displayLarge.withFont(display),
        displayMedium = base.displayMedium.withFont(display),
        displaySmall = base.displaySmall.withFont(display),
        headlineLarge = base.headlineLarge.withFont(display),
        headlineMedium = base.headlineMedium.withFont(display),
        headlineSmall = base.headlineSmall.withFont(title),
        titleLarge = base.titleLarge.withFont(body),
        titleMedium = base.titleMedium.withFont(body),
        titleSmall = base.titleSmall.withFont(body),
        bodyLarge = base.bodyLarge.withFont(body),
        bodyMedium = base.bodyMedium.withFont(body),
        bodySmall = base.bodySmall.withFont(body),
        labelLarge = base.labelLarge.withFont(body),
        labelMedium = base.labelMedium.withFont(body),
        labelSmall = base.labelSmall.withFont(body),
    )
}

/**
 * The body face as a Compose family with its three real weights. The theme attribute points at
 * the XML font family (for Views); Compose loads the font files themselves.
 */
private val zenMaruGothic = FontFamily(
    Font(R.font.zen_maru_gothic_regular, FontWeight.Normal),
    Font(R.font.zen_maru_gothic_medium, FontWeight.Medium),
    Font(R.font.zen_maru_gothic_bold, FontWeight.Bold),
)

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

/**
 * Material shapes, softened under the ink (Sumi) theme to match the design reference: chips and
 * small surfaces read as pills (16dp), cards and sheets as raised paper (16dp / 20dp).
 * Other themes keep the Material defaults.
 */
private fun Context.karasuShapes(): Shapes {
    if (!isInkTheme()) return Shapes()
    return Shapes(
        small = RoundedCornerShape(16.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(20.dp),
    )
}

private fun Context.isInkTheme(): Boolean {
    val array = obtainStyledAttributes(intArrayOf(R.attr.karasuInkStyle))
    return try {
        array.getBoolean(0, false)
    } finally {
        array.recycle()
    }
}

/**
 * The theme adapter does not read Material 3's surface-container roles, so they would fall back to
 * the baseline (violet-grey) tones. Under the ink theme they are derived from its own paper and ink:
 * the background, the raised surface ([ColorScheme.surfaceVariant], colorPrimaryVariant in XML),
 * and small steps of the text colour above it. No tonal tint, so raised surfaces never turn red.
 */
private fun ColorScheme.withInkSurfaces(): ColorScheme {
    val raised = surfaceVariant
    return copy(
        surfaceTint = Color.Transparent,
        surfaceContainerLowest = background,
        surfaceContainerLow = lerp(background, raised, 0.5f),
        surfaceContainer = raised,
        surfaceContainerHigh = lerp(raised, onSurface, 0.04f),
        surfaceContainerHighest = lerp(raised, onSurface, 0.08f),
        surfaceBright = lerp(raised, onSurface, 0.08f),
        surfaceDim = background,
        inverseSurface = onSurface,
        inverseOnSurface = surface,
    )
}
