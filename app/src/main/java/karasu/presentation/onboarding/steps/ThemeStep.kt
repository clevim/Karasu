package karasu.presentation.onboarding.steps

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.google.android.material.color.DynamicColors
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.system.Themes
import eu.kanade.tachiyomi.util.system.appDelegateNightMode
import karasu.i18n.MR
import karasu.presentation.component.THEME_ITEM_DEFAULT_WIDTH
import karasu.presentation.component.ThemeItem
import karasu.presentation.theme.Size
import karasu.presentation.theme.karasuSwitchColors
import karasu.util.lang.getString
import kotlin.math.abs
import uy.kohesive.injekt.injectLazy

/**
 * The two padded columns around the step: the screen's and the step's own. The theme rows scroll
 * sideways, so they run past both to the screen's edges, starting in line with the text; inside
 * the padding a half-shown preview was cut straight down at the content's edge.
 */
private val THEME_ROW_BLEED = Size.medium * 2

private fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val side = by.roundToPx()
    val width = constraints.maxWidth + side * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-side, 0) }
}

/**
 * The previews' width and the gap between them, picked together so the row ends on 40% of a
 * preview: that cut preview is what says the row scrolls. [room] is what the row really shows,
 * from the first preview's left edge to where the row is cut.
 *
 * Rounds 10 and 12 only moved the gap (12 to 20dp) with the preview fixed at 110dp, then fell back
 * to 16dp when no gap fit; round 13 moved the width too. Round 13 still showed 20% and not 40%: it
 * took the room from the row's own width, which bleeds 32dp past the content to reach the screen's
 * edge, but the step's card clips it 16dp before that edge. So the room is now read from what is
 * on screen ([shownRoom]), whatever clips the row.
 */
private fun themeRowSizing(room: Dp): Pair<Dp, Dp> {
    val peek = 0.4f
    var best: Pair<Dp, Dp>? = null
    var bestScore = Float.MAX_VALUE
    for (whole in 1..6) {
        for (gap in listOf(16, 14, 12, 18, 20)) {
            // room = whole * (width + gap) + peek * width
            val width = (room.value - whole * gap) / (whole + peek)
            if (width !in 96f..124f) continue
            val score = abs(width - THEME_ITEM_DEFAULT_WIDTH.value) + abs(gap - 16) * 0.5f
            if (score < bestScore) {
                bestScore = score
                best = width.dp to gap.dp
            }
        }
    }
    return best ?: (THEME_ITEM_DEFAULT_WIDTH to Size.medium)
}

/**
 * Reports the room a bled theme row really shows, from its first preview (one [THEME_ROW_BLEED]
 * in) to where it is cut: the row's bounds clipped by every parent, the step's card included.
 * Read on the viewport, before the scroll, so it does not change with the scroll or the previews.
 */
private fun Modifier.shownRoom(density: Density, onRoom: (Dp) -> Unit): Modifier =
    onGloballyPositioned { coordinates ->
        val left = coordinates.positionInWindow().x
        val right = coordinates.boundsInWindow().right
        val px = right - left - with(density) { THEME_ROW_BLEED.toPx() }
        if (px > 0f) onRoom(with(density) { px.toDp() })
    }

internal class ThemeStep : OnboardingStep {
    override val isComplete: Boolean = true

    private val preferences: PreferencesHelper by injectLazy()

