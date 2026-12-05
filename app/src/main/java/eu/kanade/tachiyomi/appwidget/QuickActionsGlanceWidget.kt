package eu.kanade.tachiyomi.appwidget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.appwidget.components.WidgetContainer
import eu.kanade.tachiyomi.appwidget.components.appIntent
import eu.kanade.tachiyomi.appwidget.util.WidgetPadding
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.main.SearchActivity
import eu.kanade.tachiyomi.ui.source.browse.BrowseSourceController
import karasu.i18n.MR
import karasu.util.lang.getString
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class QuickActionsGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickActionsGlanceWidget()
}

/** Four shortcuts into the app. It shows nothing of the library, so the app lock leaves it alone. */
class QuickActionsGlanceWidget : KarasuGlanceWidget<List<QuickActionsGlanceWidget.Tile>>() {

    class Tile(val label: String, val icon: Int, val intent: Intent)

    override val lockable = false

    override suspend fun load(context: Context, size: DpSize): List<Tile> {
        val lastSource = preferences.lastUsedSources().get()
            // Stored as "id:last used".
            .maxByOrNull { it.substringAfter(":").toLongOrNull() ?: 0L }
            ?.substringBefore(":")?.toLongOrNull()
            ?.let { Injekt.get<SourceManager>().get(it) }
        return listOf(
            Tile(context.getString(MR.strings.library), R.drawable.ic_library_outline_24dp, appIntent(context, MainActivity.SHORTCUT_LIBRARY)),
            // ponytail: opens Browse rather than global search, which needs a query to start from.
            Tile(context.getString(MR.strings.search), R.drawable.ic_search_24dp, appIntent(context, MainActivity.SHORTCUT_BROWSE)),
            if (lastSource != null) {
                Tile(
                    lastSource.name,
                    R.drawable.ic_book_24dp,
                    Intent(context, SearchActivity::class.java)
                        .setAction(MainActivity.SHORTCUT_SOURCE)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(BrowseSourceController.SOURCE_ID_KEY, lastSource.id)
                        // https://issuetracker.google.com/issues/238793260
                        .addCategory("source:${lastSource.id}"),
                )
            } else {
                Tile(context.getString(MR.strings.appwidget_last_source), R.drawable.ic_book_24dp, appIntent(context, MainActivity.SHORTCUT_BROWSE))
            },
            Tile(context.getString(MR.strings.downloads), R.drawable.ic_file_download_24dp, appIntent(context, MainActivity.SHORTCUT_DOWNLOADS)),
        )
    }

    @Composable
    override fun Content(data: List<Tile>) {
        val size = LocalSize.current
        val labels = size.width >= 200.dp
        val twoRows = size.height >= 150.dp && size.width < 300.dp
        WidgetContainer(intent = null, modifier = GlanceModifier.padding(WidgetPadding / 2)) {
            if (twoRows) {
                data.chunked(2).forEachIndexed { i, row ->
                    if (i > 0) Spacer(GlanceModifier.height(6.dp))
                    Row(modifier = GlanceModifier.defaultWeight()) { Tiles(row, labels) }
                }
            } else {
                Row(modifier = GlanceModifier.fillMaxSize()) { Tiles(data, labels) }
            }
        }
    }

    @Composable
    private fun RowScope.Tiles(tiles: List<Tile>, labels: Boolean) {
        tiles.forEachIndexed { i, tile ->
            if (i > 0) Spacer(GlanceModifier.width(6.dp))
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .background(
                        imageProvider = ImageProvider(R.drawable.appwidget_background),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.secondaryContainer),
                    )
                    .clickable(actionStartActivity(tile.intent)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(tile.icon),
                    contentDescription = if (labels) null else tile.label,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer),
                    modifier = GlanceModifier.size(24.dp),
                )
                if (labels) {
                    Text(
                        tile.label,
                        style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 12.sp, textAlign = TextAlign.Center),
                        maxLines = 1,
                        modifier = GlanceModifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
                    )
                }
            }
        }
    }
}
