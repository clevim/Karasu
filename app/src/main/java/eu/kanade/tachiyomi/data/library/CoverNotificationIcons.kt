package eu.kanade.tachiyomi.data.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import eu.kanade.tachiyomi.domain.manga.models.Manga
import karasu.domain.manga.models.cover

/**
 * Large icons for the new chapters notifications, drawn from the covers: one whole cover with
 * rounded corners, or up to three fanned out like the covers of the recents digest. The icon is
 * square, as Android shows large icons, and the cover keeps its own proportion inside it.
 */
object CoverNotificationIcons {

    /** One cover, whole, centred on a clear square. Null when the cover can't be loaded. */
    suspend fun single(context: Context, manga: Manga, size: Int): Bitmap? =
        load(context, manga, size)?.let { single(it, size) }

    private fun single(cover: Bitmap, size: Int): Bitmap {
        val icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(icon)
        val height = size * 0.96f
        val width = height * COVER_RATIO
        val left = (size - width) / 2f
        val top = (size - height) / 2f
        drawCover(canvas, cover, RectF(left, top, left + width, top + height), size * 0.09f)
        return icon
    }

    /**
     * Up to three covers fanned out, the first on the left: the same tilts and steps as the
     * recents digest (34×48 covers, 20 apart, tilted −8°, 0° and 8°). Null when none loads.
     */
    suspend fun fan(context: Context, manga: List<Manga>, size: Int): Bitmap? {
        val covers = manga.take(3).mapNotNull { load(context, it, size) }
        if (covers.isEmpty()) return null
        // The one that loaded, not the first series again: that one may be the cover that failed.
        if (covers.size == 1) return single(covers.first(), size)
        val tilts = if (covers.size == 2) listOf(-8f, 8f) else listOf(-8f, 0f, 8f)
        val start = if (covers.size == 2) 10f else 0f
        // The fan is laid out on the digest's 76×52 box, then fitted into the square.
        val scale = size / FAN_BOX_WIDTH
        val offsetY = (size - FAN_BOX_HEIGHT * scale) / 2f
        val icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(icon)
        covers.forEachIndexed { i, cover ->
            val tilt = tilts[i]
            val left = (start + 20f * i) * scale
            val top = offsetY + (if (tilt == 0f) 0f else 4f) * scale
            val rect = RectF(left, top, left + 34f * scale, top + 48f * scale)
            canvas.save()
            canvas.rotate(tilt, rect.centerX(), rect.centerY())
            drawCover(canvas, cover, rect, 6f * scale)
            canvas.restore()
        }
        return icon
    }

    private suspend fun load(context: Context, manga: Manga, size: Int): Bitmap? = try {
        val request = ImageRequest.Builder(context).data(manga.cover())
            .networkCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            // Drawn on a software canvas: a hardware bitmap had to be copied first.
            .allowHardware(false)
            .size(width = (size * COVER_RATIO).toInt().coerceAtLeast(1), height = size)
            .build()
        val drawable = context.imageLoader.execute(request).image?.asDrawable(context.resources)
        (drawable as? BitmapDrawable)?.bitmap
    } catch (_: Exception) {
        null
    }

    /** [cover] cropped to fill [rect], centred, with rounded corners and a hairline edge. */
    private fun drawCover(canvas: Canvas, cover: Bitmap, rect: RectF, radius: Float) {
        val source = if (cover.config == Bitmap.Config.HARDWARE) {
            cover.copy(Bitmap.Config.ARGB_8888, false) ?: return
        } else {
            cover
        }
        val fill = maxOf(rect.width() / source.width, rect.height() / source.height)
        val matrix = Matrix().apply {
            setScale(fill, fill)
            postTranslate(
                rect.left + (rect.width() - source.width * fill) / 2f,
                rect.top + (rect.height() - source.height * fill) / 2f,
            )
        }
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(matrix)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
        canvas.drawRoundRect(rect, radius, radius, paint)
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1f, rect.width() / 60f)
            color = Color.argb(70, 0, 0, 0)
        }
        canvas.drawRoundRect(rect, radius, radius, edge)
    }

    private const val COVER_RATIO = 2f / 3f
    private const val FAN_BOX_WIDTH = 76f
    private const val FAN_BOX_HEIGHT = 52f
}
