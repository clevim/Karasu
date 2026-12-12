package karasu.presentation.extension.repo.component

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import karasu.presentation.theme.LocalInkStyle
import karasu.presentation.theme.inkTitleSmall
import android.content.res.Configuration
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextFieldDefaults.indicatorLine
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.util.compose.textHint
import karasu.domain.extension.repo.model.ExtensionRepo
import karasu.presentation.component.Gap
import karasu.presentation.theme.Size

// TODO: Redesign
// - Edit
@Composable
fun ExtensionRepoItem(
    modifier: Modifier = Modifier,
    extensionRepo: ExtensionRepo,
    onDeleteClick: (String) -> Unit = {},
) {
    if (LocalInkStyle.current) {
        InkExtensionRepoItem(modifier, extensionRepo, onDeleteClick)
        return
    }
    Row(
        modifier = modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            modifier = Modifier.padding(horizontal = 8.dp),
            imageVector = Icons.AutoMirrored.Outlined.Label,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
        )
        Column(
            modifier = modifier.weight(1.0f),
        ) {
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(),
                text = extensionRepo.name,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
            )
            Gap(Size.tiny)
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(),
                text = extensionRepo.baseUrl,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
            )
        }
        IconButton(onClick = { onDeleteClick(extensionRepo.baseUrl) }) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
fun ExtensionRepoInput(
    inputHint: String,
    modifier: Modifier = Modifier,
    inputText: String = "",
    onInputChange: (String) -> Unit = {},
    onAddClick: (String) -> Unit = {},
    isLoading: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }

    val colors = TextFieldDefaults.colors().copy(
        cursorColor = MaterialTheme.colorScheme.secondary,
        focusedPlaceholderColor = MaterialTheme.colorScheme.textHint,
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.textHint,
        errorPlaceholderColor = MaterialTheme.colorScheme.textHint,
        focusedTextColor = MaterialTheme.colorScheme.onBackground,
        unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
        errorTextColor = MaterialTheme.colorScheme.onBackground,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )
    val ink = LocalInkStyle.current
    // Under design A the pill behind the row is the field, so the field draws no box of its own.
    val fieldColors = if (!ink) {
        colors
    } else {
        colors.copy(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
        )
    }
    Row(
        modifier = if (ink) {
            // Design A: the add field is one pill on a raised surface.
            modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 4.dp)
        } else {
            modifier.padding(16.dp)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            modifier = Modifier.padding(horizontal = 8.dp),
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
        )
        TextField(
            modifier = Modifier
                .indicatorLine(
                    enabled = false,
                    colors = colors,
                    interactionSource = interactionSource,
                    isError = true,
                )
                .weight(1.0f),
            value = inputText,
            onValueChange = onInputChange,
            enabled = !isLoading,
            placeholder = { Text(text = inputHint, fontSize = 16.sp) },
            textStyle = TextStyle(fontSize = 16.sp),
            colors = fieldColors,
        )
        IconButton(
            onClick = { onAddClick(inputText) },
            enabled = inputText.isNotEmpty(),
        ) {
            if (!isLoading)
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
            else
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                )
        }
    }
}

/** Design A: each repo is a raised card with its name in Mincho and the address muted under it. */
@Composable
private fun InkExtensionRepoItem(
    modifier: Modifier,
    extensionRepo: ExtensionRepo,
    onDeleteClick: (String) -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                modifier = Modifier.fillMaxWidth().basicMarquee(),
                text = extensionRepo.name,
                style = MaterialTheme.typography.inkTitleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Gap(Size.tiny)
            Text(
                modifier = Modifier.fillMaxWidth().basicMarquee(),
                text = extensionRepo.baseUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        IconButton(onClick = { onDeleteClick(extensionRepo.baseUrl) }) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, showBackground = true)
@Composable
fun ExtensionRepoItemPreview() {
    val input = "https://raw.githubusercontent.com/clevim/totally-real-extensions/repo/index.min.json"
    Surface {
        Column {
            ExtensionRepoItem(extensionRepo = ExtensionRepo("", "", "", "", ""))
            ExtensionRepoInput(inputHint = "Input")
            ExtensionRepoInput(inputHint = "", inputText = input)
            ExtensionRepoInput(inputHint = "", inputText = input, isLoading = true)
        }
    }
}
