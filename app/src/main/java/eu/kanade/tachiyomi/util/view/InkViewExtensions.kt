package eu.kanade.tachiyomi.util.view

import android.content.Context
import android.graphics.Typeface
import android.view.View
import androidx.annotation.AttrRes
import androidx.core.content.res.ResourcesCompat
import eu.kanade.tachiyomi.R

/**
 * Helpers for the ink (Sumi) design language on the view side.
 * See docs/design/sumi.md; the Compose side lives in karasu.presentation.component.ink.
 */

/** True when the current theme uses the ink language (the Sumi/Washi theme). */
fun Context.isInkStyle(): Boolean {
    val array = obtainStyledAttributes(intArrayOf(R.attr.karasuInkStyle))
    return try {
        array.getBoolean(0, false)
    } finally {
        array.recycle()
    }
}

/**
 * The typeface a theme sets in [attr] ([R.attr.karasuDisplayFont], [R.attr.karasuTitleFont] or
 * [R.attr.karasuBodyFont]),
 * or null when the theme sets none. Fonts are cached by the framework after the first load.
 */
fun Context.themeTypeface(@AttrRes attr: Int): Typeface? {
    val array = obtainStyledAttributes(intArrayOf(attr))
    val resId = try {
        array.getResourceId(0, 0)
    } finally {
        array.recycle()
    }
    if (resId == 0) return null
    return try {
        ResourcesCompat.getFont(this, resId)
    } catch (_: Exception) {
        null
    }
}

/**
 * A seal being pressed onto paper: the view drops in from 120% scale and fades in.
 * Layer-only (scale and alpha), and it follows the system animator duration scale.
 * Call it when something new appears (a badge that was not there), not on every bind.
 */
fun View.inkStamp() {
    animate().cancel()
    alpha = 0f
    scaleX = 1.2f
    scaleY = 1.2f
    animate()
        .alpha(1f)
        .scaleX(1f)
        .scaleY(1f)
        .setDuration(resources.getInteger(R.integer.ink_motion_short).toLong())
        .setInterpolator(android.view.animation.OvershootInterpolator(1.2f))
        .start()
}

/** Design A: action buttons are round (or pill-ended when they carry a label), never rounded squares. */
fun View.inkRoundFab() {
    if (!context.isInkStyle()) return
    val shapeable = this as? com.google.android.material.shape.Shapeable ?: return
    shapeable.shapeAppearanceModel = shapeable.shapeAppearanceModel.toBuilder()
        .setAllCornerSizes(com.google.android.material.shape.RelativeCornerSize(0.5f))
        .build()
}

/** A typeface span that works on every API level the app supports (TypefaceSpan(Typeface) is API 28). */
class InkTypefaceSpan(private val typeface: Typeface) : android.text.style.MetricAffectingSpan() {
    override fun updateDrawState(paint: android.text.TextPaint) { paint.typeface = typeface }
    override fun updateMeasureState(paint: android.text.TextPaint) { paint.typeface = typeface }
}
