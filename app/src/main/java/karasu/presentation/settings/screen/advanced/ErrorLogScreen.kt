package karasu.presentation.settings.screen.advanced

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.CrashLogUtil
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.withUIContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.collections.immutable.persistentListOf
import karasu.core.ErrorLog
import karasu.i18n.MR
import karasu.presentation.AppBarType
import karasu.presentation.component.AppBar
import karasu.presentation.component.AppBarActions
import karasu.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior
import karasu.presentation.settings.SettingsScaffold
import karasu.util.Screen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Settings > Advanced > Error log: the warnings and errors [ErrorLog] kept, newest first, to read,
 * copy or export as a text file.
 */
class ErrorLogScreen : Screen() {

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val preferences = remember { Injekt.get<PreferencesHelper>() }
        val useLargeAppBar by preferences.useLargeToolbar().collectAsState()
        val listState = rememberLazyListState()
        var entries by remember { mutableStateOf(ErrorLog.entries()) }

        val exportLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("text/plain"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launchIO {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use {
                        it.write(fullReport(context))
                    }
                }.isSuccess
                withUIContext {
                    context.toast(if (ok) MR.strings.error_log_exported else MR.strings.error_log_export_failed)
                }
            }
        }

        SettingsScaffold(
            title = stringResource(MR.strings.error_log),
            appBarType = if (useLargeAppBar) AppBarType.LARGE else AppBarType.SMALL,
            appBarScrollBehavior = if (useLargeAppBar) enterAlwaysCollapsedAppBarScrollBehavior(
                canScroll = { listState.canScrollForward || listState.canScrollBackward },
                isAtTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
            ) else null,
            appBarActions = {
                AppBarActions(
                    persistentListOf(
                        AppBar.Action(
                            title = stringResource(MR.strings.error_log_copy),
                            icon = Icons.Outlined.ContentCopy,
                            enabled = entries.isNotEmpty(),
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Karasu", fullReport(context)))
                                context.toast(MR.strings.error_log_copied)
                            },
                        ),
                        AppBar.Action(
                            title = stringResource(MR.strings.error_log_export),
                            icon = Icons.Outlined.SaveAlt,
                            enabled = entries.isNotEmpty(),
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
                                exportLauncher.launch("karasu-erros-$stamp.txt")
                            },
                        ),
                        AppBar.Action(
                            title = stringResource(MR.strings.clear),
                            icon = Icons.Outlined.Delete,
                            enabled = entries.isNotEmpty(),
                            onClick = {
                                ErrorLog.clear()
                                entries = emptyList()
                            },
                        ),
                    ),
                )
            },
            content = { contentPadding ->
                if (entries.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(contentPadding).padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(MR.strings.error_log_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = contentPadding.calculateTopPadding() + 8.dp,
                                bottom = contentPadding.calculateBottomPadding() + 16.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(entries) { entry ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = entry,
                                        modifier = Modifier.padding(12.dp),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            },
        )
    }

    private fun fullReport(context: Context): String = buildString {
        appendLine(CrashLogUtil(context).getDebugInfo())
        appendLine()
        append(ErrorLog.entries().joinToString(ErrorLog.ENTRY_SEPARATOR))
        appendLine()
    }
}
