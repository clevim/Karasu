package eu.kanade.tachiyomi.appwidget.components

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.Text
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.appwidget.RefreshWidgetsAction
import eu.kanade.tachiyomi.appwidget.util.coverGrid
import eu.kanade.tachiyomi.appwidget.util.hasHeader
import eu.kanade.tachiyomi.appwidget.util.inner
import eu.kanade.tachiyomi.appwidget.util.stringResource
import eu.kanade.tachiyomi.ui.main.MainActivity
import java.text.DateFormat
import karasu.i18n.MR

class UpdatesWidgetData(val covers: List<CoverItem>, val updatedAt: Long)

private val HeaderHeight = 28.dp
private val FooterHeight = 20.dp

@Composable
fun UpdatesWidget(data: UpdatesWidgetData) {
    val context = LocalContext.current
    val size = LocalSize.current
    val chrome = hasHeader(size)
    val inner = size.inner()
    val grid = coverGrid(inner.width, inner.height - if (chrome) HeaderHeight + FooterHeight else 0.dp)

    WidgetContainer(intent = appIntent(context, MainActivity.SHORTCUT_RECENTLY_UPDATED)) {
        if (chrome) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(MR.strings.updates), style = titleStyle(), modifier = GlanceModifier.defaultWeight())
                Image(
                    provider = ImageProvider(R.drawable.ic_refresh_24dp),
                    contentDescription = stringResource(MR.strings.refresh),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                    modifier = GlanceModifier.size(20.dp).clickable(actionRunCallback<RefreshWidgetsAction>()),
                )
            }
        }
        if (data.covers.isEmpty()) {
            Text(stringResource(MR.strings.appwidget_no_updates), style = bodyStyle())
        } else {
            CoverGridView(data.covers, grid)
        }
        if (chrome && data.updatedAt > 0) {
            Text(
                stringResource(
                    MR.strings.appwidget_updated_at,
                    // A time rather than "20 min ago": the widget is not redrawn as the minutes pass.
                    DateUtils.formatSameDayTime(data.updatedAt, System.currentTimeMillis(), DateFormat.SHORT, DateFormat.SHORT),
                ),
                style = bodyStyle(),
                maxLines = 1,
                modifier = GlanceModifier.padding(top = 4.dp),
            )
        }
    }
}
