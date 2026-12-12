package karasu.presentation.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Motion tokens for the Sumi design language: short, decelerating and never blocking.
 *
 * Every animation here only changes draw-time properties (alpha, scale, rotation, colour, an arc's
 * sweep), so it costs a redraw, not a layout or a recomposition. All of them follow the system
 * "Animator duration scale", including 0 (animations off).
 */
object Motion {
    /** Fast feedback: press states, toggles. */
    const val QUICK_MS = 120

    /** Small elements appearing or changing: badges, dots, chips. */
    const val SHORT_MS = 200

    /** Containers and progress: cards, sheets content, rings. */
    const val MEDIUM_MS = 320

    /** Material 3 "emphasized decelerate": enters fast, settles softly. */
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Material 3 "standard": for state changes in place. */
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    fun <T> quick(): FiniteAnimationSpec<T> = tween(QUICK_MS, easing = Standard)

    fun <T> short(): FiniteAnimationSpec<T> = tween(SHORT_MS, easing = EmphasizedDecelerate)

    fun <T> medium(): FiniteAnimationSpec<T> = tween(MEDIUM_MS, easing = EmphasizedDecelerate)

    /** A seal being pressed onto paper: a quick drop with a barely visible settle. */
    fun <T> stamp(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 0.6f,
        stiffness = Spring.StiffnessMediumLow,
    )
}
