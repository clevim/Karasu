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
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.text.inSpans
import androidx.core.view.children
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.ReaderActivityBinding
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import karasu.i18n.MR
import karasu.util.lang.getString

/**
 * Sumi reader menu (design A). The bars become floating pieces over the page: a round close
 * button, the title in a pill, a disc that bookmarks the page, a row of chips (auto-scroll,
 * translation, reading settings) over a pill that holds "page N of M" and a thin slider, and a
 * thin progress line down the right edge. Every control the old bars had keeps its own listener.
 */
class ReaderInkMenu(
    private val binding: ReaderActivityBinding,
    private val actions: Actions,
) {

    /** What the menu's own pieces do; the activity owns all of it. */
    interface Actions {
        fun bookmarkPage()
        fun toggleAutoScroll()
        fun isAutoScrollOn(): Boolean
        fun toggleTranslation()
        fun isTranslationOn(): Boolean
        fun openReadingSettings()
    }

    private val context = binding.root.context
    private val surface = ColorUtils.setAlphaComponent(context.getResourceColor(R.attr.colorPrimaryVariant), 0xDB)
    private val ink = context.getResourceColor(R.attr.colorOnBackground)
    private val muted = context.getResourceColor(R.attr.colorOnSurfaceVariant)
    private val accent = context.getResourceColor(R.attr.colorPrimary)

    private val titlePill = SansEllipsisText(context, muted).apply {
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

    private val mincho by lazy { ResourcesCompat.getFont(context, R.font.zen_kaku_gothic_new_bold) ?: Typeface.DEFAULT_BOLD }

    private val bookmarkButton = ImageButton(context).apply {
        setImageDrawable(icon(R.drawable.ic_bookmark_border_24dp, accent, 20))
        scaleType = android.widget.ImageView.ScaleType.CENTER
        background = discRipple(44)
        contentDescription = context.getString(MR.strings.bookmark_page)
        setOnClickListener { actions.bookmarkPage() }
    }

    private val autoChip = chip(context.getString(MR.strings.ink_reader_auto)).apply {
        compoundDrawablePadding = 8.dpToPx
        contentDescription = context.getString(MR.strings.auto_scroll)
        setOnClickListener { actions.toggleAutoScroll() }
    }

    private val translateChip = chip(context.getString(MR.strings.ink_reader_translate)).apply {
        contentDescription = context.getString(MR.strings.translate_pages)
        setOnClickListener {
            actions.toggleTranslation()
            // The overlay comes on as the chapter is read, so the chip shows the ask at once.
            setActive(this, !isActive(this))
        }
    }

    // Reading settings: the slider icon (tune), as the rest of the app's adjustments use. "Aa"
    // read as text size, and these settings are the reading mode, layout, colours and scale.
    private val settingsChip = chip("").apply {
        setCompoundDrawablesRelative(icon(R.drawable.ic_tune_24dp, ink, 18), null, null, null)
        compoundDrawablePadding = 0
        setPadding(13.dpToPx, 0, 13.dpToPx, 0)
        contentDescription = context.getString(MR.strings.ink_reader_settings)
        setOnClickListener { actions.openReadingSettings() }
    }

    private val chips = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        listOf(autoChip, translateChip, settingsChip).forEachIndexed { i, chip ->
            addView(
                chip,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 38.dpToPx).apply {
                    if (i > 0) marginStart = 8.dpToPx
                },
            )
        }
    }

    /** "page N of M", over the slider inside the bottom pill. */
    private val pageLabel = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        // The slider's touch area reaches up under the label (see styleBottomPill): the label sits
        // above it and takes its own taps, so a tap on "page N of M" does not jump the page.
        translationZ = 1f
        isClickable = true
        setTextColor(muted)
        maxLines = 1
    }

    private var title: String = ""
    private var chapter: String = ""

    fun apply(toolbar: Toolbar) {
        binding.appBar.background = null
        toolbar.background = ColorDrawable(Color.TRANSPARENT)
        // Design A closes the reader with an X, not a back arrow; it still goes where back went.
        toolbar.navigationIcon = round(icon(R.drawable.ic_close_24dp, ink, 20))
        toolbar.navigationContentDescription = context.getString(MR.strings.close)
        // The disc first: Toolbar measures its own views in the order they were added, each one with
        // the room the ones before it took. With the pill first, it was measured as if the disc
        // were not there, so a long title ran under the bookmark disc.
        toolbar.addView(bookmarkButton, Toolbar.LayoutParams(44.dpToPx, 44.dpToPx, Gravity.END or Gravity.CENTER_VERTICAL))
        toolbar.addView(
            titlePill,
            Toolbar.LayoutParams(Toolbar.LayoutParams.WRAP_CONTENT, Toolbar.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
                // The same gap on both sides, so the pill never touches the close or the bookmark disc.
                marginStart = 8.dpToPx
                marginEnd = 8.dpToPx
            },
        )

        // The chips sit right above the bottom pill, and come and go with it.
        binding.navLayout.addView(
            chips,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, 38.dpToPx, Gravity.TOP or Gravity.CENTER_HORIZONTAL),
        )
        // 6dp over the bottom pill, so they read as part of it.
        binding.readerNav.root.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = 44.dpToPx }
        // They follow the pill on every frame. The pill only goes invisible when the menu hides
        // (it keeps its place), and the chips, left visible, floated over the page in the middle
        // of the screen, fixed while it scrolled.
        binding.navLayout.viewTreeObserver.addOnPreDrawListener {
            syncChips()
            true
        }
        styleBottomPill()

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
        // peeks its whole 56dp bar, so the disc fits below the drag handle with room under it.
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
        menuShown = visible
        progressTrack.isVisible = visible
        if (visible) refreshChips()
        syncChips()
    }

    private var menuShown = false

    /** Shown with the menu and its bottom pill only, fading with the pill. */
    private fun syncChips() {
        val nav = binding.readerNav.root
        val alpha = when {
            !menuShown -> 0f
            // A one-page chapter has no pill: the chips still come with the menu.
            nav.visibility == View.GONE -> 1f
            nav.visibility == View.VISIBLE -> nav.alpha
            else -> 0f
        }
        if (chips.alpha != alpha) chips.alpha = alpha
        val hidden = alpha <= 0f
        if (chips.isInvisible != hidden) chips.isInvisible = hidden
    }

    /** Puts "page [page] of [total]" in the bottom pill, the page number in the Mincho face. */
    fun setPage(page: String, total: String) {
        if (binding.readerNav.pageSeekbar.thumbRadius == 0) binding.readerNav.pageSeekbar.setThumbRadius(6.dpToPx)
        val text = context.getString(MR.strings.ink_reader_page_of, page, total)
        val at = text.indexOf(page)
        pageLabel.text = buildSpannedString {
            if (at < 0) {
                append(text)
                return@buildSpannedString
            }
            append(text.substring(0, at))
            inSpans(TypefaceCompatSpan(mincho), android.text.style.AbsoluteSizeSpan(15, true)) {
                color(ink) { append(page) }
            }
            append(text.substring(at + page.length))
        }
    }

    fun refreshChips() {
        val auto = actions.isAutoScrollOn()
        setActive(autoChip, auto)
        val iconRes = if (auto) R.drawable.ic_pause_24dp else R.drawable.ic_play_arrow_24dp
        // A 14dp glyph: the chip's text is 13sp, and a full-size icon dwarfed it.
        autoChip.setCompoundDrawablesRelative(icon(iconRes, accent, 14), null, null, null)
        setActive(translateChip, actions.isTranslationOn())
    }

    /**
     * The bottom pill of design A: chapter arrows at the ends and, between them, "page N of M"
     * over a thin slider. The old page numbers either side of the slider give way to the label.
     */
    private fun styleBottomPill() {
        val nav = binding.readerNav
        nav.leftPageText.isVisible = false
        nav.rightPageText.isVisible = false
        nav.readerSeekbar.orientation = LinearLayout.VERTICAL
        nav.readerSeekbar.gravity = Gravity.CENTER_HORIZONTAL
        nav.readerSeekbar.addView(
            pageLabel,
            0,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        nav.pageSeekbar.updateLayoutParams<LinearLayout.LayoutParams> {
            width = LinearLayout.LayoutParams.MATCH_PARENT
            height = 24.dpToPx
            weight = 0f
        }
        nav.pageSeekbar.minimumHeight = 24.dpToPx
        // Compact (Clevs, round 10): the Material slider keeps a touch-sized height whatever its
        // layout asks, with the thin track in its middle and empty room above and below. Negative
        // margins pull that empty room in under the label and out past the column's foot, so the
        // pill wraps the label and the track only. The touch area stays the slider's full size.
        nav.readerSeekbar.clipChildren = false
        nav.readerSeekbar.clipToPadding = false
        nav.pageSeekbar.addOnLayoutChangeListener { slider, _, _, _, _, _, _, _, _ ->
            val half = slider.height / 2
            val top = -(half - 9.dpToPx).coerceAtLeast(0)
            val bottom = -(half - 9.dpToPx).coerceAtLeast(0)
            val lp = slider.layoutParams as LinearLayout.LayoutParams
            if (lp.topMargin != top || lp.bottomMargin != bottom) {
                slider.post {
                    slider.updateLayoutParams<LinearLayout.LayoutParams> {
                        topMargin = top
                        bottomMargin = bottom
                    }
                }
            }
        }
        nav.root.setPadding(nav.root.paddingLeft, 4.dpToPx, nav.root.paddingRight, 4.dpToPx)
        listOf(nav.leftChapter, nav.rightChapter, nav.leftProgress, nav.rightProgress).forEach {
            it.updateLayoutParams<ViewGroup.LayoutParams> {
                width = 36.dpToPx
                height = 36.dpToPx
            }
        }
        listOf(nav.leftChapter, nav.rightChapter).forEach { it.setPadding(6.dpToPx, 6.dpToPx, 6.dpToPx, 6.dpToPx) }
        // Thin: a 3dp line with a small round thumb, not the thick Material 3 track.
        nav.pageSeekbar.setTrackHeight(3.dpToPx)
        // No thumb until the first page is known: while the chapter loads the slider has no
        // real position, and a thumb parked at either end read as the end of the chapter.
        nav.pageSeekbar.setThumbRadius(0)
        nav.pageSeekbar.value = nav.pageSeekbar.valueFrom
        nav.pageSeekbar.setHaloRadius(14.dpToPx)
        nav.pageSeekbar.setThumbTrackGapSize(0)
        nav.pageSeekbar.setTrackStopIndicatorSize(0)
        nav.pageSeekbar.trackActiveTintList = ColorStateList.valueOf(accent)
        nav.pageSeekbar.trackInactiveTintList = ColorStateList.valueOf(context.getResourceColor(R.attr.colorOutlineVariant))
        nav.pageSeekbar.thumbTintList = ColorStateList.valueOf(ink)
        // Design A steps through chapters with chevrons, not skip icons.
        nav.leftChapter.setImageResource(R.drawable.ic_chevron_left_24dp)
        nav.rightChapter.setImageResource(R.drawable.ic_chevron_right_24dp)
        listOf(nav.leftChapter, nav.rightChapter).forEach {
            it.imageTintList = ColorStateList.valueOf(ink)
        }
        // The page label stacks above the track, so a centred column leaves the track below
        // the chevrons. The chevrons (and the spinners that stand in for them) move down to the
        // track's middle. The column stays put: lifting it instead, as before, pushed the label
        // half its height above the pill's inner edge, and the pill cut the top of the number.
        nav.root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val column = nav.readerSeekbar
            if (column.translationY != 0f) column.translationY = 0f
            // The chevrons sit centred in the pill (gravity center), even while one is hidden.
            val arrowMid = (nav.root.paddingTop + nav.root.height - nav.root.paddingBottom) / 2f
            val trackMid = column.top + nav.pageSeekbar.top + nav.pageSeekbar.height / 2f
            val drop = trackMid - arrowMid
            listOf(nav.leftChapter, nav.rightChapter, nav.leftProgress, nav.rightProgress).forEach {
                if (kotlin.math.abs(it.translationY - drop) > 0.5f) it.translationY = drop
            }
        }
    }

    private fun chip(label: String) = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        minWidth = 44.dpToPx
        setPadding(14.dpToPx, 0, 14.dpToPx, 0)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(ink)
        isClickable = true
        isFocusable = true
        setActive(this, false)
    }

    private fun isActive(chip: TextView) = chip.isSelected

    /** An active chip gets a hairline of the accent, as Auto does in the design. */
    private fun setActive(chip: TextView, active: Boolean) {
        val was = chip.isSelected
        chip.isSelected = active
        val fill = chip.getTag(R.id.ink_chip_fill) as? InkChipFill ?: InkChipFill(surface, accent).also {
            chip.setTag(R.id.ink_chip_fill, it)
            chip.background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 0x33)), it, null)
        }
        // The ink runs only when the state changes in front of the reader; otherwise it is set.
        fill.set(active, animate = was != active && chip.isShown && chip.alpha > 0f)
    }

    /**
     * A chip's own surface, and when the chip is on, the accent ink: it pours in from the chip's
     * leading edge and fills the pill inside its rounded shape, then the hairline settles. Turning
     * it off drains the ink back the same way. Every frame stays inside the pill's final outline.
     */
    private class InkChipFill(private val surface: Int, private val accent: Int) : Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val outline = android.graphics.Path()
        private val rect = android.graphics.RectF()
        private var level = 0f
        private var animator: android.animation.ValueAnimator? = null

        fun set(on: Boolean, animate: Boolean) {
            val target = if (on) 1f else 0f
            animator?.cancel()
            if (!animate) {
                level = target
                invalidateSelf()
                return
            }
            animator = android.animation.ValueAnimator.ofFloat(level, target).apply {
                duration = 320
                interpolator = android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)
                addUpdateListener {
                    level = it.animatedValue as Float
                    invalidateSelf()
                }
                start()
            }
        }

        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            rect.set(b)
            val radius = b.height() / 2f
            outline.reset()
            outline.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = surface
            canvas.drawPath(outline, paint)
            if (level <= 0f) return
            canvas.save()
            canvas.clipPath(outline)
            // A drop at the leading edge that spreads to cover the pill.
            val reach = kotlin.math.hypot(b.width().toFloat(), b.height().toFloat())
            paint.color = ColorUtils.setAlphaComponent(accent, 0x38)
            canvas.drawCircle(b.left + radius, b.exactCenterY(), radius * 0.6f + (reach - radius * 0.6f) * level, paint)
            canvas.restore()
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = 1f * android.content.res.Resources.getSystem().displayMetrics.density
            paint.color = ColorUtils.setAlphaComponent(accent, (255 * level).toInt())
            val inset = paint.strokeWidth / 2f
            rect.inset(inset, inset)
            canvas.drawRoundRect(rect, radius - inset, radius - inset, paint)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun icon(res: Int, tint: Int, sizeDp: Int): Drawable =
        ContextCompat.getDrawable(context, res)!!.mutate().apply {
            setTint(tint)
            setBounds(0, 0, sizeDp.dpToPx, sizeDp.dpToPx)
        }.let { drawable ->
            // A fixed size even where the drawable is used by its intrinsic size.
            object : InsetDrawable(drawable, 0) {
                override fun getIntrinsicWidth() = sizeDp.dpToPx
                override fun getIntrinsicHeight() = sizeDp.dpToPx
            }.also { it.setBounds(0, 0, sizeDp.dpToPx, sizeDp.dpToPx) }
        }

    private fun discRipple(sizeDp: Int): Drawable {
        val disc = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(surface)
            setSize(sizeDp.dpToPx, sizeDp.dpToPx)
        }
        return RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 0x33)), disc, disc)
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
        titlePill.setFull(
            buildSpannedString {
                inSpans(TypefaceCompatSpan(mincho)) { append(title) }
                if (chapter.isNotBlank()) color(muted) { append("  ·  $chapter") }
            },
        )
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
        return LayerDrawable(arrayOf(disc, icon)).apply {
            setLayerGravity(1, Gravity.CENTER)
            setLayerSize(1, icon.intrinsicWidth, icon.intrinsicHeight)
        }
    }
}

