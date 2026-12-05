package eu.kanade.tachiyomi.appwidget.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.appwidget.util.CoverGap
import eu.kanade.tachiyomi.appwidget.util.CoverGrid
import eu.kanade.tachiyomi.appwidget.util.appWidgetInnerRadius
import eu.kanade.tachiyomi.appwidget.util.widgetCover
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.ui.main.SearchActivity

/** One cover on a widget. [badge] is a count drawn on its corner, hidden at 0. */
class CoverItem(val mangaId: Long, val title: String, val bitmap: Bitmap?, val badge: Int = 0)

/**
 * Decodes covers for [mangas], once per manga even when it shows up twice, so a widget that lays
 * the same series out in two places pays for one bitmap.
 */
class CoverLoader(private val context: Context) {
    private val decoded = mutableMapOf<Long, Bitmap?>()

    suspend fun item(manga: Manga, badge: Int = 0): CoverItem? {
        val id = manga.id ?: return null
        val bitmap = if (id in decoded) decoded[id] else context.widgetCover(manga).also { decoded[id] = it }
        return CoverItem(id, manga.title, bitmap, badge)
    }
}

fun mangaIntent(context: Context, mangaId: Long): Intent =
    SearchActivity.openMangaIntent(context, mangaId, true)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // https://issuetracker.google.com/issues/238793260
        .addCategory(mangaId.toString())

@Composable
fun CoverImage(bitmap: Bitmap?, title: String, modifier: GlanceModifier) {
    Image(
        provider = if (bitmap != null) ImageProvider(bitmap) else ImageProvider(R.drawable.appwidget_cover_error),
        contentDescription = title,
        modifier = modifier.appWidgetInnerRadius(),
        contentScale = ContentScale.Crop,
    )
}

/**
 * A cover that opens its series, with the unread badge when it has one.
 *
 * The gaps are padding inside the cover's own box rather than spacers: a Glance row or column keeps
 * only its first 10 children, and a spacer between every cover would halve that.
 */
@Composable
fun MangaCover(
    item: CoverItem,
    width: Dp,
    height: Dp,
    startGap: Dp = 0.dp,
    topGap: Dp = 0.dp,
    intent: Intent = mangaIntent(LocalContext.current, item.mangaId),
) {
    Box(
        modifier = GlanceModifier
            .size(width + startGap, height + topGap)
            .padding(start = startGap, top = topGap)
            .clickable(actionStartActivity(intent)),
    ) {
        CoverImage(item.bitmap, item.title, GlanceModifier.fillMaxSize())
        if (item.badge > 0) {
            Box(modifier = GlanceModifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.TopEnd) {
                Box(
                    modifier = GlanceModifier
                        .background(
                            imageProvider = ImageProvider(R.drawable.appwidget_pill),
                            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                        )
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        item.badge.toString(),
                        style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }
        }
    }
}

/** [covers] laid out row by row in [grid], left-aligned so a short last row does not drift to the middle. */
@Composable
fun CoverGridView(covers: List<CoverItem>, grid: CoverGrid) {
    Column {
        covers.take(grid.count).chunked(grid.columns).forEachIndexed { row, items ->
            CoverRow(items, grid.coverWidth, grid.coverHeight, topGap = if (row > 0) CoverGap else 0.dp)
        }
    }
}

@Composable
fun CoverRow(covers: List<CoverItem>, width: Dp, height: Dp, topGap: Dp = 0.dp) {
    Row {
        covers.take(10).forEachIndexed { i, item ->
            MangaCover(item, width, height, startGap = if (i > 0) CoverGap else 0.dp, topGap = topGap)
        }
    }
}
