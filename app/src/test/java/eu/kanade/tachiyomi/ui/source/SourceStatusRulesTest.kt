package eu.kanade.tachiyomi.ui.source

import org.junit.jupiter.api.Assertions.assertEquals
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
}
