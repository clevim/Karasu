package karasu.data.manga

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.lang.Hash
import java.io.File
import java.io.InputStream
import karasu.data.DatabaseHandler

data class PageBookmark(
    val mangaId: Long,
    val chapterUrl: String,
    val page: Int,
    val note: String,
    val createdAt: Long,
)

/** Pages the user saved to come back to, with a small picture of each. See `page_bookmarks.sq`. */
class PageBookmarks(private val handler: DatabaseHandler, private val context: Context) {

    suspend fun getAll(): List<PageBookmark> =
        handler.awaitList { page_bookmarksQueries.findAll(::map) }

    suspend fun getByManga(mangaId: Long): List<PageBookmark> =
        handler.awaitList { page_bookmarksQueries.findByManga(mangaId, ::map) }

    suspend fun get(mangaId: Long, chapterUrl: String, page: Int): PageBookmark? =
        handler.awaitOneOrNull { page_bookmarksQueries.find(mangaId, chapterUrl, page.toLong(), ::map) }

    /** Does nothing when the page is already saved. */
    suspend fun insert(bookmark: PageBookmark) {
        with(bookmark) {
            handler.await { page_bookmarksQueries.insert(mangaId, chapterUrl, page.toLong(), note, createdAt) }
        }
    }

    suspend fun updateNote(bookmark: PageBookmark, note: String) {
        with(bookmark) {
            handler.await { page_bookmarksQueries.updateNote(note, mangaId, chapterUrl, page.toLong()) }
        }
    }

    suspend fun delete(bookmark: PageBookmark) {
        with(bookmark) {
            handler.await { page_bookmarksQueries.delete(mangaId, chapterUrl, page.toLong()) }
        }
        thumbnail(bookmark).delete()
    }

    // ponytail: not in backups, and a series deleted from the database leaves its files behind;
    // sweep the folder against the table if it ever grows enough to matter.
    fun thumbnail(bookmark: PageBookmark): File {
        val key = Hash.md5("${bookmark.mangaId}|${bookmark.chapterUrl}|${bookmark.page}")
        return File(context.filesDir, "page_bookmarks/$key.jpg")
    }

    /** Best effort: without a picture the gallery shows the series cover. */
    fun saveThumbnail(bookmark: PageBookmark, stream: () -> InputStream) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            stream().use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= THUMBNAIL_WIDTH) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = stream().use { BitmapFactory.decodeStream(it, null, options) } ?: return
            // The top of a long strip only: a whole one squeezed into a cell shows nothing.
            val height = minOf(bitmap.height, bitmap.width * 3 / 2)
            val cropped = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, height)
            val file = thumbnail(bookmark)
            file.parentFile?.mkdirs()
            file.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        } catch (e: Exception) {
            Logger.w(e) { "Could not save the page bookmark's picture" }
        } catch (e: OutOfMemoryError) {
            Logger.w(e) { "Could not save the page bookmark's picture" }
        }
    }

    private fun map(mangaId: Long, chapterUrl: String, page: Long, note: String, createdAt: Long) =
        PageBookmark(mangaId, chapterUrl, page.toInt(), note, createdAt)

    private companion object {
        const val THUMBNAIL_WIDTH = 300
    }
}
