package tv.openbrowser.settings

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.KeyEvent
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import tv.openbrowser.BuildConfig
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R
import tv.openbrowser.browser.BrowserActivity
import tv.openbrowser.core.AppSettings
import tv.openbrowser.core.SearchEngine
import tv.openbrowser.core.ThemeMode
import tv.openbrowser.core.Urls
import tv.openbrowser.data.HistoryRepository
import tv.openbrowser.library.LibraryActivity
import tv.openbrowser.ui.BaseActivity
import tv.openbrowser.ui.Dialogs
import tv.openbrowser.ui.FocusCardView
import tv.openbrowser.ui.GradientBackgroundView
import tv.openbrowser.ui.KeyboardOverlay
import tv.openbrowser.ui.NavSection
import tv.openbrowser.ui.SidebarView
import tv.openbrowser.ui.ToggleView
import tv.openbrowser.ui.dp
import tv.openbrowser.ui.dpf
import tv.openbrowser.ui.toast
import java.io.File

class SettingsActivity : BaseActivity() {

    private lateinit var background: GradientBackgroundView
    private lateinit var sidebar: SidebarView
    private lateinit var content: LinearLayout
    private lateinit var scroll: ScrollView
    private val rows = mutableListOf<FocusCardView>()
    private lateinit var keyboard: KeyboardOverlay
    private lateinit var firstRow: View

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var appliedTheme: ThemeMode = ThemeMode.MIDNIGHT
    private var clearing = false
    /** True while the keyboard is collecting a custom search URL, not the homepage. */
    private var typingEngine = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        appliedTheme = AppSettings.theme

        background = findViewById(R.id.background)
        sidebar = findViewById(R.id.sidebar)
        content = findViewById(R.id.settings_content)
        scroll = findViewById(R.id.settings_scroll)
        val palette = OpenBrowserApp.palette
        background.applyPalette(palette)
        sidebar.applyPalette(palette)
        sidebar.setSelected(NavSection.SETTINGS)
        sidebar.onSelect = ::onSidebarSelected
        findViewById<TextView>(R.id.settings_version).apply {
            text = getString(R.string.setting_version, BuildConfig.VERSION_NAME)
            setTextColor(palette.muted)
        }

        keyboard = KeyboardOverlay(this)
        keyboard.onSubmit = ::onKeyboardValue
        keyboard.onDismiss = {
            typingEngine = false
            firstRow.requestFocus()
        }

