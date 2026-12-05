package eu.kanade.tachiyomi.ui.setting.controllers

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import java.io.File
import karasu.i18n.MR
import karasu.reader.SkippedPages

/** The pages marked "always skip", each removable. */
class SkippedPagesController : BaseComposeController() {

    @Composable
    override fun ScreenContent() {
        val context = LocalContext.current
        val skippedPages = remember { SkippedPages(context) }
        var pages by remember { mutableStateOf(skippedPages.thumbnails()) }
        var removing by remember { mutableStateOf<File?>(null) }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(112.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(if (pages.isEmpty()) MR.strings.skipped_pages_none else MR.strings.skipped_pages),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(pages, key = { it.name }) { file ->
                val image = remember(file) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
                Card(onClick = { removing = file }, modifier = Modifier.aspectRatio(0.7f)) {
                    image?.let {
                        Image(
                            bitmap = it,
                            contentDescription = stringResource(MR.strings.skipped_pages_remove_title),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        removing?.let { file ->
            AlertDialog(
                onDismissRequest = { removing = null },
                title = { Text(stringResource(MR.strings.skipped_pages_remove_title)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            file.delete()
                            pages = skippedPages.thumbnails()
                            removing = null
                        },
                    ) { Text(stringResource(MR.strings.remove)) }
                },
                dismissButton = {
                    TextButton(onClick = { removing = null }) { Text(stringResource(MR.strings.cancel)) }
                },
            )
        }
    }
}
