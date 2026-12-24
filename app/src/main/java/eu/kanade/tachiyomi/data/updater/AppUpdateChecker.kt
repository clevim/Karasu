package eu.kanade.tachiyomi.data.updater

import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import androidx.annotation.VisibleForTesting
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.withIOContext
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Headers
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import karasu.domain.base.models.Version
import karasu.i18n.MR
import karasu.util.lang.getString

class AppUpdateChecker(
    private val json: Json = Injekt.get(),
    private val networkService: NetworkHelper = Injekt.get(),
    private val preferences: PreferencesHelper = Injekt.get(),
) {

    // A hung GitHub call must not hold the check for the client's two minutes.
    private val client by lazy { networkService.client.newBuilder().callTimeout(30, TimeUnit.SECONDS).build() }

    suspend fun checkForUpdate(context: Context, isUserPrompt: Boolean = false, doExtrasAfterNewUpdate: Boolean = true): AppUpdateResult {
        // Limit checks to once a day at most
        if (!isUserPrompt && Date().time < preferences.lastAppCheck().get() + TimeUnit.DAYS.toMillis(1)) {
            return AppUpdateResult.NoNewUpdate
        }

        return withIOContext {
            val result = if (preferences.checkForBetas().get()) {
                fetchReleases<List<GithubRelease>>(context, "https://api.github.com/repos/$GITHUB_REPO/releases")
                    .let { githubReleases ->
                        val releases =
                            githubReleases.take(10).filter { isNewVersion(it.version) }
                        // Check if any of the latest versions are newer than the current version
                        val release = releases
                            .maxWithOrNull { r1, r2 ->
                                when {
                                    r1.version == r2.version -> 0
                                    isNewVersion(r2.version, r1.version) -> -1
                                    else -> 1
                                }
                            }
                        preferences.lastAppCheck().set(Date().time)

                        if (release != null) {
                            AppUpdateResult.NewUpdate(release)
                        } else {
                            AppUpdateResult.NoNewUpdate
                        }
                    }
            } else {
                fetchReleases<GithubRelease>(context, "https://api.github.com/repos/$GITHUB_REPO/releases/latest")
                    .let {
                        preferences.lastAppCheck().set(Date().time)

                        // Check if latest version is newer than the current version
                        if (isNewVersion(it.version)) {
                            AppUpdateResult.NewUpdate(it)
                        } else {
                            AppUpdateResult.NoNewUpdate
                        }
                    }
            }
            if (doExtrasAfterNewUpdate && result is AppUpdateResult.NewUpdate) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    preferences.appShouldAutoUpdate().get() != AppDownloadInstallJob.NEVER
                ) {
                    AppDownloadInstallJob.start(context, null, false, waitUntilIdle = true)
                }
                AppUpdateNotifier(context.localeContext).promptUpdate(result.release)
            }

            result
        }
    }

    /**
     * Reads a GitHub releases answer. Before 2.0.2 the body was parsed whatever the status, so a
     * refusal (GitHub sends an object such as {"message": "API rate limit exceeded ..."} with 403
     * or 429; the releases list is an array) reached the user as "Unexpected JSON token at offset
     * 0: Expected start of the array". Unsigned calls get 60 an hour per IP, and a mobile network
     * shares one IP among many phones, so the refusal is common there. Now a refusal, or an
     * answer that doesn't parse, becomes a sentence the user can act on.
     */
    private suspend inline fun <reified T> fetchReleases(context: Context, url: String): T {
        val response = client
            .newCall(GET(url, headers = Headers.headersOf("Accept", "application/vnd.github+json")))
            .await()
        if (!response.isSuccessful) {
            val code = response.code
            val remaining = response.header("X-RateLimit-Remaining")
            val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
            val body = runCatching { response.peekBody(512).string() }.getOrNull()
            response.close()
            throw UpdateCheckException(context.updateCheckMessage(updateCheckFailure(code, remaining, reset, body)))
        }
        return try {
            response.parseAs<T>()
        } catch (e: SerializationException) {
            throw UpdateCheckException(context.getString(MR.strings.update_check_bad_answer), e)
        }
    }

    @VisibleForTesting
    fun isNewVersion(newVersion: String, currentVersion: String = BuildConfig.VERSION_NAME): Boolean =
        try {
            Version.parse(newVersion) > Version.parse(currentVersion)
        } catch (e: IllegalArgumentException) {
            false
        }
}

/** Why GitHub refused an update check, from its status, rate limit headers and body. */
sealed interface UpdateCheckFailure {
    /** The hourly limit is used up; [resetAtSeconds] is when it refills (epoch seconds), if known. */
    data class RateLimited(val resetAtSeconds: Long?) : UpdateCheckFailure
    data class Http(val code: Int) : UpdateCheckFailure
}

@VisibleForTesting
fun updateCheckFailure(code: Int, remaining: String?, resetAtSeconds: Long?, body: String?): UpdateCheckFailure {
    val limited = code == 429 ||
        (code == 403 && (remaining == "0" || body?.contains("rate limit", ignoreCase = true) == true))
    return if (limited) UpdateCheckFailure.RateLimited(resetAtSeconds) else UpdateCheckFailure.Http(code)
}

private fun Context.updateCheckMessage(failure: UpdateCheckFailure): String = when (failure) {
    is UpdateCheckFailure.RateLimited -> failure.resetAtSeconds
        ?.let { getString(MR.strings.update_check_rate_limited, DateFormat.getTimeFormat(this).format(Date(it * 1000))) }
        ?: getString(MR.strings.update_check_rate_limited_later)
    is UpdateCheckFailure.Http -> getString(MR.strings.update_check_http_error, failure.code)
}

/** An update check GitHub refused or answered in a shape the app can't read; the message is for the user. */
class UpdateCheckException(message: String, cause: Throwable? = null) : Exception(message, cause)

val RELEASE_TAG: String by lazy {
    if (BuildConfig.NIGHTLY) {
        "r${BuildConfig.COMMIT_COUNT}"
    } else {
        "v${BuildConfig.VERSION_NAME}"
    }
}

val GITHUB_REPO: String by lazy {
    if (BuildConfig.NIGHTLY) {
        "clevim/Karasu-nightly"
    } else {
        "clevim/Karasu"
    }
}

val RELEASE_URL = "https://github.com/$GITHUB_REPO/releases/tag/$RELEASE_TAG"