        buildRows()
        window.decorView.post {
            (firstRow as? FocusCardView)?.requestFocus()
        }
    }

    override fun onResume() {
        super.onResume()
        if (AppSettings.theme != appliedTheme) {
            recreate()
            return
        }
        rebuildValues()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun onSidebarSelected(section: NavSection) {
        when (section) {
            NavSection.HOME -> finish()
            NavSection.BOOKMARKS -> LibraryActivity.start(this, LibraryActivity.SECTION_BOOKMARKS)
            NavSection.HISTORY -> LibraryActivity.start(this, LibraryActivity.SECTION_HISTORY)
            NavSection.DOWNLOADS -> LibraryActivity.start(this, LibraryActivity.SECTION_DOWNLOADS)
            NavSection.INCOGNITO -> BrowserActivity.start(this, null, incognito = true)
            NavSection.SETTINGS -> scroll.post { (firstRow as? FocusCardView)?.requestFocus() }
        }
    }

    private fun buildRows() {
        content.removeAllViews()
        rows.clear()
        addSection(R.string.settings_general)

        firstRow = addRow(
            title = getString(R.string.setting_search_engine),
            subtitle = null,
            value = AppSettings.searchEngine.label,
            chevron = true,
            tag = TAG_ENGINE
        ) { chooseSearchEngine() }

        addRow(
            title = getString(R.string.setting_homepage),
            subtitle = null,
            value = homepageLabel(),
            chevron = true,
            tag = TAG_HOMEPAGE
        ) { chooseHomepage() }

        addRow(
            title = getString(R.string.setting_theme),
            subtitle = null,
            value = themeLabel(AppSettings.theme),
            chevron = true,
            tag = TAG_THEME
        ) { chooseTheme() }

        addToggle(
            title = getString(R.string.setting_desktop_mode),
            checked = AppSettings.desktopByDefault,
            tag = TAG_DESKTOP
        ) { AppSettings.desktopByDefault = it }

        addRow(
            title = getString(R.string.setting_zoom),
            subtitle = null,
            value = getString(R.string.zoom_value, AppSettings.defaultZoom),
            chevron = true,
            tag = TAG_ZOOM
        ) { chooseZoom() }

        addToggle(
            title = getString(R.string.setting_voice),
            checked = AppSettings.voiceSearch,
            tag = TAG_VOICE
        ) { AppSettings.voiceSearch = it }

        addSection(R.string.settings_display)

        addRow(
            title = getString(R.string.setting_accent),
            subtitle = null,
            value = accentLabel(),
            chevron = true,
            tag = TAG_ACCENT
        ) { chooseAccent() }

        addRow(
            title = getString(R.string.setting_wallpaper),
            subtitle = null,
            value = wallpaperLabel(),
            chevron = true,
            tag = TAG_WALLPAPER
        ) { chooseWallpaper() }

        addToggle(
            title = getString(R.string.setting_fullscreen),
            checked = AppSettings.fullscreen,
            tag = TAG_FULLSCREEN
        ) { AppSettings.fullscreen = it }

        addToggle(
            title = getString(R.string.setting_hide_headers),
            checked = AppSettings.hideSiteHeaders,
            tag = TAG_HIDE_HEADERS
        ) { AppSettings.hideSiteHeaders = it }

        addSection(R.string.settings_privacy)

        addToggle(
            title = getString(R.string.setting_block_trackers),
            checked = AppSettings.blockTrackers,
            tag = TAG_TRACKERS
        ) { AppSettings.blockTrackers = it }

        addToggle(
            title = getString(R.string.setting_https_first),
            checked = AppSettings.httpsFirst,
            tag = TAG_HTTPS
        ) { AppSettings.httpsFirst = it }

        addToggle(
            title = getString(R.string.setting_block_popups),
            checked = AppSettings.blockPopups,
            tag = TAG_POPUPS
        ) { AppSettings.blockPopups = it }

        addToggle(
            title = getString(R.string.setting_save_history),
            checked = AppSettings.saveHistory,
            tag = TAG_HISTORY
        ) { AppSettings.saveHistory = it }

        addSection(R.string.settings_data)

        addRow(
            title = getString(R.string.setting_clear_data),
            subtitle = null,
            value = "",
            chevron = true,
            tag = TAG_CLEAR
        ) { chooseClearData() }

        addRow(
            title = getString(R.string.setting_download_location),
            subtitle = getString(R.string.download_location),
            value = "",
            chevron = true,
            tag = TAG_DOWNLOADS
        ) { LibraryActivity.start(this, LibraryActivity.SECTION_DOWNLOADS) }

        addSection(R.string.settings_about)

        addRow(
            title = getString(R.string.setting_about),
            subtitle = null,
            value = "",
            chevron = true,
            tag = TAG_ABOUT
        ) { showAbout() }

        addRow(
            title = getString(R.string.setting_licenses),
            subtitle = null,
            value = "",
            chevron = true,
            tag = TAG_LICENSES
        ) { LicensesActivity.start(this) }

        addRow(
            title = getString(R.string.setting_source),
            subtitle = getString(R.string.source_url),
            value = "",
            chevron = true,
            tag = TAG_SOURCE
        ) { BrowserActivity.start(this, getString(R.string.source_url), incognito = false) }
    }

    private fun addSection(titleRes: Int) {
        val palette = OpenBrowserApp.palette
        val header = TextView(this).apply {
            text = getString(titleRes).uppercase()
            setTextColor(palette.dim)
            textSize = 10f
            letterSpacing = 0.14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(dp(4), dp(14), 0, dp(8))
        }
        content.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun addRow(
        title: String,
        subtitle: String?,
        value: String,
        chevron: Boolean,
        tag: String,
        onClick: () -> Unit
    ): View {
        val palette = OpenBrowserApp.palette
        val row = FocusCardView(this).apply {
            this.tag = tag
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(62)
            ).apply { bottomMargin = dp(6) }
            cornerRadiusPx = dpf(14f)
            fillColor = palette.surface
            focusedFillColor = palette.surfaceFocused
            strokeColor = palette.stroke
            animateScale = false
            contentDescription = title
        }
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(14), 0)
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        texts.addView(TextView(this).apply {
            text = title
            setTextColor(palette.text)
            textSize = 14f
        })
        if (!subtitle.isNullOrBlank()) {
            texts.addView(TextView(this).apply {
                text = subtitle
                setTextColor(palette.dim)
                textSize = 10f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dp(2), 0, 0)
            })
        }
        holder.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val valueView = TextView(this).apply {
            text = value
            setTextColor(palette.muted)
            textSize = 12f
            gravity = Gravity.END
            maxWidth = dp(230)
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        valueView.tag = "value"
        holder.addView(valueView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(10) })

        if (chevron) {
            holder.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_chevron_right)
                setColorFilter(palette.dim)
                contentDescription = null
            }, LinearLayout.LayoutParams(dp(16), dp(16)))
        }
        row.addView(holder, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        row.setOnClickListener { onClick() }
        content.addView(row)
        rows += row
        return row
    }

    private fun addToggle(title: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
        val palette = OpenBrowserApp.palette
        val row = FocusCardView(this).apply {
            this.tag = tag
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(58)
            ).apply { bottomMargin = dp(6) }
            cornerRadiusPx = dpf(14f)
            fillColor = palette.surface
            focusedFillColor = palette.surfaceFocused
            strokeColor = palette.stroke
            animateScale = false
            contentDescription = title
        }
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        holder.addView(TextView(this).apply {
            text = title
            setTextColor(palette.text)
            textSize = 14f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val toggle = ToggleView(this).apply {
            setChecked(checked, animate = false)
            isFocusable = false
        }
        toggle.tag = "toggle"
        holder.addView(toggle, LinearLayout.LayoutParams(dp(46), dp(26)))
        row.addView(holder, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        row.setOnClickListener {
            val next = !toggle.checked
            toggle.setChecked(next, animate = true)
            onChange(next)
            toast(getString(R.string.settings_saved))
        }
        content.addView(row)
        rows += row
    }

    // Android's focus finder jumps to the sidebar when it runs out of rows at
    // either end of the list. Step through the rows explicitly instead, and
    // keep the focused row scrolled into view.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && rows.isNotEmpty()) {
            val index = rows.indexOf(currentFocus)
            if (index >= 0) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        val next = rows.getOrNull(index + 1)
                        if (next != null) {
                            focusRow(next)
                        }
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (index > 0) focusRow(rows[index - 1])
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun focusRow(row: View) {
        row.requestFocus()
        scroll.post {
            val top = (row.top - dp(24)).coerceAtLeast(0)
            scroll.smoothScrollTo(0, top)
        }
    }

    private fun rebuildValues() {
        setValue(TAG_ENGINE, AppSettings.searchEngine.label)
        setValue(TAG_HOMEPAGE, homepageLabel())
        setValue(TAG_THEME, themeLabel(AppSettings.theme))
        setValue(TAG_ZOOM, getString(R.string.zoom_value, AppSettings.defaultZoom))
        syncToggle(TAG_DESKTOP, AppSettings.desktopByDefault)
        syncToggle(TAG_VOICE, AppSettings.voiceSearch)
        syncToggle(TAG_FULLSCREEN, AppSettings.fullscreen)
        syncToggle(TAG_HIDE_HEADERS, AppSettings.hideSiteHeaders)
        syncToggle(TAG_TRACKERS, AppSettings.blockTrackers)
        syncToggle(TAG_HTTPS, AppSettings.httpsFirst)
        syncToggle(TAG_POPUPS, AppSettings.blockPopups)
        syncToggle(TAG_HISTORY, AppSettings.saveHistory)
    }

    private fun setValue(tag: String, value: String) {
        val row = content.findViewWithTag<FocusCardView>(tag) ?: return
        val holder = row.getChildAt(0) as? LinearLayout ?: return
        holder.findViewWithTag<TextView>("value")?.text = value
    }

    private fun syncToggle(tag: String, checked: Boolean) {
        val row = content.findViewWithTag<FocusCardView>(tag) ?: return
        val holder = row.getChildAt(0) as? LinearLayout ?: return
        holder.findViewWithTag<ToggleView>("toggle")?.setChecked(checked, animate = false)
    }

    private fun homepageLabel(): String =
        if (AppSettings.homepage.isBlank()) getString(R.string.homepage_start)
        else Urls.displayUrl(AppSettings.homepage)

    private fun themeLabel(mode: ThemeMode): String = when (mode) {
        ThemeMode.LIGHT -> getString(R.string.theme_light)
        ThemeMode.MIDNIGHT -> getString(R.string.theme_midnight)
        ThemeMode.AURORA -> getString(R.string.theme_aurora)
        ThemeMode.AMOLED -> getString(R.string.theme_amoled)
    }

    private fun chooseSearchEngine() {
        val engines = SearchEngine.entries
        Dialogs.singleChoice(
            this,
            getString(R.string.setting_search_engine),
            engines.map { it.label },
            engines.indexOf(AppSettings.searchEngine)
        ) { index ->
            val engine = engines[index]
            if (engine == SearchEngine.CUSTOM) {
                typingEngine = true
                keyboard.show(
                    AppSettings.customSearchUrl,
                    getString(R.string.custom_search_title),
                    getString(R.string.save)
                )
            } else {
                AppSettings.searchEngine = engine
                setValue(TAG_ENGINE, engine.label)
                toast(getString(R.string.settings_saved))
            }
        }
    }

    private fun onEngineTyped(value: String) {
        val url = value.trim()
        if (!url.contains("%s") || !Urls.looksLikeAddress(url.substringBefore("%s"))) {
            toast(getString(R.string.search_url_invalid))
            return
        }
        AppSettings.customSearchUrl = url
        AppSettings.searchEngine = SearchEngine.CUSTOM
        setValue(TAG_ENGINE, SearchEngine.CUSTOM.label)
        toast(getString(R.string.settings_saved))
    }


    private fun chooseHomepage() {
        Dialogs.options(
            this,
            getString(R.string.setting_homepage),
            listOf(getString(R.string.homepage_start), getString(R.string.homepage_custom))
        ) { index ->
            if (index == 0) {
                AppSettings.homepage = ""
                setValue(TAG_HOMEPAGE, homepageLabel())
                toast(getString(R.string.settings_saved))
            } else {
                keyboard.show(
                    AppSettings.homepage,
                    getString(R.string.homepage_custom),
                    getString(R.string.save)
                )
            }
        }
    }

    private fun onKeyboardValue(value: String) {
        if (typingEngine) {
            typingEngine = false
            onEngineTyped(value)
        } else {
            onHomepageTyped(value)
        }
    }

    private fun onHomepageTyped(value: String) {
        if (!Urls.looksLikeAddress(value)) {
            toast(getString(R.string.homepage_invalid))
            return
        }
        val url = Urls.resolve(value) ?: return
        AppSettings.homepage = url
        setValue(TAG_HOMEPAGE, homepageLabel())
        toast(getString(R.string.settings_saved))
    }

    private fun accentLabel(): String = listOf(
        getString(R.string.accent_theme),
        getString(R.string.accent_blue),
        getString(R.string.accent_teal),
        getString(R.string.accent_rose),
        getString(R.string.accent_amber),
        getString(R.string.accent_green)
    )[AppSettings.accentIndex]

    private fun wallpaperLabel(): String = listOf(
        getString(R.string.wallpaper_none),
        getString(R.string.wallpaper_blush),
        getString(R.string.wallpaper_mint),
        getString(R.string.wallpaper_lavender),
        getString(R.string.wallpaper_sand)
    )[AppSettings.wallpaperIndex]

    private fun chooseAccent() {
        val labels = listOf(
            getString(R.string.accent_theme),
            getString(R.string.accent_blue),
            getString(R.string.accent_teal),
            getString(R.string.accent_rose),
            getString(R.string.accent_amber),
            getString(R.string.accent_green)
        )
        Dialogs.singleChoice(
            this,
            getString(R.string.setting_accent),
            labels,
            AppSettings.accentIndex
        ) { index ->
            if (index != AppSettings.accentIndex) {
                AppSettings.accentIndex = index
                recreate()
            }
        }
    }

    private fun chooseWallpaper() {
        val labels = listOf(
            getString(R.string.wallpaper_none),
            getString(R.string.wallpaper_blush),
            getString(R.string.wallpaper_mint),
            getString(R.string.wallpaper_lavender),
            getString(R.string.wallpaper_sand)
        )
        Dialogs.singleChoice(
            this,
            getString(R.string.setting_wallpaper),
            labels,
            AppSettings.wallpaperIndex
        ) { index ->
            if (index != AppSettings.wallpaperIndex) {
                AppSettings.wallpaperIndex = index
                recreate()
            }
        }
    }

    private fun chooseTheme() {
        val modes = ThemeMode.entries
        Dialogs.singleChoice(
            this,
            getString(R.string.setting_theme),
            modes.map { themeLabel(it) },
            modes.indexOf(AppSettings.theme)
        ) { index ->
            val selected = modes[index]
            if (selected != AppSettings.theme) {
                AppSettings.theme = selected
                recreate()
            }
        }
    }

    private fun chooseZoom() {
        val levels = listOf(75, 90, 100, 110, 125, 150, 175, 200)
        val current = levels.indexOf(AppSettings.defaultZoom).let {
            if (it >= 0) it else levels.indexOf(100)
        }
        Dialogs.singleChoice(
            this,
            getString(R.string.setting_zoom),
            levels.map { getString(R.string.zoom_value, it) },
            current
        ) { index ->
            AppSettings.defaultZoom = levels[index]
            setValue(TAG_ZOOM, getString(R.string.zoom_value, levels[index]))
            toast(getString(R.string.settings_saved))
        }
    }

    private fun chooseClearData() {
        if (clearing) return
        val options = listOf(
            getString(R.string.setting_clear_history),
            getString(R.string.setting_clear_cookies),
            getString(R.string.setting_clear_cache),
            getString(R.string.setting_clear_all)
        )
        Dialogs.options(this, getString(R.string.setting_clear_data), options) { index ->
            Dialogs.confirm(
                this,
                getString(R.string.setting_clear_data),
                getString(R.string.clear_data_confirm),
                getString(R.string.clear)
            ) {
                performClear(index)
            }
        }
    }

    private fun performClear(index: Int) {
        clearing = true
        val clearHistory = index == 0 || index == 3
        val clearCookies = index == 1 || index == 3
        val clearCache = index == 2 || index == 3

        scope.launch {
            if (clearHistory) HistoryRepository.clear(this@SettingsActivity)
            if (clearCookies) {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                WebViewDatabase.getInstance(this@SettingsActivity).clearFormData()
                WebViewDatabase.getInstance(this@SettingsActivity).clearHttpAuthUsernamePassword()
            }
            if (clearCache) {
                try {
                    WebView(this@SettingsActivity).apply {
                        clearCache(true)
                        clearFormData()
                        clearHistory()
                        destroy()
                    }
                } catch (ignored: Exception) {
                }
                deleteRecursively(cacheDir)
            }
            clearing = false
            if (!isFinishing) toast(getString(R.string.data_cleared))
        }
    }

    private fun deleteRecursively(file: File?) {
        if (file == null || !file.exists()) return
        try {
            if (file.isDirectory) file.listFiles()?.forEach { deleteRecursively(it) }
            file.delete()
        } catch (ignored: Exception) {
        }
    }

    private fun showAbout() {
        val engine = try {
            WebView.getCurrentWebViewPackage()?.versionName
        } catch (e: Exception) {
            null
        }
        // Sites built in 2024+ use :has(), container queries and CSS nesting,
        // which the engine gained in Chrome 105-112. Below that, the newest
        // sites degrade, so tell the user how to fix it instead of guessing.
        val major = engine?.substringBefore('.')?.toIntOrNull() ?: 0
        val body = buildString {
            append(getString(R.string.about_body, BuildConfig.VERSION_NAME))
            if (!engine.isNullOrBlank()) {
                append("\n\n")
                append(getString(R.string.about_engine, engine))
                if (major in 1 until 120) {
                    append(" ")
                    append(getString(R.string.about_engine_old))
                }
            }
            append("\n\n")
            append(getString(R.string.about_drm))
        }
        Dialogs.message(
            this,
            getString(R.string.setting_about),
            body
        )
    }

    companion object {
        private const val TAG_ENGINE = "row_engine"
        private const val TAG_HOMEPAGE = "row_homepage"
        private const val TAG_THEME = "row_theme"
    private const val TAG_ACCENT = "row_accent"
    private const val TAG_WALLPAPER = "row_wallpaper"
        private const val TAG_DESKTOP = "row_desktop"
        private const val TAG_ZOOM = "row_zoom"
        private const val TAG_VOICE = "row_voice"
        private const val TAG_FULLSCREEN = "row_fullscreen"
        private const val TAG_HIDE_HEADERS = "row_hide_headers"
        private const val TAG_TRACKERS = "row_trackers"
        private const val TAG_HTTPS = "row_https"
        private const val TAG_POPUPS = "row_popups"
        private const val TAG_HISTORY = "row_history"
        private const val TAG_CLEAR = "row_clear"
        private const val TAG_DOWNLOADS = "row_downloads"
        private const val TAG_ABOUT = "row_about"
        private const val TAG_LICENSES = "row_licenses"
        private const val TAG_SOURCE = "row_source"

        fun start(context: Context) {
            context.startActivity(Intent(context, SettingsActivity::class.java))
        }
    }
}
