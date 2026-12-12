package karasu.presentation.recents.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.i18n.MR
import karasu.presentation.component.ink.HankoBadge
import karasu.presentation.component.ink.pressScale
import karasu.presentation.manga.components.MangaCover

/**
 * Sumi recents (design A): the subtitle under the "Journal" title, then what arrived as one card,
 * its covers fanned and its count stamped, in place of a list of the newest chapters.
 */
@Composable
fun InkRecentsDigest(
    newChapters: Int,
    manga: List<Manga>,
    onOpenUpdates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 10.dp)) {
        Text(
            text = stringResource(MR.strings.ink_recents_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
        )
        if (newChapters > 0 && manga.isNotEmpty()) {
            val interaction = remember { MutableInteractionSource() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .padding(top = 14.dp)
                    .fillMaxWidth()
                    .pressScale(interaction)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(interactionSource = interaction, indication = null, onClick = onOpenUpdates)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                FannedCovers(manga.take(3))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = pluralStringResource(MR.plurals.ink_new_chapters_count, newChapters, newChapters),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = titlesLine(manga),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                HankoBadge(text = if (newChapters > 99) "99+" else newChapters.toString())
            }
        }
    }
}

@Composable
private fun titlesLine(manga: List<Manga>): String {
    val shown = manga.take(2).joinToString(", ") { it.title }
    val rest = manga.size - 2
    return if (rest > 0) stringResource(MR.strings.ink_titles_and_more, shown, rest) else shown
}

/** Up to three covers, the outer two tilted out, like a hand of cards. */
@Composable
private fun FannedCovers(manga: List<Manga>) {
    val tilts = when (manga.size) {
        1 -> listOf(0f)
        2 -> listOf(-8f, 8f)
        else -> listOf(-8f, 0f, 8f)
    }
    Box(Modifier.size(width = 76.dp, height = 52.dp)) {
        manga.forEachIndexed { i, item ->
            val tilt = tilts[i]
            MangaCover(
                data = item,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .offset(x = (20 * i + if (manga.size == 1) 20 else if (manga.size == 2) 10 else 0).dp, y = if (tilt == 0f) 0.dp else 4.dp)
                    .size(width = 34.dp, height = 48.dp)
                    .rotate(tilt),
            )
        }
    }
}
