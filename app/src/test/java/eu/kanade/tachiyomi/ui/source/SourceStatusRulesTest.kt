package eu.kanade.tachiyomi.ui.source

import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.ui.source.browse.NoResultsException
import java.io.IOException
import java.net.UnknownHostException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SourceStatusRulesTest {

    private fun status(code: Int?, millis: Long, vararg headers: Pair<String, String>) =
        SourceStatusRules.classify(code, millis) { name -> headers.firstOrNull { it.first == name }?.second }

    @Test
    fun `a quick answer means the site is up, a 404 at the root included`() {
        assertEquals(SourceStatus.UP, status(200, 300))
        assertEquals(SourceStatus.UP, status(301, 300))
        assertEquals(SourceStatus.UP, status(404, 300))
    }

    @Test
    fun `no answer or a server error means the site is down`() {
        assertEquals(SourceStatus.DOWN, status(null, 0))
        assertEquals(SourceStatus.DOWN, status(500, 200))
        assertEquals(SourceStatus.DOWN, status(502, 200))
    }

    @Test
    fun `a slow answer or too many requests means the site is slow`() {
        assertEquals(SourceStatus.SLOW, status(200, SourceStatusRules.SLOW_MS + 1))
        assertEquals(SourceStatus.SLOW, status(429, 100))
    }

    @Test
    fun `Cloudflare's challenge is an answer, not an outage`() {
        assertEquals(SourceStatus.UP, status(403, 200, "server" to "cloudflare"))
        assertEquals(SourceStatus.UP, status(503, 200, "server" to "cloudflare"))
        assertEquals(SourceStatus.UP, status(403, 200, "cf-mitigated" to "challenge"))
        assertEquals(SourceStatus.SLOW, status(503, SourceStatusRules.SLOW_MS + 1, "server" to "cloudflare"))
        // Without Cloudflare, a 503 is the server failing.
        assertEquals(SourceStatus.DOWN, status(503, 200, "server" to "nginx"))
    }

    private fun listing(code: Int, millis: Long, listed: Int?) =
        SourceStatusRules.classify(code, millis, ofList = true, listed = listed) { null }

    @Test
    fun `a source that lists titles in time is up`() {
        assertEquals(SourceStatus.UP, listing(200, 800, 24))
        assertEquals(SourceStatus.UP, listing(200, SourceStatusRules.SLOW_MS, 1))
    }

    @Test
    fun `a source that lists titles but takes too long is slow`() {
        assertEquals(SourceStatus.SLOW, listing(200, SourceStatusRules.SLOW_MS + 1, 24))
        assertEquals(SourceStatus.SLOW, listing(429, 100, null))
    }

    @Test
    fun `a source that lists nothing is down, whatever its server answers`() {
        // Argos Scan: the site answers, the source reads "Sessão expirada" and lists nothing.
        assertEquals(SourceStatus.DOWN, listing(200, 300, 0))
        // The list's own address failing is the list failing, a 404 included.
        assertEquals(SourceStatus.DOWN, listing(404, 300, null))
        assertEquals(SourceStatus.DOWN, listing(401, 300, null))
        assertEquals(SourceStatus.DOWN, listing(502, 300, null))
        // A quick 200 does not save a list that read as nothing.
        assertEquals(SourceStatus.DOWN, listing(200, 50, 0))
    }

    @Test
    fun `a list that was not parsed is judged by its answer alone`() {
        assertEquals(SourceStatus.UP, listing(200, 300, null))
        assertEquals(SourceStatus.SLOW, listing(200, SourceStatusRules.SLOW_MS + 1, null))
    }

    @Test
    fun `what happened when the source was opened is what the dot says`() {
        assertEquals(SourceStatus.UP, SourceStatusRules.fromOutcome(null, 900))
        assertEquals(SourceStatus.SLOW, SourceStatusRules.fromOutcome(null, SourceStatusRules.SLOW_MS + 1))
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromOutcome(HttpException(502)))
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromOutcome(HttpException(404)))
        assertEquals(SourceStatus.SLOW, SourceStatusRules.fromOutcome(HttpException(429)))
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromOutcome(UnknownHostException("azuretoons.com")))
        // A page the source could not read, an expired session included, is a list that failed.
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromOutcome(IllegalStateException("Sessão expirada")))
        // A search that found nothing says nothing against the source.
        assertNull(SourceStatusRules.fromOutcome(NoResultsException()))
    }

    @Test
    fun `the check's own call for the list decides the dot`() {
        // Titles in time, titles late, and nothing.
        assertEquals(SourceStatus.UP, SourceStatusRules.fromProbe(24, null, 900))
        assertEquals(SourceStatus.SLOW, SourceStatusRules.fromProbe(24, null, SourceStatusRules.SLOW_MS + 1))
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromProbe(0, null, 400))
        // Argos Scan's client throws these before the list: down, though its site answers.
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromProbe(null, IOException("Sessão expirada. Faça login novamente no WebView."), 200))
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromProbe(null, IOException("Login necessário."), 50))
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromProbe(null, HttpException(401), 200))
        assertEquals(SourceStatus.SLOW, SourceStatusRules.fromProbe(null, HttpException(429), 200))
        // A page the source could not read.
        assertEquals(SourceStatus.DOWN, SourceStatusRules.fromProbe(null, IllegalStateException("parse"), 200))
    }

    @Test
    fun `a source with no list of its own is left to its site's answer`() {
        assertNull(SourceStatusRules.fromProbe(null, IllegalStateException(SourceStatusRules.NOT_USED), 10))
        assertNull(SourceStatusRules.fromProbe(null, UnsupportedOperationException(), 10))
        assertNull(SourceStatusRules.fromProbe(null, NotImplementedError(), 10))
    }

    @Test
    fun `Cloudflare's challenge is told apart without reading the page`() {
        assertEquals(true, SourceStatusRules.isChallenge(403) { if (it == "cf-mitigated") "challenge" else null })
        assertEquals(true, SourceStatusRules.isChallenge(503) { if (it == "server") "cloudflare" else null })
        assertEquals(false, SourceStatusRules.isChallenge(200) { if (it == "server") "cloudflare" else null })
        assertEquals(false, SourceStatusRules.isChallenge(403) { null })
    }
}
