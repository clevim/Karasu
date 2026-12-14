package eu.kanade.tachiyomi.appwidget.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.appwidget.util.CoverGap
import eu.kanade.tachiyomi.appwidget.util.CoverGrid
import eu.kanade.tachiyomi.appwidget.util.DayLabelHeight
import eu.kanade.tachiyomi.appwidget.util.HeaderHeight
import eu.kanade.tachiyomi.appwidget.util.LocalWidgetInk
import eu.kanade.tachiyomi.appwidget.util.coverGrid
import eu.kanade.tachiyomi.appwidget.util.inner
import eu.kanade.tachiyomi.appwidget.util.isWeekLayout
import eu.kanade.tachiyomi.appwidget.util.stringResource
import eu.kanade.tachiyomi.appwidget.util.weekColumns
import eu.kanade.tachiyomi.ui.main.MainActivity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayStyle
import java.util.Locale
import karasu.i18n.MR
import karasu.util.lang.getString

/**
 * @param today whether [covers] are expected today, as opposed to being the next day that has
 *  anything. The header depends on it, and getting it wrong would tell someone a chapter is out
 *  when it is days away.
 * @param week the 7 days from today with their covers, filled only for the tablet layout.
 */
class ReleasesWidgetData(
    val today: Boolean,
    val date: LocalDate?,
    val covers: List<CoverItem>,
    val week: List<Pair<LocalDate, List<CoverItem>>>,
    val weekSeries: Int,
)

@Composable
fun ReleasesWidget(data: ReleasesWidgetData) {
    val context = LocalContext.current
    val size = LocalSize.current
    val inner = size.inner()
    val intent = appIntent(context, MainActivity.SHORTCUT_RELEASE_CALENDAR)

    if (isWeekLayout(size) && data.week.isNotEmpty()) {
        WidgetContainer(intent) {
            Header(
                stringResource(MR.strings.appwidget_this_week),
                context.getString(MR.plurals.appwidget_series_count, data.weekSeries, data.weekSeries),
            )
            WeekStrip(data.week, weekColumns(inner))
        }
        return
    }

    if (data.covers.isEmpty()) {
        MessageWidget(intent, body = stringResource(MR.strings.release_widget_nothing), icon = R.drawable.ic_calendar_month_24dp)
        return
    }
    WidgetContainer(intent) {
        Header(
            stringResource(if (data.today) MR.strings.release_widget_today else MR.strings.release_widget_soon),
            data.date?.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())),
            accent = data.today,
        )
        CoverGridView(data.covers, coverGrid(inner.width, inner.height - HeaderHeight))
    }
}

/** The title on the left and a small chip on the right. */
@Composable
private fun Header(title: String, chip: String?, accent: Boolean = false) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(HeaderHeight).padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = titleStyle(), maxLines = 1, modifier = GlanceModifier.defaultWeight())
        if (chip != null) Chip(chip, accent = accent)
    }
}

/**
 * A small pill of text. [highlighted] gives it a fill; [accent] makes that fill the accent colour
 * in the new look, which keeps raised paper for the rest so the accent marks one thing only.
 */
@Composable
fun Chip(text: String, highlighted: Boolean = true, accent: Boolean = false) {
    val ink = LocalWidgetInk.current
    val fill = when {
        !highlighted -> null
        ink == null -> GlanceTheme.colors.secondaryContainer
        accent -> GlanceTheme.colors.primary
        else -> ink.raised
    }
    val textColor = when {
        !highlighted -> GlanceTheme.colors.onSurfaceVariant
        ink == null -> GlanceTheme.colors.onSecondaryContainer
        accent -> GlanceTheme.colors.onPrimary
        else -> GlanceTheme.colors.onSurface
    }
    Box(
        modifier = GlanceModifier
            .let {
                if (fill != null) {
                    it.background(imageProvider = ImageProvider(R.drawable.appwidget_pill), colorFilter = ColorFilter.tint(fill))
                } else {
                    it
                }
            }
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            maxLines = 1,
        )
    }
}

/** Seven columns, today first and highlighted, each with its day's covers stacked under it. */
@Composable
private fun WeekStrip(week: List<Pair<LocalDate, List<CoverItem>>>, grid: CoverGrid) {
    Row {
        week.take(7).forEachIndexed { i, (date, covers) ->
            Column(
                modifier = GlanceModifier.width(grid.coverWidth + if (i > 0) CoverGap else 0.dp)
                    .padding(start = if (i > 0) CoverGap else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(modifier = GlanceModifier.height(DayLabelHeight).padding(bottom = 4.dp), contentAlignment = Alignment.Center) {
                    Chip(
                        "${date.dayOfWeek.getDisplayName(DayStyle.SHORT, Locale.getDefault())} ${date.dayOfMonth}",
                        highlighted = i == 0,
                        accent = i == 0,
                    )
                }
                covers.take(grid.rows).forEachIndexed { row, item ->
                    MangaCover(item, grid.coverWidth, grid.coverHeight, topGap = if (row > 0) CoverGap else 0.dp)
                }
            }
        }
    }
}
