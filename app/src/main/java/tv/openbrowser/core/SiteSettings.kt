package tv.openbrowser.core

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Per-host overrides. Kept tiny: a host either has an explicit value or falls
 * back to the global setting, so a fresh site never inherits another site's
 * choice by accident.
 */
object SiteSettings {

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("openbrowser_sites", Context.MODE_PRIVATE)
    }

    private fun key(kind: String, host: String) = "$kind:$host"

    fun desktop(host: String): Boolean? =
        if (prefs.contains(key("desktop", host))) prefs.getBoolean(key("desktop", host), false) else null

    fun setDesktop(host: String, value: Boolean) = prefs.edit { putBoolean(key("desktop", host), value) }

    fun clearDesktop(host: String) = prefs.edit { remove(key("desktop", host)) }

    fun zoom(host: String): Int? =
        if (prefs.contains(key("zoom", host))) prefs.getInt(key("zoom", host), 100).coerceIn(50, 200) else null

    fun setZoom(host: String, value: Int) = prefs.edit { putInt(key("zoom", host), value.coerceIn(50, 200)) }

    fun clearZoom(host: String) = prefs.edit { remove(key("zoom", host)) }

    fun clear(host: String) = prefs.edit {
        remove(key("desktop", host))
        remove(key("zoom", host))
    }
}
