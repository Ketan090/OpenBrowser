package tv.openbrowser.core

import android.net.Uri
import java.net.URLEncoder

enum class SearchEngine(val key: String, val label: String, val queryUrl: String) {
    GOOGLE("google", "Google", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BING("bing", "Bing", "https://www.bing.com/search?q=%s"),
    BRAVE("brave", "Brave Search", "https://search.brave.com/search?q=%s"),
    STARTPAGE("startpage", "Startpage", "https://www.startpage.com/sp/search?query=%s"),
    CUSTOM("custom", "Custom", "");

    fun searchUrl(query: String): String {
        val template = if (this == CUSTOM) AppSettings.customSearchUrl else queryUrl
        val safe = template.takeIf { it.contains("%s") } ?: GOOGLE.queryUrl
        return safe.replace("%s", URLEncoder.encode(query, "UTF-8"))
    }

    companion object {
        fun fromKey(key: String?): SearchEngine =
            entries.firstOrNull { it.key == key } ?: GOOGLE
    }
}

/**
 * URL parsing and normalisation. Kept free of Android WebView types so it can be
 * unit tested and reused by the home screen and the browser.
 */
object Urls {

    private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
    private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?$")
    private val HOST_LIKE = Regex(
        "^([a-zA-Z0-9](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}(:\\d+)?([/?#].*)?$"
    )
    private val LOCALHOST = Regex("^(localhost|127\\.0\\.0\\.1|\\[::1\\])(:\\d+)?([/?#].*)?$", RegexOption.IGNORE_CASE)

    fun resolve(input: String, engine: SearchEngine = AppSettings.searchEngine): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        if (SCHEME.containsMatchIn(text)) {
            val scheme = text.substringBefore(':').lowercase()
            return when (scheme) {
                "http", "https", "file", "about", "data" -> text
                else -> engine.searchUrl(text)
            }
        }
        if (text.any { it.isWhitespace() }) return engine.searchUrl(text)
        if (LOCALHOST.matches(text) || IPV4.matches(text)) {
            return "http://$text"
        }
        if (HOST_LIKE.matches(text)) {
            val secure = if (AppSettings.httpsFirst) "https" else "http"
            return "$secure://$text"
        }
        return engine.searchUrl(text)
    }

    /** True when the input can be treated as a website address. */
    fun looksLikeAddress(input: String): Boolean {
        val text = input.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return false
        if (SCHEME.containsMatchIn(text)) return true
        return HOST_LIKE.matches(text) || IPV4.matches(text) || LOCALHOST.matches(text)
    }

    fun host(url: String): String {
        return try {
            Uri.parse(url).host?.removePrefix("www.") ?: url.substringAfter("://").substringBefore('/')
        } catch (e: Exception) {
            url
        }
    }

    fun displayUrl(url: String): String {
        if (url.startsWith("about:")) return "Openbrowser"
        return try {
            val uri = Uri.parse(url)
            val host = uri.host ?: return url
            val path = uri.path?.takeIf { it.isNotEmpty() && it != "/" } ?: ""
            val query = uri.query?.let { "?$it" } ?: ""
            host.removePrefix("www.") + path + query
        } catch (e: Exception) {
            url
        }
    }

    fun origin(url: String): String {
        return try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme ?: "https"
            val host = uri.host ?: return url
            "$scheme://$host"
        } catch (e: Exception) {
            url
        }
    }

    fun isHttps(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

    fun isInternal(url: String): Boolean =
        url.startsWith("about:") || url.startsWith("data:") || url.startsWith("file:")

    /** Local and private-network hosts must not be silently upgraded to HTTPS. */
    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || h == "::1" || h.startsWith("127.")) return true
        if (h.endsWith(".local")) return true
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() != null }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            if (a == 10 || a == 192 && b == 168 || a == 172 && b in 16..31) return true
        }
        return false
    }

    /** Attempts a secure upgrade for scheme-less hosts only; never rewrites user-typed http. */
    fun httpsFirstUrl(url: String): String {
        if (!AppSettings.httpsFirst) return url
        if (!url.startsWith("http://", ignoreCase = true)) return url
        val host = host(url)
        if (isPrivateHost(host)) return url
        return "https://" + url.substring("http://".length)
    }
}
