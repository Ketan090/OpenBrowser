package tv.openbrowser.downloads

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tv.openbrowser.BuildConfig
import tv.openbrowser.core.AppSettings
import java.io.File

data class DownloadItem(
    val id: Long,
    val title: String,
    val status: Int,
    val bytes: Long,
    val total: Long,
    val localUri: String?,
    val mime: String?,
    val url: String?,
    val lastModified: Long,
    val reason: Int
) {
    val isActive: Boolean
        get() = status == DownloadManager.STATUS_PENDING ||
            status == DownloadManager.STATUS_RUNNING ||
            status == DownloadManager.STATUS_PAUSED

    val isSuccessful: Boolean
        get() = status == DownloadManager.STATUS_SUCCESSFUL

    val isFailed: Boolean
        get() = status == DownloadManager.STATUS_FAILED

    val progress: Int
        get() = if (total > 0) ((bytes * 100) / total).toInt().coerceIn(0, 100) else 0
}

/** Only ids enqueued by Openbrowser are shown, never other apps' downloads. */
object DownloadStore {
    fun ids(context: Context): Set<Long> {
        val raw = AppSettings.downloadIds
        if (raw.isBlank()) return emptySet()
        return raw.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
    }

    fun add(context: Context, id: Long) {
        val current = ids(context).toMutableSet()
        current.add(id)
        AppSettings.downloadIds = current.joinToString(",")
    }

    fun remove(context: Context, id: Long) {
        val current = ids(context).toMutableSet()
        current.remove(id)
        AppSettings.downloadIds = current.joinToString(",")
    }

    fun replace(context: Context, ids: Collection<Long>) {
        AppSettings.downloadIds = ids.joinToString(",")
    }
}

object DownloadsRepository {

    private fun manager(context: Context): DownloadManager =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    fun enqueue(
        context: Context,
        url: String,
        mimeType: String?,
        contentDisposition: String?,
        userAgent: String?,
        referer: String?
    ): Long? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        return try {
            val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val fileName = sanitizeFileName(guessed)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(fileName)
                setDescription("Openbrowser")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(false)
                if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                if (!referer.isNullOrBlank()) addRequestHeader("Referer", referer)
                val cookie = CookieManager.getInstance().getCookie(url)
                if (!cookie.isNullOrBlank()) addRequestHeader("Cookie", cookie)
            }
            if (Build.VERSION.SDK_INT < 29) {
                @Suppress("DEPRECATION")
                request.allowScanningByMediaScanner()
            }
            val id = manager(context).enqueue(request)
            DownloadStore.add(context, id)
            id
        } catch (e: Exception) {
            null
        }
    }

    suspend fun query(context: Context): List<DownloadItem> = withContext(Dispatchers.IO) {
        val ids = DownloadStore.ids(context)
        if (ids.isEmpty()) return@withContext emptyList()
        val items = mutableListOf<DownloadItem>()
        try {
            manager(context).query(DownloadManager.Query().setFilterById(*ids.toLongArray())).use { c ->
                while (c.moveToNext()) {
                    items.add(
                        DownloadItem(
                            id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)),
                            title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE))
                                ?: "Download",
                            status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                            bytes = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                            total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                            localUri = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)),
                            mime = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)),
                            url = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)),
                            lastModified = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP)),
                            reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // DownloadManager may have purged records; fall through with what we have.
        }
        val foundIds = items.map { it.id }.toSet()
        val stale = ids - foundIds
        if (stale.isNotEmpty()) {
            DownloadStore.replace(context, foundIds)
        }
        items.sortedByDescending { it.lastModified }
    }

    fun cancel(context: Context, id: Long) {
        try {
            manager(context).remove(id)
        } catch (ignored: Exception) {
        }
        DownloadStore.remove(context, id)
    }

    fun remove(context: Context, id: Long) {
        cancel(context, id)
    }

    fun retry(context: Context, item: DownloadItem): Long? {
        val url = item.url ?: return null
        cancel(context, item.id)
        return enqueue(context, url, item.mime, null, null, null)
    }

    fun open(context: Context, item: DownloadItem): Boolean {
        val uri = resolveOpenUri(context, item) ?: return false
        val mime = item.mime?.takeIf { it.isNotBlank() }
            ?: context.contentResolver.getType(uri)
            ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun resolveOpenUri(context: Context, item: DownloadItem): Uri? {
        return try {
            manager(context).getUriForDownloadedFile(item.id)
        } catch (e: Exception) {
            null
        } ?: item.localUri?.let { raw ->
            if (raw.startsWith("file://")) {
                try {
                    val file = File(Uri.parse(raw).path ?: return null)
                    if (!file.exists()) return null
                    FileProvider.getUriForFile(
                        context,
                        "${BuildConfig.APPLICATION_ID}.files",
                        file
                    )
                } catch (e: Exception) {
                    null
                }
            } else {
                Uri.parse(raw)
            }
        }
    }

    fun clearFinished(context: Context) {
        val ids = DownloadStore.ids(context).toMutableSet()
        try {
            manager(context).query(DownloadManager.Query()).use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID))
                    if (id !in ids) continue
                    val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    if (status == DownloadManager.STATUS_SUCCESSFUL || status == DownloadManager.STATUS_FAILED) {
                        manager(context).remove(id)
                        ids.remove(id)
                    }
                }
            }
        } catch (ignored: Exception) {
        }
        DownloadStore.replace(context, ids)
    }

    private fun sanitizeFileName(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return cleaned.ifBlank { "download_${System.currentTimeMillis()}" }
            .take(120)
    }
}
