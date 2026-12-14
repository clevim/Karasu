package eu.kanade.tachiyomi.appwidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.Text
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.appwidget.components.WidgetContainer
import eu.kanade.tachiyomi.appwidget.components.appIntent
import eu.kanade.tachiyomi.appwidget.components.bodyStyle
import eu.kanade.tachiyomi.appwidget.components.titleStyle
import eu.kanade.tachiyomi.appwidget.util.LocalWidgetInk
import eu.kanade.tachiyomi.appwidget.util.inner
import eu.kanade.tachiyomi.appwidget.util.stringResource
import eu.kanade.tachiyomi.appwidget.util.weekBuckets
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.more.stats.StatsHelper.getReadDuration
import java.time.LocalDate
import java.time.ZoneId
import karasu.data.DatabaseHandler
import karasu.i18n.MR
import karasu.util.lang.getString
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class WeekGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekGlanceWidget()
}

/**
 * Chapters opened and time spent reading over the last 7 days.
 *
 * History keeps one row per chapter with its total reading time and the last time it was opened, so
 * the time of a chapter started before the window and finished inside it counts whole. That is why
 * the widget says "about".
 */
class WeekGlanceWidget : KarasuGlanceWidget<WeekGlanceWidget.Data>() {

    /** [days] holds the chapters per day, the last one being today. */
    class Data(val days: IntArray, val timeRead: Long)

    override suspend fun load(context: Context, size: DpSize): Data {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val since = today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        val rows = Injekt.get<DatabaseHandler>().awaitList {
            historyQueries.getReadSince(since) { lastRead, timeRead -> (lastRead ?: 0L) to (timeRead ?: 0L) }
        }
        return Data(weekBuckets(rows.map { it.first }, today, zone), rows.sumOf { it.second })
    }

    @Composable
    override fun Content(data: Data) {
        val context = LocalContext.current
        val size = LocalSize.current
        val chapters = data.days.sum()
        WidgetContainer(intent = appIntent(context, MainActivity.SHORTCUT_RECENTLY_READ)) {
            Text(stringResource(MR.strings.appwidget_last_7_days), style = bodyStyle(), maxLines = 1)
            Text(
                context.getString(MR.plurals.chapters_plural, chapters, chapters),
                style = titleStyle(size = 24),
                maxLines = 1,
            )
            if (size.height >= 150.dp) Bars(data.days, size.inner().height)
            Spacer(GlanceModifier.defaultWeight())
            if (data.timeRead > 0) {
                Text(
                    stringResource(MR.strings.appwidget_reading_time_approx, data.timeRead.getReadDuration()),
                    style = bodyStyle(),
                    maxLines = 1,
                )
            }
        }
    }

    /** One bar a day, today's in the accent colour. A day with nothing keeps a stub so the week stays readable. */
    @Composable
    private fun Bars(days: IntArray, innerHeight: Dp) {
        val max = days.max().coerceAtLeast(1)
        val tallest = (innerHeight - 80.dp).coerceIn(16.dp, 96.dp)
        Row(
            modifier = GlanceModifier.fillMaxWidth().height(tallest).padding(top = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // Gaps are padding, not spacers: a Glance row keeps only its first 10 children.
            days.forEachIndexed { i, count ->
                Box(
                    modifier = GlanceModifier.defaultWeight().padding(horizontal = 2.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(((tallest - 8.dp) * count / max).coerceAtLeast(3.dp))
                            .background(
                                imageProvider = ImageProvider(R.drawable.appwidget_pill),
                                colorFilter = ColorFilter.tint(
                                    if (i == days.lastIndex) {
                                        GlanceTheme.colors.primary
                                    } else {
                                        LocalWidgetInk.current?.hairline ?: GlanceTheme.colors.surfaceVariant
                                    },
                                ),
                            ),
                    ) {}
                }
            }
        }
    }
}
