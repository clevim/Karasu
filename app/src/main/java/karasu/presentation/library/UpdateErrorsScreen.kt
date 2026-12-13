package karasu.presentation.library

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import eu.kanade.tachiyomi.util.isTablet
import karasu.presentation.component.EmptyScreen
import karasu.presentation.theme.LocalInkStyle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import karasu.presentation.KarasuListScaffold
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import karasu.domain.manga.failures.causeOf
import karasu.i18n.MR
import karasu.presentation.theme.inkTitleMedium

data class UpdateError(
    val mangaId: Long,
    val title: String,
    val sourceName: String,
    val message: String,
)

/** Every series that failed in the last library update, one card each. */
@Composable
fun UpdateErrorsScreen(
    errors: List<UpdateError>,
    onMigrate: (UpdateError) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val listState = rememberLazyListState()
    KarasuListScaffold(title = stringResource(MR.strings.update_errors), listState = listState) { innerPadding ->
    if (errors.isEmpty()) {
        // The crow with its line, the same empty state as every other list.
        EmptyScreen(
            image = Icons.Outlined.CheckCircle,
            message = stringResource(MR.strings.update_errors_none),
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
        items(errors, key = { it.mangaId }) { error ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (LocalInkStyle.current) 16.dp else 12.dp),
                shape = if (LocalInkStyle.current) RoundedCornerShape(16.dp) else CardDefaults.shape,
                colors = CardDefaults.cardColors(
                    containerColor = if (LocalInkStyle.current) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(text = error.title, style = MaterialTheme.typography.inkTitleMedium)
                    Text(
                        text = error.sourceName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    causeOf(error.message).label()?.let { cause ->
                        Text(
                            text = stringResource(cause),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (error.message.isNotBlank()) {
                        Text(
                            text = error.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { onMigrate(error) }) {
                        Text(text = stringResource(MR.strings.migrate))
                    }
                }
            }
        }
    }
    }
}
