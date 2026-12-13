package karasu.presentation.component.preference.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import karasu.presentation.theme.LocalInkStyle

@Composable
fun PreferenceGroupHeader(title: String) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp, top = 14.dp),
    ) {
        // Design A: section titles in the accent, Mincho, over the card that holds the group,
        // as the other settings screens have them.
        val ink = LocalInkStyle.current
        Text(
            text = title,
            color = MaterialTheme.colorScheme.secondary,
            // Under Sumi in line with the text inside the cards (16dp card margin + 16dp inset), as
            // the other settings screens have it.
            modifier = Modifier.padding(horizontal = if (ink) 32.dp else PrefsHorizontalPadding),
            // The theme's title face (Mincho under Sumi); the same sans as before otherwise.
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MaterialTheme.typography.headlineSmall.fontFamily,
                fontSize = if (ink) 15.sp else MaterialTheme.typography.bodyMedium.fontSize,
            ),
        )
    }
}
