package karasu.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import co.touchlab.kermit.Logger
import java.io.File
import java.io.InputStream
import kotlin.math.min

/**
 * Ads and credit pages the reader asked never to see again, recognised by how they look.
 *
 * The folder of thumbnails is the whole list: each file is named after its page's hash, and
 * deleting it takes the page back.
 *
 * ponytail: not part of backups, and every page check lists the folder. Fine for a few dozen pages.
 */
class SkippedPages(context: Context) {

    private val dir = File(context.filesDir, "skipped_pages")

    fun thumbnails(): List<File> =
        dir.listFiles { file -> file.extension == "jpg" }.orEmpty().sortedByDescending { it.lastModified() }

    fun isSkipped(stream: () -> InputStream): Boolean {
        val known = thumbnails().mapNotNull { it.nameWithoutExtension.toULongOrNull(16)?.toLong() }
        // Nothing marked is the normal case, and it must not cost a second decode of every page.
        if (known.isEmpty()) return false
        val hash = read(stream)?.second ?: return false
        return known.any { samePage(it, hash) }
    }

    /** The thumbnail saved for this page, or null if it cannot be told apart from others. */
    fun add(stream: () -> InputStream): File? {
        val (bitmap, hash) = read(stream) ?: return null
        if (hash == null) return null
        return runCatching {
            dir.mkdirs()
            File(dir, "${java.lang.Long.toHexString(hash)}.jpg").also { file ->
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            }
        }.onFailure { Logger.e(it) { "Could not save a skipped page" } }.getOrNull()
    }

    private fun read(stream: () -> InputStream): Pair<Bitmap, Long?>? = runCatching {
        val bytes = stream().use { it.readBytes() }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        options.inSampleSize = (min(options.outWidth, options.outHeight) / THUMBNAIL_SIDE).coerceAtLeast(1)
        options.inJustDecodeBounds = false
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: error("Not an image Android can decode")
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        bitmap to pageHash(pixels, bitmap.width, bitmap.height)
    }.onFailure { Logger.w(it) { "Could not read a page to compare it" } }.getOrNull()
}

private const val THUMBNAIL_SIDE = 128

/** How many of the 64 bits may differ and still be the same page. To be tuned on real ads. */
private const val MAX_DISTANCE = 5

/** Grey levels between the darkest and lightest cell, below which a page counts as blank. */
private const val MIN_CONTRAST = 24

/** Neighbours closer than this are equal: re-encoding must not flip bits in white margins. */
private const val BIT_MARGIN = 2

internal fun samePage(a: Long, b: Long): Boolean = java.lang.Long.bitCount(a xor b) <= MAX_DISTANCE

/**
 * Difference hash: one bit per pair of neighbours on a 9x8 grayscale average of the image.
 * Null when there is too little in it to tell it from other pages.
 */
internal fun pageHash(pixels: IntArray, width: Int, height: Int): Long? {
    if (width < 9 || height < 8) return null
    val grid = IntArray(9 * 8) { cell ->
        var sum = 0L
        var count = 0
        for (row in cell / 9 * height / 8 until (cell / 9 + 1) * height / 8) {
            for (column in cell % 9 * width / 9 until (cell % 9 + 1) * width / 9) {
                val pixel = pixels[row * width + column]
                sum += ((pixel shr 16 and 0xFF) * 299 + (pixel shr 8 and 0xFF) * 587 + (pixel and 0xFF) * 114) / 1000
                count++
            }
        }
        (sum / count).toInt()
    }
    if (grid.max() - grid.min() < MIN_CONTRAST) return null

    var hash = 0L
    for (y in 0 until 8) {
        for (x in 0 until 8) {
            hash = hash shl 1
            if (grid[y * 9 + x] > grid[y * 9 + x + 1] + BIT_MARGIN) hash = hash or 1L
        }
    }
    // A hash that is nearly all zeros or all ones would match every other mostly blank page.
    return hash.takeIf { java.lang.Long.bitCount(it) in MAX_DISTANCE * 2..64 - MAX_DISTANCE * 2 }
}
