package karasu.presentation.settings.screen

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import co.touchlab.kermit.Logger
import com.hippo.unifile.UniFile
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.backup.BackupFileValidator
import eu.kanade.tachiyomi.data.backup.create.BackupCreatorJob
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.util.compose.LocalDialogHostState
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.relativeTimeSpanString
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.launchNonCancellableIO
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.withUIContext
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import karasu.data.backup.DriveBackup
import karasu.data.koreader.KoreaderApi
import karasu.domain.backup.BackupPreferences
import karasu.domain.category.interactor.TransferCategoryRules
import karasu.domain.koreader.KoreaderPreferences
import karasu.domain.storage.StorageManager
import karasu.domain.storage.StoragePreferences
import karasu.i18n.MR
import karasu.presentation.component.ToolTipButton
import karasu.presentation.component.preference.Preference
import karasu.presentation.component.preference.storageLocationText
import karasu.presentation.component.preference.widget.BasePreferenceWidget
import karasu.presentation.component.preference.widget.PrefsHorizontalPadding
import karasu.presentation.settings.ComposableSettings
import karasu.presentation.settings.screen.data.StorageInfo
import karasu.presentation.settings.screen.data.awaitCreateBackup
import karasu.presentation.settings.screen.data.awaitRestoreBackup
import karasu.presentation.settings.screen.data.awaitSelectRemoteBackup
import karasu.presentation.settings.screen.data.storageLocationPicker
import karasu.util.lang.getString
import java.io.File
import androidx.compose.material.icons.automirrored.outlined.HelpOutline

object SettingsDataScreen : ComposableSettings() {

    private fun readResolve(): Any = SettingsDataScreen

    @Composable
    override fun getTitleRes(): StringResource = MR.strings.data_and_storage

