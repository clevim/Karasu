package eu.kanade.tachiyomi.appwidget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.Text
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.appwidget.components.Chip
import eu.kanade.tachiyomi.appwidget.components.CoverImage
import eu.kanade.tachiyomi.appwidget.components.CoverItem
import eu.kanade.tachiyomi.appwidget.components.CoverLoader
import eu.kanade.tachiyomi.appwidget.components.CoverRow
import eu.kanade.tachiyomi.appwidget.components.MessageWidget
import eu.kanade.tachiyomi.appwidget.components.PillButton
import eu.kanade.tachiyomi.appwidget.components.WidgetContainer
import eu.kanade.tachiyomi.appwidget.components.appIntent
import eu.kanade.tachiyomi.appwidget.components.bodyStyle
import eu.kanade.tachiyomi.appwidget.components.mangaIntent
import eu.kanade.tachiyomi.appwidget.components.titleStyle
import eu.kanade.tachiyomi.appwidget.util.CoverGap
import eu.kanade.tachiyomi.appwidget.util.ContinueLayout
import eu.kanade.tachiyomi.appwidget.util.HeroDecodeSize
import eu.kanade.tachiyomi.appwidget.util.LocalWidgetInk
import eu.kanade.tachiyomi.appwidget.util.appWidgetBackgroundRadius
import eu.kanade.tachiyomi.appwidget.util.continueLayoutFor
import eu.kanade.tachiyomi.appwidget.util.inner
import eu.kanade.tachiyomi.appwidget.util.stringResource
import eu.kanade.tachiyomi.appwidget.util.widgetCover
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.recents.RecentsPresenter
import eu.kanade.tachiyomi.util.chapter.ChapterUtil.Companion.preferredChapterName
import karasu.domain.chapter.interactor.GetChapter
import karasu.domain.history.HistoryRepository
import karasu.i18n.MR
import karasu.util.lang.getString
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class ContinueReadingGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ContinueReadingGlanceWidget()
}

/** The chapter to pick up next, from the series read last, and the series read before it. */
class ContinueReadingGlanceWidget : KarasuGlanceWidget<ContinueReadingGlanceWidget.Data>() {

    class Data(val hero: Hero?, val recent: List<CoverItem>)

    class Hero(
        val mangaId: Long,
        val title: String,
        val chapter: String,
        /** Page progress through [chapter], or null when it has not been opened. */
        val pages: Pair<Int, Int>?,
        val unread: Int,
        val cover: Bitmap?,
        val reader: Intent,
    )

    override suspend fun load(context: Context, size: DpSize): Data {
        val rows = Injekt.get<HistoryRepository>().getRecentsBySeries(filterScanlators = true, limit = 7L)
        // The latest series that still has something to read. When every one is caught up, the last
        // chapter read stays on show rather than an empty widget.
        val (picked, chapter) = rows.firstNotNullOfOrNull { row ->
            val next = if (!row.chapter.read) row.chapter else RecentsPresenter.getNextChapter(row.manga)
            next?.let { row to it }
        } ?: rows.firstOrNull()?.let { it to it.chapter } ?: return Data(null, emptyList())

        val manga = picked.manga
        val mangaId = manga.id!!
        val total = chapter.last_page_read + chapter.pages_left
        val hero = Hero(
            mangaId = mangaId,
            title = manga.title,
            chapter = chapter.preferredChapterName(context, manga, preferences),
            pages = (chapter.last_page_read + 1 to total).takeIf { !chapter.read && (chapter.last_page_read > 0 || chapter.pages_left > 0) },
            unread = Injekt.get<GetChapter>().awaitUnread(mangaId, true).size,
            cover = context.widgetCover(manga, HeroDecodeSize),
            reader = ReaderActivity.newIntent(context, manga, chapter)
                // https://issuetracker.google.com/issues/238793260
                .addCategory("chapter:${chapter.id}"),
        )

        val layout = continueLayoutFor(size)
        val covers = CoverLoader(context)
        val recent = if (layout == ContinueLayout.WIDE || layout == ContinueLayout.TABLET) {
            rows.filter { it !== picked }.take(6).mapNotNull { covers.item(it.manga) }
        } else {
            emptyList()
        }
        return Data(hero, recent)
    }

