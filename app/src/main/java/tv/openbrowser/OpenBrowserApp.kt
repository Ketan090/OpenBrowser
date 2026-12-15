package tv.openbrowser

import android.app.Application
import android.webkit.WebView
import tv.openbrowser.core.AppSettings
import tv.openbrowser.core.Palette
import tv.openbrowser.core.Palettes
import tv.openbrowser.core.SiteSettings

/**
 * Deliberately tiny application class. Nothing heavy is initialised at startup:
 * no WebView is created, no database is opened and no network call is made until
 * an activity actually needs it. This keeps cold start fast on low-end TVs.
 */
class OpenBrowserApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppSettings.init(this)
        SiteSettings.init(this)
        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
    }

    companion object {
        lateinit var instance: OpenBrowserApp
            private set

        val palette: Palette
            get() {
                val base = Palettes.of(AppSettings.theme)
                val accent = Palettes.accent(AppSettings.accentIndex)
                val wallpaper = Palettes.wallpaper(AppSettings.wallpaperIndex)
                var result = base
                if (accent != null) {
                    result = result.copy(accent = accent[0], accent2 = accent[1])
                }
                if (wallpaper != null) {
                    result = result.copy(
                        bgTop = Palettes.tint(result.bgTop, wallpaper[0], 0.20f),
                        bgBottom = Palettes.tint(result.bgBottom, wallpaper[1], 0.20f),
                        glowViolet = Palettes.tint(result.bgTop, wallpaper[0], 0.30f),
                        glowBlue = Palettes.tint(result.bgBottom, wallpaper[1], 0.30f)
                    )
                }
                return result
            }
    }
}