    @Composable
    override fun RowScope.AppBarAction() {
        val context = LocalContext.current

        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.help),
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            buttonClicked = { context.openInBrowser(BACKUPS_HELP_URL) },
        )
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val storagePreferences: StoragePreferences by injectLazy()
        val backupPreferences: BackupPreferences by injectLazy()

        return persistentListOf(
            getStorageLocationPreference(storagePreferences = storagePreferences),
            getBackupAndRestoreGroup(backupPreferences = backupPreferences),
            getDriveBackupGroup(backupPreferences = backupPreferences),
            getCategoryRulesGroup(),
            getDataGroup(),
        )
    }

    /**
     * Rules on their own, separate from a full backup.
     *
     * A backup carries a whole library and is useless to anyone else; a rule set is the one part
     * worth sending to another person, or keeping while starting a library over.
     */
    @Composable
    private fun getCategoryRulesGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val transfer = remember { Injekt.get<TransferCategoryRules>() }

        val exportRules = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launchIO {
                val message = try {
                    val payload = transfer.export()
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(payload.toByteArray())
                    } ?: error("Could not open the chosen file")
                    MR.strings.category_rules_exported.getString(context)
                } catch (e: Exception) {
                    context.getString(MR.strings.category_rules_transfer_failed, e.messageOrType())
                }
                withUIContext { context.toast(message) }
            }
        }

        val importRules = rememberLauncherForActivityResult(
            ActivityResultContracts.GetContent(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launchIO {
                val message = try {
                    val raw = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().decodeToString()
                    } ?: error("Could not read the chosen file")
                    val result = transfer.import(raw)
                    if (result.unknownCategories.isEmpty()) {
                        context.getString(MR.strings.category_rules_imported, result.applied)
                    } else {
                        context.getString(
                            MR.strings.category_rules_imported_partial,
                            result.applied,
                            result.unknownCategories.joinToString(", "),
                        )
                    }
                } catch (e: Exception) {
                    context.getString(MR.strings.category_rules_transfer_failed, e.messageOrType())
                }
                withUIContext { context.toast(message) }
            }
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.category_rules),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.category_rules_export),
                    subtitle = stringResource(MR.strings.category_rules_export_summary),
                    onClick = {
                        try {
                            exportRules.launch(RULES_FILENAME)
                        } catch (e: ActivityNotFoundException) {
                            context.toast(MR.strings.file_picker_error)
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.category_rules_import),
                    subtitle = stringResource(MR.strings.category_rules_import_summary),
                    onClick = {
                        try {
                            importRules.launch("*/*")
                        } catch (e: ActivityNotFoundException) {
                            context.toast(MR.strings.file_picker_error)
                        }
                    },
                ),
            ),
        )
    }

    /** Exceptions from a file picker are routinely message-less, and "null" helps nobody. */
    private fun Throwable.messageOrType() = message ?: this::class.simpleName.orEmpty()

    @Composable
    private fun getStorageLocationPreference(storagePreferences: StoragePreferences): Preference.PreferenceItem.TextPreference {
        val context = LocalContext.current
        val pickStoragePicker = storageLocationPicker(storagePreferences.baseStorageDirectory())

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(MR.strings.storage_location),
            subtitle = storageLocationText(storagePreferences.baseStorageDirectory()),
            onClick = {
                try {
                    pickStoragePicker.launch(null)
                } catch (e: ActivityNotFoundException) {
                    context.toast(MR.strings.file_picker_error)
                }
            }
        )
    }

    @Composable
    private fun getBackupAndRestoreGroup(backupPreferences: BackupPreferences): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val alertDialog = LocalDialogHostState.currentOrThrow
        val extensionManager = remember { Injekt.get<ExtensionManager>() }
        val storageManager = remember { Injekt.get<StorageManager>() }
        val koreaderApi = remember { Injekt.get<KoreaderApi>() }
        val koreaderPreferences = remember { Injekt.get<KoreaderPreferences>() }

        val chooseBackup = rememberLauncherForActivityResult(
            object : ActivityResultContracts.GetContent() {
                override fun createIntent(context: Context, input: String): Intent {
                    val intent = super.createIntent(context, input)
                    intent.addCategory(Intent.CATEGORY_OPENABLE)
                    return Intent.createChooser(intent, context.getString(MR.strings.select_backup_file))
                }
            },
        ) {
            if (it == null) return@rememberLauncherForActivityResult

            val results = try {
                Pair(BackupFileValidator().validate(context, it), null)
            } catch (e: Exception) {
                Pair(null, e)
            }

            scope.launch {
                alertDialog.awaitRestoreBackup(
                    context = context,
                    uri = it,
                    pair = results,
                )
            }
        }

        val backupInterval by backupPreferences.backupInterval().collectAsState()
        val lastAutoBackup by backupPreferences.lastAutoBackupTimestamp().collectAsState()
        val serverUrl by koreaderPreferences.serverUrl().collectAsState()
        val fallbackUrl by koreaderPreferences.fallbackServerUrl().collectAsState()
        val isYatagarasuConfigured = remember(serverUrl, fallbackUrl) { koreaderApi.isConfigured }

        val remoteBackupItems = if (isYatagarasuConfigured) {
            listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.yata_backup_restore),
                    subtitle = stringResource(MR.strings.yata_backup_restore_summary),
                    onClick = {
                        if (BackupRestoreJob.isRunning(context)) {
                            context.toast(MR.strings.restore_in_progress)
                        } else {
                            if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                                context.toast(MR.strings.restore_miui_warning, Toast.LENGTH_LONG)
                            }
                            scope.launchIO {
                                val backups = try {
                                    koreaderApi.listBackups().sortedByDescending { it.createdAt }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    withUIContext {
                                        context.toast(
                                            context.getString(
                                                MR.strings.koreader_connection_failed,
                                                e.messageOrType(),
                                            ),
                                        )
                                    }
                                    return@launchIO
                                }

                                if (backups.isEmpty()) {
                                    withUIContext { context.toast(MR.strings.yata_backup_remote_empty) }
                                    return@launchIO
                                }

                                val selected = withUIContext {
                                    alertDialog.awaitSelectRemoteBackup(
                                        context = context,
                                        backups = backups,
                                    )
                                } ?: return@launchIO

                                scope.launch { extensionManager.getExtensionUpdates(true) }
                                withUIContext { context.toast(MR.strings.yata_backup_downloading) }

                                val tempFile = try {
                                    val safeName = selected.name
                                        .ifBlank { "${selected.id}.tachibk" }
                                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                    val file = File(context.cacheDir, "yata_restore_$safeName")
                                    val uniFile = UniFile.fromFile(file)
                                        ?: error("Could not create temporary backup file")
                                    koreaderApi.downloadBackup(selected.id, uniFile)
                                    file
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    withUIContext {
                                        context.toast(
                                            context.getString(
                                                MR.strings.koreader_connection_failed,
                                                e.messageOrType(),
                                            ),
                                        )
                                    }
                                    return@launchIO
                                }

                                val tempUri = Uri.fromFile(tempFile)
                                val results = try {
                                    Pair(BackupFileValidator().validate(context, tempUri), null)
                                } catch (e: Exception) {
                                    Pair(null, e)
                                }

                                withUIContext {
                                    alertDialog.awaitRestoreBackup(
                                        context = context,
                                        uri = tempUri,
                                        pair = results,
                                    )
                                }
                            }
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.yata_backup_upload_now),
                    subtitle = stringResource(MR.strings.yata_backup_upload_summary),
                    onClick = {
                        scope.launchIO {
                            val message = try {
                                val backupsDir = storageManager.getBackupsDirectory()
                                val latest = backupsDir?.listFiles()
                                    .orEmpty()
                                    .filter {
                                        it.isFile && (
                                            it.name?.endsWith(".tachibk") == true ||
                                                it.name?.endsWith(".proto.gz") == true
                                            )
                                    }
                                    .maxByOrNull { it.lastModified() }
                                if (latest == null) {
                                    MR.strings.yata_backup_none_found.getString(context)
                                } else {
                                    val info = koreaderApi.uploadBackup(latest, latest.name ?: "karasu.tachibk")
                                    context.getString(MR.strings.yata_backup_uploaded, info.name)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                context.getString(
                                    MR.strings.koreader_connection_failed,
                                    e.messageOrType(),
                                )
                            }
                            withUIContext { context.toast(message) }
                        }
                    },
                ),
            )
        } else {
            emptyList()
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.backup_and_restore),
            preferenceItems = buildList<Preference.PreferenceItem<out Any>> {
                add(
                    Preference.PreferenceItem.CustomPreference(
                        title = stringResource(MR.strings.backup_and_restore),
                    ) {
                        BasePreferenceWidget(
                            subcomponent = {
                                MultiChoiceSegmentedButtonRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(intrinsicSize = IntrinsicSize.Min)
                                        .padding(horizontal = PrefsHorizontalPadding),
                                ) {
                                    SegmentedButton(
                                        modifier = Modifier.fillMaxHeight(),
                                        checked = false,
                                        onCheckedChange = {
                                            if (!BackupRestoreJob.isRunning(context)) {
                                                if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                                                    context.toast(MR.strings.restore_miui_warning, Toast.LENGTH_LONG)
                                                }

                                                val dir = storageManager.getBackupsDirectory()
                                                if (dir == null) {
                                                    context.toast(MR.strings.invalid_location_generic)
                                                    return@SegmentedButton
                                                }

                                                scope.launch {
                                                    alertDialog.awaitCreateBackup(
                                                        context = context,
                                                        uri = dir.uri,
                                                    )
                                                }
                                            } else {
                                                context.toast(MR.strings.backup_in_progress)
                                            }
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                                    ) {
                                        Text(stringResource(MR.strings.create_backup))
                                    }
                                    SegmentedButton(
                                        modifier = Modifier.fillMaxHeight(),
                                        checked = false,
                                        onCheckedChange = {
                                            if (!BackupRestoreJob.isRunning(context)) {
                                                if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                                                    context.toast(MR.strings.restore_miui_warning, Toast.LENGTH_LONG)
                                                }

                                                scope.launch { extensionManager.getExtensionUpdates(true) }
                                                chooseBackup.launch("*/*")
                                            } else {
                                                context.toast(MR.strings.restore_in_progress)
                                            }
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                                    ) {
                                        Text(stringResource(MR.strings.restore_backup))
                                    }
                                }
                            },
                        )
                    },
                )

                addAll(remoteBackupItems)

                // Automatic backups
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = backupPreferences.backupInterval(),
                        title = stringResource(MR.strings.backup_frequency),
                        entries = persistentMapOf(
                            0 to stringResource(MR.strings.manual),
                            6 to stringResource(MR.strings.every_6_hours),
                            12 to stringResource(MR.strings.every_12_hours),
                            24 to stringResource(MR.strings.daily),
                            48 to stringResource(MR.strings.every_2_days),
                            168 to stringResource(MR.strings.weekly),
                        ),
                        onValueChanged = {
                            BackupCreatorJob.setupTask(context, it)
                            true
                        },
                    ),
                )
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = backupPreferences.numberOfBackups(),
                        title = stringResource(MR.strings.max_auto_backups),
                        entries = (1..5).associateWith { it.toString() }.toImmutableMap(),
                        enabled = backupInterval > 0,
                    ),
                )
                add(
                    Preference.PreferenceItem.InfoPreference(
                        stringResource(MR.strings.backup_info) +
                            "\n\n" + stringResource(MR.strings.last_auto_backup_info, relativeTimeSpanString(lastAutoBackup)),
                    ),
                )
            }.toImmutableList(),
        )
    }

    /**
     * Round 23: backup to Google Drive. One file in Drive, picked in the system picker (the Drive
     * app is the provider), that every backup also writes to. See [DriveBackup] for why a file
     * and not a folder, and why there is no Google sign-in here.
     */
    @Composable
    private fun getDriveBackupGroup(backupPreferences: BackupPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val alertDialog = LocalDialogHostState.currentOrThrow
        val driveBackup = remember { Injekt.get<DriveBackup>() }
        val storageManager = remember { Injekt.get<StorageManager>() }
        val extensionManager = remember { Injekt.get<ExtensionManager>() }

        val driveUri by backupPreferences.driveBackupUri().collectAsState()
        val driveName by backupPreferences.driveBackupName().collectAsState()
        val paused by backupPreferences.driveBackupPaused().collectAsState()
        val lastCopy by backupPreferences.lastDriveBackupTimestamp().collectAsState()
        val lastError by backupPreferences.lastDriveBackupError().collectAsState()

        /** Reads the Drive file and offers to restore it, as the usual restore does. */
        fun offerRestore(uri: Uri) {
            if (BackupRestoreJob.isRunning(context)) {
                context.toast(MR.strings.restore_in_progress)
                return
            }
            if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                context.toast(MR.strings.restore_miui_warning, Toast.LENGTH_LONG)
            }
            // Round 24: reading a file through Drive can take a moment; say it started.
            context.toast(MR.strings.drive_backup_reading)
            scope.launch { extensionManager.getExtensionUpdates(true) }
            scope.launchIO {
                val results = try {
                    Pair(BackupFileValidator().validate(context, uri), null)
                } catch (e: Exception) {
                    Pair(null, e)
                }
                withUIContext {
                    alertDialog.awaitRestoreBackup(
                        context = context,
                        uri = uri,
                        pair = results,
                        onRestore = { driveBackup.resume() },
                    )
                }
            }
        }

        fun keep(uri: Uri?, existing: Boolean) {
            if (uri == null) return
            scope.launchIO {
                try {
                    driveBackup.set(uri, existing)
                } catch (e: SecurityException) {
                    withUIContext { context.toast(MR.strings.drive_backup_lost_access) }
                    return@launchIO
                }
                withUIContext {
                    if (existing) {
                        // A file already in Drive is most likely a backup to bring back.
                        offerRestore(uri)
                    } else {
                        val name = backupPreferences.driveBackupName().get()
                            .ifBlank { context.getString(MR.strings.drive_backup_file_chosen) }
                        context.toast(context.getString(MR.strings.drive_backup_set, name))
                    }
                }
            }
        }

        val createFile = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { keep(it, existing = false) }
        val openFile = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { keep(it, existing = true) }

        fun launchPicker(block: () -> Unit) {
            try {
                block()
            } catch (e: ActivityNotFoundException) {
                context.toast(MR.strings.file_picker_error)
            }
        }

        val isSet = driveUri.isNotBlank()
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.drive_backup),
            preferenceItems = buildList<Preference.PreferenceItem<out Any>> {
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.drive_backup_file),
                        // Round 24: a saved name or a fixed line, never the document's raw id
                        // while the name loads (it showed, changed and moved the rows below).
                        subtitle = when {
                            !isSet -> stringResource(MR.strings.drive_backup_file_off)
                            driveName.isNotBlank() -> driveName
                            else -> stringResource(MR.strings.drive_backup_file_chosen)
                        },
                        onClick = { launchPicker { createFile.launch(DRIVE_FILENAME) } },
                    ),
                )
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.drive_backup_pick_existing),
                        subtitle = stringResource(MR.strings.drive_backup_pick_existing_summary),
                        onClick = { launchPicker { openFile.launch(arrayOf("*/*")) } },
                    ),
                )
                if (!isSet) return@buildList

                add(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.drive_backup_upload_now),
                        subtitle = stringResource(MR.strings.drive_backup_upload_now_summary),
                        onClick = {
                            if (BackupCreatorJob.isManualJobRunning(context)) {
                                context.toast(MR.strings.backup_in_progress)
                                return@TextPreference
                            }
                            val dir = storageManager.getBackupsDirectory()
                            if (dir == null) {
                                context.toast(MR.strings.invalid_location_generic)
                                return@TextPreference
                            }
                            // Asked for by hand: the Drive file is to be written now.
                            driveBackup.resume()
                            BackupCreatorJob.startNow(context, dir.uri, BackupOptions())
                            context.toast(MR.strings.drive_backup_started)
                        },
                    ),
                )
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.drive_backup_restore),
                        subtitle = stringResource(MR.strings.drive_backup_restore_summary),
                        onClick = { driveBackup.uri?.let { offerRestore(it) } },
                    ),
                )
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.drive_backup_stop),
                        subtitle = stringResource(MR.strings.drive_backup_stop_summary),
                        onClick = { driveBackup.clear() },
                    ),
                )
                val status = when {
                    lastError == DriveBackup.LOST_ACCESS -> stringResource(MR.strings.drive_backup_lost_access)
                    paused -> stringResource(MR.strings.drive_backup_paused)
                    lastError.isNotBlank() -> stringResource(MR.strings.drive_backup_error, lastError)
                    lastCopy > 0L -> stringResource(MR.strings.drive_backup_last, relativeTimeSpanString(lastCopy))
                    else -> null
                }
                add(
                    Preference.PreferenceItem.InfoPreference(
                        listOfNotNull(stringResource(MR.strings.drive_backup_info), status).joinToString("\n\n"),
                    ),
                )
            }.toImmutableList(),
        )
    }

    @Composable
    private fun getDataGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        // TODO
        // val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }

        val coverCache = remember { Injekt.get<CoverCache>() }
        val chapterCache = remember { Injekt.get<ChapterCache>() }
        var cacheReadableSizeSema by remember { mutableIntStateOf(0) }
        val cacheReadableSize = remember(cacheReadableSizeSema) { chapterCache.readableSize }
        var onlineCoverCacheSizeSema by remember { mutableIntStateOf(0) }
        val onlineCoverCacheSize = remember(onlineCoverCacheSizeSema) { coverCache.getOnlineCoverCacheSize() }
        var chapterCoverCacheSizeSema by remember { mutableIntStateOf(0) }
        val chapterCoverCacheSize = remember(chapterCoverCacheSizeSema) { coverCache.getChapterCacheSize() }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.storage_usage),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.storage_usage),
                ) {
                    BasePreferenceWidget(
                        subcomponent = {
                            StorageInfo(
                                modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                            )
                        },
                    )
                },

                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.clear_chapter_cache),
                    subtitle = stringResource(MR.strings.used_, cacheReadableSize),
                    onClick = {
                        scope.launchNonCancellableIO {
                            try {
                                val deletedFiles = chapterCache.clear()
                                withUIContext {
                                    context.toast(context.getString(
                                        MR.plurals.cache_cleared,
                                        deletedFiles,
                                        deletedFiles,
                                    ))
                                    cacheReadableSizeSema++
                                }
                            } catch (e: Throwable) {
                                Logger.e(e) { "Unable to clear cache" }
                                withUIContext { context.toast(MR.strings.cache_delete_error) }
                            }
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.clear_cached_covers_non_library),
                    subtitle = stringResource(
                        MR.strings.delete_all_covers__not_in_library_used_,
                        onlineCoverCacheSize,
                    ),
                    onClick = {
                        context.toast(MR.strings.starting_cleanup)
                        scope.launchNonCancellableIO {
                            coverCache.deleteAllCachedCovers()
                            withUIContext { onlineCoverCacheSizeSema++ }
                        }
                    }
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.clean_up_cached_covers),
                    subtitle = stringResource(
                        MR.strings.delete_old_covers_in_library_used_,
                        chapterCoverCacheSize,
                    ),
                    onClick = {
                        context.toast(MR.strings.starting_cleanup)
                        scope.launchNonCancellableIO {
                            coverCache.deleteOldCovers()
                            withUIContext { chapterCoverCacheSizeSema++ }
                        }
                    }
                ),
                /*
                Preference.PreferenceItem.SwitchPreference(
                    pref = libraryPreferences.autoClearChapterCache(),
                    title = stringResource(MR.strings.pref_auto_clear_chapter_cache),
                ),
                 */
            ),
        )
    }
}

private const val DRIVE_FILENAME = "karasu_drive_backup.tachibk"

const val BACKUPS_HELP_URL = "https://mihon.app/docs/guides/backups"

private const val RULES_FILENAME = "karasu_category_rules.json"
