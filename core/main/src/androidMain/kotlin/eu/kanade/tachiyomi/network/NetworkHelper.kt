package eu.kanade.tachiyomi.network

import android.content.Context
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.network.interceptor.UncaughtExceptionInterceptor
import eu.kanade.tachiyomi.network.interceptor.UserAgentInterceptor
import eu.kanade.tachiyomi.util.system.WebViewUtil
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.OkHttpClient

class NetworkHelper(
    val context: Context,
    private val preferences: NetworkPreferences,
    private val block: (OkHttpClient.Builder) -> Unit,
) {

    val cookieJar = AndroidCookieJar()

    val flareSolverr = FlareSolverr(
        cookieJar = cookieJar,
        solversProvider = {
            listOf(
                FlareSolverr.Solver("FlareSolverr", preferences.flareSolverrUrl().get()),
                FlareSolverr.Solver("TRAWL", preferences.trawlUrl().get()),
            )
        },
        userAgents = HostUserAgentStore(preferences.flareSolverrUserAgents()),
    )

    val client: OkHttpClient = run {
        val builder = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(2, TimeUnit.MINUTES)
            .cache(
                Cache(
                    directory = File(context.cacheDir, "network_cache"),
                    maxSize = 5L * 1024 * 1024, // 5 MiB
                )
            )
            .addInterceptor(UncaughtExceptionInterceptor())
            // Pinning a host to the agent that solved it only makes sense while the fallback is on:
            // clearing the URL has to release those hosts, or they stay pinned to a desktop agent
            // forever. Dropping it just 403s once and lets the WebView re-solve normally.
            .addInterceptor(
                UserAgentInterceptor(::defaultUserAgent) { host ->
                    if (flareSolverr.isEnabled) flareSolverr.userAgents[host] else null
                },
            )
            // No IgnoreGzip/Brotli here: KeiSource (extension-lib 1.6) asserts they are absent on
            // the host client and refuses to build on top of it otherwise. Sources that want
            // brotli or zstd add OkHttp's own CompressionInterceptor to their own client.

        block(builder)

        builder.addInterceptor(
            CloudflareInterceptor(context, cookieJar, flareSolverr, ::defaultUserAgent),
        )

        when (preferences.dohProvider().get()) {
            PREF_DOH_CLOUDFLARE -> builder.dohCloudflare()
            PREF_DOH_GOOGLE -> builder.dohGoogle()
            PREF_DOH_ADGUARD -> builder.dohAdGuard()
            PREF_DOH_QUAD9 -> builder.dohQuad9()
            PREF_DOH_ALIDNS -> builder.dohAliDNS()
            PREF_DOH_DNSPOD -> builder.dohDNSPod()
            PREF_DOH_360 -> builder.doh360()
            PREF_DOH_QUAD101 -> builder.dohQuad101()
            PREF_DOH_MULLVAD -> builder.dohMullvad()
            PREF_DOH_CONTROLD -> builder.dohControlD()
            PREF_DOH_NJALLA -> builder.dohNajalla()
            PREF_DOH_SHECAN -> builder.dohShecan()
        }

        builder.build()
    }

    @Deprecated("The regular client handles Cloudflare by default")
    @Suppress("UNUSED")
    val cloudflareClient: OkHttpClient = client

    /**
     * The user's own agent, or Chrome for Android at the installed WebView's version.
     *
     * Not rotated on purpose: Cloudflare's clearance is bound to the agent that earned it, and an
     * agent that changes, or claims a Chrome other than the engine behind the WebView that solves
     * the challenge, is what gets challenged in the first place.
     */
    val defaultUserAgent: String
        get() {
            val custom = preferences.defaultUserAgent().get().replace("\n", " ").trim()
            return if (custom.isEmpty() || custom == NetworkPreferences.DEFAULT_USER_AGENT) {
                automaticUserAgent
            } else {
                custom
            }
        }

    private val automaticUserAgent by lazy { WebViewUtil.getDefaultUserAgent() }
}
