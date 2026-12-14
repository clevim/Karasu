package eu.kanade.tachiyomi.data.backup.create

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import co.touchlab.kermit.Logger
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.e
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.notificationManager
import eu.kanade.tachiyomi.util.system.tryToSetForeground
import eu.kanade.tachiyomi.util.system.workManager
import java.io.File
import java.util.concurrent.TimeUnit
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import karasu.data.backup.DriveBackup
import karasu.data.koreader.KoreaderApi
import karasu.domain.backup.BackupPreferences
import karasu.domain.koreader.KoreaderPreferences
import karasu.domain.storage.StorageManager
import karasu.i18n.MR
import karasu.util.lang.getString
import kotlinx.coroutines.CancellationException

class BackupCreatorJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val notifier = BackupNotifier(context.localeContext)

    override suspend fun doWork(): Result {
        val isAutoBackup = inputData.getBoolean(IS_AUTO_BACKUP_KEY, true)

        if (isAutoBackup && BackupRestoreJob.isRunning(context)) return Result.retry()

        val options = inputData.getBooleanArray(BACKUP_FLAGS_KEY)?.let { BackupOptions.fromBooleanArray(it) }
            ?: BackupOptions()
        val drive = Injekt.get<DriveBackup>()

        // Round 27: the Drive card's "Back up" button makes a backup only for Drive. It used to
        // hand this job the local backups folder as if it were a file, which failed with
        // "Invalid backup destination", and it needed a local folder that Drive doesn't need.
        if (inputData.getBoolean(DRIVE_ONLY_KEY, false)) {
            tryToSetForeground()
            return backUpToDriveOnly(drive, options, isAutoBackup = false)
        }

        val uri = inputData.getString(LOCATION_URI_KEY)?.toUri()
            ?: getAutomaticBackupLocation()
        if (uri == null) {
            // No local folder chosen yet: an automatic backup still goes to Drive when it is set.
            if (!isAutoBackup || !drive.isSet || drive.isPaused) return Result.failure()
            tryToSetForeground()
            return backUpToDriveOnly(drive, options, isAutoBackup = true)
        }

        tryToSetForeground()

        return try {
            val location = BackupCreator(context.localeContext).createBackup(uri, options, isAutoBackup)
            val createdFile = UniFile.fromUri(context, location.toUri())
            if (!isAutoBackup && createdFile != null) notifier.showBackupComplete(createdFile)
            if (createdFile != null) {
                // Round 26: the same file is also uploaded to the Karasu folder in Google Drive.
                // A failed copy keeps the local backup and says so, it never fails the job.
                drive.upload(createdFile)?.let { notifier.showDriveBackupError(it) }
                val koreaderApi = Injekt.get<KoreaderApi>()
                val koreaderPreferences = Injekt.get<KoreaderPreferences>()
                if (koreaderApi.isConfigured && koreaderPreferences.autoUploadBackups().get()) {
                    try {
                        koreaderApi.uploadBackup(createdFile, createdFile.name ?: "karasu.tachibk")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Logger.w(e) { "Failed to auto-upload backup to Yatagarasu" }
                    }
                }
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(e) { "Unable to create backup" }
            if (!isAutoBackup) notifier.showBackupError(readableError(e))
            Result.failure()
        } finally {
            context.notificationManager.cancel(Notifications.ID_BACKUP_PROGRESS)
        }
    }

    /**
     * Writes the backup to a file in the app's cache, uploads it to the Karasu folder in Drive
     * and deletes the cache copy, so no local folder is needed. The upload keeps the file's
     * name, which starts with the application id, so pruning old Drive backups still works.
     */
    private suspend fun backUpToDriveOnly(drive: DriveBackup, options: BackupOptions, isAutoBackup: Boolean): Result {
        val localeContext = context.localeContext
        if (!drive.isSet) {
            if (!isAutoBackup) notifier.showDriveBackupError(localeContext.getString(MR.strings.drive_backup_lost_access))
            return Result.failure()
        }
        val dir = File(context.cacheDir, DRIVE_CACHE_DIR)
        return try {
            dir.deleteRecursively()
            dir.mkdirs()
            val file = File(dir, Backup.getBackupFilename())
            file.createNewFile()
            BackupCreator(localeContext).createBackup(Uri.fromFile(file), options, isAutoBackup = false)
            val error = drive.upload(UniFile.fromFile(file)!!)
            if (error != null) {
                notifier.showDriveBackupError(error)
                return Result.failure()
            }
            if (isAutoBackup) {
                Injekt.get<BackupPreferences>().lastAutoBackupTimestamp().set(System.currentTimeMillis())
            } else {
                notifier.showDriveBackupComplete()
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(e) { "Unable to create the backup for Drive" }
            if (!isAutoBackup) notifier.showBackupError(readableError(e))
            Result.failure()
        } finally {
            dir.deleteRecursively()
            context.notificationManager.cancel(Notifications.ID_BACKUP_PROGRESS)
        }
    }

    /** Messages written for the reader are shown as they are, anything else gets a plain line. */
    private fun readableError(e: Exception): String =
        (e as? BackupCreatorException)?.message
            ?: context.localeContext.getString(MR.strings.backup_failed_unknown)

    private fun getAutomaticBackupLocation(): Uri? {
        val storageManager = Injekt.get<StorageManager>()
        return storageManager.getAutomaticBackupsDirectory()?.uri
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_BACKUP_PROGRESS,
            notifier.showBackupProgress().build(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    companion object {
        fun isManualJobRunning(context: Context): Boolean {
            return context.workManager
                .getWorkInfosByTag(TAG_MANUAL).get()
                .find { it.state == WorkInfo.State.RUNNING } != null
        }

        fun setupTask(context: Context, prefInterval: Int? = null) {
            val preferences = Injekt.get<BackupPreferences>()
            val interval = prefInterval ?: preferences.backupInterval().get()
            if (interval > 0) {
                val constraints = Constraints(
                    requiresBatteryNotLow = true,
                )

                val request = PeriodicWorkRequestBuilder<BackupCreatorJob>(
                    interval.toLong(),
                    TimeUnit.HOURS,
                    10,
                    TimeUnit.MINUTES,
                )
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                    .addTag(TAG_AUTO)
                    .setConstraints(constraints)
                    .setInputData(workDataOf(IS_AUTO_BACKUP_KEY to true))
                    .build()

                context.workManager.enqueueUniquePeriodicWork(TAG_AUTO, ExistingPeriodicWorkPolicy.UPDATE, request)
            } else {
                context.workManager.cancelUniqueWork(TAG_AUTO)
            }
        }

        /** A backup made only for Google Drive, with no local folder involved. */
        fun startDriveNow(context: Context) {
            val inputData = workDataOf(
                IS_AUTO_BACKUP_KEY to false,
                DRIVE_ONLY_KEY to true,
                BACKUP_FLAGS_KEY to BackupOptions().asBooleanArray(),
            )
            val request = OneTimeWorkRequestBuilder<BackupCreatorJob>()
                .addTag(TAG_MANUAL)
                .setInputData(inputData)
                .build()
            context.workManager.enqueueUniqueWork(TAG_MANUAL, ExistingWorkPolicy.KEEP, request)
        }

        fun startNow(context: Context, uri: Uri, options: BackupOptions) {
            val inputData = workDataOf(
                IS_AUTO_BACKUP_KEY to false,
                LOCATION_URI_KEY to uri.toString(),
                BACKUP_FLAGS_KEY to options.asBooleanArray(),
            )
            val request = OneTimeWorkRequestBuilder<BackupCreatorJob>()
                .addTag(TAG_MANUAL)
                .setInputData(inputData)
                .build()
            context.workManager.enqueueUniqueWork(TAG_MANUAL, ExistingWorkPolicy.KEEP, request)
        }
    }
}

private const val TAG_AUTO = "BackupCreator"
private const val TAG_MANUAL = "$TAG_AUTO:manual"

private const val IS_AUTO_BACKUP_KEY = "is_auto_backup" // Boolean
private const val LOCATION_URI_KEY = "location_uri" // String
private const val BACKUP_FLAGS_KEY = "backup_flags" // Int
private const val DRIVE_ONLY_KEY = "drive_only" // Boolean
private const val DRIVE_CACHE_DIR = "drive_backup"