/** A typeface span that works on every API level the app supports. */
private class TypefaceCompatSpan(private val typeface: Typeface) : android.text.style.MetricAffectingSpan() {
    override fun updateDrawState(paint: android.text.TextPaint) { paint.typeface = typeface }
    override fun updateMeasureState(paint: android.text.TextPaint) { paint.typeface = typeface }
}

/**
 * The title pill's text, cut to fit with an ellipsis set in the sans face.
 *
 * Round 18: TextView's own ellipsis takes the span at the cut, the Shippori Mincho title, and
 * Mincho draws "…" as a Japanese leader centred on the line (and cut to two dots in a short
 * room). Here the text is cut before the TextView lays it out: the longest start that fits with a
 * sans "…" after it. Done in onMeasure from the width it is offered, so the result is the same on
 * every pass for the same room and the text is only set again when that room changes.
 */
private class SansEllipsisText(context: android.content.Context, private val chapterColor: Int) : TextView(context) {
    private var full: CharSequence = ""
    private var shown: CharSequence? = null

    private var graphemes: android.icu.text.BreakIterator =
        android.icu.text.BreakIterator.getCharacterInstance().apply { setText("") }

    fun setFull(text: CharSequence) {
        full = text
        graphemes = android.icu.text.BreakIterator.getCharacterInstance().apply { setText(text.toString()) }
        shown = text
        setText(text)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val mode = MeasureSpec.getMode(widthMeasureSpec)
        if (mode != MeasureSpec.UNSPECIFIED && full.isNotEmpty()) {
            // One dp short of the room, so a rounding gap never lets TextView's own Mincho
            // ellipsis (drawn mid-line, two dots) back in.
            val room = MeasureSpec.getSize(widthMeasureSpec) - totalPaddingLeft - totalPaddingRight - 1.dpToPx
            val fit = fit(room.toFloat())
            if (fit.toString() != shown?.toString()) {
                shown = fit
                setText(fit)
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun width(text: CharSequence) = android.text.Layout.getDesiredWidth(text, paint)

    private fun fit(room: Float): CharSequence {
        if (room <= 0f || width(full) <= room) return full
        val titleEnd = (full as? android.text.Spanned)
            ?.getSpans(0, full.length, TypefaceCompatSpan::class.java)?.firstOrNull()
            ?.let { (full as android.text.Spanned).getSpanEnd(it) } ?: full.length
        var lo = 0
        var hi = full.length
        // The longest start that still fits with the ellipsis after it.
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (width(cut(mid, titleEnd)) <= room) lo = mid else hi = mid - 1
        }
        return cut(lo, titleEnd)
    }

    private fun cut(end: Int, titleEnd: Int): CharSequence {
        var e = end
        // No ellipsis after a space or the "·" between the title and the chapter.
        // Never split what reads as one character. Round 20: a surrogate pair was not enough
        // (a family emoji joined by ZWJ was cut after its first person, a keycap "1⃣" lost its
        // keycap), so the cut snaps back to the previous grapheme boundary.
        if (e in 1 until full.length && !graphemes.isBoundary(e)) e = graphemes.preceding(e).coerceAtLeast(0)
        while (e > 0 && (full[e - 1].isWhitespace() || full[e - 1] == '·')) e--
        val out = android.text.SpannableStringBuilder(full, 0, e)
        val at = out.length
        out.append('…')
        out.setSpan(TypefaceCompatSpan(Typeface.DEFAULT), at, at + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        // The colour follows where the text actually stops (after trimming), so a cut that
        // falls on the " · " keeps the title's colour.
        if (e > titleEnd) {
            out.setSpan(android.text.style.ForegroundColorSpan(chapterColor), at, at + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return out
    }
}
