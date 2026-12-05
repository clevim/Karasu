package karasu.domain.library

import eu.kanade.tachiyomi.data.database.models.MangaImpl
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class BulkAddTest {

    // Never a favourite with a title read: that path asks Injekt for custom titles.
    private fun manga(id: Long, title: String) = MangaImpl(id = id, url = "/$id").also { it.title = title }

    @Test
    fun `keeps only new, unique, not duplicated picks`() {
        val favorite = manga(1, "Owned").apply { favorite = true }
        val picks = listOf(favorite, manga(2, "New"), manga(2, "New"), manga(3, "new"), manga(4, "Elsewhere"))

        picks.bulkAddable { it.title == "Elsewhere" }.map { it.id } shouldBe listOf(2L)
    }
}
