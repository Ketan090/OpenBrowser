package tv.openbrowser.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tv.openbrowser.core.AppSettings

object HistoryRepository {

    suspend fun record(context: Context, url: String, title: String?, favicon: Bitmap?) =
        withContext(Dispatchers.IO) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) return@withContext
            if (!AppSettings.saveHistory) return@withContext
            val db = BrowserDatabase.get(context).writableDatabase
            val now = System.currentTimeMillis()
            val cleanTitle = title?.trim().orEmpty().ifBlank { url }
            val bytes = FaviconCodec.encode(favicon)

            // Collapse rapid re-visits of the same URL into one row.
            db.rawQuery(
                "SELECT id, visited_at FROM history WHERE url = ? ORDER BY visited_at DESC LIMIT 1",
                arrayOf(url)
            ).use { c ->
                if (c.moveToFirst()) {
                    val id = c.getLong(0)
                    val last = c.getLong(1)
                    if (now - last < 20_000L) {
                        val values = ContentValues().apply {
                            put("title", cleanTitle)
                            put("visited_at", now)
                            if (bytes != null) put("favicon", bytes)
                        }
                        db.update("history", values, "id = ?", arrayOf(id.toString()))
                        return@withContext
                    }
                }
            }

            val values = ContentValues().apply {
                put("url", url)
                put("title", cleanTitle)
                put("visited_at", now)
                if (bytes != null) put("favicon", bytes)
            }
            db.insert("history", null, values)
            db.execSQL(
                "DELETE FROM history WHERE id NOT IN " +
                    "(SELECT id FROM history ORDER BY visited_at DESC LIMIT 1000)"
            )
        }

    suspend fun recent(context: Context, limit: Int = 8): List<HistoryEntry> =
        withContext(Dispatchers.IO) {
            val db = BrowserDatabase.get(context).readableDatabase
            val sql = """
                SELECT h.id, h.url, h.title, h.visited_at, h.favicon
                FROM history h
                JOIN (SELECT url, MAX(visited_at) AS m FROM history GROUP BY url) x
                  ON h.url = x.url AND h.visited_at = x.m
                GROUP BY h.url
                ORDER BY h.visited_at DESC
                LIMIT ?
            """.trimIndent()
            db.rawQuery(sql, arrayOf(limit.toString())).use { c ->
                buildList { while (c.moveToNext()) add(c.toHistory()) }
            }
        }

    suspend fun all(context: Context, limit: Int = 500): List<HistoryEntry> =
        withContext(Dispatchers.IO) {
            val db = BrowserDatabase.get(context).readableDatabase
            db.rawQuery(
                "SELECT id, url, title, visited_at, favicon FROM history " +
                    "ORDER BY visited_at DESC LIMIT ?",
                arrayOf(limit.toString())
            ).use { c ->
                buildList { while (c.moveToNext()) add(c.toHistory()) }
            }
        }

    suspend fun delete(context: Context, id: Long) = withContext(Dispatchers.IO) {
        BrowserDatabase.get(context).writableDatabase.delete("history", "id = ?", arrayOf(id.toString()))
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        BrowserDatabase.get(context).writableDatabase.delete("history", null, null)
    }

    private fun Cursor.toHistory(): HistoryEntry = HistoryEntry(
        id = getLong(0),
        url = getString(1) ?: "",
        title = getString(2) ?: getString(1) ?: "",
        visitedAt = getLong(3),
        favicon = getBlob(4)
    )
}

object BookmarkRepository {

    suspend fun all(context: Context): List<Bookmark> = withContext(Dispatchers.IO) {
        val db = BrowserDatabase.get(context).readableDatabase
        db.rawQuery(
            "SELECT id, url, title, created_at FROM bookmarks ORDER BY created_at DESC",
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Bookmark(
                            id = c.getLong(0),
                            url = c.getString(1) ?: "",
                            title = c.getString(2) ?: c.getString(1) ?: "",
                            createdAt = c.getLong(3)
                        )
                    )
                }
            }
        }
    }

    suspend fun add(context: Context, url: String, title: String): Long =
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put("url", url)
                put("title", title.trim().ifBlank { url })
                put("created_at", System.currentTimeMillis())
            }
            BrowserDatabase.get(context).writableDatabase
                .insertWithOnConflict("bookmarks", null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
        }

    suspend fun removeByUrl(context: Context, url: String) = withContext(Dispatchers.IO) {
        BrowserDatabase.get(context).writableDatabase.delete("bookmarks", "url = ?", arrayOf(url))
    }

    suspend fun delete(context: Context, id: Long) = withContext(Dispatchers.IO) {
        BrowserDatabase.get(context).writableDatabase.delete("bookmarks", "id = ?", arrayOf(id.toString()))
    }

    suspend fun exists(context: Context, url: String): Boolean = withContext(Dispatchers.IO) {
        val db = BrowserDatabase.get(context).readableDatabase
        db.rawQuery("SELECT 1 FROM bookmarks WHERE url = ? LIMIT 1", arrayOf(url)).use { it.moveToFirst() }
    }
}

