package karasu.reader

import android.animation.ValueAnimator
import android.graphics.Rect
import android.os.SystemClock
import android.view.Choreographer
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import co.touchlab.kermit.Logger
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.WebtoonViewer
import eu.kanade.tachiyomi.util.system.toast
import karasu.domain.translation.TranslationPreferences
import karasu.domain.ui.settings.ReaderPreferences
import karasu.i18n.MR
import karasu.translation.TranslationManager
import karasu.translation.model.PageTranslation
import karasu.translation.recognizer.TextRecognizer
import karasu.util.lang.getString
import kotlin.coroutines.resume
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import uy.kohesive.injekt.injectLazy

/**
 * Turns pages by itself, for reading in bed. Built around the reader falling asleep: it never
 * crosses into the next chapter alone, the chapter is not marked read until the reader answers,
 * and after a grace period the screen is let go so the phone locks as usual.
 */
class AutoScroll(private val activity: ReaderActivity) {

    private enum class State { OFF, RUNNING, PAUSED, WAITING }

    private val readerPreferences: ReaderPreferences by injectLazy()
    private val preferences: PreferencesHelper by injectLazy()
    private val translationPreferences: TranslationPreferences by injectLazy()
    private val translationManager: TranslationManager by injectLazy()

    private var state = State.OFF
    private var current: ReaderPage? = null
    private var hasExtraPage = false
    private var turnJob: Job? = null
    private var scrollJob: Job? = null
    private var ringAnimator: ValueAnimator? = null
    private var sleepTimer: Job? = null
    private var graceJob: Job? = null

    private var recognizer: TextRecognizer? = null
    private val ocrLock = Mutex()
    private var ocrJob: Job? = null

    private var downX = 0f
    private var downY = 0f
    private var swallowTap = false
    private var lastInput = 0L
    private var expectingNext = false

    /** The last page the reader showed signs of being awake on. */
    private var lastAwake: ReaderPage? = null

    // When the page on screen started its time, how long it got, and when a touch held it.
    private var shownSince = 0L
    private var shownFor = 0L
    private var heldSince = 0L

    /** The reader's own correction, with the volume keys, over the pace. */
    private val speedScale get() = readerPreferences.autoScrollSpeedScale().get()

    private val bar get() = activity.binding.autoScrollBar
    private val scope get() = activity.lifecycleScope

    val isOn get() = state != State.OFF

    fun start() {
        if (isOn) return
        state = State.RUNNING
        activity.viewModel.holdReadMark()
        lastAwake = current
        bar.autoScrollStop.text = activity.getString(MR.strings.auto_scroll_hold_to_stop)
        bar.autoScrollStop.setOnClickListener(null)
        bar.autoScrollStop.setOnLongClickListener {
            stop(userAwake = true)
            true
        }
        keepScreenOn()
        startSleepTimer()
        activity.hideMenu()
        run()
    }

    /** [userAwake] decides whether a chapter whose last page was reached counts as read. */
    fun stop(userAwake: Boolean) {
        if (!isOn) return
        state = State.OFF
        turnJob?.cancel()
        scrollJob?.cancel()
        sleepTimer?.cancel()
        graceJob?.cancel()
        ocrJob?.cancel()
        activity.binding.autoScrollDim.alpha = 0f
        if (userAwake) forgetSleptAt()
        // Closed under the lock: a page may still be going through the recognizer.
        scope.launch {
            ocrLock.withLock {
                if (!isOn) {
                    recognizer?.close()
                    recognizer = null
                }
            }
        }
        bar.root.isVisible = false
        hidePauseChip()
        activity.viewModel.releaseReadMark(markRead = userAwake)
        if (preferences.keepScreenOn().get()) keepScreenOn() else releaseScreen()
    }

