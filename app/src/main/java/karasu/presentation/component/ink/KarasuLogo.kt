package karasu.presentation.component.ink

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R

/**
 * The Karasu emblem in the colours of the current theme: the crow and wings in the text colour,
 * the sun (and the eye) in the accent colour. Under Washi it reads as black ink on paper with a red
 * sun; under Sumi, white on ink; under any other theme it takes that theme's accent.
 *
 * Two alpha masks drawn with a tint, so it costs two bitmap draws and stays sharp up to 512px.
 * [contentDescription] is null by default because it is usually decorative next to the app name.
 */
@Composable
fun KarasuLogo(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    bodyColor: Color = MaterialTheme.colorScheme.onSurface,
    sunColor: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null,
) {
    Box(modifier.size(size)) {
        Image(
            painter = painterResource(R.drawable.karasu_emblem_body),
            contentDescription = contentDescription,
            colorFilter = ColorFilter.tint(bodyColor),
            modifier = Modifier.fillMaxSize(),
        )
        Image(
            painter = painterResource(R.drawable.karasu_emblem_sun),
            contentDescription = null,
            colorFilter = ColorFilter.tint(sunColor),
            modifier = Modifier.fillMaxSize(),
        )
    }
}
