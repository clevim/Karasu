package karasu.presentation.browse.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import karasu.i18n.MR
import karasu.presentation.component.ink.HankoBadge
import karasu.presentation.component.ink.pressScale

/**
 * Sumi browse (design A): extensions waiting for an update, as one card above the sources — the
 * count stamped, the names under it. Tapping the card opens the list; "Update" updates them all.
 */
@Composable
fun InkExtensionUpdates(
    count: Int,
    names: List<String>,
    onOpen: () -> Unit,
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalInset: Dp = 20.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .padding(start = horizontalInset, end = horizontalInset, top = 4.dp, bottom = 6.dp)
            .fillMaxWidth()
            .pressScale(interaction)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = null, onClick = onOpen)
            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
    ) {
        HankoBadge(text = if (count > 99) "99+" else count.toString())
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(MR.strings.ink_extension_updates),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (names.isNotEmpty()) {
                Text(
                    text = names.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        TextButton(onClick = onUpdate) {
            Text(stringResource(MR.strings.update), fontWeight = FontWeight.SemiBold)
        }
    }
}
