package eu.kanade.tachiyomi.ui.setting

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.material.icons.outlined.Info
import androidx.preference.Preference
import androidx.preference.PreferenceController
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceScreen
import com.bluelinelabs.conductor.ControllerChangeHandler
import com.bluelinelabs.conductor.ControllerChangeType
import eu.kanade.tachiyomi.R
import karasu.i18n.MR
import karasu.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.preference.changesIn
import eu.kanade.tachiyomi.ui.base.controller.BaseControllerPreferenceControllerCommonInterface
import eu.kanade.tachiyomi.ui.main.FloatingSearchInterface
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.BackHandlerControllerInterface
import eu.kanade.tachiyomi.util.view.backgroundColor
import eu.kanade.tachiyomi.util.view.isControllerVisible
import eu.kanade.tachiyomi.util.view.isInkStyle
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroupAdapter
import eu.kanade.tachiyomi.util.view.InkGroupCards
import eu.kanade.tachiyomi.util.view.scrollViewWith
import eu.kanade.tachiyomi.widget.LinearLayoutManagerAccurateOffset
import kotlinx.coroutines.MainScope
import uy.kohesive.injekt.injectLazy
import karasu.domain.base.BasePreferences
import java.util.*

abstract class SettingsLegacyController : PreferenceController(), SettingsControllerInterface, BackHandlerControllerInterface, BaseControllerPreferenceControllerCommonInterface {

    var preferenceKey: String? = null
    val basePreferences: BasePreferences by injectLazy()
    val preferences: PreferencesHelper by injectLazy()
    val viewScope = MainScope()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        listView.layoutManager = LinearLayoutManagerAccurateOffset(view.context)
        if (view.context.isInkStyle()) listView.addItemDecoration(
            InkGroupCards(
                view.context,
                endsGroup = { list, position ->
                    val prefs = list.adapter as? PreferenceGroupAdapter
                    prefs != null && position in 0 until prefs.itemCount && prefs.getItem(position)?.key in inkGroupEnds
                },
            ) { list, position ->
                (list.adapter as? PreferenceGroupAdapter)?.getItem(position) is PreferenceCategory
            },
        )
    }

    /** Sumi groups rows on cards; the stock edge-to-edge line between sections only cuts across them. */
    override fun setDivider(divider: android.graphics.drawable.Drawable?) {
        super.setDivider(if (activity?.isInkStyle() == true) null else divider)
    }

    private var inkEmpty: eu.kanade.tachiyomi.widget.EmptyView? = null

    /**
     * Shows the crow emblem with [message] over a list that has nothing in it, or hides it when
     * [message] is null. Screens of rows built from data (sources, filters) call this.
     */
    protected fun showEmptyState(
        message: dev.icerock.moko.resources.StringResource?,
        image: androidx.compose.ui.graphics.vector.ImageVector = androidx.compose.material.icons.Icons.Outlined.Info,
    ) {
        val parent = listView.parent as? ViewGroup ?: return
        if (message == null) {
            inkEmpty?.hide()
            return
        }
        val empty = inkEmpty ?: eu.kanade.tachiyomi.widget.EmptyView(parent.context).also {
            parent.addView(it)
            inkEmpty = it
        }
        empty.show(image, message)
    }

    /** Keys of rows that close their card in Sumi, for a screen of rows with no titles between them. */
    protected open val inkGroupEnds: Set<String> = emptySet()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup, savedInstanceState: Bundle?): View {
        val view = super.onCreateView(inflater, container, savedInstanceState)
        view.backgroundColor = view.context.getResourceColor(R.attr.background)
        scrollViewWith(listView, padBottom = true)
        return view
    }

    override fun onAttach(view: View) {
        super.onAttach(view)

        preferenceKey?.let { prefKey ->
            val adapter = listView.adapter
            scrollToPreference(prefKey)

            listView.post {
                if (adapter is PreferenceGroup.PreferencePositionCallback) {
                    val pos = adapter.getPreferenceAdapterPosition(prefKey)
                    listView.findViewHolderForAdapterPosition(pos)?.let {
                        animatePreferenceHighlight(it.itemView)
                    }
                    preferenceKey = null
                }
            }
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val screen = preferenceManager.createPreferenceScreen(getThemedContext())
        preferenceScreen = screen
        setupPreferenceScreen(screen)
    }

    abstract fun setupPreferenceScreen(screen: PreferenceScreen): PreferenceScreen

    private fun getThemedContext(): Context {
        val tv = TypedValue()
        activity!!.theme.resolveAttribute(R.attr.preferenceTheme, tv, true)
        return ContextThemeWrapper(activity, tv.resourceId)
    }

    private fun animatePreferenceHighlight(view: View) {
        ValueAnimator
            .ofObject(ArgbEvaluator(), Color.TRANSPARENT, view.context.getResourceColor(R.attr.colorControlHighlight))
            .apply {
                duration = 500L
                repeatCount = 2
                addUpdateListener { animator -> view.setBackgroundColor(animator.animatedValue as Int) }
                reverse()
            }
    }

    override fun getTitle(): String? = __getTitle() ?: preferenceScreen?.title?.toString()

    override fun getSearchTitle(): String? {
        return if (this is FloatingSearchInterface) {
            searchTitle(preferenceScreen?.title?.toString()?.lowercase(Locale.ROOT))
        } else {
            null
        }
    }

    fun setTitle() = __setTitle()

    override fun onChangeStarted(handler: ControllerChangeHandler, type: ControllerChangeType) {
        if (type.isEnter && isControllerVisible) {
            setTitle()
        } else if (type.isEnter) {
            view?.alpha = 0f
        }
        setHasOptionsMenu(type.isEnter && isControllerVisible)
        super.onChangeStarted(handler, type)
    }

    inline fun <T> Preference.visibleIf(preference: eu.kanade.tachiyomi.core.preference.Preference<T>, crossinline block: (T) -> Boolean) {
        preference.changesIn(viewScope) { isVisible = block(it) }
    }
}