    @Composable
    override fun Content(data: Data) {
        val context = LocalContext.current
        val hero = data.hero
        if (hero == null) {
            MessageWidget(
                intent = appIntent(context, MainActivity.SHORTCUT_RECENTLY_READ),
                title = stringResource(MR.strings.appwidget_nothing_read),
                body = stringResource(MR.strings.appwidget_nothing_read_hint),
                icon = R.drawable.ic_history_24dp,
            )
            return
        }
        val size = LocalSize.current
        val inner = size.inner()
        when (continueLayoutFor(size)) {
            ContinueLayout.COVER -> CoverOnly(hero)
            ContinueLayout.ROW -> WidgetContainer(hero.reader, verticalAlignment = Alignment.CenterVertically) {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val h = inner.height.coerceAtMost(72.dp)
                    CoverImage(hero.cover, hero.title, GlanceModifier.size(h / 1.5f, h))
                    Column(modifier = GlanceModifier.defaultWeight().padding(horizontal = 10.dp)) { Details(hero, progress = false) }
                    PillButton(stringResource(MR.strings.resume), GlanceModifier.clickable(actionStartActivity(hero.reader)))
                }
            }
            ContinueLayout.COMPACT -> WidgetContainer(hero.reader) {
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    CoverImage(hero.cover, hero.title, GlanceModifier.size(48.dp, 72.dp))
                    Column(modifier = GlanceModifier.defaultWeight().padding(start = 8.dp)) { Details(hero, progress = false) }
                }
                Progress(hero)
                Spacer(GlanceModifier.defaultWeight())
                ResumeButton(hero)
            }
            ContinueLayout.WIDE, ContinueLayout.TABLET -> WidgetContainer(hero.reader) {
                val stripHeight = if (data.recent.isEmpty()) 0.dp else RecentStripHeight
                Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    val h = (inner.height - stripHeight).coerceAtMost(HeroDecodeSize.height)
                    CoverImage(hero.cover, hero.title, GlanceModifier.size(h / 1.5f, h))
                    Column(modifier = GlanceModifier.defaultWeight().padding(start = 12.dp)) {
                        Details(hero, progress = true)
                        Spacer(GlanceModifier.defaultWeight())
                        ResumeButton(hero)
                    }
                }
                if (data.recent.isNotEmpty()) RecentStrip(data.recent, inner.width)
            }
        }
    }

    @Composable
    private fun CoverOnly(hero: Hero) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .appWidgetBackgroundRadius()
                .clickable(actionStartActivity(hero.reader)),
            contentAlignment = Alignment.BottomEnd,
        ) {
            CoverImage(hero.cover, hero.title, GlanceModifier.fillMaxSize())
            Box(
                modifier = GlanceModifier
                    .padding(6.dp)
                    .size(28.dp)
                    .background(
                        imageProvider = ImageProvider(R.drawable.appwidget_pill),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                PlayIcon(GlanceModifier.size(18.dp))
            }
        }
    }

    @Composable
    private fun ColumnScope.Details(hero: Hero, progress: Boolean) {
        val context = LocalContext.current
        Text(
            hero.title,
            style = titleStyle(),
            maxLines = 2,
            modifier = GlanceModifier.clickable(actionStartActivity(mangaIntent(context, hero.mangaId))),
        )
        Text(hero.chapter, style = bodyStyle(), maxLines = 1)
        if (progress) {
            hero.pages?.let { (page, total) ->
                Text(stringResource(MR.strings.page_x_of_y, page, total), style = bodyStyle(), maxLines = 1)
            }
            Progress(hero)
            if (hero.unread > 0) {
                Spacer(GlanceModifier.height(6.dp))
                Chip(context.getString(MR.plurals.appwidget_unread_chapters, hero.unread, hero.unread))
            }
        }
    }

    @Composable
    private fun Progress(hero: Hero) {
        val (page, total) = hero.pages ?: return
        LinearProgressIndicator(
            progress = page.toFloat() / total,
            modifier = GlanceModifier.fillMaxWidth().height(4.dp),
            color = GlanceTheme.colors.primary,
            backgroundColor = LocalWidgetInk.current?.hairline ?: GlanceTheme.colors.surfaceVariant,
        )
    }

    @Composable
    private fun ResumeButton(hero: Hero) {
        PillButton(stringResource(MR.strings.resume), GlanceModifier.fillMaxWidth().clickable(actionStartActivity(hero.reader)))
    }

    @Composable
    private fun RecentStrip(recent: List<CoverItem>, width: Dp) {
        Text(
            stringResource(MR.strings.appwidget_recently_read),
            style = bodyStyle(),
            maxLines = 1,
            modifier = GlanceModifier.padding(top = 8.dp, bottom = 4.dp),
        )
        val coverHeight = RecentStripHeight - 32.dp
        val fit = ((width + CoverGap) / (coverHeight / 1.5f + CoverGap)).toInt().coerceAtLeast(1)
        CoverRow(recent.take(fit), coverHeight / 1.5f, coverHeight)
    }

    private companion object {
        /** The "recently read" label and its row of covers. */
        val RecentStripHeight = 104.dp
    }
}

@Composable
private fun PlayIcon(modifier: GlanceModifier) {
    Image(
        provider = ImageProvider(R.drawable.appwidget_ic_play),
        contentDescription = stringResource(MR.strings.resume),
        colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
        modifier = modifier,
    )
}
