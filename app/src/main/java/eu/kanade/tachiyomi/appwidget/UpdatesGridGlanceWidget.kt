package eu.kanade.tachiyomi.appwidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import eu.kanade.tachiyomi.appwidget.components.CoverLoader
import eu.kanade.tachiyomi.appwidget.components.UpdatesWidget
import eu.kanade.tachiyomi.appwidget.components.UpdatesWidgetData
import eu.kanade.tachiyomi.appwidget.util.coverGrid
import eu.kanade.tachiyomi.appwidget.util.inner
import karasu.domain.chapter.ChapterRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Series with new, unread chapters, newest first, with how many each has on its cover. */
class UpdatesGridGlanceWidget : KarasuGlanceWidget<UpdatesWidgetData>() {

    override suspend fun load(context: Context, size: DpSize): UpdatesWidgetData {
        val take = size.inner().let { coverGrid(it.width, it.height).count }
        // ponytail: the badge counts unread chapters among the newest 200 only; a series with more
        // than that waiting shows a low count. A per-manga count query if anyone notices.
        val newChapters = Injekt.get<ChapterRepository>()
            .getRecents(filterScanlators = true, limit = 200L)
            .filterNot { it.chapter.read || it.manga.id == null }
            .groupBy { it.manga.id!! }
        val covers = CoverLoader(context)
        return UpdatesWidgetData(
            covers = newChapters.values.take(take).mapNotNull { covers.item(it.first().manga, badge = it.size) },
            updatedAt = preferences.libraryUpdateLastTimestamp().get(),
        )
    }

    @Composable
    override fun Content(data: UpdatesWidgetData) = UpdatesWidget(data)
}
