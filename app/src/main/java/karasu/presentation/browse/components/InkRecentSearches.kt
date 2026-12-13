package karasu.presentation.browse.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Sumi browse (design A): the last searches across all sources, as outlined pills under the search
 * field. A tap searches again; a long press takes the search off the row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InkRecentSearches(
    queries: List<String>,
    onSearch: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
    horizontalInset: Dp = 20.dp,
) {
    val shape = RoundedCornerShape(16.dp)
    val outline = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(PaddingValues(start = horizontalInset, end = horizontalInset, top = 2.dp, bottom = 8.dp)),
    ) {
        queries.forEach { query ->
            Text(
                text = query,
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(shape)
                    .border(outline, shape)
                    .combinedClickable(onClick = { onSearch(query) }, onLongClick = { onRemove(query) })
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}
