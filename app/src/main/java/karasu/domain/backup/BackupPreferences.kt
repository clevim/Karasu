package karasu.domain.backup

import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.core.preference.PreferenceStore
import eu.kanade.tachiyomi.data.preference.PreferenceKeys

class BackupPreferences(private val preferenceStore: PreferenceStore) {

    fun numberOfBackups() = preferenceStore.getInt(PreferenceKeys.numberOfBackups, 5)

    fun backupInterval() = preferenceStore.getInt(PreferenceKeys.backupInterval, 0)

    fun lastAutoBackupTimestamp() = preferenceStore.getLong(Preference.appStateKey("last_auto_backup_timestamp"), 0L)

    /**
     * The Google account the Drive backup signed in with; empty when Drive is off. App state (as
     * all the Drive keys), so a backup restored on another phone does not turn Drive on there.
     */
    fun driveAccount() = preferenceStore.getString(Preference.appStateKey("drive_account"), "")

    /** The account's name and picture, as Drive gave them, for the settings row. */
    fun driveAccountName() = preferenceStore.getString(Preference.appStateKey("drive_account_name"), "")

    fun driveAccountPhoto() = preferenceStore.getString(Preference.appStateKey("drive_account_photo"), "")

    /** The id of the "Karasu" folder in Drive that the app created and saves the backups in. */
    fun driveFolderId() = preferenceStore.getString(Preference.appStateKey("drive_folder_id"), "")

    /** How many backups the Drive folder keeps; older ones are deleted after each upload. */
    fun driveBackupsKept() = preferenceStore.getInt("drive_backups_kept", 5)

    fun lastDriveBackupTimestamp() = preferenceStore.getLong(Preference.appStateKey("last_drive_backup_timestamp"), 0L)

    /**
     * True while the Drive folder already held backups when this phone signed in (a new phone, a
     * reinstall): nothing is uploaded until one is restored or a backup is made by hand, so a
     * fresh empty library never pushes the good backups out of the history.
     */
    fun driveBackupPaused() = preferenceStore.getBoolean(Preference.appStateKey("drive_backup_paused"), false)

    /** Why the last upload to Drive failed; empty after one that worked. */
    fun lastDriveBackupError() = preferenceStore.getString(Preference.appStateKey("last_drive_backup_error"), "")

    /** Rounds 23 and 24 kept a file picked in the system picker; only read to clean it up. */
    fun legacyDriveBackupUri() = preferenceStore.getString(Preference.appStateKey("drive_backup_uri"), "")

    fun legacyDriveBackupName() = preferenceStore.getString(Preference.appStateKey("drive_backup_name"), "")
}