    /** The activity is going away. Its lifecycle scope may already be cancelled. */
    fun destroy() {
        if (!isOn) return
        // A rotation keeps the hold, so the next activity picks the mode back up.
        if (!activity.isChangingConfigurations) activity.viewModel.releaseReadMark(markRead = false)
        state = State.OFF
        turnJob?.cancel()
        scrollJob?.cancel()
        sleepTimer?.cancel()
        graceJob?.cancel()
        ocrJob?.cancel()
        // A read still in flight fails against the closed recognizer, and nobody is waiting for it.
        recognizer?.close()
        recognizer = null
        ringAnimator?.cancel()
    }

    /** Call before the view model moves to [page]'s chapter, or "previous chapter" has moved too. */
    fun onPageSelected(page: ReaderPage, hasExtraPage: Boolean) {
        val previous = current
        current = page
        this.hasExtraPage = hasExtraPage
        if (!isOn) {
            if (activity.viewModel.holdingReadMark) {
                start()
            } else if (previous == null) {
                offerSleptPage()
            } else if (bar.root.isVisible) {
                // The reader moved on instead of taking the offer.
                bar.root.isVisible = false
                forgetSleptAt()
            }
            return
        }
        val byUser = SystemClock.elapsedRealtime() - lastInput < USER_ACTION_WINDOW
        if (previous != null && previous.chapter.chapter.id != page.chapter.chapter.id) {
            if (page.chapter.chapter.id == activity.viewModel.adjacentChapter(false)?.chapter?.id && !expectingNext) {
                if (byUser) return turnOffForRereading()
            }
            // Crossed without the reader asking: hold still, and let the screen go.
            if (!byUser && !expectingNext) return waitForReader(MR.strings.auto_scroll)
            expectingNext = false
            lastAwake = page
            activity.viewModel.confirmHeldRead()
            if (state == State.WAITING) return resume()
        } else if (previous != null && byUser && page.index < previous.index) {
            // The reader went back on purpose: they are reading by hand now.
            return turnOffForRereading()
        } else if (previous != null && byUser && page.index - previous.index in 1..2 && activity.viewer !is WebtoonViewer) {
            learnFromEarlyTurn()
        }
        if (state == State.RUNNING) run()
    }

    /**
     * Sees every touch before the reader does. A tap while pages are turning only pauses: a
     * drowsy hand must neither turn the mode off nor flip a page.
     */
    fun onTouch(event: MotionEvent) {
        if (!isOn) return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastInput = SystemClock.elapsedRealtime()
                lastAwake = current
                // A touch on a screen that is dimming says the timer ran short.
                if (state != State.WAITING && activity.binding.autoScrollDim.alpha > 0f) startSleepTimer()
                downX = event.rawX
                downY = event.rawY
                // The bar and the pause chip take their own touches.
                val onBar = listOf<View>(bar.root, activity.binding.autoScrollChip).any { view ->
                    view.isVisible && Rect().also { view.getGlobalVisibleRect(it) }
                        .contains(event.rawX.toInt(), event.rawY.toInt())
                }
                swallowTap = !onBar && !activity.menuVisible && state != State.PAUSED
                when {
                    state == State.WAITING -> startGrace()
                    !onBar && !activity.menuVisible -> pause()
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> swallowTap = false
            MotionEvent.ACTION_UP -> {
                lastInput = SystemClock.elapsedRealtime()
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                val moved = hypot(dx, dy) > ViewConfiguration.get(activity).scaledTouchSlop
                // Cancelled instead of lifted, so the viewer never sees a tap.
                if (swallowTap && !moved) event.action = MotionEvent.ACTION_CANCEL
                // A strip can be scrolled back a long way without the page changing.
                val view = activity.viewer?.getView()
                if (activity.viewer is WebtoonViewer && !activity.menuVisible && view != null && dy > view.height / 10) {
                    turnOffForRereading()
                    return
                }
                if (activity.viewer is WebtoonViewer && !activity.menuVisible && view != null && dy < -view.height / 10) {
                    learnFromEarlyTurn()
                }
                if (state == State.PAUSED) {
                    pause()
                }
            }
        }
    }

