package karasu.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import com.hippo.unifile.UniFile
import java.io.FileNotFoundException
import java.io.OutputStream
import karasu.domain.backup.BackupPreferences
import kotlinx.coroutines.CancellationException

/**
 * Backup to Google Drive through the system file picker (round 23).
 *
 * The user picks (or creates) one file in Drive once, in the same picker the restore uses, and
 * every backup is then also written into that file. No Google sign-in inside Karasu and no
 * Google Cloud project: the Drive app is the document provider, keeps the permission and uploads
 * the file when there is a connection. A folder cannot be used instead, because Drive does not
 * offer folders to ACTION_OPEN_DOCUMENT_TREE, so the copy keeps one file and the local backups
 * folder keeps the history.
 */
class DriveBackup(
    private val context: Context,
    private val preferences: BackupPreferences,
) {

    val uri: Uri?
        get() = preferences.driveBackupUri().get().takeIf { it.isNotBlank() }?.toUri()

    val isSet: Boolean get() = uri != null

    /**
     * Keeps [newUri] as the Drive file, with a permission that survives a restart. Blocking (it
     * asks the provider for the name), so call it off the main thread.
     *
     * [existing] is a file picked with "use a file already in Drive": it may hold the backup the
     * user came to restore (a new phone, a reinstall), so writing to it waits ([isPaused]) until
     * it is restored or a backup is made by hand. A new file starts being written right away.
     */
    fun set(newUri: Uri, existing: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(newUri, flags)
        val old = uri
        if (old != null && old != newUri) release(old)
        preferences.driveBackupUri().set(newUri.toString())
        preferences.driveBackupPaused().set(existing)
        // The last copy and its error were about the file before.
        preferences.lastDriveBackupTimestamp().delete()
        preferences.lastDriveBackupError().delete()
        preferences.driveBackupName().set(displayName().orEmpty())
    }

    /** Writing waits for a restore or a backup made by hand (see [set]). */
    val isPaused: Boolean get() = preferences.driveBackupPaused().get()

    /** The file in Drive is in use now: it was restored, or a backup is being made by hand. */
    fun resume() {
        preferences.driveBackupPaused().delete()
    }

    /** Stops writing to Drive. The file stays in Drive. */
    fun clear() {
        uri?.let(::release)
        preferences.driveBackupUri().delete()
        preferences.driveBackupName().delete()
        preferences.driveBackupPaused().delete()
        preferences.lastDriveBackupTimestamp().delete()
        preferences.lastDriveBackupError().delete()
    }

    /** The file's name as Drive shows it, or null when it cannot be read. */
    fun displayName(): String? {
        val target = uri ?: return null
        return try {
            context.contentResolver.query(target, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Writes [source] over the Drive file. Returns the error message when it fails, null when it
     * worked or when Drive is off. A failure never fails the backup itself: the local file exists.
     */
    fun copyFrom(source: UniFile): String? {
        val target = uri ?: return null
        if (isPaused) return null
        return try {
            val input = source.openInputStream()
            input.use { from ->
                openForReplace(target).use { to -> from.copyTo(to) }
            }
            preferences.lastDriveBackupTimestamp().set(System.currentTimeMillis())
            preferences.lastDriveBackupError().delete()
            // A file renamed in Drive shows its new name.
            displayName()?.let { preferences.driveBackupName().set(it) }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(e) { "Unable to copy the backup to Drive" }
            // Round 24: a file deleted in Drive is a FileNotFoundException, not a permission
            // error; both mean the file has to be picked again.
            val message = if (e is SecurityException || e is FileNotFoundException) {
                LOST_ACCESS
            } else {
                e.message ?: e::class.simpleName.orEmpty()
            }
            preferences.lastDriveBackupError().set(message)
            message
        }
    }

    /**
     * "wt" truncates, so a smaller backup cannot leave the tail of a bigger one behind (local
     * providers do not truncate on "w"). A provider that refuses "wt" gets "w", which Drive
     * treats as a whole new content for the file.
     */
    private fun openForReplace(target: Uri): OutputStream {
        val resolver = context.contentResolver
        val truncating = try {
            resolver.openOutputStream(target, "wt")
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: UnsupportedOperationException) {
            null
        } catch (e: FileNotFoundException) {
            null
        }
        return truncating
            ?: resolver.openOutputStream(target, "w")
            ?: throw FileNotFoundException("Could not open the Drive file")
    }

    private fun release(old: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(old, flags)
        } catch (e: SecurityException) {
            // Already gone.
        }
    }

    companion object {
        /** Stored instead of the system's text, so the settings can say what to do. */
        const val LOST_ACCESS = "lost_access"
    }
}
