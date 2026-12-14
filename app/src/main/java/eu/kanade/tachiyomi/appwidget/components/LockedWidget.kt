package eu.kanade.tachiyomi.appwidget.components

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.appwidget.util.LocalWidgetInk
import eu.kanade.tachiyomi.appwidget.util.WidgetPadding
import eu.kanade.tachiyomi.appwidget.util.appWidgetBackgroundRadius
import eu.kanade.tachiyomi.appwidget.util.stringResource
import eu.kanade.tachiyomi.ui.main.MainActivity
import karasu.i18n.MR

/*
 * Pieces every widget is built from, so they all share one look: surface background, 12dp padding,
 * a 14sp title and 12sp secondary text. With the new look on (LocalWidgetInk) the same pieces wear
 * it: the page colour with a hairline edge, serif titles, raised paper cards, the crow emblem.
 */

/** Whether the widgets wear the new look. */
@Composable
fun isInk() = LocalWidgetInk.current != null

@Composable
fun titleStyle(size: Int = 14): TextStyle {
    // A widget cannot load the app's Mincho, so the system serif stands in for it.
    val ink = isInk()
    return TextStyle(
        color = GlanceTheme.colors.onSurface,
        fontSize = size.sp,
        fontWeight = if (ink && size >= 20) FontWeight.Bold else FontWeight.Medium,
        fontFamily = if (ink) FontFamily.Serif else null,
    )
}

@Composable
fun bodyStyle() = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp)

/** Opens the app, on [action]'s screen when given. */
fun appIntent(context: Context, action: String? = null): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

@Composable
fun WidgetContainer(
    intent: Intent?,
    modifier: GlanceModifier = GlanceModifier.padding(WidgetPadding),
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ink = LocalWidgetInk.current
    if (ink != null) {
        // The hairline is the outer box showing 1dp around the page: RemoteViews draw no borders.
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .background(
                    imageProvider = ImageProvider(R.drawable.appwidget_background),
                    colorFilter = ColorFilter.tint(ink.hairline),
                )
                .appWidgetBackgroundRadius()
                .let { if (intent != null) it.clickable(actionStartActivity(intent)) else it }
                .padding(1.dp),
        ) {
            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(
                        imageProvider = ImageProvider(R.drawable.appwidget_background),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.widgetBackground),
                    )
                    .appWidgetBackgroundRadius()
                    .then(modifier),
                horizontalAlignment = horizontalAlignment,
                verticalAlignment = verticalAlignment,
                content = content,
            )
        }
        return
    }
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            // A tinted shape rather than a plain colour, so the corners stay round before Android 12.
            .background(
                imageProvider = ImageProvider(R.drawable.appwidget_background),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.widgetBackground),
            )
            .appWidgetBackgroundRadius()
            .let { if (intent != null) it.clickable(actionStartActivity(intent)) else it }
            .then(modifier),
        horizontalAlignment = horizontalAlignment,
        verticalAlignment = verticalAlignment,
        content = content,
    )
}

/**
 * A raised paper card of the new look, with its hairline edge, or [fallback]'s flat tint in the old
 * one. [content] goes on the card.
 */
@Composable
fun RaisedCard(
    modifier: GlanceModifier,
    fallback: ColorProvider,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ink = LocalWidgetInk.current
    if (ink == null) {
        Column(
            modifier = modifier.background(
                imageProvider = ImageProvider(R.drawable.appwidget_background),
                colorFilter = ColorFilter.tint(fallback),
            ),
            horizontalAlignment = horizontalAlignment,
            verticalAlignment = verticalAlignment,
            content = content,
        )
        return
    }
    Box(
        modifier = modifier
            .background(imageProvider = ImageProvider(R.drawable.appwidget_inner), colorFilter = ColorFilter.tint(ink.hairline))
            .padding(1.dp),
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(imageProvider = ImageProvider(R.drawable.appwidget_inner), colorFilter = ColorFilter.tint(ink.raised)),
            horizontalAlignment = horizontalAlignment,
            verticalAlignment = verticalAlignment,
            content = content,
        )
    }
}

/** The crow's head on its sun, the emblem of the app's empty screens: sun in the accent, crow in the ink. */
@Composable
fun Emblem(size: Dp) {
    Box(modifier = GlanceModifier.size(size)) {
        Image(
            provider = ImageProvider(R.drawable.karasu_emblem_head_sun),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.secondary),
            modifier = GlanceModifier.fillMaxSize(),
        )
        Image(
            provider = ImageProvider(R.drawable.karasu_emblem_head_body),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
            modifier = GlanceModifier.fillMaxSize(),
        )
    }
}

/**
 * A centred message: the empty, locked and error states. In the new look [icon] gives way to the
 * crow emblem, as on the app's empty screens, unless [keepIcon] (the lock means something).
 */
@Composable
fun MessageWidget(
    intent: Intent,
    title: String? = null,
    body: String? = null,
    icon: Int? = null,
    button: String? = null,
    keepIcon: Boolean = false,
) {
    WidgetContainer(
        intent = intent,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isInk() && !keepIcon && LocalSize.current.height >= 100.dp) {
            Emblem(40.dp)
            Spacer(GlanceModifier.height(6.dp))
        } else if (icon != null) {
            Image(
                provider = ImageProvider(icon),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.size(24.dp),
            )
            Spacer(GlanceModifier.height(6.dp))
        }
        if (title != null) {
            Text(title, style = titleStyle().copy(textAlign = TextAlign.Center), maxLines = 2)
        }
        if (body != null) {
            Text(body, style = bodyStyle().copy(textAlign = TextAlign.Center), maxLines = 3)
        }
        if (button != null) {
            Spacer(GlanceModifier.height(8.dp))
            PillButton(button)
        }
    }
}

/** A filled, fully rounded button. The tap goes to whatever [modifier] or the parent sets. */
@Composable
fun PillButton(text: String, modifier: GlanceModifier = GlanceModifier) {
    Box(
        modifier = modifier
            .height(32.dp)
            .background(
                imageProvider = ImageProvider(R.drawable.appwidget_pill),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

@Composable
fun LockedWidget() {
    // Nothing of the library shows while the app is locked, not even a title.
    MessageWidget(
        intent = appIntent(LocalContext.current),
        body = stringResource(MR.strings.appwidget_tap_to_unlock),
        icon = R.drawable.ic_lock_24dp,
        keepIcon = true,
    )
}

@Composable
fun ErrorWidget() {
    MessageWidget(
        intent = appIntent(LocalContext.current),
        body = stringResource(MR.strings.appwidget_load_failed),
        button = stringResource(MR.strings.appwidget_open_app),
    )
}