    /** The reader is about to turn past a skipped page itself: not a turn by hand, whatever was just touched. */
    fun onAutoSkip() {
        lastInput = 0L
    }

    /** Volume up speeds a strip up, volume down slows it. True when the key was taken. */
    fun onVolumeKey(event: KeyEvent): Boolean {
        if ((state != State.RUNNING && state != State.PAUSED) || activity.viewer !is WebtoonViewer || activity.menuVisible) return false
        val up = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> true
            KeyEvent.KEYCODE_VOLUME_DOWN -> false
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val scale = (speedScale * if (up) SPEED_STEP else 1 / SPEED_STEP).coerceIn(0.3f, 4f)
            readerPreferences.autoScrollSpeedScale().set(scale)
            activity.toast("${(scale * 100).roundToInt()}%")
        }
        return true
    }

    fun onKey() {
        lastInput = SystemClock.elapsedRealtime()
        lastAwake = current
    }

    fun onActivityPause() {
        if (activity.isChangingConfigurations) return
        when (state) {
            // The prompt stays up for when they come back.
            State.WAITING -> graceJob?.cancel()
            else -> stop(userAwake = false)
        }
    }

    fun onActivityResume() {
        if (state == State.WAITING) startGrace()
    }

    private fun turnOffForRereading() {
        learn(tooSlow = false)
        stop(userAwake = true)
        activity.toast(MR.strings.auto_scroll_off)
    }

    /** (Re)starts the countdown after which pages turn again. */
    private fun pause() {
        if (state == State.RUNNING) heldSince = SystemClock.elapsedRealtime()
        state = State.PAUSED
        turnJob?.cancel()
        showPauseChip()
        turnJob = scope.launch {
            delay(PAUSE_MILLIS)
            run()
        }
    }

    /** A small ring in the corner, not a panel over the page: it fills as the pause runs out. */
    private fun showPauseChip() {
        val chip = activity.binding.autoScrollChip
        bar.root.isVisible = false
        val percent = activity.binding.autoScrollChipPercent
        percent.isVisible = activity.viewer is WebtoonViewer
        percent.text = "${(speedScale * 100).roundToInt()}%"
        chip.isVisible = true
        chip.setOnClickListener {
            turnJob?.cancel()
            run()
        }
        chip.setOnLongClickListener {
            stop(userAwake = true)
            true
        }
        ringAnimator?.cancel()
        ringAnimator = ValueAnimator.ofInt(0, 1000).apply {
            duration = PAUSE_MILLIS
            interpolator = LinearInterpolator()
            addUpdateListener { activity.binding.autoScrollRing.setProgressCompat(it.animatedValue as Int, false) }
            start()
        }
    }

    private fun hidePauseChip() {
        ringAnimator?.cancel()
        activity.binding.autoScrollChip.isVisible = false
    }

    private fun resume() {
        // Answering a prompt says the reader is awake.
        activity.viewModel.confirmHeldRead()
        expectingNext = false
        lastAwake = current
        forgetSleptAt()
        startSleepTimer()
        graceJob?.cancel()
        keepScreenOn()
        run()
    }

    private fun run() {
        turnJob?.cancel()
        state = State.RUNNING
        bar.root.isVisible = false
        hidePauseChip()
        val page = current ?: return
        readAhead(page)
        (activity.viewer as? WebtoonViewer)?.let { return scrollContinuously(it) }
        turnJob = scope.launch {
            var blocked = 0L
            while (true) {
                var waited = 0
                while (page.status != Page.State.Ready) {
                    delay(500)
                    if (++waited > 120) return@launch waitForReader(MR.strings.auto_scroll_page_failed)
                }
                val time = duration(page)
                shownSince = SystemClock.elapsedRealtime()
                shownFor = time
                delay(time)
                // Before the menu check: the end of the last chapter opens the menu by itself.
                if (isChapterEnd(page)) return@launch waitForReader(MR.strings.auto_scroll_chapter_end, chapterEnd = true)
                // A sheet, a dialog or the menu is open: this page gets its time again, but not
                // for ever, or a reader asleep with the menu up would keep the screen on.
                if (activity.menuVisible || !activity.hasWindowFocus()) {
                    blocked += time
                    if (blocked >= BLOCKED_MILLIS) return@launch waitForReader(MR.strings.auto_scroll)
                    continue
                }
                blocked = 0L
                activity.viewer?.moveToNext()
            }
        }
    }

    /**
     * A strip is not turned in steps: it moves every frame, and its speed follows the text
     * ahead, eased so it never jumps. A touch, a menu or a busy window ease it to a stop.
     */
    private fun scrollContinuously(webtoon: WebtoonViewer) {
        if (scrollJob?.isActive == true) return
        scrollJob = scope.launch {
            var speed = 0f
            var target = 0f
            var carry = 0f
            var blocked = 0L
            var stalled = 0L
            var targetAt = 0L
            var last = nextFrame()
            while (true) {
                val now = nextFrame()
                val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                val page = current ?: continue
                val held = activity.menuVisible || !activity.hasWindowFocus()
                if (held) {
                    blocked += (dt * 1000).toLong()
                    if (blocked >= BLOCKED_MILLIS) return@launch waitForReader(MR.strings.auto_scroll)
                } else {
                    blocked = 0L
                }
                if (isChapterEnd(page) && webtoon.transitionVisible()) {
                    return@launch waitForReader(MR.strings.auto_scroll_chapter_end, chapterEnd = true)
                }
                // A page that never arrives must not keep the screen on for ever.
                val loading = state == State.RUNNING && webtoon.loadingAhead()
                stalled = if (loading) stalled + (dt * 1000).toLong() else 0L
                if (stalled >= STALLED_MILLIS) return@launch waitForReader(MR.strings.auto_scroll_page_failed)
                if (state != State.RUNNING || held || loading) {
                    target = 0f
                } else if (now / 1_000_000 - targetAt > TARGET_REFRESH_MILLIS) {
                    targetAt = now / 1_000_000
                    // A step's distance over the time the text in it deserves.
                    target = webtoon.stepPx * 1000f / duration(page) * speedScale
                }
                // A finger on the strip owns it: no easing, or the two fight over the scroll.
                if (webtoon.userScrolling()) {
                    speed = 0f
                    carry = 0f
                    continue
                }
                speed += (target - speed) * (1 - exp(-dt / if (target == 0f) STOP_EASE else RAMP_EASE))
                carry += speed * dt
                val px = carry.toInt()
                carry -= px
                if (px != 0) webtoon.scrollByPx(px)
                // Lets a swipe forward count as "too slow" at any moment.
                shownSince = SystemClock.elapsedRealtime()
                shownFor = 1_000_000L
            }
        }
    }

    private suspend fun nextFrame(): Long = suspendCancellableCoroutine { cont ->
        val callback = Choreographer.FrameCallback { cont.resume(it) }
        Choreographer.getInstance().postFrameCallback(callback)
        cont.invokeOnCancellation { Choreographer.getInstance().removeFrameCallback(callback) }
    }

    private fun isChapterEnd(page: ReaderPage): Boolean {
        val last = page.chapter.pages?.lastIndex ?: return false
        // The same rule that marks a chapter read in `saveChapterProgress`.
        return (page.index == last && page.firstHalf != true) || (hasExtraPage && page.index == last - 1)
    }

    private fun waitForReader(message: StringResource, chapterEnd: Boolean = false) {
        state = State.WAITING
        sleepTimer?.cancel()
        turnJob?.cancel()
        scrollJob?.cancel()
        hidePauseChip()
        val action = when {
            !chapterEnd -> MR.strings.auto_scroll_continue
            activity.viewModel.adjacentChapter(true) != null -> MR.strings.auto_scroll_next
            else -> null
        }
        showBar(message, action) {
            if (chapterEnd) {
                // Still waiting until the new chapter's first page arrives: if it never does,
                // the grace period lets the screen go.
                expectingNext = true
                forgetSleptAt()
                activity.viewModel.confirmHeldRead()
                startGrace()
                activity.loadNextChapter()
            } else {
                resume()
            }
        }
        startGrace()
    }

    private fun showBar(message: StringResource, action: StringResource?, onAction: () -> Unit = {}) {
        bar.autoScrollMessage.text = activity.getString(message)
        bar.autoScrollAction.isVisible = action != null
        if (action != null) bar.autoScrollAction.text = activity.getString(action)
        bar.autoScrollAction.setOnClickListener { onAction() }
        bar.autoScrollBack.isVisible = false
        bar.root.isVisible = true
    }

    private fun startGrace() {
        graceJob?.cancel()
        keepScreenOn()
        graceJob = scope.launch {
            delay(readerPreferences.autoScrollGraceSeconds().get() * 1000L)
            // From here the system's own screen timeout applies.
            releaseScreen()
            rememberSleptAt()
        }
    }

    /** Nobody answered: keep the page the reader was last awake on, if it is a way back. */
    private fun rememberSleptAt() {
        val here = current ?: return
        val awake = lastAwake ?: return
        if (here.chapter.chapter.id != awake.chapter.chapter.id || here.index - awake.index < 2) return
        readerPreferences.autoScrollSleptAt().set("${awake.chapter.chapter.id}:${awake.index}")
        showBackButton()
    }

    private fun forgetSleptAt() = readerPreferences.autoScrollSleptAt().delete()

    /** The same offer, for a reader who left the reader and came back to the chapter. */
    private fun offerSleptPage() {
        if (sleptPage() == null) return
        showBar(MR.strings.auto_scroll_slept, action = null)
        bar.autoScrollStop.text = activity.getString(MR.strings.close)
        bar.autoScrollStop.setOnClickListener {
            bar.root.isVisible = false
            forgetSleptAt()
        }
        bar.autoScrollStop.setOnLongClickListener(null)
        showBackButton()
    }

    /** Index of the remembered page, when it is behind the current one in this chapter. */
    private fun sleptPage(): Int? {
        val here = current ?: return null
        val (chapter, index) = readerPreferences.autoScrollSleptAt().get().split(':')
            .takeIf { it.size == 2 } ?: return null
        if (chapter != here.chapter.chapter.id.toString()) return null
        return index.toIntOrNull()?.takeIf { it < here.index }
    }

    private fun showBackButton() {
        val index = sleptPage() ?: return
        bar.autoScrollBack.text = activity.getString(MR.strings.auto_scroll_slept_back, index + 1)
        bar.autoScrollBack.isVisible = true
        bar.autoScrollBack.setOnClickListener {
            // Not awake enough to have read what follows: the chapter stays unread.
            stop(userAwake = false)
            bar.root.isVisible = false
            forgetSleptAt()
            activity.moveToPageIndex(index, animated = false)
        }
    }

    /** A page turned by hand well before its time was up. */
    private fun learnFromEarlyTurn() {
        if (state != State.RUNNING && state != State.PAUSED) return
        if (shownFor == 0L) return
        val at = if (state == State.PAUSED) heldSince else SystemClock.elapsedRealtime()
        if (at - shownSince < shownFor * 8 / 10) learn(tooSlow = true)
        // One lesson for each timed page.
        shownFor = 0L
    }

    private fun learn(tooSlow: Boolean) {
        if (!readerPreferences.autoScrollAdaptive().get()) return
        val factor = readerPreferences.autoScrollLearned(readerPreferences.autoScrollSeconds().get())
        factor.set(learnedPace(factor.get(), tooSlow))
    }

    private fun startSleepTimer() {
        sleepTimer?.cancel()
        activity.binding.autoScrollDim.alpha = 0f
        val minutes = readerPreferences.autoScrollTimerMinutes().get()
        if (minutes <= 0) return
        sleepTimer = scope.launch {
            delay(minutes * 60_000L - DIM_STEPS * DIM_STEP_MILLIS)
            repeat(DIM_STEPS) { step ->
                activity.binding.autoScrollDim.alpha = DIM_ALPHA * (step + 1) / DIM_STEPS
                delay(DIM_STEP_MILLIS)
            }
            waitForReader(MR.strings.auto_scroll_timer_done)
        }
    }

    private fun keepScreenOn() = activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    private fun releaseScreen() = activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    private fun duration(page: ReaderPage): Long {
        val pace = readerPreferences.autoScrollSeconds().get()
        val plain = pace * 1000L
        if (!readerPreferences.autoScrollAdaptive().get()) return plain
        val webtoon = activity.viewer as? WebtoonViewer
        val blocks = if (webtoon != null) {
            webtoon.newlyShownBlocks()
        } else {
            val extra = if (hasExtraPage) page.chapter.pages?.getOrNull(page.index + 1) else null
            listOfNotNull(page, extra).map { (it.translation ?: it.textLoad)?.blocks }
                .takeIf { read -> read.none { it == null } }
                ?.flatMap { it.orEmpty() }
        } ?: return plain
        // What is on screen: the translation when it is drawn over the page (never on a double page).
        val translated = !hasExtraPage && translationPreferences.showTranslations().get() &&
            blocks.any { it.translation.isNotBlank() }
        val estimate = pageDelayMillis(
            chars = blocks.sumOf { block ->
                (if (translated) block.translation.ifBlank { block.text } else block.text).count(Char::isLetterOrDigit)
            },
            balloons = blocks.size,
            language = if (translated) {
                translationPreferences.translateTo().get()
            } else {
                translationPreferences.translateFrom().get().code
            },
            paceSeconds = pace,
        )
        return (estimate * readerPreferences.autoScrollLearned(pace).get()).toLong()
    }

    /** Reads the text on this page and the next two. Translated pages already carry theirs. */
    private fun readAhead(page: ReaderPage) {
        if (!readerPreferences.autoScrollAdaptive().get()) return
        val pages = page.chapter.pages ?: return
        ocrJob?.cancel()
        ocrJob = scope.launch {
            for (next in pages.drop(page.index).take(3)) {
                if (next.translation != null || next.textLoad != null) continue
                val stream = next.stream ?: continue
                ocrLock.withLock {
                    val reader = recognizer
                        ?: TextRecognizer(translationPreferences.translateFrom().get()).also { recognizer = it }
                    next.textLoad = withContext(Dispatchers.IO) {
                        try {
                            val bytes = stream().use { it.readBytes() }
                            translationManager.readPageText(bytes, reader) ?: PageTranslation.EMPTY
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            // The page just gets the plain pace.
                            Logger.w(e) { "Auto-scroll could not read the text of a page" }
                            null
                        }
                    }
                }
            }
        }
    }
}

/** The screen darkens over the last three minutes of the sleep timer, up to this much. */
private const val DIM_ALPHA = 0.7f
private const val DIM_STEPS = 36
private const val DIM_STEP_MILLIS = 5_000L

/** Time constants (seconds) of the speed easing: up to the pace, and down to a stop. */
private const val RAMP_EASE = 1.5f
private const val STOP_EASE = 0.4f

/** What one press of a volume key does to the speed. */
private const val SPEED_STEP = 1.2f

/** How often the pace is looked up again from the text on screen. */
private const val TARGET_REFRESH_MILLIS = 250L

/** How long a touch holds the pages still. */
private const val PAUSE_MILLIS = 10_000L

/** How long a menu or dialog can sit over the pages before this gives up on the reader. */
private const val BLOCKED_MILLIS = 120_000L

/** How long the strip waits for a page to load before giving up on it. */
private const val STALLED_MILLIS = 60_000L

/** A page change this soon after a touch or key is the reader's doing. */
private const val USER_ACTION_WINDOW = 3_000L
