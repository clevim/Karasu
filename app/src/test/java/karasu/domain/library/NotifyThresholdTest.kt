package karasu.domain.library

import eu.kanade.tachiyomi.data.database.models.Chapter
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class NotifyThresholdTest {

    private fun chapter(number: Float, fetch: Long, read: Boolean = false): Chapter = Chapter.create().apply {
        chapter_number = number
        date_fetch = fetch
        this.read = read
    }

    private val threshold = NotifyThreshold(n = 3, since = 100)

    @Test
    fun `below n is silent`() {
        threshold.pending(listOf(chapter(1f, 101), chapter(2f, 101))) shouldBe emptyList()
    }

    @Test
    fun `at n returns all of them in order`() {
        val pending = threshold.pending(listOf(chapter(3f, 103), chapter(1f, 101), chapter(2f, 102)))
        pending.map { it.chapter_number } shouldBe listOf(1f, 2f, 3f)
    }

    @Test
    fun `read chapters do not count`() {
        val unread = listOf(chapter(1f, 101), chapter(2f, 101), chapter(3f, 101, read = true))
        threshold.pending(unread) shouldBe emptyList()
    }

    @Test
    fun `advancing since starts the count over`() {
        val unread = listOf(chapter(1f, 101), chapter(2f, 102), chapter(3f, 103))
        threshold.copy(since = 103).pending(unread) shouldBe emptyList()
    }
}
