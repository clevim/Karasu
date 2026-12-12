package eu.kanade.tachiyomi.widget

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors
import karasu.i18n.MR
import karasu.presentation.component.ink.InkBrush
import karasu.util.lang.getString
import kotlin.math.min

/**
 * View version of the ensō brush loading indicator, in the theme's primary colour. It only animates
 * while it is shown, so a hidden indicator costs nothing.
 */
class InkBrushLoadingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val brush = InkBrush()
    private var startedAt = SystemClock.uptimeMillis()

    var color: Int = MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary)
        set(value) {
            field = value
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = context.getString(MR.strings.loading)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        val size = min(w, h).toFloat()
        val (rotation, sweep) = InkBrush.indeterminate(SystemClock.uptimeMillis() - startedAt)
        brush.draw(
            canvas,
            paddingLeft + (w - size) / 2f,
            paddingTop + (h - size) / 2f,
            size,
            rotation,
            sweep,
            color,
        )
        if (isShown) postInvalidateOnAnimation()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) invalidate()
    }
}
