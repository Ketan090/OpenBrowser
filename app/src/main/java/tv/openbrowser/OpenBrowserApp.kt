package tv.openbrowser

import android.app.Application
import android.webkit.WebView
import tv.openbrowser.core.AppSettings
import tv.openbrowser.core.Palette
import tv.openbrowser.core.Palettes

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
        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
    }

    companion object {
        lateinit var instance: OpenBrowserApp
            private set

        val palette: Palette
            get() = Palettes.of(AppSettings.theme)
    }
}
