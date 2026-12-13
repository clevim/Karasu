package eu.kanade.tachiyomi.util.view

import eu.kanade.tachiyomi.util.system.dpToPx

/**
 * Sumi: the corner radii of every ink surface, in one place. The drawables (through the dimens in
 * values/sumi_shapes.xml, checked against these by a unit test), the outlines that clip the
 * openings and the joins between ink and the bar all read them from here, so a frame of an
 * animation and the card it ends as can never disagree about a corner.
 */
object InkShapes {
    /** The bottom bar's pill. */
    const val BAR_DP = 32f

    /** A sheet that comes out of the bar (the library's filter sheet). */
    const val BAR_SHEET_DP = 28f

    /** A bottom sheet. */
    const val SHEET_DP = 24f

    /** A dialog card. */
    const val DIALOG_DP = 24f

    /** A dropdown or overflow menu. */
    const val MENU_DP = 20f

    /** The fillet where ink joins a surface while it sits on it; it stretches as they part. */
    const val JOIN_DP = 10f

    val BAR get() = BAR_DP.dpToPx
    val BAR_SHEET get() = BAR_SHEET_DP.dpToPx
    val SHEET get() = SHEET_DP.dpToPx
    val DIALOG get() = DIALOG_DP.dpToPx
    val MENU get() = MENU_DP.dpToPx
    val JOIN get() = JOIN_DP.dpToPx
}
