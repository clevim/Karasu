package eu.kanade.tachiyomi.ui.library.duplicates

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.bluelinelabs.conductor.ControllerChangeHandler
import com.bluelinelabs.conductor.ControllerChangeType
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.manga.MangaDetailsController
import eu.kanade.tachiyomi.util.chapter.MergedSourceSync
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.withIOContext
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import eu.kanade.tachiyomi.source.SourceManager
import karasu.domain.chapter.interactor.GetChapter
import karasu.domain.manga.duplicates.DuplicateGroup
import karasu.domain.manga.duplicates.FindDuplicates
import karasu.domain.manga.duplicates.MergeLibraryEntries
import karasu.domain.manga.interactor.UpdateManga
import karasu.domain.manga.merged.interactor.MergedSources
import karasu.domain.manga.models.MangaUpdate
import karasu.i18n.MR
import karasu.presentation.library.DuplicateEntry
import karasu.presentation.library.DuplicatesScreen
import karasu.util.lang.getString
import uy.kohesive.injekt.injectLazy
import android.R as AR

/** Library entries that look like the same series, to merge into one or drop. */
class DuplicatesController : BaseComposeController() {

    private val findDuplicates: FindDuplicates by injectLazy()
    private val mergeLibraryEntries: MergeLibraryEntries by injectLazy()
    private val mergedSources: MergedSources by injectLazy()
    private val mergedSourceSync: MergedSourceSync by injectLazy()
    private val getChapter: GetChapter by injectLazy()
    private val updateManga: UpdateManga by injectLazy()
    private val sourceManager: SourceManager by injectLazy()

    /** Null while loading. */
    private var groups by mutableStateOf<List<DuplicateGroup<DuplicateEntry>>?>(null)

    @Composable
    override fun ScreenContent() {
        LaunchedEffect(Unit) { reload() }

        DuplicatesScreen(
            groups = groups,
            contentPadding = PaddingValues(bottom = 32.dp),
            onOpen = { entry ->
                entry.manga.id?.let { router.pushController(MangaDetailsController(it).withFadeTransaction()) }
            },
            onMerge = ::confirmMerge,
            onRemove = ::confirmRemove,
        )
    }

    private fun confirmMerge(keeper: DuplicateEntry, duplicate: DuplicateEntry) {
        val activity = activity ?: return
        confirm(
            activity.getString(
                MR.strings.duplicates_merge_confirm,
                duplicate.manga.title,
                duplicate.sourceName,
                keeper.manga.title,
                keeper.sourceName,
            ),
        ) {
            if (mergeLibraryEntries.await(keeper.manga, duplicate.manga)) {
                // The link is already stored; a source that is down syncs on the next update.
                runCatching { mergedSourceSync.await(keeper.manga.id!!) }
                    .onFailure { e -> viewScope.launchUI { this@DuplicatesController.activity?.toast(e.message) } }
            }
        }
    }

    private fun confirmRemove(entry: DuplicateEntry) {
        val activity = activity ?: return
        confirm(activity.getString(MR.strings.duplicates_remove_confirm, entry.manga.title, entry.sourceName)) {
            updateManga.await(MangaUpdate(id = entry.manga.id!!, favorite = false))
        }
    }

    private fun confirm(message: String, action: suspend () -> Unit) {
        activity?.materialAlertDialog()
            ?.setMessage(message)
            ?.setNegativeButton(AR.string.cancel, null)
            ?.setPositiveButton(AR.string.ok) { _, _ ->
                groups = null
                viewScope.launchUI {
                    withIOContext { action() }
                    reload()
                }
            }
            ?.show()
    }

    override fun onChangeEnded(handler: ControllerChangeHandler, type: ControllerChangeType) {
        super.onChangeEnded(handler, type)
        // The details page can remove or merge an entry too.
        if (type == ControllerChangeType.POP_ENTER) {
            viewScope.launchUI { reload() }
        }
    }

    /**
     * Round 27: an uninstalled extension's source used to show as its bare numeric id. Now it
     * reads "Source not installed", with the name when Karasu still remembers it.
     */
    private fun sourceLabel(context: android.content.Context, sourceId: Long): String {
        val source = sourceManager.getOrStub(sourceId)
        if (source !is SourceManager.StubSource) return source.toString()
        val name = source.name.takeUnless { it == sourceId.toString() }
        return if (name != null) {
            context.getString(MR.strings.source_not_installed_, name)
        } else {
            context.getString(MR.strings.source_not_installed)
        }
    }

    private suspend fun reload() {
        val activity = activity ?: return
        groups = withIOContext {
            findDuplicates.await().map { group ->
                val entries = group.entries.map { manga ->
                    DuplicateEntry(
                        manga = manga,
                        sourceName = sourceLabel(activity, manga.source),
                        chapters = getChapter.awaitAll(manga.id!!, false).size,
                        mergedSources = mergedSources.await(manga.id!!).map { it.source }.toSet(),
                    )
                }
                DuplicateGroup(entries, group.sameId)
            }
        }
    }
}
