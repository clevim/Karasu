package karasu.domain.backup

import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.core.preference.PreferenceStore
import eu.kanade.tachiyomi.data.preference.PreferenceKeys

class BackupPreferences(private val preferenceStore: PreferenceStore) {

    fun numberOfBackups() = preferenceStore.getInt(PreferenceKeys.numberOfBackups, 5)

    fun backupInterval() = preferenceStore.getInt(PreferenceKeys.backupInterval, 0)

    fun lastAutoBackupTimestamp() = preferenceStore.getLong(Preference.appStateKey("last_auto_backup_timestamp"), 0L)

    /**
     * The file in Google Drive (any document the system picker returned) that every backup is
     * also written to; empty when off. App state, so a backup restored on another phone does not
     * bring a link this phone has no permission for.
     */
    fun driveBackupUri() = preferenceStore.getString(Preference.appStateKey("drive_backup_uri"), "")

    fun lastDriveBackupTimestamp() = preferenceStore.getLong(Preference.appStateKey("last_drive_backup_timestamp"), 0L)

    /** Why the last copy to Drive failed; empty after a copy that worked. */
    fun lastDriveBackupError() = preferenceStore.getString(Preference.appStateKey("last_drive_backup_error"), "")
}
