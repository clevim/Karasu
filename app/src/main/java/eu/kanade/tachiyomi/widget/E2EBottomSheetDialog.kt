package eu.kanade.tachiyomi.widget

import android.app.Activity
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnPreDraw
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.view.InkReveal
import eu.kanade.tachiyomi.util.view.isInkStyle

/**
 * Edge to Edge BottomSheetDialog that uses a custom theme and settings to extend pass the nav bar
 */
@Suppress("LeakingThis")
abstract class E2EBottomSheetDialog<VB : ViewBinding>(activity: Activity) :
    BottomSheetDialog(activity) {
    protected val binding: VB

    protected val sheetBehavior: BottomSheetBehavior<*>
    protected open var recyclerView: RecyclerView? = null

    private val isLight: Boolean

    /** Sumi: the sheet is drawn in with liquid ink instead of sliding in. */
    private val inkSheet = context.isInkStyle()
    private var inkClosing = false

    init {
        binding = createBinding(activity.layoutInflater)
        setContentView(binding.root)

        sheetBehavior = BottomSheetBehavior.from(binding.root.parent as ViewGroup)

        val contentView = binding.root

        val aWic = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        isLight = aWic.isAppearanceLightStatusBars
        window?.let { window ->
            val wic = WindowInsetsControllerCompat(window, binding.root)
            window.navigationBarColor = activity.window.navigationBarColor
            wic.isAppearanceLightNavigationBars = isLight
            if (inkSheet) window.setWindowAnimations(R.style.Theme_Widget_Animation_Ink)
        }
        contentView.requestLayout()
    }

    override fun onStart() {
        super.onStart()
        if (inkSheet) {
            inkClosing = false
            val sheet = binding.root.parent as ViewGroup
            sheet.doOnPreDraw { InkReveal.sheet(sheet, binding.root, window, opening = true) }
        }
        recyclerView?.let { recyclerView ->
            recyclerView.addOnScrollListener(
                object : RecyclerView.OnScrollListener() {
                    override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                        super.onScrollStateChanged(recyclerView, newState)
                        if (newState == RecyclerView.SCROLL_STATE_IDLE ||
                            newState == RecyclerView.SCROLL_STATE_SETTLING
                        ) {
                            sheetBehavior.isDraggable = true
                        } else {
                            sheetBehavior.isDraggable = !recyclerView.canScrollVertically(-1)
                        }
                    }
                },
            )
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        window?.let { window ->
            val wic = WindowInsetsControllerCompat(window, binding.root)
            wic.isAppearanceLightNavigationBars = isLight
        }
    }

    override fun cancel() {
        // Sumi: the content goes first and the ink flows back down before the sheet closes.
        // A sheet that was swiped away is already off screen, so it just closes.
        val sheet = binding.root.parent as? ViewGroup
        if (!inkSheet || inkClosing || sheet == null || !isShowing ||
            sheetBehavior.state == BottomSheetBehavior.STATE_HIDDEN
        ) {
            super.cancel()
            return
        }
        inkClosing = true
        InkReveal.sheet(sheet, binding.root, window, opening = false) {
            if (isShowing) super.cancel()
        }
    }

    abstract fun createBinding(inflater: LayoutInflater): VB
}
