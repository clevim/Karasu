package karasu.presentation.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.i18n.MR
import karasu.presentation.component.ink.pressScale
import karasu.presentation.manga.components.MangaCover
import karasu.presentation.theme.inkTitleLarge

@Immutable
data class InkContinue(
    val manga: Manga,
    val chapterNumber: String,
    val page: Int,
    val pageCount: Int,
)

@Immutable
data class InkCategoryTab(
    val order: Int,
    val name: String,
    val count: Int,
)

/**
 * Top of the Sumi library (design A): a one-line summary, the "continue reading" card and the
 * categories as text tabs with their counts. It scrolls with the grid; the categories' own
 * headers, sorting and filters stay below it, unchanged.
 */
@Composable
fun InkLibraryHeader(
    seriesCount: Int,
    newChapters: Int,
    continueReading: InkContinue?,
    tabs: List<InkCategoryTab>,
    activeTab: Int,
    onOpenManga: (Manga) -> Unit,
    onContinue: (Manga) -> Unit,
    onTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    listInset: Dp = 0.dp,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    // Everything here lines up 16dp from the screen edge, like the cards under it and the search field above;
    // the list already pads its items by listInset.
    val edge = (16.dp - listInset).coerceAtLeast(0.dp)
    Column(modifier.fillMaxWidth().padding(horizontal = edge)) {
        Text(
            text = buildAnnotatedString {
                append(pluralStringResource(MR.plurals.release_calendar_series, seriesCount, seriesCount))
                if (newChapters > 0) {
                    append(" · ")
                    withStyle(SpanStyle(color = accent)) {
                        append(pluralStringResource(MR.plurals.ink_library_new_chapters, newChapters, newChapters))
                    }
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = muted,
            modifier = Modifier.padding(bottom = 12.dp),
        )

        if (continueReading != null) {
            ContinueCard(continueReading, onOpenManga, onContinue)
        }

        if (tabs.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 20.dp, bottom = 6.dp),
            ) {
                tabs.forEach { tab ->
                    val selected = tab.order == activeTab
                    Column(
                        horizontalAlignment = Alignment.Start,
                        modifier = Modifier.clickable(role = Role.Tab) { onTab(tab.order) },
                    ) {
                        Text(
                            text = "${tab.name} ${tab.count}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else muted,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier
                                .height(2.dp)
                                .width(if (selected) 28.dp else 0.dp)
                                .background(accent, RoundedCornerShape(1.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(
    item: InkContinue,
    onOpenManga: (Manga) -> Unit,
    onContinue: (Manga) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = null) { onOpenManga(item.manga) }
            .padding(14.dp),
    ) {
        MangaCover(
            data = item.manga,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(width = 78.dp, height = 117.dp),
        )
        Column(Modifier.weight(1f).heightIn(min = 117.dp)) {
            Text(
                text = stringResource(MR.strings.ink_continue).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                color = muted,
            )
            Text(
                text = item.manga.title,
                style = MaterialTheme.typography.inkTitleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                text = if (item.pageCount > 0) {
                    stringResource(MR.strings.ink_chapter_page, item.chapterNumber, item.page, item.pageCount)
                } else {
                    stringResource(MR.strings.ink_chapter, item.chapterNumber)
                },
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.weight(1f))
            if (item.pageCount > 0) {
                val progress = (item.page.toFloat() / item.pageCount).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            // Design A: a quiet outlined pill, the red only in its ring and play mark, so the
            // card does not shout over the covers below it.
            OutlinedButton(
                onClick = { onContinue(item.manga) },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .height(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(MR.strings.continue_reading), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