object ShortcutRepository {

    private data class DefaultShortcut(val title: String, val url: String, val accent: Int)

    private val defaults = listOf(
        DefaultShortcut("YouTube", "https://m.youtube.com", Color.rgb(255, 0, 51)),
        DefaultShortcut("Google", "https://www.google.com", Color.rgb(66, 133, 244)),
        DefaultShortcut("Netflix", "https://www.netflix.com", Color.rgb(229, 9, 20)),
        DefaultShortcut("Disney+", "https://www.disneyplus.com", Color.rgb(17, 60, 207)),
        DefaultShortcut("Amazon", "https://www.amazon.com", Color.rgb(255, 153, 0))
    )

    suspend fun ensureSeeded(context: Context) = withContext(Dispatchers.IO) {
        if (AppSettings.shortcutsSeeded) return@withContext
        val db = BrowserDatabase.get(context).writableDatabase
        db.beginTransaction()
        try {
            defaults.forEachIndexed { index, item ->
                val values = ContentValues().apply {
                    put("url", item.url)
                    put("title", item.title)
                    put("position", index)
                    put("accent", item.accent)
                }
                db.insertWithOnConflict(
                    "shortcuts", null, values,
                    android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        AppSettings.shortcutsSeeded = true
    }

    suspend fun all(context: Context): List<Shortcut> = withContext(Dispatchers.IO) {
        val db = BrowserDatabase.get(context).readableDatabase
        db.rawQuery(
            "SELECT id, title, url, position, accent FROM shortcuts ORDER BY position ASC, id ASC",
            null
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Shortcut(
                            id = c.getLong(0),
                            title = c.getString(1) ?: "",
                            url = c.getString(2) ?: "",
                            position = c.getInt(3),
                            accent = c.getInt(4)
                        )
                    )
                }
            }
        }
    }

    suspend fun add(context: Context, url: String, title: String, accent: Int): Long =
        withContext(Dispatchers.IO) {
            val db = BrowserDatabase.get(context).writableDatabase
            val position = db.rawQuery("SELECT COALESCE(MAX(position), -1) + 1 FROM shortcuts", null)
                .use { if (it.moveToFirst()) it.getInt(0) else 0 }
            val values = ContentValues().apply {
                put("url", url)
                put("title", title.trim().ifBlank { url })
                put("position", position)
                put("accent", accent)
            }
            db.insertWithOnConflict(
                "shortcuts", null, values,
                android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
            )
        }

    suspend fun remove(context: Context, id: Long) = withContext(Dispatchers.IO) {
        BrowserDatabase.get(context).writableDatabase.delete("shortcuts", "id = ?", arrayOf(id.toString()))
    }

    /** Swaps this shortcut with its neighbour. Returns true when the order changed. */
    suspend fun move(context: Context, id: Long, delta: Int): Boolean = withContext(Dispatchers.IO) {
        val db = BrowserDatabase.get(context).writableDatabase
        val items = mutableListOf<Pair<Long, Int>>()
        db.rawQuery("SELECT id, position FROM shortcuts ORDER BY position ASC, id ASC", null).use { c ->
            while (c.moveToNext()) items.add(c.getLong(0) to c.getInt(1))
        }
        val index = items.indexOfFirst { it.first == id }
        if (index < 0) return@withContext false
        val target = index + delta
        if (target < 0 || target >= items.size) return@withContext false

        db.beginTransaction()
        try {
            val a = items[index]
            val b = items[target]
            db.execSQL("UPDATE shortcuts SET position = ? WHERE id = ?", arrayOf(b.second, a.first))
            db.execSQL("UPDATE shortcuts SET position = ? WHERE id = ?", arrayOf(a.second, b.first))
            // Positions may be equal after manual edits; re-normalise below.
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        true
    }

    fun accentFor(host: String): Int {
        val palette = intArrayOf(
            Color.rgb(124, 92, 255),
            Color.rgb(59, 130, 246),
            Color.rgb(34, 211, 238),
            Color.rgb(236, 72, 153),
            Color.rgb(245, 158, 11),
            Color.rgb(74, 222, 128)
        )
        return palette[(host.hashCode() and Int.MAX_VALUE) % palette.size]
    }
}
