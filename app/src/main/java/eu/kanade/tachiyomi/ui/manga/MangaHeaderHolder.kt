package eu.kanade.tachiyomi.ui.manga

import androidx.constraintlayout.widget.ConstraintSet
import android.view.Gravity
import android.util.TypedValue
import androidx.core.content.res.ResourcesCompat
import android.text.TextUtils
import android.widget.ImageView
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.LinearLayout
import androidx.appcompat.widget.TooltipCompat
import eu.kanade.tachiyomi.util.view.InkCoverPlaceholder
import eu.kanade.tachiyomi.util.view.isInkStyle
import android.view.ViewGroup
import eu.kanade.tachiyomi.util.system.dpToPx
import android.animation.AnimatorInflater
import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toDrawable
import androidx.core.text.buildSpannedString
import androidx.core.text.scale
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.TextViewCompat
import androidx.transition.TransitionSet
import androidx.vectordrawable.graphics.drawable.AnimatedVectorDrawableCompat
import coil3.asDrawable
import coil3.request.CachePolicy
import coil3.request.error
import coil3.request.placeholder
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.seriesType
import eu.kanade.tachiyomi.databinding.ChapterHeaderItemBinding
import eu.kanade.tachiyomi.databinding.MangaHeaderItemBinding
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.nameBasedOnEnabledLanguages
import eu.kanade.tachiyomi.ui.base.holder.BaseFlexibleViewHolder
import eu.kanade.tachiyomi.util.isLocal
import eu.kanade.tachiyomi.util.lang.toNormalized
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.isInNightMode
import eu.kanade.tachiyomi.util.system.isLTR
import eu.kanade.tachiyomi.util.view.resetStrokeColor
import io.noties.markwon.Markwon
import io.noties.markwon.SoftBreakAddsNewLinePlugin
import android.text.method.LinkMovementMethod
import eu.kanade.tachiyomi.util.manga.format
import karasu.domain.manga.interval.ReleaseEstimate
import karasu.domain.manga.interval.releaseLabel
import karasu.i18n.MR
import karasu.util.coil.loadManga
import karasu.util.lang.getString
import android.R as AR

