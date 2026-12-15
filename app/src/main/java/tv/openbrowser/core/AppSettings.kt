package tv.openbrowser.core

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Single source of truth for user preferences. Backed by SharedPreferences so
 * startup never touches disk beyond a small XML file. All reads are cheap and
 * cached by the framework after the first access.
 */
object AppSettings {

    private const val FILE = "openbrowser_settings"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    private fun p(): SharedPreferences = prefs

    var searchEngine: SearchEngine
        get() = SearchEngine.fromKey(p().getString("search_engine", null))
        set(value) = p().edit { putString("search_engine", value.key) }

    /** Template for SearchEngine.CUSTOM; %s is replaced with the escaped query. */
    var customSearchUrl: String
        get() = p().getString("custom_search_url", "") ?: ""
        set(value) = p().edit { putString("custom_search_url", value) }

    /** 0 keeps the theme accent, 1..5 select an explicit accent pair. */
    var accentIndex: Int
        get() = p().getInt("accent_index", 0).coerceIn(0, 5)
        set(value) = p().edit { putInt("accent_index", value.coerceIn(0, 5)) }

    /** 0..4 select a home/browser background tint. */
    var wallpaperIndex: Int
        get() = p().getInt("wallpaper_index", 0).coerceIn(0, 4)
        set(value) = p().edit { putInt("wallpaper_index", value.coerceIn(0, 4)) }

    /** Empty string means the built-in start page. */
    var homepage: String
        get() = p().getString("homepage", "") ?: ""
        set(value) = p().edit { putString("homepage", value) }

    var theme: ThemeMode
        get() = ThemeMode.fromKey(p().getString("theme", null))
        set(value) = p().edit { putString("theme", value.key) }

    var desktopByDefault: Boolean
        get() = p().getBoolean("desktop_default", false)
        set(value) = p().edit { putBoolean("desktop_default", value) }

    /** 100 = 100% text zoom. */
    var defaultZoom: Int
        get() = p().getInt("default_zoom", 100).coerceIn(50, 200)
        set(value) = p().edit { putInt("default_zoom", value.coerceIn(50, 200)) }

    var blockTrackers: Boolean
        get() = p().getBoolean("block_trackers", true)
        set(value) = p().edit { putBoolean("block_trackers", value) }

    var httpsFirst: Boolean
        get() = p().getBoolean("https_first", true)
        set(value) = p().edit { putBoolean("https_first", value) }

    var blockPopups: Boolean
        get() = p().getBoolean("block_popups", true)
        set(value) = p().edit { putBoolean("block_popups", value) }

    var saveHistory: Boolean
        get() = p().getBoolean("save_history", true)
        set(value) = p().edit { putBoolean("save_history", value) }

    var voiceSearch: Boolean
        get() = p().getBoolean("voice_search", true)
        set(value) = p().edit { putBoolean("voice_search", value) }

    /** Hide the browser's own toolbar and the system bars for a full-page view. */
    var fullscreen: Boolean
        get() = p().getBoolean("fullscreen", false)
        set(value) = p().edit { putBoolean("fullscreen", value) }

    /** Hide sticky site headers/nav bars until the pointer reaches the top. */
    var hideSiteHeaders: Boolean
        get() = p().getBoolean("hide_site_headers", false)
        set(value) = p().edit { putBoolean("hide_site_headers", value) }

    var shortcutsSeeded: Boolean
        get() = p().getBoolean("shortcuts_seeded", false)
        set(value) = p().edit { putBoolean("shortcuts_seeded", value) }

    var sessionJson: String
        get() = p().getString("session_json", "") ?: ""
        set(value) = p().edit { putString("session_json", value) }

    var sessionActive: Int
        get() = p().getInt("session_active", 0)
        set(value) = p().edit { putInt("session_active", value) }

    var closedTabsJson: String
        get() = p().getString("closed_tabs_json", "") ?: ""
        set(value) = p().edit { putString("closed_tabs_json", value) }

    /** DownloadManager ids that belong to Openbrowser (not other apps). */
    var downloadIds: String
        get() = p().getString("download_ids", "") ?: ""
        set(value) = p().edit { putString("download_ids", value) }

    var lastSeenVersion: Int
        get() = p().getInt("last_version", 0)
        set(value) = p().edit { putInt("last_version", value) }
}
