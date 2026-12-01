package tv.openbrowser.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.ByteArrayOutputStream

data class HistoryEntry(
    val id: Long,
    val url: String,
    val title: String,
    val visitedAt: Long,
    val favicon: ByteArray?
)

data class Bookmark(
    val id: Long,
    val url: String,
    val title: String,
    val createdAt: Long
)

data class Shortcut(
    val id: Long,
    val title: String,
    val url: String,
    val position: Int,
    val accent: Int
)

/** Small PNG favicons, capped so the database stays tiny. */
object FaviconCodec {
    private const val MAX_BYTES = 24_000
    private const val SIZE = 48

    private val cache = object : LruCache<String, Bitmap>(3 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun encode(bitmap: Bitmap?): ByteArray? {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return null
        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, SIZE, SIZE, true)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            if (scaled !== bitmap) scaled.recycle()
            out.toByteArray().takeIf { it.size <= MAX_BYTES }
        } catch (e: Exception) {
            null
        }
    }

    fun decode(key: String, bytes: ByteArray?): Bitmap? {
        if (bytes == null || bytes.isEmpty()) return null
        cache.get(key)?.let { return it }
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { cache.put(key, it) }
        } catch (e: Exception) {
            null
        }
    }

    fun clear() = cache.evictAll()
}
