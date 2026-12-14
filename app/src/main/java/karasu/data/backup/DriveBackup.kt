package karasu.data.backup

import android.accounts.Account
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.withIOContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.util.concurrent.TimeUnit
import karasu.domain.backup.BackupPreferences
import karasu.i18n.MR
import karasu.util.lang.getString
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.BufferedSink
import okio.source

/**
 * Backup to Google Drive with the user's Google account (round 26).
 *
 * Rounds 23 and 24 wrote into one file picked in the system picker. Now the user signs in once
 * (Google's AuthorizationClient with only the drive.file scope: Karasu sees nothing in Drive but
 * what it created itself) and every backup is uploaded as a new file into a "Karasu" folder that
 * the app creates, keeping the last [BackupPreferences.driveBackupsKept] of them.
 *
 * Google matches the Android OAuth client by the package name and the signing key, so no client
 * id lives in the code: the release app and the test APK each have their own client in the same
 * Cloud project. The calls go straight to the Drive REST API (v3) with OkHttp.
 */
class DriveBackup(
    private val context: Context,
    private val preferences: BackupPreferences,
) {

    private val api = DriveApi()

    init {
        cleanUpLegacyFile()
    }

    /** Signed in, with the folder found or created. */
    val isSet: Boolean get() = preferences.driveFolderId().get().isNotBlank()

    val account: String get() = preferences.driveAccount().get()

    /** Uploading waits for a restore or a backup made by hand (see [connect]). */
    val isPaused: Boolean get() = preferences.driveBackupPaused().get()

    /** The Drive folder is in use from this phone now: it was restored, or a backup was asked for. */
    fun resume() {
        preferences.driveBackupPaused().delete()
    }

    // ---- Authorization ----

    private val scopes = listOf(Scope(DRIVE_FILE_SCOPE))

    private fun request(account: String?): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(scopes)
            .apply { if (!account.isNullOrBlank()) setAccount(Account(account, ACCOUNT_TYPE)) }
            .build()

    /**
     * Asks Google for access to Drive. When the user has to pick an account or approve, the result
     * has a resolution, which only an activity can show (the settings screen does); otherwise it
     * holds a token. A signed-in account is passed along, so a phone with several accounts keeps
     * using the one chosen before without asking.
     */
    suspend fun authorize(account: String? = this.account): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(request(account)).await()

    /** The result of the approval screen that [authorize]'s resolution opened. */
    fun resultFromIntent(data: Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)

    /** A token with no screen to show: the background backup. */
    private suspend fun backgroundToken(): String {
        val result = try {
            authorize()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            throw NeedsSignIn(e)
        }
        if (result.hasResolution()) throw NeedsSignIn(null)
        return result.accessToken ?: throw NeedsSignIn(null)
    }

    private suspend fun clearToken(token: String) {
        try {
            Identity.getAuthorizationClient(context)
                .clearToken(ClearTokenRequest.builder().setToken(token).build())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(e) { "Unable to clear the Drive token" }
        }
    }

    /** Runs [block] with a background token, once more with a fresh one if Google refused the old one. */
    private suspend fun <T> withBackgroundToken(block: (String) -> T): T {
        val token = backgroundToken()
        return try {
            withIOContext { block(token) }
        } catch (e: DriveHttpException) {
            if (e.code != 401) throw e
            clearToken(token)
            val fresh = backgroundToken()
            withIOContext { block(fresh) }
        }
    }

    // ---- Signing in and out ----

    /**
     * Finishes signing in with a token the user just approved: reads the account (address, name,
     * picture), finds the "Karasu" folder (one made by this app on another phone too) or creates
     * it, and returns the backups already in it, newest first.
     *
     * When the folder already holds backups this is most likely a new phone or a reinstall, so
     * uploads wait ([isPaused]) until one is restored or a backup is made by hand: an empty
     * library uploading on its own would push the good backups out of the history.
     */
    suspend fun connect(token: String): List<DriveFile> = withIOContext {
        val user = try {
            api.accountInfo(token)
        } catch (e: IOException) {
            Logger.w(e) { "Unable to read the Drive account" }
            null
        }
        val folder = api.findFolder(token) ?: api.createFolder(token)
        val existing = api.listBackups(token, folder)
        preferences.driveAccount().set(user?.email.orEmpty())
        preferences.driveAccountName().set(user?.name.orEmpty())
        preferences.driveAccountPhoto().set(user?.photo.orEmpty())
        preferences.driveFolderId().set(folder)
        preferences.driveBackupPaused().set(existing.isNotEmpty())
        preferences.lastDriveBackupTimestamp().delete()
        preferences.lastDriveBackupError().delete()
        existing
    }

    /** Signs out: Karasu loses its access to Drive. The folder and its backups stay in Drive. */
    suspend fun disconnect() {
        val email = account
        if (email.isNotBlank()) {
            try {
                Identity.getAuthorizationClient(context)
                    .revokeAccess(
                        RevokeAccessRequest.builder()
                            .setAccount(Account(email, ACCOUNT_TYPE))
                            .setScopes(scopes)
                            .build(),
                    )
                    .await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(e) { "Unable to revoke the Drive access" }
            }
        }
        preferences.driveAccount().delete()
        preferences.driveAccountName().delete()
        preferences.driveAccountPhoto().delete()
        preferences.driveFolderId().delete()
        preferences.driveBackupPaused().delete()
        preferences.lastDriveBackupTimestamp().delete()
        preferences.lastDriveBackupError().delete()
    }

    // ---- Backups ----

    /** The backups in the folder, newest first, from every Karasu build signed in to it. */
    suspend fun listBackups(token: String): List<DriveFile> = withIOContext {
        api.listBackups(token, folder(token))
    }

    /** Downloads [file] into the cache and returns it, for the usual restore. */
    suspend fun download(token: String, file: DriveFile): Uri = withIOContext {
        val target = File(context.cacheDir, "drive_restore.tachibk")
        api.download(token, file.id, target)
        Uri.fromFile(target)
    }

    /**
     * Uploads [source] as a new backup and deletes the oldest of this build's backups past the
     * number kept. Returns the error message when it fails, null when it worked or when Drive is
     * off or paused. A failure never fails the backup itself: the local file exists.
     */
    suspend fun upload(source: UniFile): String? {
        if (!isSet || isPaused) return null
        return try {
            withBackgroundToken { token ->
                val folder = folder(token)
                api.upload(token, folder, source.name ?: "karasu.tachibk", source)
                prune(token, folder)
            }
            preferences.lastDriveBackupTimestamp().set(System.currentTimeMillis())
            preferences.lastDriveBackupError().delete()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: NeedsSignIn) {
            Logger.w(e) { "Drive needs the user to sign in again" }
            preferences.lastDriveBackupError().set(LOST_ACCESS)
            describe(e)
        } catch (e: Exception) {
            Logger.w(e) { "Unable to upload the backup to Drive" }
            val message = describe(e)
            preferences.lastDriveBackupError().set(message)
            message
        }
    }

    /**
     * Round 27: what went wrong, in the reader's language. Drive's own messages are in English
     * and written for developers, so they only go to the log.
     */
    fun describe(e: Throwable): String {
        val http = e as? DriveHttpException
        val reason = http?.reason.orEmpty()
        val text = when {
            e is NeedsSignIn || http?.code == 401 -> MR.strings.drive_backup_lost_access
            reason in FULL_REASONS -> MR.strings.drive_error_full
            reason in API_OFF_REASONS -> MR.strings.drive_error_api_off
            reason in BUSY_REASONS || http?.code == 429 || (http?.code ?: 0) >= 500 ->
                MR.strings.drive_error_busy
            http?.code == 403 -> MR.strings.drive_error_denied
            e is UnknownHostException || e is ConnectException || e is SocketTimeoutException ->
                MR.strings.drive_error_offline
            else -> MR.strings.drive_error_unknown
        }
        return context.localeContext.getString(text)
    }

    /**
     * Only this build's own backups count toward the number kept (their names start with its
     * application id), so the test build signed in to the same account never deletes the
     * regular app's backups, nor the other way round.
     */
    private fun prune(token: String, folder: String) {
        val keep = preferences.driveBackupsKept().get().coerceAtLeast(1)
        val own = api.listBackups(token, folder).filter { it.name.startsWith("${BuildConfig.APPLICATION_ID}_") }
        own.drop(keep).forEach { old ->
            try {
                api.delete(token, old.id)
            } catch (e: IOException) {
                Logger.w(e) { "Unable to delete an old Drive backup" }
            }
        }
    }

    /** The saved folder, or a found or new one when it was deleted or trashed in Drive. */
    private fun folder(token: String): String {
        val saved = preferences.driveFolderId().get()
        if (saved.isNotBlank() && api.isUsableFolder(token, saved)) return saved
        val folder = api.findFolder(token) ?: api.createFolder(token)
        preferences.driveFolderId().set(folder)
        return folder
    }

    /** Rounds 23 and 24 kept a picked file with a persisted permission; that is let go once. */
    private fun cleanUpLegacyFile() {
        val legacy = preferences.legacyDriveBackupUri().get()
        if (legacy.isBlank()) return
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(legacy.toUri(), flags)
        } catch (e: Exception) {
            // Already gone.
        }
        preferences.legacyDriveBackupUri().delete()
        preferences.legacyDriveBackupName().delete()
        preferences.lastDriveBackupTimestamp().delete()
        preferences.lastDriveBackupError().delete()
        preferences.driveBackupPaused().delete()
    }

    data class DriveFile(val id: String, val name: String, val createdAt: Long, val size: Long)

    data class DriveUser(val email: String?, val name: String?, val photo: String?)

    /** The background backup has no screen to ask on: the user has to sign in again in the settings. */
    class NeedsSignIn(cause: Throwable?) : Exception("Google sign-in needed", cause)

    class DriveHttpException(val code: Int, val reason: String?, message: String) : IOException(message)

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        private const val ACCOUNT_TYPE = "com.google"
        const val FOLDER_NAME = "Karasu"
        private val FULL_REASONS = setOf("storageQuotaExceeded", "quotaExceeded")
        private val API_OFF_REASONS = setOf("accessNotConfigured", "SERVICE_DISABLED")
        private val BUSY_REASONS = setOf("rateLimitExceeded", "userRateLimitExceeded", "backendError")

        /** Stored instead of a message, so the settings can say what to do. */
        const val LOST_ACCESS = "lost_access"
    }
}

