package karasu.presentation.component.preference.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import karasu.presentation.theme.LocalInkStyle
import karasu.presentation.theme.Size
import karasu.util.secondaryItemAlpha

@Composable
internal fun InfoWidget(text: String) {
    if (LocalInkStyle.current) {
        // Design A: the note reads as one line of text with its icon beside it, like a hint under a field,
        // not an icon standing alone on its own line above the text.
        Row(
            modifier = Modifier
                .padding(horizontal = PrefsHorizontalPadding, vertical = Size.medium)
                .secondaryItemAlpha(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                modifier = Modifier.padding(top = 1.dp).size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        return
    }
    Column(
        modifier = Modifier
            .padding(
                horizontal = PrefsHorizontalPadding,
                vertical = Size.medium,
            )
            .secondaryItemAlpha(),
        verticalArrangement = Arrangement.spacedBy(Size.medium),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