@SuppressLint("ClickableViewAccessibility")
class MangaHeaderHolder(
    view: View,
    private val adapter: MangaDetailsAdapter,
    startExpanded: Boolean,
    private val isTablet: Boolean = false,
) : BaseFlexibleViewHolder(view, adapter) {

    val binding: MangaHeaderItemBinding? = try {
        MangaHeaderItemBinding.bind(view)
    } catch (e: Exception) {
        null
    }
    private val chapterBinding: ChapterHeaderItemBinding? = try {
        ChapterHeaderItemBinding.bind(view)
    } catch (e: Exception) {
        null
    }

    private val markwon by lazy { Markwon.builder(itemView.context).usePlugin(SoftBreakAddsNewLinePlugin.create()).build() }

    private var showReadingButton = true
    private var showMoreButton = true
    var hadSelection = false
    private var canCollapse = true

    private val isInk = itemView.context.isInkStyle()

    /** Sumi phones show the cover as a band above the title: room it takes under the toolbar. */
    private val inkHero: Int
        get() = if (isInk && binding?.inkStats != null) 150.dpToPx else 0

    init {

        if (binding == null) {
            with(chapterBinding) {
                this ?: return@with
                chapterLayout.setOnClickListener { adapter.delegate.showChapterFilter() }
            }
        }
        with(binding) {
            this ?: return@with
            startReadingButton.transitionName = "details start reading transition"
            chapterLayout.setOnClickListener { adapter.delegate.showChapterFilter() }
            startReadingButton.setOnClickListener { adapter.delegate.readNextChapter(it) }
            mangaNotes.setOnClickListener { adapter.delegate.showPersonalNotesDialog() }
            topView.updateLayoutParams<ConstraintLayout.LayoutParams> {
                height = adapter.delegate.topCoverHeight() + inkHero
            }
            moreButton.setOnClickListener {
                expandDesc(true)
            }
            mangaSummary.setOnClickListener {
                if (moreButton.isVisible) {
                    expandDesc(true)
                } else if (!hadSelection) {
                    collapseDesc(true)
                } else {
                    hadSelection = false
                }
            }
            mangaSummary.setOnLongClickListener {
                if (mangaSummary.isTextSelectable && !adapter.recyclerView.canScrollVertically(
                        -1,
                    )
                ) {
                    (adapter.delegate as MangaDetailsController).binding.swipeRefresh.isEnabled =
                        false
                }
                false
            }
            mangaSummary.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    view.requestFocus()
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    hadSelection = mangaSummary.hasSelection()
                    (adapter.delegate as MangaDetailsController).binding.swipeRefresh.isEnabled =
                        true
                }
                false
            }
            if (!itemView.resources.isLTR) {
                moreBgGradient.rotation = 180f
            }
            lessButton.setOnClickListener {
                collapseDesc(true)
            }

            webviewButton.setOnClickListener { adapter.delegate.openInWebView() }
            shareButton.setOnClickListener { adapter.delegate.prepareToShareManga() }
            favoriteButton.setOnClickListener {
                adapter.delegate.favoriteManga(false)
            }
            favoriteButton.setOnLongClickListener {
                adapter.delegate.favoriteManga(true)
                true
            }
            title.setOnClickListener { view ->
                title.text?.toString()?.toNormalized()?.let {
                    adapter.delegate.showFloatingActionMode(view as TextView, it)
                }
            }
            title.setOnLongClickListener {
                title.text?.toString()?.toNormalized()?.let {
                    adapter.delegate.copyContentToClipboard(it, MR.strings.title)
                }
                true
            }
            mangaAuthor.setOnClickListener { view ->
                adapter.delegate.showSearchMenu(view)
            }
            mangaAuthor.setOnLongClickListener {
                mangaAuthor.text?.toString()?.let {
                    adapter.delegate.copyContentToClipboard(it, MR.strings.author)
                }
                true
            }
            mangaSummary.customSelectionActionModeCallback = adapter.delegate.customActionMode(mangaSummary)
            applyBlur()
            mangaCover.setOnClickListener { adapter.delegate.zoomImageFromThumb(coverCard) }
            trackButton.setOnClickListener { adapter.delegate.showTrackingSheet() }
            shelfButton.setOnClickListener { adapter.delegate.toggleShelf() }
            if (startExpanded) {
                expandDesc()
            } else {
                collapseDesc()
            }
            if (isInk) applyInkLayout()
            if (isTablet) {
                chapterLayout.isVisible = false
                expandDesc()
            }
        }
    }

    private fun applyBlur() {
        if (isInk) {
            // Sumi: the cover is the page's header, seen rather than smudged.
            binding?.backdrop?.alpha = 0.72f
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            binding?.backdrop?.alpha = 0.2f
            binding?.backdrop?.setRenderEffect(
                RenderEffect.createBlurEffect(
                    20f,
                    20f,
                    Shader.TileMode.MIRROR,
                ),
            )
        }
    }

    private fun expandDesc(animated: Boolean = false) {
        binding ?: return
        if (binding.moreButton.visibility == View.VISIBLE || isTablet) {
            androidx.transition.TransitionManager.endTransitions(adapter.controller.binding.recycler)
            binding.mangaSummary.maxLines = Integer.MAX_VALUE
            binding.mangaSummary.setTextIsSelectable(true)
            setDescription()
            binding.mangaGenresTags.isVisible = true
            binding.lessButton.isVisible = !isTablet
            binding.moreButtonGroup.isVisible = false
            if (animated) {
                val animVector = AnimatedVectorDrawableCompat.create(binding.root.context, R.drawable.anim_expand_more_to_less)
                binding.lessButton.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, animVector, null)
                animVector?.start()
            }
            binding.title.maxLines = Integer.MAX_VALUE
            binding.mangaAuthor.maxLines = Integer.MAX_VALUE
            binding.mangaSummary.requestFocus()
            if (animated) {
                val transition = TransitionSet()
                    .addTransition(androidx.transition.ChangeBounds())
                    .addTransition(androidx.transition.Fade())
                    .addTransition(androidx.transition.Slide())
                transition.duration = binding.root.resources.getInteger(
                    AR.integer.config_shortAnimTime,
                ).toLong()
                androidx.transition.TransitionManager.beginDelayedTransition(
                    adapter.controller.binding.recycler,
                    transition,
                )
            }
        }
    }

    private fun collapseDesc(animated: Boolean = false) {
        binding ?: return
        if (isTablet || !canCollapse) return
        binding.moreButtonGroup.isVisible = !isTablet
        if (animated) {
            androidx.transition.TransitionManager.endTransitions(adapter.controller.binding.recycler)
            val animVector = AnimatedVectorDrawableCompat.create(
                binding.root.context,
                R.drawable.anim_expand_less_to_more,
            )
            binding.moreButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
                null,
                null,
                animVector,
                null,
            )
            animVector?.start()
            val transition = TransitionSet()
                .addTransition(androidx.transition.ChangeBounds())
                .addTransition(androidx.transition.Fade())
            transition.duration = binding.root.resources.getInteger(
                AR.integer.config_shortAnimTime,
            ).toLong()
            androidx.transition.TransitionManager.beginDelayedTransition(
                adapter.controller.binding.recycler,
                transition,
            )
        }
        binding.mangaSummary.setTextIsSelectable(false)
        binding.mangaSummary.isClickable = true
        binding.mangaSummary.maxLines = 3
        setDescription()
        binding.mangaGenresTags.isVisible = isTablet
        binding.lessButton.isVisible = false
        binding.title.maxLines = 4
        binding.mangaAuthor.maxLines = 2
        adapter.recyclerView.post {
            adapter.delegate.updateScroll()
        }
    }

    private fun setDescription() {
        if (binding != null) {
            val desc = adapter.controller.mangaPresenter().manga.description?.replace("<", "&lt;")?.replace(">", "&gt;")?.replace(Regex("""(?m)^\s*-\s*$"""), "\\-")?.replace(Regex("""(?m)^\s*\*\s*$"""), "\\*")
            binding.mangaSummary.movementMethod = LinkMovementMethod.getInstance()
            binding.mangaSummary.text = when {
                desc.isNullOrBlank() -> itemView.context.getString(MR.strings.no_description)
                else -> markwon.toMarkdown(desc.trim())
            }
        }
    }

    fun bindChapters() {
        val presenter = adapter.delegate.mangaPresenter()
        val count = presenter.chapters.size
        if (binding != null) {
            binding.chaptersTitle.text =
                itemView.context.getString(MR.plurals.chapters_plural, count, count)
            binding.filtersText.text = presenter.chapterListSubtitle(itemView.context)
            binding.releaseEstimate.bindReleaseEstimate(presenter)
        } else if (chapterBinding != null) {
            chapterBinding.chaptersTitle.text =
                itemView.context.getString(MR.plurals.chapters_plural, count, count)
            chapterBinding.filtersText.text = presenter.chapterListSubtitle(itemView.context)
            chapterBinding.releaseEstimate.bindReleaseEstimate(presenter)
        }
    }

    /**
     * Shows when the next chapter is expected, or nothing at all.
     *
     * Hidden rather than filled with a placeholder: an entry the app cannot place yet is the
     * normal state of anything recently added, and "unknown" beside the chapter count would be
     * noise on every single one of them.
     */
    private fun TextView.bindReleaseEstimate(presenter: MangaDetailsPresenter) {
        val label = presenter.releaseEstimate?.releaseLabel(
            grace = ReleaseEstimate.graceOf(presenter.preferences.releaseMissGraceDays().get()),
        )
        isVisible = label != null
        text = label?.format(context).orEmpty()
    }

    fun bindPersonalNotes() {
        val presenter = adapter.delegate.mangaPresenter()
        binding?.mangaNotes?.text = presenter.personalNotes
        binding?.mangaNotes?.isVisible = presenter.personalNotes.isNotEmpty() && !presenter.isLockedFromSearch
    }

    @SuppressLint("SetTextI18n", "StringFormatInvalid")
    fun bind(item: MangaHeaderItem) {
        val presenter = adapter.delegate.mangaPresenter()
        val manga = presenter.manga

        if (binding == null) {
            if (chapterBinding != null) {
                val count = presenter.chapters.size
                chapterBinding.chaptersTitle.text =
                    itemView.context.getString(MR.plurals.chapters_plural, count, count)
                chapterBinding.filtersText.text = presenter.chapterListSubtitle(itemView.context)
                chapterBinding.releaseEstimate.bindReleaseEstimate(presenter)
                if (adapter.preferences.themeMangaDetails().get()) {
                    val accentColor = adapter.delegate.accentColor() ?: return
                    chapterBinding.filterButton.imageTintList = ColorStateList.valueOf(accentColor)
                }
            }
            return
        }
        binding.title.text = manga.title
        bindPersonalNotes()

        setGenreTags(binding, manga)

        if (manga.hasSameAuthorAndArtist) {
            binding.mangaAuthor.text = manga.author?.trim()
        } else {
            binding.mangaAuthor.text = listOfNotNull(manga.author?.trim(), manga.artist?.trim()).joinToString(", ")
        }
        setDescription()

        binding.mangaSummary.post {
            if (binding.subItemGroup.isVisible) {
                if (binding.mangaSummary.lineCount < 3 && manga.genre.isNullOrBlank() &&
                    binding.moreButton.isVisible && manga.initialized
                ) {
                    expandDesc()
                    binding.lessButton.isVisible = false
                    showMoreButton = binding.lessButton.isVisible
                    canCollapse = false
                }
            }
            if (adapter.hasFilter()) {
                collapse()
            } else {
                expand()
            }
        }
        binding.mangaSummaryLabel.text = when (manga.seriesType()) {
            // The word for manga is a plural in some languages ("Mangás"), so it gets its own line.
            Manga.TYPE_MANGA -> itemView.context.getString(MR.strings.about_this_manga)
            else -> itemView.context.getString(MR.strings.about_this_, manga.seriesType(itemView.context))
        }
        with(binding.favoriteButton) {
            icon = ContextCompat.getDrawable(
                itemView.context,
                when {
                    item.isLocked -> R.drawable.ic_lock_24dp
                    manga.favorite -> R.drawable.ic_heart_24dp
                    else -> R.drawable.ic_heart_outline_24dp
                },
            )
            text = itemView.context.getString(
                when {
                    item.isLocked -> MR.strings.unlock
                    manga.favorite -> MR.strings.in_library
                    else -> MR.strings.add_to_library
                },
            )
            checked(!item.isLocked && manga.favorite)
            adapter.delegate.setFavButtonPopup(this)
        }
        binding.trueBackdrop.setBackgroundColor(
            adapter.delegate.coverColor()
                ?: itemView.context.getResourceColor(R.attr.background),
        )

        val tracked = presenter.isTracked() && !item.isLocked

        with(binding.trackButton) {
            isVisible = presenter.hasTrackers()
            text = itemView.context.getString(
                if (tracked) {
                    MR.strings.tracked
                } else {
                    MR.strings.tracking
                },
            )

            icon = ContextCompat.getDrawable(
                itemView.context,
                if (tracked) R.drawable.ic_check_24dp else R.drawable.ic_sync_24dp,
            )
            checked(tracked)
        }

        val onShelf = presenter.isOnShelf() && !item.isLocked

        with(binding.shelfButton) {
            // Nothing to send to until a server is configured, and a button that only ever says
            // "set this up elsewhere first" is worse than no button.
            isVisible = presenter.hasShelf() && manga.favorite && !item.isLocked
            text = itemView.context.getString(
                if (onShelf) MR.strings.koreader_on_shelf else MR.strings.koreader_send_to_shelf,
            )
            icon = ContextCompat.getDrawable(
                itemView.context,
                if (onShelf) R.drawable.ic_check_24dp else R.drawable.ic_send_to_reader_24dp,
            )
            checked(onShelf)
        }

        with(binding.startReadingButton) {
            val nextChapter = presenter.getNextUnreadChapter()
            isVisible = presenter.chapters.isNotEmpty() && !item.isLocked && !adapter.hasFilter()
            showReadingButton = isVisible
            isEnabled = (nextChapter != null)
            text = if (nextChapter != null) {
                val number = adapter.decimalFormat.format(nextChapter.chapter_number.toDouble())
                if (nextChapter.chapter_number > 0) {
                    context.getString(
                        if (nextChapter.last_page_read > 0) {
                            MR.strings.continue_reading_chapter_
                        } else {
                            MR.strings.start_reading_chapter_
                        },
                        number,
                    )
                } else {
                    context.getString(
                        if (nextChapter.last_page_read > 0) {
                            MR.strings.continue_reading
                        } else {
                            MR.strings.start_reading
                        },
                    )
                }
            } else {
                context.getString(MR.strings.all_chapters_read)
            }
        }

        val count = presenter.chapters.size
        binding.chaptersTitle.text = itemView.context.getString(MR.plurals.chapters_plural, count, count)

        binding.topView.updateLayoutParams<ConstraintLayout.LayoutParams> {
            height = adapter.delegate.topCoverHeight() + inkHero
        }

        binding.mangaStatus.isVisible = manga.status != 0
        binding.mangaStatus.text = (
            itemView.context.getString(
                when (manga.status) {
                    SManga.ONGOING -> MR.strings.ongoing
                    SManga.COMPLETED -> MR.strings.completed
                    SManga.LICENSED -> MR.strings.licensed
                    SManga.PUBLISHING_FINISHED -> MR.strings.publishing_finished
                    SManga.CANCELLED -> MR.strings.cancelled
                    SManga.ON_HIATUS -> MR.strings.on_hiatus
                    else -> MR.strings.unknown_status
                },
            )
            )
        with(binding.mangaSource) {
            val enabledLanguages = presenter.preferences.enabledLanguages().get()

            val stub = presenter.source is SourceManager.StubSource
            text = buildSpannedString {
                if (stub && presenter.source.name == presenter.source.id.toString()) {
                    // Nothing knows this source's name, so its bare number would only puzzle.
                    append(context.getString(MR.strings.source_not_installed))
                    return@buildSpannedString
                }
                append(presenter.source.nameBasedOnEnabledLanguages(enabledLanguages))
                if (stub) {
                    scale(0.9f) {
                        append(" (${context.getString(MR.strings.source_not_installed)})")
                    }
                }
            }
        }

        // The same line the tablet header uses: the phone was showing filters only, so a gap in
        // the chapter numbering never reached the one screen that lists the chapters.
        binding.filtersText.text = presenter.chapterListSubtitle(itemView.context)
        binding.releaseEstimate.bindReleaseEstimate(presenter)

        if (manga.isLocal()) {
            binding.webviewButton.isVisible = false
            binding.shareButton.isVisible = false
        }

        if (isInk) bindInk()
        if (!manga.initialized) return
        updateCover(manga)
        if (adapter.preferences.themeMangaDetails().get()) {
            updateColors(false)
        }
    }

    /**
     * Sumi (design A): the cover fills the top of the page, the author and status sit over the
     * title as one small line, three figures follow, then the reading button as a pill beside
     * round icon buttons. Every view keeps its listener; only where it sits and how it looks
     * change, so nothing the old header could do is lost.
     */
    private fun applyInkLayout() {
        val b = binding ?: return
        // Only the phone header carries the figures; the tablet keeps its own layout.
        val stats = b.inkStats ?: return
        val context = itemView.context
        val dp = { v: Int -> v.dpToPx }
        val set = ConstraintSet().apply { clone(b.mangaHeaderLayout) }
        val parent = ConstraintSet.PARENT_ID
        val top = ConstraintSet.TOP
        val bottom = ConstraintSet.BOTTOM
        val start = ConstraintSet.START
        val end = ConstraintSet.END

        // The cover card stays laid out, unseen, where the hero is: the full-cover zoom grows
        // out of it.
        set.setVisibility(b.coverCard.id, View.INVISIBLE)
        set.connect(b.backdrop.id, top, parent, top)

        set.clear(b.mangaAuthor.id)
        set.constrainWidth(b.mangaAuthor.id, ConstraintSet.WRAP_CONTENT)
        set.constrainHeight(b.mangaAuthor.id, ConstraintSet.WRAP_CONTENT)
        set.setHorizontalBias(b.mangaAuthor.id, 0f)
        set.constrainedWidth(b.mangaAuthor.id, true)
        set.connect(b.mangaAuthor.id, top, b.topView.id, bottom)
        set.connect(b.mangaAuthor.id, start, parent, start, dp(20))
        set.connect(b.mangaAuthor.id, end, parent, end, dp(20))

        set.clear(b.title.id)
        set.constrainWidth(b.title.id, ConstraintSet.WRAP_CONTENT)
        set.constrainHeight(b.title.id, ConstraintSet.WRAP_CONTENT)
        set.setHorizontalBias(b.title.id, 0f)
        set.constrainedWidth(b.title.id, true)
        set.connect(b.title.id, top, b.mangaAuthor.id, bottom, dp(6))
        set.connect(b.title.id, start, parent, start, dp(20))
        set.connect(b.title.id, end, parent, end, dp(20))

        set.setVisibility(b.mangaStatus.id, View.GONE)
        set.clear(b.mangaSource.id)
        set.constrainWidth(b.mangaSource.id, ConstraintSet.WRAP_CONTENT)
        set.constrainHeight(b.mangaSource.id, ConstraintSet.WRAP_CONTENT)
        set.setHorizontalBias(b.mangaSource.id, 0f)
        set.constrainedWidth(b.mangaSource.id, true)
        set.connect(b.mangaSource.id, top, b.title.id, bottom, dp(4))
        set.connect(b.mangaSource.id, start, parent, start, dp(20))
        set.connect(b.mangaSource.id, end, parent, end, dp(20))

        set.setVisibility(stats.root.id, View.VISIBLE)
        set.connect(stats.root.id, top, b.bottomLine.id, bottom, dp(10))
        set.connect(stats.root.id, start, parent, start, dp(20))
        set.connect(stats.root.id, end, parent, end, dp(20))

        // The reading pill has its own full row: beside five 50dp discs it was squeezed into a
        // small, lopsided disc. The discs sit on the row below it, from the left edge.
        set.clear(b.startReadingButton.id)
        set.constrainWidth(b.startReadingButton.id, ConstraintSet.MATCH_CONSTRAINT)
        set.constrainHeight(b.startReadingButton.id, dp(50))
        set.connect(b.startReadingButton.id, top, stats.root.id, bottom, dp(18))
        set.connect(b.startReadingButton.id, start, parent, start, dp(20))
        set.connect(b.startReadingButton.id, end, parent, end, dp(20))

        set.clear(b.subButtonScroll.id)
        set.constrainWidth(b.subButtonScroll.id, ConstraintSet.WRAP_CONTENT)
        set.constrainHeight(b.subButtonScroll.id, dp(50))
        set.constrainedWidth(b.subButtonScroll.id, true)
        set.connect(b.subButtonScroll.id, top, b.startReadingButton.id, bottom, dp(12))
        set.setGoneMargin(b.subButtonScroll.id, top, dp(18))
        set.connect(b.subButtonScroll.id, start, parent, start, dp(20))
        set.connect(b.subButtonScroll.id, end, parent, end, dp(20))
        set.setHorizontalBias(b.subButtonScroll.id, 0f)

        // The series' own tools sit in a row of chips under the discs, when any applies.
        val quick = b.quickActionScroll
        if (quick != null) {
            set.clear(quick.id)
            set.constrainWidth(quick.id, ConstraintSet.MATCH_CONSTRAINT)
            set.constrainHeight(quick.id, ConstraintSet.WRAP_CONTENT)
            set.connect(quick.id, top, b.subButtonScroll.id, bottom, dp(10))
            set.connect(quick.id, start, parent, start)
            set.connect(quick.id, end, parent, end)
            set.connect(b.mangaSummaryLabel.id, top, quick.id, bottom, dp(22))
        } else {
            set.connect(b.mangaSummaryLabel.id, top, b.subButtonScroll.id, bottom, dp(22))
        }
        set.connect(b.mangaSummaryLabel.id, start, parent, start, dp(20))
        set.connect(b.mangaSummary.id, start, parent, start, dp(20))
        set.connect(b.mangaSummary.id, end, parent, end, dp(20))
        set.connect(b.mangaGenresTags.id, start, parent, start, dp(20))
        set.connect(b.mangaGenresTags.id, end, parent, end, dp(20))

        set.clear(b.lessButton.id, bottom)
        set.connect(b.mangaNotes.id, top, b.lessButton.id, bottom, dp(14))
        set.connect(b.mangaNotes.id, start, parent, start, dp(20))
        set.connect(b.mangaNotes.id, end, parent, end, dp(20))
        set.applyTo(b.mangaHeaderLayout)

        b.bottomLine.referencedIds = intArrayOf(b.mangaSource.id)
        b.chaptersTitle.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = dp(20) }
        b.filterButton.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginEnd = dp(15) }
        b.buttonLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = 0 }
        b.buttonLayout.gravity = Gravity.CENTER_VERTICAL
        b.buttonLayout.setPaddingRelative(0, 0, 0, 0)
        b.backdrop.setOnClickListener { b.mangaCover.performClick() }
        // Round 17: the author and status line sat where the old fade was still clear (it only
        // darkened the lower half of its 300dp), so small grey caps over a busy cover could not be
        // read. The cover now fades into the page above the text, from wherever the author line
        // is, so every line over the cover has the page's own colour behind it, in both themes.
        // Round 18: the fade was the backdrop's foreground, but the cover placeholder owns that
        // slot (InkCoverPlaceholder.set puts the crow there or clears it to null, and the bind
        // clears it as soon as the cover loads), so the fade was gone on every page with a cover.
        // It now lives in the backdrop's overlay, which nothing else uses. The overlay draws
        // under the foreground, so the opaque placeholder, when shown, still covers it.
        val author = b.mangaAuthor
        val backdrop = b.backdrop
        // Round 19: the scroll parallax moves the backdrop down (translationY) while the author
        // line stays put, and the overlay moves with the backdrop. So the text's place in the
        // overlay's own coordinates takes the translation off, and the fade is redrawn whenever
        // the translation changes.
        val scrim = InkHeroScrim(
            context.getResourceColor(R.attr.background),
            textTop = { (author.top - backdrop.top).toFloat() },
            shift = { backdrop.translationY },
        )
        var drawnFor = backdrop.translationY
        val preDraw = android.view.ViewTreeObserver.OnPreDrawListener {
            if (backdrop.translationY != drawnFor) {
                drawnFor = backdrop.translationY
                scrim.invalidateSelf()
            }
            true
        }
        // Round 20: the listener lives only while the backdrop is on screen. Added once to the
        // window's observer, it outlived the page (one more per page opened, each holding the
        // backdrop, the fade and the cover, and running every frame). Same pattern as InkGooView.
        var observer: android.view.ViewTreeObserver? = null
        val attach = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                observer = v.viewTreeObserver.also { it.addOnPreDrawListener(preDraw) }
            }

            override fun onViewDetachedFromWindow(v: View) {
                observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(preDraw)
                observer = null
            }
        }
        backdrop.addOnAttachStateChangeListener(attach)
        if (backdrop.isAttachedToWindow) attach.onViewAttachedToWindow(backdrop)
        backdrop.overlay.add(scrim)
        scrim.setBounds(0, 0, backdrop.width, backdrop.height)
        backdrop.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            scrim.setBounds(0, 0, v.width, v.height)
        }
        author.addOnLayoutChangeListener { _, _, top, _, _, _, oldTop, _, _ ->
            if (top != oldTop) scrim.invalidateSelf()
        }

        b.mangaAuthor.isAllCaps = true
        b.mangaAuthor.letterSpacing = 0.14f
        b.mangaAuthor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        b.mangaAuthor.setTextColor(context.getResourceColor(R.attr.colorOnSurfaceVariant))
        b.title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
        b.title.setLineSpacing(0f, 1.05f)
        b.title.typeface = ResourcesCompat.getFont(context, R.font.shippori_mincho_extrabold)
        b.mangaSource.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)

        stats.statChaptersLabel.text = context.getString(MR.strings.ink_stat_chapters)
        stats.statPaceLabel.text = context.getString(MR.strings.ink_stat_pace)
        stats.statReadLabel.text = context.getString(MR.strings.ink_stat_read)

        with(b.startReadingButton) {
            insetTop = 0
            insetBottom = 0
            cornerRadius = dp(25)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            icon = ContextCompat.getDrawable(context, R.drawable.ic_play_arrow_24dp)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = dp(8)
            iconTint = textColors
        }
        listOf(b.favoriteButton, b.trackButton, b.shelfButton).forEach {
            it.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                width = dp(50)
                height = dp(50)
                marginStart = dp(8)
            }
            it.insetTop = 0
            it.insetBottom = 0
            it.minWidth = 0
            it.minimumWidth = 0
            it.cornerRadius = dp(25)
            it.iconPadding = 0
            it.iconSize = dp(22)
            // The icon sits at a fixed inset rather than relying on text gravity with no text,
            // which left some glyphs off centre on the disc.
            it.iconGravity = MaterialButton.ICON_GRAVITY_START
            it.setPaddingRelative(dp(14), 0, 0, 0)
            it.strokeWidth = 1.dpToPx
        }
        b.favoriteButton.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginStart = 0 }
        // Web view and share are the same 50dp hairline discs as the buttons beside them.
        val hairline = context.getResourceColor(R.attr.colorOutlineVariant)
        listOf(b.webviewButton, b.shareButton).forEach {
            it.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                width = dp(50)
                height = dp(50)
                marginStart = dp(8)
                marginEnd = 0
            }
            it.scaleType = ImageView.ScaleType.FIT_CENTER
            it.setPadding(dp(14), dp(14), dp(14), dp(14))
            val disc = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(1.dpToPx, hairline)
            }
            it.background = android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(context.getResourceColor(R.attr.colorControlHighlight)),
                disc,
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) },
            )
        }

        with(b.mangaNotes) {
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(context.getResourceColor(R.attr.colorPrimaryVariant))
            }
            foreground = ContextCompat.getDrawable(context, R.drawable.list_item_selector)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(0f, 1.3f)
            compoundDrawablePadding = dp(10)
        }
    }

    /** Fills what the Sumi header shows beyond the shared views: figures, short labels, icons only. */
    private fun bindInk() {
        val b = binding ?: return
        val stats = b.inkStats ?: return
        val context = itemView.context
        val presenter = adapter.delegate.mangaPresenter()
        val manga = presenter.manga
        val status = b.mangaStatus.text?.takeIf { manga.status != 0 }
        b.mangaAuthor.text = listOfNotNull(b.mangaAuthor.text?.toString()?.takeIf { it.isNotBlank() }, status)
            .joinToString(" · ")
        b.mangaAuthor.isVisible = b.mangaAuthor.text.isNotBlank()
        b.mangaStatus.isVisible = false

        val all = presenter.allChapters
        stats.statChapters.text = all.size.toString()
        val pace = presenter.releaseEstimate?.releaseLabel(
            grace = ReleaseEstimate.graceOf(presenter.preferences.releaseMissGraceDays().get()),
        )?.format(context)
        stats.statPace.text = pace ?: "—"
        stats.statRead.text = if (all.isEmpty()) "—" else "${all.count { it.read } * 100 / all.size}%"

        val next = presenter.getNextUnreadChapter()
        if (next != null && next.chapter_number > 0) {
            val number = adapter.decimalFormat.format(next.chapter_number.toDouble())
            b.startReadingButton.text = context.getString(
                if (next.last_page_read > 0) MR.strings.ink_continue_chapter else MR.strings.ink_start_chapter,
                number,
            )
        }
        bindInkIconButtons()
        bindQuickActions()
    }

    /** Whether the chip row has anything to show; [collapse] and [expand] go by it. */
    private var quickRowWanted = false

    /**
     * Sumi: the series' own tools a tap away, as the reader has its auto-scroll chip, instead of
     * three deep under the overflow menu. Only what applies to this series shows.
     */
    private fun bindQuickActions() {
        val b = binding ?: return
        // Only the phone header has the row; the tablet layouts keep their own.
        val scroll = b.quickActionScroll ?: return
        val row = b.quickActionLayout ?: return
        val context = itemView.context
        val presenter = adapter.delegate.mangaPresenter()
        val manga = presenter.manga
        val locked = presenter.isLockedFromSearch
        val gaps = presenter.chapterGaps.sumOf { it.size }
        val chips = buildList {
            fun chip(action: MangaQuickAction, icon: Int, label: String) = add(Triple(action, icon, label))
            if (!locked && gaps > 0) {
                val label = context.getString(MR.plurals.missing_chapters_count, gaps, gaps)
                chip(MangaQuickAction.MISSING_CHAPTERS, R.drawable.ic_warning_outline_24dp, label)
            }
            if (!locked && !manga.author.isNullOrBlank()) {
                chip(MangaQuickAction.SAME_AUTHOR, R.drawable.ic_author_24dp, context.getString(MR.strings.same_author))
            }
            if (!locked) {
                chip(MangaQuickAction.NOTES, R.drawable.ic_edit_note_24dp, context.getString(MR.strings.personal_notes))
                val saved = context.getString(MR.strings.saved_pages)
                chip(MangaQuickAction.SAVED_PAGES, R.drawable.ic_bookmark_border_24dp, saved)
            }
            if (!locked && presenter.hasDownloads()) {
                val label = context.getString(MR.strings.ink_reader_translate)
                chip(MangaQuickAction.TRANSLATE, R.drawable.ic_translate_24dp, label)
            }
            if (!locked && manga.favorite && !manga.isLocal()) {
                chip(MangaQuickAction.MIGRATE, R.drawable.ic_swap_horiz_24dp, context.getString(MR.strings.migrate))
            }
        }
        row.removeAllViews()
        row.setPaddingRelative(20.dpToPx, 0, 12.dpToPx, 0)
        chips.forEach { (action, icon, label) ->
            row.addView(quickChip(action, icon, label, warn = action == MangaQuickAction.MISSING_CHAPTERS))
        }
        quickRowWanted = chips.isNotEmpty()
        scroll.isVisible = quickRowWanted && b.subItemGroup.isVisible

        // The release estimate opens how often the series comes out, where it can be set.
        val canSetInterval = !locked && manga.favorite
        listOfNotNull(b.releaseEstimate, b.inkStats?.statPace).forEach { view ->
            view.setOnClickListener(
                if (canSetInterval) {
                    View.OnClickListener { adapter.delegate.onQuickAction(MangaQuickAction.RELEASE_INTERVAL) }
                } else {
                    null
                },
            )
            view.isClickable = canSetInterval
        }
        // The gap count on the chapter header opens the gaps too.
        val canOpenGaps = !locked && gaps > 0
        b.filtersText.setOnClickListener(
            if (canOpenGaps) {
                View.OnClickListener { adapter.delegate.onQuickAction(MangaQuickAction.MISSING_CHAPTERS) }
            } else {
                null
            },
        )
        b.filtersText.isClickable = canOpenGaps
    }

    /** One small ink pill: a hairline edge, an icon and a word; red only for what needs a look. */
    private fun quickChip(action: MangaQuickAction, icon: Int, label: String, warn: Boolean): View {
        val context = itemView.context
        val ink = context.getResourceColor(if (warn) R.attr.colorPrimary else R.attr.colorOnSurface)
        val iconTint = context.getResourceColor(if (warn) R.attr.colorPrimary else R.attr.colorOnSurfaceVariant)
        val edge = context.getResourceColor(R.attr.colorOutlineVariant)
        val shape = GradientDrawable().apply {
            cornerRadius = 18.dpToPx.toFloat()
            setStroke(1.dpToPx, edge)
            setColor(Color.TRANSPARENT)
        }
        val ripple = RippleDrawable(
            ColorStateList.valueOf(ColorUtils.setAlphaComponent(context.getResourceColor(R.attr.colorOnSurface), 0x1F)),
            shape,
            GradientDrawable().apply { cornerRadius = 18.dpToPx.toFloat(); setColor(Color.WHITE) },
        )
        return TextView(context).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(ink)
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
            background = ripple
            minHeight = 36.dpToPx
            setPaddingRelative(12.dpToPx, 0, 14.dpToPx, 0)
            compoundDrawablePadding = 6.dpToPx
            val drawable = ContextCompat.getDrawable(context, icon)?.mutate()?.apply {
                setBounds(0, 0, 18.dpToPx, 18.dpToPx)
                setTint(iconTint)
            }
            setCompoundDrawablesRelative(drawable, null, null, null)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                36.dpToPx,
            ).apply { marginEnd = 8.dpToPx }
            setOnClickListener { chip ->
                // The author's menu opens from the chip that was tapped, as the ink does elsewhere.
                if (action == MangaQuickAction.SAME_AUTHOR) {
                    adapter.delegate.showSearchMenu(chip)
                } else {
                    adapter.delegate.onQuickAction(action)
                }
            }
        }
    }

    /** The library, tracking and shelf buttons are round icons in Sumi; their words move to the description. */
    private fun bindInkIconButtons() {
        val b = binding ?: return
        listOf(b.favoriteButton, b.trackButton, b.shelfButton).forEach { button ->
            val label = button.text?.toString().orEmpty()
            if (label.isNotEmpty()) {
                button.contentDescription = label
                TooltipCompat.setTooltipText(button, label)
                button.text = null
            }
        }
    }


    private fun setGenreTags(binding: MangaHeaderItemBinding, manga: Manga) {
        with(binding.mangaGenresTags) {
            removeAllViews()
            val dark = context.isInNightMode()
            val amoled = adapter.delegate.mangaPresenter().preferences.themeDarkAmoled().get()
            val baseTagColor = context.getResourceColor(R.attr.background)
            val bgArray = FloatArray(3)
            val accentArray = FloatArray(3)

            ColorUtils.colorToHSL(baseTagColor, bgArray)
            ColorUtils.colorToHSL(adapter.delegate.accentColor() ?: context.getResourceColor(R.attr.colorSecondary), accentArray)
            val downloadedColor = ColorUtils.setAlphaComponent(
                ColorUtils.HSLToColor(
                    floatArrayOf(
                        if (adapter.delegate.accentColor() != null) accentArray[0] else bgArray[0],
                        bgArray[1],
                        (
                            when {
                                amoled && dark -> 0.1f
                                dark -> 0.225f
                                else -> 0.85f
                            }
                            ),
                    ),
                ),
                199,
            )
            val textColor = ColorUtils.HSLToColor(
                floatArrayOf(
                    accentArray[0],
                    accentArray[1],
                    if (dark) 0.945f else 0.175f,
                ),
            )
            val states = arrayOf(
                intArrayOf(-AR.attr.state_activated),
                intArrayOf(),
            )
            val colors = intArrayOf(
                downloadedColor,
                ColorUtils.blendARGB(
                    downloadedColor,
                    context.getResourceColor(R.attr.colorControlNormal),
                    0.25f,
                ),
            )
            val colorStateList = ColorStateList(states, colors)
            if (manga.genre.isNullOrBlank().not()) {
                (manga.getGenres() ?: emptyList()).map { genreText ->
                    val chip = LayoutInflater.from(binding.root.context).inflate(
                        R.layout.genre_chip,
                        this,
                        false,
                    ) as Chip
                    val id = View.generateViewId()
                    chip.id = id
                    chip.chipBackgroundColor = colorStateList
                    chip.setTextColor(textColor)
                    chip.text = genreText
                    chip.setOnClickListener {
                        adapter.delegate.showSearchMenu(chip, genreText)
                    }
                    chip.setOnLongClickListener {
                        adapter.delegate.copyContentToClipboard(genreText, genreText)
                        true
                    }
                    this.addView(chip)
                }
            }
        }
    }

    fun clearDescFocus() {
        binding ?: return
        binding.mangaSummary.setTextIsSelectable(false)
        binding.mangaSummary.clearFocus()
    }

    private fun MaterialButton.checked(checked: Boolean) {
        if (checked) {
            stateListAnimator = AnimatorInflater.loadStateListAnimator(context, R.animator.icon_btn_state_list_anim)
            backgroundTintList = ColorStateList.valueOf(
                ColorUtils.blendARGB(
                    adapter.delegate.accentColor() ?: context.getResourceColor(R.attr.colorSecondary),
                    context.getResourceColor(R.attr.background),
                    0.706f,
                ),
            )
            strokeColor = ColorStateList.valueOf(Color.TRANSPARENT)
        } else {
            stateListAnimator = null
            resetStrokeColor()
            backgroundTintList =
                ColorStateList.valueOf(context.getResourceColor(R.attr.background))
        }
    }

    fun setTopHeight(newHeight: Int) {
        binding ?: return
        if (newHeight + inkHero == binding.topView.height) return
        binding.topView.updateLayoutParams<ConstraintLayout.LayoutParams> {
            height = newHeight + inkHero
        }
    }

    fun setBackDrop(color: Int) {
        binding ?: return
        binding.trueBackdrop.setBackgroundColor(color)
    }

    fun updateColors(updateAll: Boolean = true) {
        val accentColor = adapter.delegate.accentColor() ?: return
        if (binding == null) {
            if (chapterBinding != null) {
                chapterBinding.filterButton.imageTintList = ColorStateList.valueOf(accentColor)
            }
            return
        }
        val manga = adapter.presenter.manga
        with(binding) {
            trueBackdrop.setBackgroundColor(
                adapter.delegate.coverColor()
                    ?: trueBackdrop.context.getResourceColor(R.attr.background),
            )
            TextViewCompat.setCompoundDrawableTintList(moreButton, ColorStateList.valueOf(accentColor))
            moreButton.setTextColor(accentColor)
            TextViewCompat.setCompoundDrawableTintList(lessButton, ColorStateList.valueOf(accentColor))
            lessButton.setTextColor(accentColor)
            shareButton.imageTintList = ColorStateList.valueOf(accentColor)
            webviewButton.imageTintList = ColorStateList.valueOf(accentColor)
            filterButton.imageTintList = ColorStateList.valueOf(accentColor)

            val states = arrayOf(
                intArrayOf(-AR.attr.state_enabled),
                intArrayOf(),
            )

            val colors = intArrayOf(
                ColorUtils.setAlphaComponent(root.context.getResourceColor(R.attr.tabBarIconInactive), 43),
                accentColor,
            )

            startReadingButton.backgroundTintList = ColorStateList(states, colors)

            val textColors = intArrayOf(
                ColorUtils.setAlphaComponent(root.context.getResourceColor(R.attr.colorOnSurface), 97),
                root.context.getResourceColor(AR.attr.textColorPrimaryInverse),
            )
            startReadingButton.setTextColor(ColorStateList(states, textColors))
            if (isInk) {
                // Sumi: with nothing left to read the pill goes quiet, a hairline ring with muted
                // words, instead of a grey block.
                val ctx = root.context
                startReadingButton.backgroundTintList = ColorStateList(
                    states,
                    intArrayOf(Color.TRANSPARENT, accentColor),
                )
                startReadingButton.strokeWidth = 1.dpToPx
                startReadingButton.strokeColor = ColorStateList(
                    states,
                    intArrayOf(ctx.getResourceColor(R.attr.colorOutlineVariant), accentColor),
                )
                startReadingButton.setTextColor(
                    ColorStateList(
                        states,
                        intArrayOf(
                            ctx.getResourceColor(R.attr.colorOnSurfaceVariant),
                            ctx.getResourceColor(AR.attr.textColorPrimaryInverse),
                        ),
                    ),
                )
                startReadingButton.iconTint = startReadingButton.textColors
            }
            trackButton.iconTint = ColorStateList.valueOf(accentColor)
            favoriteButton.iconTint = ColorStateList.valueOf(accentColor)
            if (updateAll) {
                trackButton.checked(trackButton.stateListAnimator != null)
                favoriteButton.checked(favoriteButton.stateListAnimator != null)
                setGenreTags(this, manga)
            }
        }
    }

    fun updateTracking() {
        binding ?: return
        val presenter = adapter.delegate.mangaPresenter()
        val tracked = presenter.isTracked()
        with(binding.trackButton) {
            text = itemView.context.getString(
                if (tracked) {
                    MR.strings.tracked
                } else {
                    MR.strings.tracking
                },
            )

            icon = ContextCompat.getDrawable(
                itemView.context,
                if (tracked) {
                    R.drawable
                        .ic_check_24dp
                } else {
                    R.drawable.ic_sync_24dp
                },
            )
            checked(tracked)
        }
        if (isInk && binding.inkStats != null) bindInkIconButtons()
    }

    fun collapse() {
        binding ?: return
        if (!canCollapse) return
        binding.subItemGroup.isVisible = false
        binding.quickActionScroll?.isVisible = false
        binding.startReadingButton.isVisible = false
        if (binding.moreButton.isVisible || binding.moreButton.isInvisible) {
            binding.moreButtonGroup.isInvisible = !isTablet
        } else {
            binding.lessButton.isVisible = false
            binding.mangaGenresTags.isVisible = isTablet
        }
    }

    fun updateCover(manga: Manga) {
        binding ?: return
        // Sumi: the cover is the page's header. With none to show (no cover, or it fails to load)
        // the header was an empty black band 160dp tall; it shows the paper and the crow instead,
        // as a cover-less card in the library does.
        if (isInk) showInkHeroPlaceholder(manga.thumbnail_url.isNullOrBlank())
        if (!manga.initialized) return
        val drawable = adapter.controller.binding.mangaCoverFull.drawable
        binding.mangaCover.loadManga(manga) {
            placeholder(drawable)
            error(drawable)
            if (manga.favorite) networkCachePolicy(CachePolicy.READ_ONLY)
            diskCachePolicy(CachePolicy.READ_ONLY)
        }
        binding.backdrop.loadManga(manga) {
            placeholder(drawable)
            error(drawable)
            if (manga.favorite) networkCachePolicy(CachePolicy.READ_ONLY)
            diskCachePolicy(CachePolicy.READ_ONLY)
            target(
                onError = { if (isInk) showInkHeroPlaceholder(true) },
                onSuccess = {
                    if (isInk) showInkHeroPlaceholder(false)
                    val result = it.asDrawable(itemView.resources)
                    val bitmap = (result as? BitmapDrawable)?.bitmap
                    if (bitmap == null) {
                        binding.backdrop.setImageDrawable(result)
                        return@target
                    }
                    val yOffset = (bitmap.height / 2 * 0.33).toInt()

                    binding.backdrop.setImageDrawable(
                        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height - yOffset)
                            .toDrawable(itemView.resources),
                    )
                    applyBlur()
                },
            )
        }
    }

    private fun showInkHeroPlaceholder(show: Boolean) {
        val backdrop = binding?.backdrop ?: return
        // The hero band: under the toolbar, above the author line with a clear gap. The backdrop
        // itself runs on under the title, so the crow is centred on the band, not on it.
        val band = if (inkHero > 0) {
            val top = adapter.delegate.topCoverHeight()
            top..(top + inkHero - 16.dpToPx)
        } else {
            null
        }
        InkCoverPlaceholder.set(backdrop, show, band)
        if (show) {
            backdrop.setImageDrawable(null)
            applyBlur()
        }
    }

    fun expand() {
        binding ?: return
        binding.subItemGroup.isVisible = true
        binding.quickActionScroll?.isVisible = quickRowWanted
        if (!showMoreButton) {
            binding.moreButtonGroup.isVisible = false
        } else {
            if (binding.mangaSummary.maxLines != Integer.MAX_VALUE) {
                binding.moreButtonGroup.isVisible = !isTablet
            } else {
                binding.lessButton.isVisible = !isTablet
                binding.mangaGenresTags.isVisible = true
            }
        }
        binding.startReadingButton.isVisible = showReadingButton
    }

    override fun onLongClick(view: View?): Boolean {
        super.onLongClick(view)
        return false
    }
}

