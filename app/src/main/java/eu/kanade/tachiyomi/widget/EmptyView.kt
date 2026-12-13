package eu.kanade.tachiyomi.widget

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.isVisible
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.util.isTablet
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.view.isInkStyle
import karasu.presentation.component.INK_EMPTY_CROW_Y
import karasu.presentation.component.EmptyScreen
import karasu.presentation.theme.KarasuTheme
import karasu.util.lang.getString

class EmptyView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : AbstractComposeView(context, attrs, defStyleAttr) {

    private var image by mutableStateOf(Icons.Filled.Download)
    private var message by mutableStateOf("")
    private var actions by mutableStateOf(emptyList<Action>())

    init {
        layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
        if (context.isInkStyle()) {
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> anchorCrow() }
        }
    }

    /**
     * Design A: the crow sits at the same height on every screen. A wrapped empty view is centred in its parent,
     * whose top moves with each toolbar and tab row, so it is shifted within the parent until the crow's centre
     * lands at [INK_EMPTY_CROW_Y] of the window. A view that fills its parent is placed by [EmptyScreen] instead.
     */
    private fun anchorCrow() {
        val parentView = parent as? View ?: return
        if (height <= 0 || parentView.height <= 0) return
        val window = IntArray(2)
        getLocationInWindow(window)
        val crowCentre = window[1] - translationY + CROW_CENTRE_DP.dpToPx
        val wanted = rootView.height * INK_EMPTY_CROW_Y - crowCentre
        translationY = wanted.coerceIn(-top.toFloat(), (parentView.height - bottom).toFloat().coerceAtLeast(0f))
    }

    @Composable
    override fun Content() {
        KarasuTheme {
            EmptyScreen(
                image = image,
                message = message,
                isTablet = isTablet(),
                actions = actions,
            )
        }
    }

    /**
     * Hide the information view
     */
    fun hide() {
        this.isVisible = false
    }

    /**
     * Show the information view
     * @param textResource text of information view
     */
    fun show(image: ImageVector, textResource: StringResource, actions: List<Action> = emptyList()) {
        show(image, context.getString(textResource), actions)
    }

    /**
     * Show the information view
     * @param textResource text of information view
     */
    fun show(image: ImageVector, @StringRes textResource: Int, actions: List<Action> = emptyList()) {
        show(image, context.getString(textResource), actions)
    }

    /**
     * Show the information view
     * @param drawable icon of information view
     * @param textResource text of information view
     */
    fun show(image: ImageVector, message: String, actions: List<Action> = emptyList()) {
        this.image = image
        this.message = message
        this.actions = actions
        this.isVisible = true
    }

    private companion object {
        /** The empty screen's 16dp padding and half of the 104dp crow. */
        const val CROW_CENTRE_DP = 68
    }

    data class Action(
        val resId: StringResource,
        val listener: () -> Unit,
    )
}
