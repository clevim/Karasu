package karasu.domain.manga.duplicates

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FindDuplicatesTest {

    @Test
    fun `a shared id joins entries whatever they are called`() {
        val groups = groupDuplicates(
            listOf(
                DuplicateCandidate(1, listOf("Solo Leveling"), mapOf("anilist" to "1")),
                DuplicateCandidate(2, listOf("Upando Sozinho"), mapOf("anilist" to "1")),
            ),
        )

        assertEquals(listOf(DuplicateGroup(listOf(1L, 2L), sameId = true)), groups)
    }

    @Test
    fun `a shared name does not join entries with different ids, even through a third`() {
        val groups = groupDuplicates(
            listOf(
                DuplicateCandidate(1, listOf("The Gamer"), mapOf("anilist" to "1")),
                DuplicateCandidate(2, listOf("The Gamer!"), mapOf("anilist" to "2")),
            ),
        )
        assertEquals(emptyList<DuplicateGroup<Long>>(), groups)

        val withThird = groupDuplicates(
            listOf(
                DuplicateCandidate(3, listOf("The Gamer"), emptyMap()),
                DuplicateCandidate(1, listOf("The Gamer"), mapOf("anilist" to "1")),
                DuplicateCandidate(2, listOf("The Gamer"), mapOf("anilist" to "2")),
            ),
        )
        assertEquals(listOf(DuplicateGroup(listOf(3L, 1L), sameId = false)), withThird)
    }
}
