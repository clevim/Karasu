package eu.kanade.tachiyomi.network.interceptor

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.ContextCompat
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.network.AndroidCookieJar
import eu.kanade.tachiyomi.network.FlareSolverr
import eu.kanade.tachiyomi.util.system.WebViewClientCompat
import eu.kanade.tachiyomi.util.system.isOutdated
import eu.kanade.tachiyomi.util.system.toWebViewHeaders
import eu.kanade.tachiyomi.util.system.toast
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import karasu.i18n.MR
import karasu.util.lang.getString

class CloudflareInterceptor(
    private val context: Context,
    private val cookieManager: AndroidCookieJar,
    private val flareSolverr: FlareSolverr,
    defaultUserAgentProvider: () -> String,
) : WebViewInterceptor(context, defaultUserAgentProvider) {

    private val executor = ContextCompat.getMainExecutor(context)

    // One challenge per host at a time: requests that hit it together wait for the first one's
    // WebView, then go through with the cookie it got, rather than each opening a WebView of its own
    private val hostLocks = ConcurrentHashMap<String, Any>()

    override fun shouldIntercept(response: Response): Boolean {
        if (response.header("Server") !in SERVER_CHECK) return false
        // The documented way to tell a challenge apart, without reading the body
        // https://developers.cloudflare.com/cloudflare-challenges/challenge-types/challenge-pages/detect-response/
        if (response.header("cf-mitigated") == "challenge") return true
        // Check if Cloudflare anti-bot is on
        return if (response.code in ERROR_CODES) {
            val document = Jsoup.parse(
                response.peekBody(Long.MAX_VALUE).string(),
                response.request.url.toString(),
            )

            // solve with webview only on captcha, not on geo block
            document.getElementById("challenge-error-title") != null ||
                document.getElementById("challenge-error-text") != null
        } else {
            false
        }
    }

    override fun intercept(
        chain: Interceptor.Chain,
        request: Request,
        response: Response,
    ): Response {
        response.close()

        val clearanceBefore = cookieManager.get(request.url).firstOrNull { it.name == "cf_clearance" }
        return synchronized(hostLocks.getOrPut(request.url.host) { Any() }) {
            val clearanceNow = cookieManager.get(request.url).firstOrNull { it.name == "cf_clearance" }
            // Solved by whoever held the lock before us: try with that clearance first
            if (clearanceNow != null && clearanceNow != clearanceBefore) {
                val retried = chain.proceed(request)
                if (!shouldIntercept(retried)) return@synchronized retried
                retried.close()
            }
            solveChallenge(chain, request)
        }
    }

    private fun solveChallenge(chain: Interceptor.Chain, request: Request): Response {
        cookieManager.remove(request.url, COOKIE_NAMES, 0)

        // A host FlareSolverr has cleared before is a host the WebView already lost on, and losing
        // costs the full 30s latch every single time. Go straight to what worked. Still falls
        // through to the WebView if FlareSolverr can't answer today — the instance is the user's
        // own box and is often simply off.
        if (flareSolverr.hasSolved(request.url.host)) {
            flareSolverr.solve(request.url)?.let { return chain.proceedAs(request, it) }
        }

        try {
            val oldCookie = cookieManager.get(request.url)
                .firstOrNull { it.name == "cf_clearance" }
            resolveWithWebView(request, oldCookie)

            return chain.proceed(request)
        }
        // Because OkHttp's enqueue only handles IOExceptions, wrap the exception so that
        // we don't crash the entire app
        catch (e: CloudflareBypassException) {
            // The WebView lost. FlareSolverr drives a real desktop browser, so it clears challenges
            // the WebView cannot — but only if the user actually runs an instance.
            val userAgent = flareSolverr.solve(request.url)
                ?: throw IOException(context.getString(MR.strings.failed_to_bypass_cloudflare), e)

            return chain.proceedAs(request, userAgent)
        } catch (e: Exception) {
            throw IOException(e)
        }
    }

    /**
     * Retries [request] as [userAgent].
     *
     * FlareSolverr's `cf_clearance` is only valid together with the browser User-Agent it was
     * issued to, so ours has to be replaced or the fresh cookie is rejected on arrival.
     */
    private fun Interceptor.Chain.proceedAs(request: Request, userAgent: String): Response =
        proceed(
            request.newBuilder()
                .removeHeader("User-Agent")
                .addHeader("User-Agent", userAgent)
                .build(),
        )

    @SuppressLint("SetJavaScriptEnabled")
    private fun resolveWithWebView(originalRequest: Request, oldCookie: Cookie?) {
        // We need to lock this thread until the WebView finds the challenge solution url, because
        // OkHttp doesn't support asynchronous interceptors.
        val latch = CountDownLatch(1)

        var webview: WebView? = null

        var challengeFound = false
        var cloudflareBypassed = false
        var isWebViewOutdated = false
        var rendererGone = false

        val origRequestUrl = originalRequest.url.toString()
        val headers = originalRequest.headers.toWebViewHeaders()

        executor.execute {
            webview = createWebView(originalRequest)

            webview.webViewClient = object : WebViewClientCompat() {
                override fun onPageFinished(view: WebView, url: String) {
                    fun isCloudFlareBypassed(): Boolean {
                        return cookieManager.get(origRequestUrl.toHttpUrl())
                            .firstOrNull { it.name == "cf_clearance" }
                            .let { it != null && it != oldCookie }
                    }

                    if (isCloudFlareBypassed()) {
                        cloudflareBypassed = true
                        latch.countDown()
                    }

                    if (url == origRequestUrl && !challengeFound) {
                        // The first request didn't return the challenge, abort.
                        latch.countDown()
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    // Left unhandled, the dead renderer takes the whole app down with it
                    Logger.e { "Cloudflare WebView renderer gone: crashed=${detail.didCrash()}" }
                    rendererGone = true
                    view.destroy()
                    latch.countDown()
                    return true
                }

                override fun onReceivedErrorCompat(
                    view: WebView,
                    errorCode: Int,
                    description: String?,
                    failingUrl: String,
                    isMainFrame: Boolean,
                ) {
                    if (isMainFrame) {
                        if (errorCode in ERROR_CODES) {
                            // Found the Cloudflare challenge page.
                            challengeFound = true
                        } else {
                            // Unlock thread, the challenge wasn't found.
                            latch.countDown()
                        }
                    }
                }
            }

            webview.loadUrl(origRequestUrl, headers)
        }

        latch.awaitFor30Seconds()

        executor.execute {
            if (rendererGone) return@execute
            if (!cloudflareBypassed) {
                isWebViewOutdated = webview?.isOutdated() == true
            }

            webview?.run {
                stopLoading()
                destroy()
            }
        }

        // Throw exception if we failed to bypass Cloudflare
        if (!cloudflareBypassed) {
            // Prompt user to update WebView if it seems too outdated
            if (isWebViewOutdated) {
                context.toast(MR.strings.please_update_webview, Toast.LENGTH_LONG)
            }

            throw CloudflareBypassException()
        }
    }
}

private val ERROR_CODES = listOf(403, 503)
private val SERVER_CHECK = arrayOf("cloudflare-nginx", "cloudflare")
private val COOKIE_NAMES = listOf("cf_clearance")

private class CloudflareBypassException : Exception()
