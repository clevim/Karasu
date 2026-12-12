package eu.kanade.tachiyomi.ui.base.controller

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import com.bluelinelabs.conductor.ControllerChangeHandler
import com.bluelinelabs.conductor.changehandler.AnimatorChangeHandler
import eu.kanade.tachiyomi.util.system.dpToPx

/**
 * Sumi: switching tabs. The old screen leaves at once, so it never shows under the new screen's
 * bar, and the new one settles in with a short fade and a small rise.
 */
class InkTabChangeHandler : AnimatorChangeHandler {
    constructor() : super(220L)
    constructor(duration: Long, removesFromViewOnPush: Boolean) : super(duration, removesFromViewOnPush)

    override fun getAnimator(
        container: ViewGroup,
        from: View?,
        to: View?,
        isPush: Boolean,
        toAddedToContainer: Boolean,
    ): Animator {
        val animator = AnimatorSet()
        if (to != null && toAddedToContainer) {
            animator.playTogether(
                ObjectAnimator.ofFloat(to, View.ALPHA, 0f, 1f),
                ObjectAnimator.ofFloat(to, View.TRANSLATION_Y, 10.dpToPx.toFloat(), 0f),
            )
            animator.interpolator = DecelerateInterpolator(1.6f)
        }
        if (from != null && (!isPush || removesFromViewOnPush)) {
            container.removeView(from)
        }
        return animator
    }

    override fun resetFromView(from: View) {
        from.alpha = 1f
        from.translationY = 0f
    }

    override fun copy(): ControllerChangeHandler = InkTabChangeHandler(animationDuration, removesFromViewOnPush)
}
