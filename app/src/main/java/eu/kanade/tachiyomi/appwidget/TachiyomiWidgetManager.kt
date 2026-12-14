package eu.kanade.tachiyomi.appwidget

import kotlin.coroutines.cancellation.CancellationException
import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class TachiyomiWidgetManager {

    /**
     * Redraws every widget on the home screen.
     *
     * Leaving the app calls this, so without [force] it does nothing within a minute of the last
     * redraw: every redraw decodes every cover again.
     */
    suspend fun Context.init(force: Boolean = false) {
        val now = System.currentTimeMillis()
        // ponytail: one debounce for all widgets; per-widget timestamps if one ever needs fresher data.
        if (!force && now - lastRefresh < DEBOUNCE_MS) return
        lastRefresh = now
        refresh(
            ContinueReadingGlanceWidget(),
            UpdatesGridGlanceWidget(),
            ReleasesGlanceWidget(),
            WeekGlanceWidget(),
            QuickActionsGlanceWidget(),
        )
    }

    /** Redraws the widgets that change when a chapter is read. */
    suspend fun Context.refreshReading() = refresh(ContinueReadingGlanceWidget(), WeekGlanceWidget())

    companion object {
        private const val DEBOUNCE_MS = 60_000L

        @Volatile
        private var lastRefresh = 0L

        /**
         * Bumped on every refresh. A widget whose session is still open only recomposes on update,
         * it does not load again, so it watches this instead.
         */
        val tick = MutableStateFlow(0L)

        private suspend fun Context.refresh(vararg widgets: GlanceAppWidget) {
            tick.value = System.nanoTime()
            widgets.forEach { widget ->
                runCatching { widget.updateAll(this) }
                    .onFailure { if (it is CancellationException) throw it; Logger.e(it) { "Could not refresh ${widget::class.simpleName}" } }
            }
        }

        /** Redraws every widget at startup and again whenever the theme or the look changes. */
        fun watchTheme(context: Context, scope: CoroutineScope, preferences: PreferencesHelper) {
            combine(
                preferences.lightTheme().changes(),
                preferences.darkTheme().changes(),
                preferences.themeDarkAmoled().changes(),
                preferences.nightMode().changes(),
                preferences.inkLook().changes(),
            ) { _, _, _, _, _ -> }
                .onEach { with(TachiyomiWidgetManager()) { context.init(force = true) } }
                .launchIn(scope)
        }
    }
}

/** The refresh button on the updates widget. */
class RefreshWidgetsAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        with(TachiyomiWidgetManager()) { context.init(force = true) }
    }
}
