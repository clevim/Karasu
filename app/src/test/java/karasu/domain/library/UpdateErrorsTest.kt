package karasu.domain.library

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class UpdateErrorsTest {

    @Test
    fun `round trip`() {
        val errors = mapOf(1L to "HTTP error 403", 2L to "")
        decodeUpdateErrors(encodeUpdateErrors(errors)) shouldBe errors
    }

    @Test
    fun `corrupt string gives empty`() {
        decodeUpdateErrors("not json") shouldBe emptyMap()
    }
}
