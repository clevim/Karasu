package eu.kanade.tachiyomi.ui.more.stats

import android.graphics.Color
import android.text.SpannableStringBuilder
import eu.kanade.tachiyomi.source.model.SManga
import java.util.concurrent.TimeUnit

object StatsHelper {

    private val STATUS_COLOR_LIST = arrayListOf(
        Color.parseColor("#3BAEEA"),
        Color.parseColor("#7BD555"),
        Color.parseColor("#F79A63"),
        Color.parseColor("#d29d2f"),
        Color.parseColor("#E85D75"),
        Color.parseColor("#F17575"),
        Color.parseColor("#5b5b5b"),
    )

    val STATUS_COLOR_MAP = hashMapOf(
        Pair(SManga.ONGOING, STATUS_COLOR_LIST[0]),
        Pair(SManga.COMPLETED, STATUS_COLOR_LIST[1]),
        Pair(SManga.LICENSED, STATUS_COLOR_LIST[2]),
        Pair(SManga.PUBLISHING_FINISHED, STATUS_COLOR_LIST[3]),
        Pair(SManga.CANCELLED, STATUS_COLOR_LIST[4]),
        Pair(SManga.ON_HIATUS, STATUS_COLOR_LIST[5]),
        Pair(SManga.UNKNOWN, STATUS_COLOR_LIST[6]),
    )

    // from 1 - 10
    val SCORE_COLOR_LIST = arrayListOf(
        Color.parseColor("#d2492d"),
        Color.parseColor("#d2642c"),
        Color.parseColor("#d2802e"),
        Color.parseColor("#d29d2f"),
        Color.parseColor("#d2b72e"),
        Color.parseColor("#d3d22e"),
        Color.parseColor("#b8d22c"),
        Color.parseColor("#9cd42e"),
        Color.parseColor("#81d12d"),
        Color.parseColor("#63d42e"),
    )

    val SCORE_COLOR_MAP = hashMapOf(
        Pair(1, SCORE_COLOR_LIST[0]),
        Pair(2, SCORE_COLOR_LIST[1]),
        Pair(3, SCORE_COLOR_LIST[2]),
        Pair(4, SCORE_COLOR_LIST[3]),
        Pair(5, SCORE_COLOR_LIST[4]),
        Pair(6, SCORE_COLOR_LIST[5]),
        Pair(7, SCORE_COLOR_LIST[6]),
        Pair(8, SCORE_COLOR_LIST[7]),
        Pair(9, SCORE_COLOR_LIST[8]),
        Pair(10, SCORE_COLOR_LIST[9]),
    )

    val PIE_CHART_COLOR_LIST = arrayListOf(
        Color.parseColor("#55e2cf"),
        Color.parseColor("#57aee2"),
        Color.parseColor("#5668e2"),
        Color.parseColor("#8a56e2"),
        Color.parseColor("#ce56e2"),
        Color.parseColor("#e256ae"),
        Color.parseColor("#e25768"),
        Color.parseColor("#e28956"),
        Color.parseColor("#e3cf56"),
        Color.parseColor("#aee256"),
        Color.parseColor("#68e257"),
        Color.parseColor("#56e28a"),
    )

    /**
     * Sumi: the charts in the theme's own pigments (vermilion, rust, ochre, ink, stone, paper)
     * instead of the bright rainbow, which read as another app.
     */
    private val SUMI_COLOR_LIST = arrayListOf(
        Color.parseColor("#D23A45"),
        Color.parseColor("#9A9184"),
        Color.parseColor("#C08A4A"),
        Color.parseColor("#8E1F30"),
        Color.parseColor("#E0A3A8"),
        Color.parseColor("#5A544C"),
        Color.parseColor("#CFC6B6"),
        Color.parseColor("#B8243A"),
        Color.parseColor("#7A6A58"),
        Color.parseColor("#E2B98A"),
        Color.parseColor("#A8505A"),
        Color.parseColor("#3E3A35"),
    )

    private val SUMI_STATUS_COLOR_MAP = hashMapOf(
        Pair(SManga.ONGOING, SUMI_COLOR_LIST[0]),
        Pair(SManga.COMPLETED, SUMI_COLOR_LIST[1]),
        Pair(SManga.LICENSED, SUMI_COLOR_LIST[10]), // dusty red, not the ochre
        Pair(SManga.PUBLISHING_FINISHED, SUMI_COLOR_LIST[3]),
        Pair(SManga.CANCELLED, SUMI_COLOR_LIST[4]),
        Pair(SManga.ON_HIATUS, SUMI_COLOR_LIST[5]),
        Pair(SManga.UNKNOWN, SUMI_COLOR_LIST[6]),
    )

    /** Sumi: scores run from ink grey (1) to vermilion (10). */
    private val SUMI_SCORE_COLOR_LIST = arrayListOf(
        Color.parseColor("#5A544C"),
        Color.parseColor("#6C645A"),
        Color.parseColor("#7F7467"),
        Color.parseColor("#93786A"),
        Color.parseColor("#A6706A"),
        Color.parseColor("#B76465"),
        Color.parseColor("#C5555C"),
        Color.parseColor("#D24852"),
        Color.parseColor("#DD3D4A"),
        Color.parseColor("#E83548"),
    )

    fun statusColorMap(ink: Boolean): Map<Int, Int> = if (ink) SUMI_STATUS_COLOR_MAP else STATUS_COLOR_MAP

    fun scoreColorList(ink: Boolean): List<Int> = if (ink) SUMI_SCORE_COLOR_LIST else SCORE_COLOR_LIST

    fun scoreColorMap(ink: Boolean): Map<Int, Int> =
        if (ink) (1..10).associateWith { SUMI_SCORE_COLOR_LIST[it - 1] } else SCORE_COLOR_MAP

    fun pieColorList(ink: Boolean): List<Int> = if (ink) SUMI_COLOR_LIST else PIE_CHART_COLOR_LIST

    val STATS_LENGTH = arrayListOf(
        0..0,
        1..1,
        2..10,
        11..25,
        26..50,
        51..100,
        101..200,
        201..Int.MAX_VALUE,
    )

    fun Long?.getReadDuration(blankValue: String = "0"): String {
        if (this == null) return blankValue

        val days = TimeUnit.MILLISECONDS.toDays(this)
        val hours = TimeUnit.MILLISECONDS.toHours(this) % 24
        val minutes = TimeUnit.MILLISECONDS.toMinutes(this) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(this) % 60

        return SpannableStringBuilder().apply {
            if (days != 0L) append("${days}d")
            if (hours != 0L) append("${hours}h")
            if (minutes != 0L && days == 0L) append("${minutes}min")
            if (seconds != 0L && days == 0L && hours == 0L) append("${seconds}s")
        }.replace(Regex("(\\D)(?=\\d)"), "$0 ").ifBlank { blankValue }
    }
}