/**
 * Sumi: the page's colour over the lower part of the cover, rising from clear [FADE] above the
 * text to nearly solid at its first line ([textTop], from the top of the cover), and solid below.
 * Read on every draw, so it follows the text when the title wraps to more or fewer lines.
 */
private class InkHeroScrim(
    private val color: Int,
    private val textTop: () -> Float,
    // How far the backdrop (and so this overlay) has been moved down; the text has not moved.
    private val shift: () -> Float = { 0f },
) :
    android.graphics.drawable.Drawable() {
    // Two paints, so the gradient is only rebuilt when the text moves, not on every frame.
    private val fadePaint = android.graphics.Paint()
    private val solidPaint = android.graphics.Paint().apply {
        color = ColorUtils.setAlphaComponent(this@InkHeroScrim.color, 0xE6)
    }
    private var shaderFor = Float.NaN
    private var shaderTop = Int.MIN_VALUE

    override fun draw(canvas: android.graphics.Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val at = textTop().coerceIn(0f, b.height().toFloat())
        if (at != shaderFor || b.top != shaderTop) {
            shaderFor = at
            shaderTop = b.top
            val fade = FADE.dpToPx.toFloat()
            fadePaint.shader = android.graphics.LinearGradient(
                0f, b.top + at - fade, 0f, b.top + at,
                ColorUtils.setAlphaComponent(color, 0),
                ColorUtils.setAlphaComponent(color, 0xE6),
                Shader.TileMode.CLAMP,
            )
        }
        // The gradient stays built for the text's place; the parallax only shifts the canvas
        // back up by the backdrop's translation, so scrolling never rebuilds it.
        val up = shift()
        val save = canvas.save()
        canvas.clipRect(b)
        canvas.translate(0f, -up)
        canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.top + at, fadePaint)
        // From the text down, the page's colour, nearly solid: the cover only tints it.
        canvas.drawRect(b.left.toFloat(), b.top + at, b.right.toFloat(), b.bottom + up, solidPaint)
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT

    companion object {
        private const val FADE = 140
    }
}
