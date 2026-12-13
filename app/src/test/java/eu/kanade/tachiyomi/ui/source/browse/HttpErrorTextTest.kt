package eu.kanade.tachiyomi.ui.source.browse

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class HttpErrorTextTest {

    @Test
    fun `a known status has its standard name`() {
        assertEquals("Bad gateway", HttpErrorText.reason(502))
        assertEquals("Web server is down", HttpErrorText.reason(521))
    }

    @Test
    fun `an unknown status has none`() {
        assertNull(HttpErrorText.reason(599))
    }
}