/** The few Drive v3 calls the backup needs. Blocking: call them on an IO thread. */
private class DriveApi {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.MINUTES)
        .writeTimeout(5, TimeUnit.MINUTES)
        .build()

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json; charset=UTF-8".toMediaType()
    private val files = "https://www.googleapis.com/drive/v3/files".toHttpUrl()

    /** about.get works with drive.file; it needs the fields it should return. */
    fun accountInfo(token: String): DriveBackup.DriveUser? {
        val url = "https://www.googleapis.com/drive/v3/about".toHttpUrl().newBuilder()
            .addQueryParameter("fields", "user(emailAddress,displayName,photoLink)")
            .build()
        return call(token, Request.Builder().url(url).get()) { body ->
            val user = body?.jsonObject?.get("user")?.jsonObject ?: return@call null
            DriveBackup.DriveUser(
                email = user["emailAddress"]?.jsonPrimitive?.content,
                name = user["displayName"]?.jsonPrimitive?.content,
                photo = user["photoLink"]?.jsonPrimitive?.content,
            )
        }
    }

    fun findFolder(token: String): String? {
        val query = "name = '${DriveBackup.FOLDER_NAME}' and mimeType = '$FOLDER_MIME' and trashed = false"
        val url = files.newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("orderBy", "createdTime")
            .addQueryParameter("fields", "files(id)")
            .build()
        return call(token, Request.Builder().url(url).get()) { body ->
            body?.jsonObject?.get("files")?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
        }
    }

    fun createFolder(token: String): String {
        val metadata = buildJsonObject {
            put("name", DriveBackup.FOLDER_NAME)
            put("mimeType", FOLDER_MIME)
        }
        val url = files.newBuilder().addQueryParameter("fields", "id").build()
        return call(token, Request.Builder().url(url).post(metadata.toString().toRequestBody(jsonType))) { body ->
            body?.jsonObject?.get("id")?.jsonPrimitive?.content
        } ?: throw IOException("Drive did not return the new folder")
    }

    fun isUsableFolder(token: String, id: String): Boolean {
        val url = files.newBuilder().addPathSegment(id).addQueryParameter("fields", "id,trashed").build()
        return try {
            call(token, Request.Builder().url(url).get()) { body ->
                body?.jsonObject?.get("trashed")?.jsonPrimitive?.content != "true"
            } ?: false
        } catch (e: DriveBackup.DriveHttpException) {
            if (e.code == 404) false else throw e
        }
    }

    fun listBackups(token: String, folder: String): List<DriveBackup.DriveFile> {
        val url = files.newBuilder()
            .addQueryParameter("q", "'$folder' in parents and mimeType != '$FOLDER_MIME' and trashed = false")
            .addQueryParameter("spaces", "drive")
            .addQueryParameter("orderBy", "createdTime desc")
            .addQueryParameter("pageSize", "100")
            .addQueryParameter("fields", "files(id,name,createdTime,size)")
            .build()
        return call(token, Request.Builder().url(url).get()) { body ->
            body?.jsonObject?.get("files")?.jsonArray?.mapNotNull { element ->
                val file = element.jsonObject
                val id = file["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                DriveBackup.DriveFile(
                    id = id,
                    name = file["name"]?.jsonPrimitive?.content.orEmpty(),
                    createdAt = file["createdTime"]?.jsonPrimitive?.content
                        ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L,
                    size = file["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                )
            }
        }.orEmpty()
    }

    /** A resumable upload: one request for the metadata, one for the file's bytes. */
    fun upload(token: String, folder: String, name: String, source: UniFile) {
        val length = source.length()
        val metadata = buildJsonObject {
            put("name", name)
            put("parents", buildJsonArray { add(JsonPrimitive(folder)) })
        }
        val start = "https://www.googleapis.com/upload/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "resumable")
            .addQueryParameter("fields", "id")
            .build()
        val session = Request.Builder()
            .url(start)
            .header("Authorization", "Bearer $token")
            .header("X-Upload-Content-Type", BACKUP_MIME)
            .apply { if (length > 0) header("X-Upload-Content-Length", length.toString()) }
            .post(metadata.toString().toRequestBody(jsonType))
            .build()
        val location = client.newCall(session).execute().use { response ->
            if (!response.isSuccessful) throw response.toDriveException()
            response.header("Location") ?: throw IOException("Drive did not start the upload")
        }
        val body = object : RequestBody() {
            override fun contentType(): MediaType = BACKUP_MIME.toMediaType()
            override fun contentLength(): Long = if (length > 0) length else -1
            override fun writeTo(sink: BufferedSink) {
                val input = source.openInputStream() ?: throw IOException("Could not read the backup")
                input.source().use { sink.writeAll(it) }
            }
        }
        val put = Request.Builder().url(location).put(body).build()
        client.newCall(put).execute().use { response ->
            if (!response.isSuccessful) throw response.toDriveException()
        }
    }

    fun delete(token: String, id: String) {
        val url = files.newBuilder().addPathSegment(id).build()
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token").delete().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 404) throw response.toDriveException()
        }
    }

    fun download(token: String, id: String, target: File) {
        val url = files.newBuilder().addPathSegment(id).addQueryParameter("alt", "media").build()
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw response.toDriveException()
            target.outputStream().use { out -> response.body.byteStream().copyTo(out) }
        }
    }

    private fun <T> call(token: String, builder: Request.Builder, read: (JsonElement?) -> T?): T? {
        val request = builder.header("Authorization", "Bearer $token").build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw response.toDriveException()
            val text = response.body.string()
            read(if (text.isBlank()) null else json.parseToJsonElement(text))
        }
    }

    /** Drive's own message (for example that the Drive API is off in the Cloud project). */
    private fun Response.toDriveException(): DriveBackup.DriveHttpException {
        val text = try {
            body.string()
        } catch (e: IOException) {
            ""
        }
        val error = try {
            (json.parseToJsonElement(text) as? JsonObject)?.get("error")?.jsonObject
        } catch (e: Exception) {
            null
        }
        val message = error?.get("message")?.jsonPrimitive?.content
        val reason = try {
            error?.get("errors")?.jsonArray?.firstOrNull()?.jsonObject?.get("reason")?.jsonPrimitive?.content
                ?: error?.get("status")?.jsonPrimitive?.content
        } catch (e: Exception) {
            null
        }
        return DriveBackup.DriveHttpException(code, reason, message ?: "HTTP $code")
    }

    companion object {
        const val FOLDER_MIME = "application/vnd.google-apps.folder"
        const val BACKUP_MIME = "application/octet-stream"
    }
}

/** Waits for a Play services task without the coroutines-play-services library. */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
