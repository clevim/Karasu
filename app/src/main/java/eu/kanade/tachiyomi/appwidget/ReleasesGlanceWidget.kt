package eu.kanade.tachiyomi.appwidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import eu.kanade.tachiyomi.appwidget.components.CoverLoader
import eu.kanade.tachiyomi.appwidget.components.ReleasesWidget
import eu.kanade.tachiyomi.appwidget.components.ReleasesWidgetData
import eu.kanade.tachiyomi.appwidget.util.HeaderHeight
import eu.kanade.tachiyomi.appwidget.util.coverGrid
import eu.kanade.tachiyomi.appwidget.util.inner
import eu.kanade.tachiyomi.appwidget.util.isWeekLayout
import eu.kanade.tachiyomi.appwidget.util.weekColumns
import karasu.domain.manga.interval.GetReleaseSchedule
import karasu.domain.manga.interval.ReleaseEstimate
import karasu.domain.manga.interval.calendar
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Home screen widget showing what is expected to release today.
 *
 * Falls forward to the next day that has something rather than sitting empty: a widget that says
 * nothing on the days nothing is due would be blank most of the week, and a blank widget is one
 * the user removes. The header says which of the two it is showing, so the fallback never reads
 * as "these are out now". On a tablet it lays the whole week out instead.
 */
class ReleasesGlanceWidget : KarasuGlanceWidget<ReleasesWidgetData>() {

    override suspend fun load(context: Context, size: DpSize): ReleasesWidgetData {
        val categories = preferences.releaseScheduleCategories().get()
            .mapNotNull { it.toIntOrNull() }
            .toSet()
        val grace = ReleaseEstimate.graceOf(preferences.releaseMissGraceDays().get())
        val calendar = Injekt.get<GetReleaseSchedule>()
            .await(categories, onlyCaughtUp = preferences.releaseCalendarOnlyCaughtUp().get())
            .calendar(dayCount = 7, grace = grace)

        val today = calendar.days.first()
        val shown = today.takeIf { it.releases.isNotEmpty() }
            ?: calendar.days.drop(1).firstOrNull { it.releases.isNotEmpty() }
        val inner = size.inner()
        val take = coverGrid(inner.width, inner.height - HeaderHeight).count
        val covers = CoverLoader(context)

        val week = if (isWeekLayout(size)) {
            val perDay = weekColumns(inner).rows
            calendar.days.map { day -> day.date to day.releases.take(perDay).mapNotNull { covers.item(it.manga) } }
        } else {
            emptyList()
        }

        return ReleasesWidgetData(
            today = shown === today,
            date = shown?.date,
            covers = shown?.releases.orEmpty().take(take).mapNotNull { covers.item(it.manga) },
            week = week,
            weekSeries = calendar.days.flatMap { it.releases }.distinctBy { it.manga.id }.size,
        )
    }

    @Composable
    override fun Content(data: ReleasesWidgetData) = ReleasesWidget(data)
}
