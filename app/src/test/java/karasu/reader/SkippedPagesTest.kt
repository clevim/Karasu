package karasu.reader

import io.kotest.matchers.shouldBe
import kotlin.random.Random
import org.junit.jupiter.api.Test

class SkippedPagesTest {

    private val width = 90
    private val height = 80

    /** A page of 10x10 blocks of random grey, optionally with per-pixel noise on top. */
    private fun page(seed: Int, noise: Int = 0): IntArray {
        val blocks = Random(seed).let { random -> IntArray(9 * 8) { random.nextInt(20, 235) } }
        val random = Random(1)
        return IntArray(width * height) { i ->
            val grey = blocks[i / width / 10 * 9 + i % width / 10] + random.nextInt(-noise, noise + 1)
            grey * 0x010101
        }
    }

    private fun hash(pixels: IntArray) = pageHash(pixels, width, height)

    @Test
    fun `the same page re-encoded matches`() {
        samePage(hash(page(1))!!, hash(page(1, noise = 8))!!) shouldBe true
    }

    @Test
    fun `a different page does not match`() {
        samePage(hash(page(1))!!, hash(page(2))!!) shouldBe false
    }

    @Test
    fun `blank pages are refused`() {
        hash(IntArray(width * height) { 0xFFFFFF }) shouldBe null
        hash(IntArray(width * height) { (250 + it % 3) * 0x010101 }) shouldBe null
    }
}
