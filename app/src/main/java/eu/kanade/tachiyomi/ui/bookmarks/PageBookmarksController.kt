package eu.kanade.tachiyomi.ui.bookmarks

import eu.kanade.tachiyomi.util.isTablet
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.Icons
import karasu.presentation.component.EmptyScreen
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import karasu.presentation.KarasuGridScaffold
import karasu.presentation.theme.inkTitleSmall
import karasu.presentation.theme.LocalInkStyle
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import android.app.Activity
import android.os.Bundle
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import karasu.presentation.component.ink.InkBrushLoading
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.bundleOf
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.system.setTextInput
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.withIOContext
import karasu.data.manga.PageBookmark
import karasu.data.manga.PageBookmarks
import karasu.domain.chapter.interactor.GetChapter
import karasu.domain.manga.interactor.GetManga
import karasu.domain.manga.models.cover
import karasu.i18n.MR
import karasu.presentation.manga.components.MangaCover
import karasu.presentation.manga.components.MangaCoverRatio
import karasu.util.lang.getString
import uy.kohesive.injekt.injectLazy
import android.R as AR

/** The saved pages as a gallery: of one series when opened from it, otherwise of all of them. */
class PageBookmarksController(bundle: Bundle? = null) : BaseComposeController(bundle) {

    constructor(mangaId: Long) : this(bundleOf(MANGA_ID to mangaId))

    private val pageBookmarks: PageBookmarks by injectLazy()
    private val getManga: GetManga by injectLazy()
    private val getChapter: GetChapter by injectLazy()

    private class Entry(val bookmark: PageBookmark, val manga: Manga, val chapter: Chapter?)

    /** Null until first read, so the empty message doesn't flash. */
    private var entries by mutableStateOf<List<Entry>?>(null)

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun ScreenContent() {
        LaunchedEffect(Unit) { reload() }
        val ink = LocalInkStyle.current

        val gridState = rememberLazyGridState()
        KarasuGridScaffold(title = stringResource(MR.strings.saved_pages), gridState = gridState) { innerPadding ->
        if (entries == null) {
            // Still reading: the brush, so the screen is never blank.
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                InkBrushLoading(size = 56.dp)
            }
            return@KarasuGridScaffold
        }
        if (entries?.isEmpty() == true) {
            EmptyScreen(
                image = Icons.Outlined.BookmarkBorder,
                message = stringResource(MR.strings.no_saved_pages),
                isTablet = isTablet(),
                modifier = Modifier.fillMaxSize().padding(innerPadding),
            )
            return@KarasuGridScaffold
        }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(112.dp),
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            // The same 16dp side margin as every other list and card.
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                entries.orEmpty(),
                key = { "${it.bookmark.mangaId}|${it.bookmark.chapterUrl}|${it.bookmark.page}" },
            ) { entry ->
                Column(
                    modifier = Modifier
                        .then(
                            // Design A: each saved page is a small raised card.
                            if (ink) {
                                Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                            } else {
                                Modifier
                            },
                        )
                        .combinedClickable(
                            onClick = { open(entry) },
                            onLongClick = { edit(entry) },
                        )
                        .then(if (ink) Modifier.padding(8.dp) else Modifier),
                ) {
                    val picture = pageBookmarks.thumbnail(entry.bookmark)
                    MangaCover(
                        data = if (picture.exists()) picture else entry.manga.cover(),
                        ratio = MangaCoverRatio.BOOK,
                    )
                    Text(
                        text = entry.manga.title,
                        style = if (ink) MaterialTheme.typography.inkTitleSmall else MaterialTheme.typography.labelLarge,
                        modifier = if (ink) Modifier.padding(top = 6.dp) else Modifier,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(
                            entry.chapter?.name,
                            stringResource(MR.strings.page_, entry.bookmark.page + 1),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (entry.bookmark.note.isNotBlank()) {
                        Text(
                            text = entry.bookmark.note,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        }
    }

    override fun onActivityResumed(activity: Activity) {
        super.onActivityResumed(activity)
        // The reader is its own activity, and pages can be saved or removed while in it.
        if (isAttached) viewScope.launchUI { reload() }
    }

    private suspend fun reload() {
        val mangaId = args.getLong(MANGA_ID, -1L)
        // A failed read is an empty gallery, never a blank screen that waits forever.
        entries = try {
            load(mangaId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(e) { "Failed to read saved pages" }
            emptyList()
        }
    }

    private suspend fun load(mangaId: Long): List<Entry> =
        withIOContext {
            val saved = if (mangaId == -1L) pageBookmarks.getAll() else pageBookmarks.getByManga(mangaId)
            val series = saved.map { it.mangaId }.distinct().associateWith { id ->
                getManga.awaitById(id)?.let { manga ->
                    // The reader's own list, so what is found here is what it can open.
                    val chapters = getChapter.awaitAll(manga, true)
                    manga to (chapters + chapters.flatMap { it.alternates })
                }
            }
            saved.mapNotNull { bookmark ->
                val (manga, chapters) = series[bookmark.mangaId] ?: return@mapNotNull null
                // ponytail: two merged sources using the same chapter url resolve to whichever
                // comes first; store the source id with the bookmark if that ever happens.
                Entry(bookmark, manga, chapters.find { it.url == bookmark.chapterUrl })
            }
        }

    private fun open(entry: Entry) {
        val activity = activity ?: return
        val chapter = entry.chapter ?: run {
            activity.toast(MR.strings.chapter_not_found)
            return
        }
        activity.startActivity(
            ReaderActivity.newIntent(activity, entry.manga, chapter, page = entry.bookmark.page),
        )
    }

    private fun edit(entry: Entry) {
        val activity = activity ?: return
        var note = entry.bookmark.note
        activity.materialAlertDialog()
            .setTitle(entry.manga.title)
            .setTextInput(hint = activity.getString(MR.strings.page_note_hint), prefill = note) { note = it }
            .setPositiveButton(AR.string.ok) { _, _ ->
                viewScope.launchUI {
                    withIOContext { pageBookmarks.updateNote(entry.bookmark, note.trim()) }
                    reload()
                }
            }
            .setNeutralButton(activity.getString(MR.strings.remove)) { _, _ ->
                viewScope.launchUI {
                    withIOContext { pageBookmarks.delete(entry.bookmark) }
                    reload()
                }
            }
            .setNegativeButton(AR.string.cancel, null)
            .show()
    }

    private companion object {
        const val MANGA_ID = "manga_id"
    }
}
