package eu.kanade.tachiyomi.ui.more.stats

import android.view.LayoutInflater
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import co.touchlab.kermit.Logger
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.ValueFormatter
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.LibraryManga
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.databinding.StatsControllerBinding
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.base.controller.BaseLegacyController
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsController
import eu.kanade.tachiyomi.util.isLocal
import eu.kanade.tachiyomi.util.mapStatus
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.roundToTwoDecimal
import eu.kanade.tachiyomi.util.view.compatToolTipText
import eu.kanade.tachiyomi.util.view.isInkStyle
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.view.inkCardBackground
import eu.kanade.tachiyomi.util.view.scrollViewWith
import eu.kanade.tachiyomi.util.view.themeTypeface
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import kotlin.math.roundToInt
import karasu.i18n.MR
import karasu.util.lang.getString
import android.R as AR

class StatsController : BaseLegacyController<StatsControllerBinding>() {

    val presenter = StatsPresenter()

    private val mangaDistinct = presenter.mangaDistinct
    private var scoresList = emptyList<Double>()

    /**
     * Returns the toolbar title to show when this controller is attached.
     */
    override fun getTitle() = activity?.getString(MR.strings.statistics)

    override fun createBinding(inflater: LayoutInflater) = StatsControllerBinding.inflate(inflater)

    override fun onViewCreated(view: View) {
        super.onViewCreated(view)
        scrollViewWith(binding.statsScrollView, true)
        applyInkNumbers()
        handleGeneralStats()
        if (mangaDistinct.isNotEmpty()) {
            binding.viewDetailLayout.setOnClickListener {
                router.pushController(StatsDetailsController().withFadeTransaction())
            }
            handleStatusDistribution()
        }
        if (scoresList.isNotEmpty()) handleScoreDistribution()
    }