    @Composable
    override fun Content() {
        val context = LocalContext.current

        val nightModePreference = preferences.nightMode()

        val nightMode by nightModePreference.collectAsState()

        val followingSystemTheme by remember(nightMode) {
            derivedStateOf { nightMode == AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM }
        }

        val darkAppTheme by preferences.darkTheme().collectAsState()
        val lightAppTheme by preferences.lightTheme().collectAsState()
        val supportsDynamic = DynamicColors.isDynamicColorAvailable()

        Themes.entries
            .filter {
                (!it.isDarkTheme || it.followsSystem) &&
                    (it.styleRes != R.style.Theme_Tachiyomi_Monet || supportsDynamic)
            }
            .toSet()

        val lightThemes by remember {
            derivedStateOf {
                Themes.entries
                    .filter {
                        (!it.isDarkTheme || it.followsSystem) &&
                            (it.styleRes != R.style.Theme_Tachiyomi_Monet || supportsDynamic)
                    }
                    .toSet()
            }
        }

        val darkThemes by remember {
            derivedStateOf {
                Themes.entries
                    .filter {
                        (it.isDarkTheme || it.followsSystem) &&
                            (it.styleRes != R.style.Theme_Tachiyomi_Monet || supportsDynamic)
                    }
                    .toSet()
            }
        }

        Column(
            modifier = Modifier.padding(Size.medium),
            verticalArrangement = Arrangement.spacedBy(Size.medium),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = stringResource(MR.strings.follow_system_theme))
                Switch(
                    checked = nightMode == AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
                    colors = karasuSwitchColors(
                        SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
                    ),
                    onCheckedChange = {
                        when (it) {
                            true -> {
                                preferences
                                    .nightMode()
                                    .set(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                                (context as? Activity)?.let { activity ->
                                    ActivityCompat.recreate(activity)
                                }
                            }
                            false -> preferences.nightMode().set(context.appDelegateNightMode())
                        }
                    }
                )
            }

            val density = LocalDensity.current
            BoxWithConstraints {
                var shown by remember { mutableStateOf<Dp?>(null) }
                val (itemWidth, gap) = themeRowSizing(shown ?: (maxWidth + THEME_ROW_BLEED))
                Row(
                    modifier = Modifier
                        .bleed(THEME_ROW_BLEED)
                        .shownRoom(density) { shown = it }
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = THEME_ROW_BLEED),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    lightThemes.forEach { theme ->
                        val isSelected =
                            remember(darkAppTheme, lightAppTheme, nightMode) {
                                isSelected(theme, false, darkAppTheme, lightAppTheme, nightMode)
                            }
                        ThemeItem(
                            theme = theme,
                            isDarkTheme = false,
                            selected = isSelected,
                            width = itemWidth,
                            onClick = {
                                themeClicked(
                                    theme,
                                    context,
                                    isSelected = isSelected,
                                    followingSystemTheme = followingSystemTheme,
                                    isDarkTheme = false
                                )
                            }
                        )
                    }
                }
            }
            BoxWithConstraints {
                var shown by remember { mutableStateOf<Dp?>(null) }
                val (itemWidth, gap) = themeRowSizing(shown ?: (maxWidth + THEME_ROW_BLEED))
                Row(
                    modifier = Modifier
                        .bleed(THEME_ROW_BLEED)
                        .shownRoom(density) { shown = it }
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = THEME_ROW_BLEED),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    darkThemes.forEach { theme ->
                        val isSelected =
                            remember(darkAppTheme, lightAppTheme, nightMode) {
                                isSelected(theme, true, darkAppTheme, lightAppTheme, nightMode)
                            }
                        ThemeItem(
                            theme = theme,
                            isDarkTheme = true,
                            selected = isSelected,
                            width = itemWidth,
                            onClick = {
                                themeClicked(
                                    theme,
                                    context,
                                    isSelected = isSelected,
                                    followingSystemTheme = followingSystemTheme,
                                    isDarkTheme = true
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    private fun isSelected(
        theme: Themes,
        isDarkTheme: Boolean,
        darkAppTheme: Themes,
        lightAppTheme: Themes,
        nightMode: Int
    ): Boolean {
        return when (nightMode) {
            AppCompatDelegate.MODE_NIGHT_YES -> darkAppTheme == theme && isDarkTheme
            AppCompatDelegate.MODE_NIGHT_NO -> lightAppTheme == theme && !isDarkTheme
            else ->
                (darkAppTheme == theme && isDarkTheme) || (lightAppTheme == theme && !isDarkTheme)
        }
    }

    private fun themeClicked(
        theme: Themes,
        context: Context,
        isSelected: Boolean,
        followingSystemTheme: Boolean,
        isDarkTheme: Boolean
    ) {
        val nightMode =
            when (isDarkTheme) {
                true -> {
                    preferences.darkTheme().set(theme)
                    AppCompatDelegate.MODE_NIGHT_YES
                }
                false -> {
                    preferences.lightTheme().set(theme)
                    AppCompatDelegate.MODE_NIGHT_NO
                }
            }

        if (followingSystemTheme && isSelected) {
            preferences.nightMode().set(nightMode)
        } else if (!followingSystemTheme) {
            preferences.nightMode().set(nightMode)
        }

        (context as? Activity)?.let { activity -> ActivityCompat.recreate(activity) }
    }
}
