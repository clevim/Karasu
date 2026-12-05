package eu.kanade.tachiyomi.ui.library.errors

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.bluelinelabs.conductor.ControllerChangeHandler
import com.bluelinelabs.conductor.ControllerChangeType
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.migration.manga.design.PreMigrationController
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.withIOContext
import karasu.domain.library.decodeUpdateErrors
import karasu.domain.manga.interactor.GetManga
import karasu.presentation.library.UpdateError
import karasu.presentation.library.UpdateErrorsScreen
import uy.kohesive.injekt.injectLazy

/** What failed in the last library update, per series, including one-off and network errors. */
class UpdateErrorsController : BaseComposeController() {

    private val preferences: PreferencesHelper by injectLazy()
    private val getManga: GetManga by injectLazy()
    private val sourceManager: SourceManager by injectLazy()

    private var errors by mutableStateOf(emptyList<UpdateError>())

    @Composable
    override fun ScreenContent() {
        LaunchedEffect(Unit) { reload() }

        UpdateErrorsScreen(
            errors = errors,
            contentPadding = PaddingValues(bottom = 32.dp),
            onMigrate = { error ->
                PreMigrationController.navigateToMigration(
                    skipPre = false,
                    router = router,
                    mangaIds = listOf(error.mangaId),
                )
            },
        )
    }

    override fun onChangeEnded(handler: ControllerChangeHandler, type: ControllerChangeType) {
        super.onChangeEnded(handler, type)
        // Migration pops back here, and what was migrated has to leave the list.
        if (type == ControllerChangeType.POP_ENTER) {
            viewScope.launchUI { reload() }
        }
    }

    private suspend fun reload() {
        errors = withIOContext {
            decodeUpdateErrors(preferences.lastUpdateErrors().get())
                .mapNotNull { (id, message) ->
                    val manga = getManga.awaitById(id)?.takeIf { it.favorite } ?: return@mapNotNull null
                    UpdateError(id, manga.title, sourceManager.getOrStub(manga.source).name, message)
                }
                .sortedBy { it.title }
        }
    }
}
