package eu.kanade.tachiyomi.ui.reader

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.text.inSpans
import androidx.core.view.children
import androidx.core.view.isVisible
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.ReaderActivityBinding
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor

/**
 * Sumi reader menu (design A). The bars become floating pieces over the page: a round close
 * button, the title in a pill, round buttons along the bottom, and a thin progress line down the
 * right edge. Only looks change; every control keeps its own listener.
 */
class ReaderInkMenu(private val binding: ReaderActivityBinding) {

    private val context = binding.root.context
    private val surface = ColorUtils.setAlphaComponent(context.getResourceColor(R.attr.colorPrimaryVariant), 0xDB)
    private val ink = context.getResourceColor(R.attr.colorOnBackground)
    private val muted = context.getResourceColor(R.attr.colorOnSurfaceVariant)
    private val accent = context.getResourceColor(R.attr.colorPrimary)

    private val titlePill = TextView(context).apply {
        background = pill(22.dpToPx)
        setPadding(16.dpToPx, 10.dpToPx, 16.dpToPx, 10.dpToPx)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(ink)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        // The bar's own title opened the series: the pill that replaces it does too.
        setOnClickListener { binding.toolbar.performClick() }
    }

    private val progressFill = View(context).apply {
        background = GradientDrawable().apply { cornerRadius = 2.dpToPx.toFloat(); setColor(accent) }
    }

    private val progressTrack = FrameLayout(context).apply {
        background = GradientDrawable().apply {
            cornerRadius = 2.dpToPx.toFloat()
            setColor(context.getResourceColor(R.attr.colorOutlineVariant))
        }
        addView(progressFill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 0))
        isVisible = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private var title: String = ""
    private var chapter: String = ""

    fun apply(toolbar: Toolbar) {
        binding.appBar.background = null
        toolbar.background = ColorDrawable(Color.TRANSPARENT)
        toolbar.navigationIcon?.let { toolbar.navigationIcon = round(it) }
        toolbar.addView(titlePill, Toolbar.LayoutParams(Toolbar.LayoutParams.WRAP_CONTENT, Toolbar.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        binding.readerLayout.addView(
            progressTrack,
            CoordinatorLayout.LayoutParams(4.dpToPx, CoordinatorLayout.LayoutParams.MATCH_PARENT).apply {
                gravity = Gravity.END
                marginEnd = 4.dpToPx
                topMargin = 96.dpToPx
                bottomMargin = 180.dpToPx
            },
        )

        binding.readerNav.root.backgroundTintList = ColorStateList.valueOf(surface)
        // A fixed 38dp disc centred in each button, whatever size the button itself is: the sheet
        // peeks 50dp, so the disc fits whole below the drag handle.
        binding.chaptersSheet.topbarLayout.children.filterIsInstance<ImageButton>().forEach {
            val disc = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(surface)
                setSize(38.dpToPx, 38.dpToPx)
            }
            val centred = LayerDrawable(arrayOf(disc)).apply {
                setLayerGravity(0, Gravity.CENTER)
                setLayerSize(0, 38.dpToPx, 38.dpToPx)
            }
            it.background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 0x33)), centred, centred)
            it.translationY = -2.dpToPx.toFloat()
        }
        // The close disc keeps 16dp from the edge, like the rest of the page's pieces.
        toolbar.setPaddingRelative(10.dpToPx, toolbar.paddingTop, 10.dpToPx, toolbar.paddingBottom)
    }

    fun setTitle(title: String) {
        this.title = title
        render()
    }

    fun setChapter(chapter: String) {
        this.chapter = chapter
        render()
    }

    fun setMenuVisible(visible: Boolean) {
        progressTrack.isVisible = visible
    }

    /** Fills the right-edge line to [fraction] of the chapter. */
    fun setProgress(fraction: Float) {
        progressTrack.post {
            progressFill.layoutParams = progressFill.layoutParams.apply {
                height = (progressTrack.height * fraction.coerceIn(0f, 1f)).toInt()
            }
        }
    }

    private fun render() {
        val mincho = ResourcesCompat.getFont(context, R.font.shippori_mincho_extrabold) ?: Typeface.SERIF
        titlePill.text = buildSpannedString {
            inSpans(TypefaceCompatSpan(mincho)) { append(title) }
            if (chapter.isNotBlank()) color(muted) { append("  ·  $chapter") }
        }
        titlePill.contentDescription = listOf(title, chapter).filter { it.isNotBlank() }.joinToString(", ")
    }

    private fun pill(radius: Int) = GradientDrawable().apply {
        cornerRadius = radius.toFloat()
        setColor(surface)
    }

    /** [icon] centred on a 44dp disc. */
    private fun round(icon: Drawable): Drawable {
        val disc = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(surface)
            setSize(44.dpToPx, 44.dpToPx)
        }
        val inset = (44.dpToPx - icon.intrinsicWidth.coerceAtLeast(1)) / 2
        return LayerDrawable(arrayOf(disc, InsetDrawable(icon, inset)))
    }
}

/** A typeface span that works on every API level the app supports. */
private class TypefaceCompatSpan(private val typeface: Typeface) : android.text.style.MetricAffectingSpan() {
    override fun updateDrawState(paint: android.text.TextPaint) { paint.typeface = typeface }
    override fun updateMeasureState(paint: android.text.TextPaint) { paint.typeface = typeface }
}
