package karasu.presentation.component.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import karasu.presentation.theme.LocalInkStyle

/**
 * One row of a group that design A draws as a raised card: the first row rounds the card's top,
 * the last its bottom, and a hairline parts the rows in between. Outside the ink theme the row
 * is drawn as it always was.
 */
@Composable
fun InkCardRow(
    index: Int,
    lastIndex: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!LocalInkStyle.current) {
        content()
        return
    }
    val top = if (index == 0) 16.dp else 0.dp
    val bottom = if (index == lastIndex) 16.dp else 0.dp
    Column(
        modifier
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        if (index > 0) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }
        content()
    }
}