    /** Under the ink (Sumi) theme, the big numbers use the theme's display face. */
    private fun applyInkNumbers() {
        val context = binding.root.context
        if (!context.isInkStyle()) return
        val face = context.themeTypeface(R.attr.karasuDisplayFont) ?: return
        with(binding) {
            listOf(
                statsTotalMangaText, statsTotalChaptersText, statsChaptersReadText, statsMangaMeanScoreText,
                statsTrackedMangaText, statsGlobalUpdateMangaText, statsChaptersDownloadedText,
                statsReadDurationText, statsMangaLocalText, statsTotalTagsText, statsSourcesText, statsTrackersText,
            ).forEach { number ->
                number.typeface = face
                // Design A: each figure sits on its own small card instead of floating on the page.
                (number.parent as? android.view.View)?.let { cell ->
                    cell.inkCardBackground(14)
                    val pad = 12.dpToPx
                    cell.setPadding(cell.paddingLeft, pad, cell.paddingRight, pad)
                    (cell.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let { lp ->
                        lp.marginStart = 3.dpToPx
                        lp.marginEnd = 3.dpToPx
                        cell.layoutParams = lp
                    }
                }
            }
            listOf(mangaStatsStatusLayout, mangaStatsScoreLayout).forEach { section ->
                section.inkCardBackground()
                val pad = 12.dpToPx
                section.setPadding(pad, pad, pad, pad)
                (section.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let { lp ->
                    lp.marginStart = 3.dpToPx
                    lp.marginEnd = 3.dpToPx
                    section.layoutParams = lp
                }
            }
            // Section titles in the Mincho title face and the accent, as the settings' groups are.
            val titleFace = context.themeTypeface(R.attr.karasuTitleFont)
            val accent = context.getResourceColor(R.attr.colorSecondary)
            listOf(statsGeneralLabel, statsStatusLabel, statsScoreLabel).forEach { label ->
                titleFace?.let { label.typeface = it }
                label.setTextColor(accent)
                label.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
                // In from the cards' edge as far as the settings' group titles are (32dp from the
                // screen's edge); at the cards' edge it stood 22px left of every other screen's.
                // A title inside a section card already stands its 3dp margin and 12dp padding in,
                // so it takes only the rest: with the full 19dp it stood 15dp in from the others.
                val inCard = label.parent === mangaStatsStatusLayout || label.parent === mangaStatsScoreLayout
                (label.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let { lp ->
                    lp.marginStart = if (inCard) (19 - 3 - 12).dpToPx else 19.dpToPx
                    label.layoutParams = lp
                }
            }
            // The page's edge matches the other Sumi screens: cards 16dp in from the sides (the
            // cells add 3dp of their own). 21dp put them at 24dp, 8dp in from the search fields
            // and cards of the rest of the app.
            (statsScrollView.getChildAt(0)?.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.marginStart = 13.dpToPx
                lp.marginEnd = 13.dpToPx
                statsScrollView.getChildAt(0).layoutParams = lp
            }
            // The button lines up with the cards' edge, not 3dp past it.
            (viewDetailLayout.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.marginEnd = 3.dpToPx
                viewDetailLayout.layoutParams = lp
            }
        }
    }

    private fun handleGeneralStats() {
        val mangaTracks = mangaDistinct.map { it to presenter.getTracks(it.manga) }
        scoresList = getScoresList(mangaTracks)
        with(binding) {
            viewDetailLayout.isVisible = mangaDistinct.isNotEmpty()
            statsTotalMangaText.text = mangaDistinct.count().toString()
            statsTotalChaptersText.text = mangaDistinct.sumOf { it.totalChapters }.toString()
            statsChaptersReadText.text = mangaDistinct.sumOf { it.read }.toString()
            statsMangaMeanScoreText.text = if (scoresList.isEmpty()) {
                statsMangaMeanScoreText.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
                activity?.getString(MR.strings.none)
            } else {
                scoresList.average().roundToTwoDecimal().toString()
            }
            statsTrackedMangaText.text = mangaTracks.count { it.second.isNotEmpty() }.toString()
            statsChaptersDownloadedText.text = mangaDistinct.sumOf { presenter.getDownloadCount(it) }.toString()
            statsTotalTagsText.text = mangaDistinct.flatMap { it.manga.getTags() }.distinct().count().toString()
            statsMangaLocalText.text = mangaDistinct.count { it.manga.isLocal() }.toString()
            statsGlobalUpdateMangaText.text = presenter.getGlobalUpdateManga().count().toString()
            statsSourcesText.text = presenter.getSources().count().toString()
            statsTrackersText.text = presenter.getLoggedTrackers().count().toString()
            statsReadDurationText.text = presenter.getReadDuration()
            statsReadDurationLayout.compatToolTipText = activity?.getString(MR.strings.read_duration_info)
        }
    }

    private fun getScoresList(mangaTracks: List<Pair<LibraryManga, MutableList<Track>>>): List<Double> {
        return mangaTracks.filter { it.second.isNotEmpty() }
            .map {
                it.second.filter { track -> track.score > 0 }
                    .mapNotNull { track -> presenter.get10PointScore(track) }
                    .average()
            }.filter { it > 0.0 }
    }

    private fun Manga.getTags(): List<String> {
        return getGenres()?.map { it.uppercase() } ?: emptyList()
    }

    private fun handleStatusDistribution() {
        binding.mangaStatsStatusLayout.isVisible = true
        val statusMap = StatsHelper.statusColorMap(activity!!.isInkStyle())
        val pieEntries = ArrayList<PieEntry>()

        val mangaStatusDistributionList = statusMap.mapNotNull { (status, color) ->
            val libraryCount = mangaDistinct.count { it.manga.status == status }
            if (status == SManga.UNKNOWN && libraryCount == 0) return@mapNotNull null
            pieEntries.add(PieEntry(libraryCount.toFloat(), activity!!.mapStatus(status)))
            StatusDistributionItem(activity!!.mapStatus(status), libraryCount, color)
        }

        val pieDataSet = PieDataSet(pieEntries, activity!!.getString(MR.strings.manga_status_distribution))
        pieDataSet.colors = mangaStatusDistributionList.map { it.color }
        showMangaStatsStatusChart(pieDataSet)
        binding.mangaStatsStatusRecyclerView.adapter =
            StatsLegendAdapter(mangaStatusDistributionList)
    }

    private fun showMangaStatsStatusChart(pieDataSet: PieDataSet) {
        try {
            val pieData = PieData(pieDataSet)
            pieData.setDrawValues(false)

            binding.mangaStatsStatusPieChart.apply {
                setHoleColor(ContextCompat.getColor(context, AR.color.transparent))
                setDrawEntryLabels(false)
                setTouchEnabled(false)
                description.isEnabled = false
                legend.isEnabled = false
                data = pieData
                invalidate()
            }
        } catch (e: Exception) {
            Logger.e(e) { "Failed to show chart" }
        }
    }

    private fun handleScoreDistribution() {
        binding.mangaStatsScoreLayout.isVisible = true
        val scoreMap = StatsHelper.scoreColorMap(activity!!.isInkStyle())
        val userScoreList = scoresList.groupingBy { it.roundToInt().coerceIn(1..10) }
            .eachCount().toSortedMap()

        val barEntries = scoreMap.map { (score, _) ->
            BarEntry(score.toFloat(), userScoreList[score]?.toFloat() ?: 0f)
        }
        val barDataSet = BarDataSet(barEntries, activity!!.getString(MR.strings.manga_score_distribution))
        barDataSet.colors = scoreMap.values.toList()
        showMangaStatsScoreChart(barDataSet)
    }

    private fun showMangaStatsScoreChart(barDataSet: BarDataSet) {
        val valueFormatter = object : ValueFormatter() {
            override fun getFormattedValue(value: Float) = value.toInt().toString()
        }

        try {
            with(binding.mangaStatsScoreBarChart) {
                val barData = BarData(barDataSet)
                barData.setValueTextColor(activity!!.getResourceColor(R.attr.colorOnBackground))
                barData.setValueFormatter(valueFormatter)
                barData.barWidth = 0.6f
                barData.setValueTextSize(10f)
                axisLeft.isEnabled = false
                axisRight.isEnabled = false

                xAxis.apply {
                    setDrawGridLines(false)
                    position = XAxis.XAxisPosition.BOTTOM
                    setLabelCount(barDataSet.entryCount, false)
                    textColor = activity!!.getResourceColor(R.attr.colorOnBackground)
                }

                apply {
                    setTouchEnabled(false)
                    description.isEnabled = false
                    legend.isEnabled = false
                    data = barData
                    invalidate()
                }
            }
        } catch (e: Exception) {
            Logger.e(e) { "Failed to show chart" }
        }
    }

    class StatusDistributionItem(
        val status: String,
        val amount: Int,
        val color: Int,
    )
}
