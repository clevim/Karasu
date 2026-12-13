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
import androidx.compose.material3.TextButton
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

@Composable
private fun DuplicateCard(
    group: DuplicateGroup<DuplicateEntry>,
    onOpen: (DuplicateEntry) -> Unit,
    onMerge: (keeper: DuplicateEntry, duplicate: DuplicateEntry) -> Unit,
    onRemove: (DuplicateEntry) -> Unit,
) {
    var picked by remember { mutableStateOf<Long?>(null) }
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
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
                text = stringResource(
                    if (group.sameId) MR.strings.duplicates_same_id else MR.strings.duplicates_same_title,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            group.entries.forEach { entry ->
                val isKeeper = entry === keeper
                // One link per source: such a copy can only be removed.
                val canMerge = entry.manga.source != keeper.manga.source &&
                    entry.manga.source !in keeper.mergedSources
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(entry) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MangaCover(
                        data = entry.manga.cover(),
                        ratio = MangaCoverRatio.BOOK,
                        contentDescription = entry.manga.title,
                        modifier = Modifier.width(56.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.manga.title,
                            style = if (ink) MaterialTheme.typography.inkTitleSmall else MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${entry.sourceName} • ${stringResource(MR.strings.chapters)}: ${entry.chapters}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!isKeeper) {
                            if (ink) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 6.dp),
                                ) {
                                    OutlinedButton(onClick = { onMerge(keeper, entry) }, enabled = canMerge) {
                                        Text(stringResource(MR.strings.duplicates_merge))
                                    }
                                    OutlinedButton(onClick = { onRemove(entry) }) {
                                        Text(stringResource(MR.strings.remove))
                                    }
                                }
                            } else {
                                Row {
                                    TextButton(onClick = { onMerge(keeper, entry) }, enabled = canMerge) {
                                        Text(stringResource(MR.strings.duplicates_merge))
                                    }
                                    TextButton(onClick = { onRemove(entry) }) {
                                        Text(stringResource(MR.strings.remove))
                                    }
                                }
                            }
                            if (!canMerge) {
                                Text(
                                    text = stringResource(MR.strings.duplicates_same_source),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (!ink) {
                            Text(
                                text = stringResource(MR.strings.duplicates_keep),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (ink) {
                        // Sumi: the kept copy carries a red seal; an empty ring picks another one.
                        if (isKeeper) {
                            Hanko(stringResource(MR.strings.duplicates_keep), size = 56.dp, fontSize = 11.sp)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    .clickable { picked = entry.manga.id },
                            )
                        }
                    } else {
                        RadioButton(selected = isKeeper, onClick = { picked = entry.manga.id })
                    }
                }
            }
        }
    }
}
