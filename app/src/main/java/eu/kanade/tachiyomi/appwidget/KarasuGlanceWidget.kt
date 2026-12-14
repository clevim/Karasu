package eu.kanade.tachiyomi.appwidget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.appwidget.components.ErrorWidget
import eu.kanade.tachiyomi.appwidget.components.LockedWidget
import eu.kanade.tachiyomi.appwidget.util.LocalWidgetInk
import eu.kanade.tachiyomi.appwidget.util.WidgetTheme
import eu.kanade.tachiyomi.appwidget.util.widgetTheme
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import uy.kohesive.injekt.injectLazy

/**
 * What every Karasu widget shares: data is loaded inside the session, so it can never be read
 * before it exists, and loads again on [TachiyomiWidgetManager.tick]. A failed load shows an error
 * instead of a spinner that never stops, and the app lock hides everything but a lock.
 */
abstract class KarasuGlanceWidget<T> : GlanceAppWidget() {
    private val securityPreferences: SecurityPreferences by injectLazy()
    protected val preferences: PreferencesHelper by injectLazy()

    override val sizeMode: SizeMode = SizeMode.Exact

    /** Whether the app lock hides this widget. Off only for widgets that show nothing of the library. */
    protected open val lockable = true

    /** Loads what the widget shows at its largest [size]; smaller layouts draw a part of it. */
    protected abstract suspend fun load(context: Context, size: DpSize): T

    @Composable
    protected abstract fun Content(data: T)

    @OptIn(ExperimentalCoroutinesApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        coroutineScope {
            val manager = GlanceAppWidgetManager(context)
            val state = TachiyomiWidgetManager.tick
                .mapLatest { load(context, manager, id) }
                .flowOn(Dispatchers.IO)
                .stateIn(this)

            provideContent {
                val current by state.collectAsState()
                GlanceTheme(colors = current.theme?.colors ?: GlanceTheme.colors) {
                    CompositionLocalProvider(LocalWidgetInk provides current.theme?.ink) {
                        when (val data = current.data) {
                            Locked -> LockedWidget()
                            Failed -> ErrorWidget()
                            else -> @Suppress("UNCHECKED_CAST") Content(data as T)
                        }
                    }
                }
            }
        }
    }

    private suspend fun load(context: Context, manager: GlanceAppWidgetManager, id: GlanceId): Loaded {
        val theme = runCatching { widgetTheme(context, preferences) }
            .onFailure { Logger.e(it) { "Could not build the widget colours" } }
            .getOrNull()
        if (lockable && securityPreferences.useBiometrics().get()) return Loaded(theme, Locked)
        val data = runCatching {
            val size = manager.getAppWidgetSizes(id).maxByOrNull { it.width.value * it.height.value } ?: DpSize.Zero
            load(context, size)
        }
            .onFailure { Logger.e(it) { "Could not load ${this::class.simpleName}" } }
            .getOrElse { Failed }
        return Loaded(theme, data)
    }

    private class Loaded(val theme: WidgetTheme?, val data: Any?)
    private object Locked
    private object Failed
}
