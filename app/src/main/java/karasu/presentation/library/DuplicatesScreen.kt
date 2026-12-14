package karasu.presentation.library

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import karasu.presentation.KarasuListScaffold
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import dev.icerock.moko.resources.compose.pluralStringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import karasu.presentation.theme.LocalInkStyle
import karasu.presentation.theme.inkTitleLarge
import karasu.presentation.theme.inkTitleSmall
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.domain.manga.duplicates.DuplicateGroup
import karasu.domain.manga.models.cover
import karasu.i18n.MR
import karasu.presentation.manga.components.MangaCover
import karasu.presentation.manga.components.MangaCoverRatio
import karasu.presentation.component.EmptyScreen
import eu.kanade.tachiyomi.util.isTablet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.Icons

data class DuplicateEntry(
    val manga: Manga,
    val sourceName: String,
    val chapters: Int,
    val mergedSources: Set<Long>,
)

@Composable
fun DuplicatesScreen(
    groups: List<DuplicateGroup<DuplicateEntry>>?,
    onOpen: (DuplicateEntry) -> Unit,
    onMerge: (keeper: DuplicateEntry, duplicate: DuplicateEntry) -> Unit,
    onRemove: (DuplicateEntry) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val listState = rememberLazyListState()
    KarasuListScaffold(title = stringResource(MR.strings.duplicates), listState = listState) { innerPadding ->
    if (groups == null) {
        // The same brush loader every other screen opens on, not a line of text.
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            karasu.presentation.component.ink.InkBrushLoading(size = 56.dp)
        }
        return@KarasuListScaffold
    }
    if (groups.isEmpty()) {
        // The crow with its line, the same empty state as every other list.
        EmptyScreen(
            image = Icons.Outlined.CheckCircle,
            message = stringResource(MR.strings.duplicates_none),
            isTablet = isTablet(),
            modifier = Modifier.fillMaxSize().padding(innerPadding),
        )
        return@KarasuListScaffold
    }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(innerPadding),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = stringResource(MR.strings.duplicates_explainer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }

        items(groups, key = { group -> group.entries.first().manga.id!! }) { group ->
            DuplicateCard(group, onOpen, onMerge, onRemove)
        }
    }
    }
}

/**
 * Round 27: the old row put the cover, the text with both buttons and the seal side by side, so
 * on a phone the buttons had no room left: "Remove" broke one letter per line, and the row
 * centred the cover against the tall text, which pushed it below the title. Now each copy is a
 * top-aligned row (cover, text, seal or "Keep" ring) and its actions get a line of their own
 * across the card, side by side when they fit and stacked when the card is narrow.
 */
@Composable
private fun DuplicateCard(
    group: DuplicateGroup<DuplicateEntry>,
    onOpen: (DuplicateEntry) -> Unit,
    onMerge: (keeper: DuplicateEntry, duplicate: DuplicateEntry) -> Unit,
    onRemove: (DuplicateEntry) -> Unit,
) {
    var picked by remember { mutableStateOf<Long?>(null) }
    // The copy with the most chapters is kept unless the user picks another one.
    val keeper = group.entries.find { it.manga.id == picked } ?: group.entries.maxBy { it.chapters }
    val ink = LocalInkStyle.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (ink) 16.dp else 12.dp),
        shape = if (ink) RoundedCornerShape(16.dp) else CardDefaults.shape,
        colors = CardDefaults.cardColors(
            containerColor = if (ink) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Text(
                text = stringResource(
                    if (group.sameId) MR.strings.duplicates_same_id else MR.strings.duplicates_same_title,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            group.entries.forEachIndexed { index, entry ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                }
                DuplicateRow(
                    entry = entry,
                    keeper = keeper,
                    ink = ink,
                    onOpen = onOpen,
                    onPick = { picked = entry.manga.id },
                    onMerge = onMerge,
                    onRemove = onRemove,
                )
            }
        }
    }
}

@Composable
private fun DuplicateRow(
    entry: DuplicateEntry,
    keeper: DuplicateEntry,
    ink: Boolean,
    onOpen: (DuplicateEntry) -> Unit,
    onPick: () -> Unit,
    onMerge: (keeper: DuplicateEntry, duplicate: DuplicateEntry) -> Unit,
    onRemove: (DuplicateEntry) -> Unit,
) {
    val isKeeper = entry === keeper
    // One link per source: such a copy can only be removed.
    val canMerge = entry.manga.source != keeper.manga.source &&
        entry.manga.source !in keeper.mergedSources
    val keepLabel = stringResource(MR.strings.duplicates_keep)
    val pickLabel = stringResource(MR.strings.duplicates_pick)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpen(entry) }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            MangaCover(
                data = entry.manga.cover(),
                ratio = MangaCoverRatio.BOOK,
                contentDescription = entry.manga.title,
                modifier = Modifier.width(52.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = entry.manga.title,
                    style = if (ink) MaterialTheme.typography.inkTitleSmall else MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.sourceName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(MR.plurals.duplicates_chapters, entry.chapters, entry.chapters),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // The kept copy carries the red seal; the others offer a labelled ring to keep them instead.
            Box(
                modifier = Modifier.width(56.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (isKeeper) {
                    if (ink) {
                        Hanko(keepLabel, size = 52.dp, fontSize = 11.sp)
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            RadioButton(selected = true, onClick = null)
                            Text(keepLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onPick)
                            .semantics { role = Role.RadioButton }
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                        Text(
                            text = pickLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (!isKeeper) {
            DuplicateActions(
                canMerge = canMerge,
                onMerge = { onMerge(keeper, entry) },
                onRemove = { onRemove(entry) },
            )
            if (!canMerge) {
                Text(
                    text = stringResource(MR.strings.duplicates_same_source),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
                )
            }
        }
    }
}

/** Both buttons on one line when each gets enough room for its label, otherwise one above the other. */
@Composable
private fun DuplicateActions(canMerge: Boolean, onMerge: () -> Unit, onRemove: () -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val buttonPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        val merge: @Composable (Modifier) -> Unit = { modifier ->
            OutlinedButton(onClick = onMerge, enabled = canMerge, modifier = modifier, contentPadding = buttonPadding) {
                Text(stringResource(MR.strings.duplicates_merge), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val remove: @Composable (Modifier) -> Unit = { modifier ->
            OutlinedButton(onClick = onRemove, modifier = modifier, contentPadding = buttonPadding) {
                Text(stringResource(MR.strings.duplicates_remove), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (maxWidth >= 320.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                merge(Modifier.weight(1.4f))
                remove(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                merge(Modifier.fillMaxWidth())
                remove(Modifier.fillMaxWidth())
            }
        }
    }
}
