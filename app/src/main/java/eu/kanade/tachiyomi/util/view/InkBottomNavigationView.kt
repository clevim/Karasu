package eu.kanade.tachiyomi.util.view

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import com.google.android.material.bottomnavigation.BottomNavigationView

/**
 * The bottom bar, letting through the touches that are not on its own ink.
 *
 * Under Sumi the bar's drawing floats inside its view ([InkNavPill]): the band above the pill
 * is transparent, and the library's category drop sinks into the bar's top. The bar sat above
 * the drop, so a tap on the drop's lower part opened the Browse tab instead of the pill. A touch
 * that starts above the pill, or on something that asks for it with [addPassThrough], is not taken:
 * the views below get it.
 */
class InkBottomNavigationView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.bottomNavigationStyle,
) : BottomNavigationView(context, attrs, defStyleAttr) {

    /**
     * Asked on each touch that starts on the bar, with the touch's screen coordinates: true lets
     * the touch through to what is below (the library's category drop, the Diary's download drop).
     * More than one screen keeps its view while another is shown, so each adds its own check and
     * takes it away with its view; each check answers only while its own drop is on screen.
     */
    private val passThroughs = LinkedHashSet<(rawX: Float, rawY: Float) -> Boolean>()

    fun addPassThrough(check: (rawX: Float, rawY: Float) -> Boolean) {
        passThroughs.add(check)
    }

    fun removePassThrough(check: (rawX: Float, rawY: Float) -> Boolean) {
        passThroughs.remove(check)
    }

    private var lettingThrough = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val pill = background as? InkNavPill
            lettingThrough = (pill != null && ev.y < pill.pillTop) ||
                passThroughs.any { it(ev.rawX, ev.rawY) }
        }
        // Returning false on the down: the parent then offers the gesture to the views below.
        if (lettingThrough) return false
        return super.dispatchTouchEvent(ev)
    }
}
