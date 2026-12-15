package tv.openbrowser.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R
import tv.openbrowser.core.AppSettings
import tv.openbrowser.core.SiteSettings
import tv.openbrowser.core.ThemeMode
import tv.openbrowser.core.Urls
import tv.openbrowser.data.BookmarkRepository
import tv.openbrowser.data.HistoryRepository
import tv.openbrowser.data.ShortcutRepository
import tv.openbrowser.downloads.DownloadsRepository
import tv.openbrowser.library.LibraryActivity
import tv.openbrowser.settings.SettingsActivity
import tv.openbrowser.ui.BaseActivity
import tv.openbrowser.ui.Dialogs
import tv.openbrowser.ui.FocusCardView
import tv.openbrowser.ui.KeyboardOverlay
import tv.openbrowser.ui.dp
import tv.openbrowser.ui.dpf
import tv.openbrowser.ui.setVisible
import tv.openbrowser.ui.toast
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min

class BrowserActivity : BaseActivity() {

    private lateinit var chromeRoot: View
    private lateinit var toolbar: LinearLayout
    private lateinit var tabChips: LinearLayout
    private lateinit var newTabButton: FocusCardView
    private lateinit var webContainer: FrameLayout
    private lateinit var backCard: FocusCardView
    private lateinit var forwardCard: FocusCardView
    private lateinit var homeCard: FocusCardView
    private lateinit var addressCard: FocusCardView
    private lateinit var addressText: TextView
    private lateinit var securityIcon: ImageView
    private lateinit var reloadCard: FocusCardView
    private lateinit var reloadIcon: ImageView
    private lateinit var bookmarkCard: FocusCardView
    private lateinit var bookmarkIcon: ImageView
    private lateinit var tabsButton: FocusCardView
    private lateinit var tabsCount: TextView
    private lateinit var menuButton: FocusCardView
    private lateinit var incognitoBadge: TextView
    private lateinit var progress: ProgressBar
    private lateinit var errorPanel: View
    private lateinit var errorTitle: TextView
    private lateinit var errorMessage: TextView
    private lateinit var errorRetry: FocusCardView
    private lateinit var errorHome: FocusCardView
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var videoControls: View
    private lateinit var videoPlay: FocusCardView
    private lateinit var videoPlayIcon: ImageView
    private lateinit var videoRewind: FocusCardView
    private lateinit var videoForward: FocusCardView
    private lateinit var videoExit: FocusCardView
    private lateinit var videoTime: TextView
    private lateinit var overlayHost: FrameLayout
    private lateinit var keyboard: KeyboardOverlay

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val tabs = mutableListOf<Tab>()
    private val blockedRequests = AtomicInteger(0)
    private val blockedHosts: Set<String> by lazy { loadBlocklist() }
    private val closedTabs = mutableListOf<ClosedTab>()

    private var activeTab: Tab? = null
    private var bookmarkCheckedUrl: String? = null
    private var bookmarked: Boolean = false
    private var nextTabId = 1L
    private var incognito = false
    private var desktopMode = false
    private var zoom = 100
    private var loading = false
    private var overlay: View? = null
    private var pageErrorVisible = false
    private var videoFullscreen = false
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermission: PermissionRequest? = null
    private var pendingPermissionNeeds: List<String> = emptyList()
    private var pendingGeo: Pair<String, GeolocationPermissions.Callback>? = null
    private var pendingDownload: PendingDownload? = null
    private var keyboardMode = KeyboardMode.ADDRESS
    private var navScript: String? = null
    private var appliedTheme: ThemeMode = ThemeMode.MIDNIGHT
    private var centerDownAt = 0L
    private var centerLongFired = false

    private var pointerMode = false
    private var pointerX = 0f
    private var pointerY = 0f
    private var headerPeek = false
    private var chromeHidden = false
    /** True while the current page is showing the injected reader layout. */
    private var readerOpen = false
    private var appliedHideHeaders = false
    private lateinit var pointerView: ImageView

    private val autoHideChrome = Runnable {
        if (!chromeHidden && AppSettings.fullscreen) {
            val focused = currentFocus
            if (focused == null || !isInsideChrome(focused)) {
                setChromeHidden(true)
            }
        }
    }

    private val centerLongRunnable = Runnable {
        centerLongFired = true
        activeTab?.webView?.evaluateJavascript(
            "window.__obLinkOptions&&window.__obLinkOptions()",
            null
        )
    }

    private val videoPoll = object : Runnable {
        override fun run() {
            if (!videoFullscreen) return
            pollVideoState()
            handler.postDelayed(this, 700L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browser)

        incognito = intent.getBooleanExtra(EXTRA_INCOGNITO, false)
        desktopMode = AppSettings.desktopByDefault
        zoom = AppSettings.defaultZoom
        appliedTheme = AppSettings.theme

        bindViews()
        applyPalette()
        setupListeners()
        setupPointer()
        setChromeHidden(AppSettings.fullscreen)
        appliedHideHeaders = AppSettings.hideSiteHeaders

        window.decorView.setOnHoverListener { _, event ->
            if (AppSettings.fullscreen && event.action == MotionEvent.ACTION_HOVER_MOVE) {
                if (event.y < dp(56)) {
                    if (chromeHidden) setChromeHidden(false)
                    handler.removeCallbacks(autoHideChrome)
                } else {
                    scheduleChromeAutoHide()
                }
            }
            false
        }

        keyboard = KeyboardOverlay(this)
        keyboard.onSubmit = ::onKeyboardSubmit
        keyboard.onDismiss = { activeTab?.webView?.requestFocus() }

        if (incognito) {
            incognitoBadge.setVisible(true)
            CookieManager.getInstance().setAcceptCookie(false)
        } else {
            incognitoBadge.setVisible(false)
            CookieManager.getInstance().setAcceptCookie(true)
        }

        loadClosedTabs()
        val initialUrl = intent.getStringExtra(EXTRA_URL)
        when {
            initialUrl != null -> newTab(initialUrl, select = true)
            !incognito && restoreSession() -> Unit
            else -> newTab(null, select = true)
        }

        updateChrome()
        keepScreenOn(true)
        window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            if (newFocus != null && isInsideChrome(newFocus)) {
                activeTab?.webView?.evaluateJavascript(
                    "window.__obClearFocus&&window.__obClearFocus()",
                    null
                )
            }
        }
        window.decorView.post { activeTab?.webView?.requestFocus() }
    }

    private fun isInsideChrome(view: View): Boolean {
        var node: View? = view
        while (node != null) {
            if (node === chromeRoot) return true
            val parent = node.parent
            node = if (parent is View) parent else null
        }
        return false
    }

    private fun bindViews() {
        chromeRoot = findViewById(R.id.chrome_root)
        toolbar = findViewById(R.id.browser_toolbar)
        tabChips = findViewById(R.id.tab_chips)
        newTabButton = findViewById(R.id.new_tab_button)
        webContainer = findViewById(R.id.web_container)
        backCard = findViewById(R.id.nav_back)
        forwardCard = findViewById(R.id.nav_forward)
        homeCard = findViewById(R.id.nav_home)
        addressCard = findViewById(R.id.address_card)
        addressText = findViewById(R.id.address_text)
        securityIcon = findViewById(R.id.security_icon)
        reloadCard = findViewById(R.id.nav_reload)
        reloadIcon = findViewById(R.id.reload_icon)
        bookmarkCard = findViewById(R.id.nav_bookmark)
        bookmarkIcon = findViewById(R.id.bookmark_icon)
        tabsButton = findViewById(R.id.tabs_button)
        tabsCount = findViewById(R.id.tabs_count)
        menuButton = findViewById(R.id.menu_button)
        incognitoBadge = findViewById(R.id.incognito_badge)
        progress = findViewById(R.id.page_progress)
        errorPanel = findViewById(R.id.error_panel)
        errorTitle = findViewById(R.id.error_title)
        errorMessage = findViewById(R.id.error_message)
        errorRetry = findViewById(R.id.error_retry)
        errorHome = findViewById(R.id.error_home)
        fullscreenContainer = findViewById(R.id.fullscreen_container)
        videoControls = findViewById(R.id.video_controls)
        videoPlay = findViewById(R.id.video_play)
        videoPlayIcon = findViewById(R.id.video_play_icon)
        videoRewind = findViewById(R.id.video_rewind)
        videoForward = findViewById(R.id.video_forward)
        videoExit = findViewById(R.id.video_exit)
        videoTime = findViewById(R.id.video_time)
        overlayHost = findViewById(R.id.overlay_host)
    }

    private fun applyPalette() {
        val palette = OpenBrowserApp.palette
        listOf(backCard, forwardCard, homeCard, reloadCard, bookmarkCard, tabsButton, menuButton).forEach { card ->
            card.applyPalette(palette)
            card.fillColor = Color.TRANSPARENT
            card.focusedFillColor = palette.surface
            card.strokeColor = Color.TRANSPARENT
            card.cornerRadiusPx = dpf(12f)
        }
        newTabButton.applyPalette(palette)
        newTabButton.fillColor = Color.TRANSPARENT
        newTabButton.focusedFillColor = palette.surface
        newTabButton.strokeColor = Color.TRANSPARENT
        newTabButton.cornerRadiusPx = dpf(9f)
        addressCard.applyPalette(palette)
        addressCard.fillColor = palette.surfaceSoft
        addressCard.focusedFillColor = palette.surface
        addressCard.strokeColor = palette.stroke
        addressCard.cornerRadiusPx = dpf(12f)
        listOf(errorRetry, errorHome, videoPlay, videoRewind, videoForward, videoExit).forEach { card ->
            card.applyPalette(palette)
            card.cornerRadiusPx = dpf(14f)
        }
    }

    private fun setupListeners() {
        backCard.setOnClickListener { goBack() }
        forwardCard.setOnClickListener { goForward() }
        homeCard.setOnClickListener { openHomeTab() }
        bookmarkCard.setOnClickListener { toggleBookmark() }
        reloadCard.setOnClickListener {
            if (loading) activeTab?.webView?.stopLoading() else activeTab?.webView?.reload()
        }
        addressCard.setOnClickListener { openAddressKeyboard() }
        tabsButton.setOnClickListener { showTabs() }
        newTabButton.setOnClickListener { newTab(null, select = true) }
        menuButton.setOnClickListener { showMenu() }
        errorRetry.setOnClickListener { retryPage() }
        errorHome.setOnClickListener {
            hideError()
            activeTab?.let { loadStartPage(it) }
        }
        videoRewind.setOnClickListener { videoCommand("seek", -10) }
        videoForward.setOnClickListener { videoCommand("seek", 10) }
        videoPlay.setOnClickListener { videoCommand("toggle", 0) }
        videoExit.setOnClickListener { exitFullscreen() }

        val downToPage = View.OnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                activeTab?.webView?.requestFocus()
                true
            } else {
                false
            }
        }
        listOf(backCard, forwardCard, addressCard, reloadCard, tabsButton, menuButton).forEach {
            it.setOnKeyListener(downToPage)
        }
    }

    // ---------------------------------------------------------------- tabs

    private class Tab(val id: Long, var url: String?) {
        var title: String = ""
        var webView: WebView? = null
        var startPage: Boolean = url == null
        var lastUsed: Long = 0L
    }

    private data class ClosedTab(val url: String, val title: String)

    private data class PendingDownload(
        val url: String,
        val userAgent: String?,
        val contentDisposition: String?,
        val mime: String?
    )

    private data class MenuItem(
        val label: String,
        val value: String? = null,
        val action: (() -> Unit)? = null
    )

    private enum class KeyboardMode { ADDRESS, FIND, INPUT }

    private fun newTab(url: String?, select: Boolean): Tab {
        val tab = Tab(nextTabId++, url)
        tab.title = if (url == null) getString(R.string.app_name) else ""
        tabs.add(tab)
        if (select) selectTab(tab) else updateChrome()
        return tab
    }

    private fun selectTab(tab: Tab) {
        if (!tabs.contains(tab)) return
        readerOpen = false
        val previous = activeTab
        activeTab = tab
        tab.lastUsed = System.currentTimeMillis()
        if (previous != null && previous !== tab) {
            previous.webView?.onPause()
            previous.webView?.clearFocus()
        }
        webContainer.removeAllViews()
        val wv = tab.webView ?: createWebView(tab).also { tab.webView = it }
        webContainer.addView(
            wv,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        attachPointer()
        wv.onResume()
        val pendingUrl = tab.url
        when {
            tab.startPage && wv.url == null -> loadStartPage(tab)
            wv.url == null && pendingUrl != null -> wv.loadUrl(pendingUrl)
            wv.url == null -> loadStartPage(tab)
        }
        evictInactiveTabs()
        hideError()
        updateChrome()
        wv.post { wv.requestFocus() }
    }

    private fun closeTab(tab: Tab): Boolean {
        rememberClosed(tab)
        val wasActive = tab === activeTab
        val index = tabs.indexOf(tab)
        destroyTabWebView(tab)
        tabs.remove(tab)
        if (tabs.isEmpty()) {
            activeTab = null
            finish()
            return false
        }
        if (wasActive) {
            activeTab = null
            val next = tabs.getOrNull(index.coerceIn(0, tabs.lastIndex)) ?: tabs.last()
            selectTab(next)
        } else {
            updateChrome()
        }
        return true
    }

    private fun evictInactiveTabs() {
        val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val cap = if (manager.isLowRamDevice) 1 else 3
        while (tabs.count { it.webView != null } > cap) {
            val candidate = tabs
                .filter { it !== activeTab && it.webView != null }
                .minByOrNull { it.lastUsed } ?: break
            destroyTabWebView(candidate)
        }
    }

    private fun destroyTabWebView(tab: Tab) {
        val wv = tab.webView ?: return
        webContainer.removeView(wv)
        try {
            wv.stopLoading()
            wv.destroy()
        } catch (ignored: Exception) {
        }
        tab.webView = null
    }

    private fun rememberClosed(tab: Tab) {
        if (incognito) return
        val url = tab.url ?: return
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        closedTabs.add(0, ClosedTab(url, tab.title.ifBlank { Urls.host(url) }))
        while (closedTabs.size > 8) closedTabs.removeAt(closedTabs.lastIndex)
        saveClosedTabs()
    }

    private fun loadClosedTabs() {
        closedTabs.clear()
        val raw = AppSettings.closedTabsJson
        if (raw.isBlank()) return
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val url = item.optString("url")
                if (!url.startsWith("http")) continue
                closedTabs.add(ClosedTab(url, item.optString("title")))
            }
        } catch (ignored: Exception) {
        }
    }

    private fun saveClosedTabs() {
        val array = JSONArray()
        closedTabs.forEach {
            array.put(JSONObject().put("url", it.url).put("title", it.title))
        }
        AppSettings.closedTabsJson = array.toString()
    }

    private fun saveSession() {
        if (incognito) return
        val array = JSONArray()
        tabs.forEach { tab ->
            val url = tab.url
            if (url != null && url.startsWith("http")) {
                array.put(JSONObject().put("url", url).put("title", tab.title))
            } else {
                array.put(JSONObject().put("url", "").put("title", tab.title))
            }
        }
        AppSettings.sessionJson = array.toString()
        AppSettings.sessionActive = tabs.indexOf(activeTab).coerceAtLeast(0)
    }

    private fun restoreSession(): Boolean {
        val raw = AppSettings.sessionJson
        if (raw.isBlank()) return false
        return try {
            val array = JSONArray(raw)
            if (array.length() == 0) return false
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val url = item.optString("url").takeIf { it.startsWith("http") }
                val tab = Tab(nextTabId++, url)
                tab.title = item.optString("title")
                tab.startPage = url == null
                tabs.add(tab)
            }
            if (tabs.isEmpty()) return false
            val index = AppSettings.sessionActive.coerceIn(0, tabs.lastIndex)
            selectTab(tabs[index])
            true
        } catch (e: Exception) {
            false
        }
    }

    // ------------------------------------------------------------- webviews

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(tab: Tab): WebView {
        val wv = WebView(this)
        wv.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        wv.setBackgroundColor(Color.BLACK)
        val settings = wv.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadsImagesAutomatically = true
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.mediaPlaybackRequiresUserGesture = false
        settings.javaScriptCanOpenWindowsAutomatically = !AppSettings.blockPopups
        settings.setSupportMultipleWindows(!AppSettings.blockPopups)
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.textZoom = zoom
        settings.userAgentString = userAgent(desktopMode)
        applySiteOverrides(wv, tab.url)
        settings.setGeolocationEnabled(!incognito)
        if (Build.VERSION.SDK_INT >= 26) {
            settings.safeBrowsingEnabled = true
        }
        if (incognito) settings.cacheMode = WebSettings.LOAD_NO_CACHE

        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !incognito)
        wv.addJavascriptInterface(JsBridge(this, tab.id), "OpenBrowser")
        wv.webViewClient = BrowserClient(tab)
        wv.webChromeClient = BrowserChromeClient(tab)
        wv.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            onDownloadRequested(url, userAgent, contentDisposition, mimeType)
        }
        wv.isFocusable = true
        wv.isFocusableInTouchMode = true
        wv.setFindListener { activeMatch, totalMatches, done ->
            if (done) {
                val message = if (totalMatches == 0) {
                    getString(R.string.find_no_matches)
                } else {
                    getString(R.string.find_results, activeMatch, totalMatches)
                }
                toast(message)
                if (!isFinishing) wv.requestFocus()
            }
        }
        return wv
    }

    private fun ensureWebView(tab: Tab): WebView {
        tab.webView?.let { return it }
        return createWebView(tab).also { tab.webView = it }
    }

    private fun userAgent(desktop: Boolean): String {
        val base = try {
            WebSettings.getDefaultUserAgent(this)
        } catch (e: Exception) {
            "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
        }
        // The default WebView UA carries the "; wv" token, which several large
        // sites (Netflix, banking portals, some streaming apps) treat as an
        // unsupported embedded browser. Present the same engine as Chrome.
        val chrome = Regex("Chrome/([0-9][0-9.]+)")
            .find(base)?.groupValues?.getOrNull(1)
            ?: "120.0.0.0"
        val model = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android"
        val release = Build.VERSION.RELEASE ?: "10"
        return if (desktop) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/$chrome Safari/537.36"
        } else {
            "Mozilla/5.0 (Linux; Android $release; $model) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/$chrome Mobile Safari/537.36"
        }
    }

    // ----------------------------------------------------------- navigation

    private fun openAddressKeyboard() {
        keyboardMode = KeyboardMode.ADDRESS
        keyboard.allowEmptySubmit = false
        val tab = activeTab
        keyboard.show(
            tab?.url ?: "",
            getString(R.string.address_hint),
            getString(R.string.go)
        )
    }

    private fun onKeyboardSubmit(value: String) {
        when (keyboardMode) {
            KeyboardMode.ADDRESS -> {
                val url = Urls.resolve(value) ?: return
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    toast(getString(R.string.action_failed))
                    return
                }
                val tab = activeTab ?: return
                navigate(tab, url)
            }
            KeyboardMode.FIND -> {
                val wv = activeTab?.webView ?: return
                wv.clearMatches()
                wv.findAllAsync(value)
            }
            KeyboardMode.INPUT -> {
                val wv = activeTab?.webView ?: return
                wv.evaluateJavascript(
                    "window.__obSetText&&window.__obSetText(${JSONObject.quote(value)})",
                    null
                )
                wv.requestFocus()
            }
        }
    }

    private fun navigate(tab: Tab, url: String) {
        tab.startPage = false
        tab.url = url
        val wv = ensureWebView(tab)
        if (tab === activeTab) {
            if (wv.parent == null) {
                webContainer.removeAllViews()
                webContainer.addView(
                    wv,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
                attachPointer()
            }
            wv.loadUrl(url)
            wv.requestFocus()
        } else {
            wv.loadUrl(url)
        }
        updateChrome()
    }

    private fun loadStartPage(tab: Tab) {
        tab.startPage = true
        tab.url = null
        tab.title = getString(R.string.app_name)
        val wv = ensureWebView(tab)
        scope.launch {
            ShortcutRepository.ensureSeeded(this@BrowserActivity)
            val shortcuts = ShortcutRepository.all(this@BrowserActivity)
            val bookmarks = BookmarkRepository.all(this@BrowserActivity)
            if (isFinishing || isDestroyed) return@launch
            if (tab.webView === wv) {
                wv.loadDataWithBaseURL(
                    START_BASE,
                    StartPage.html(shortcuts, bookmarks, incognito, AppSettings.theme.dark),
                    "text/html",
                    "utf-8",
                    null
                )
            }
        }
        updateChrome()
    }

    private fun goBack() {
        val wv = activeTab?.webView ?: return
        if (wv.canGoBack()) wv.goBack()
    }

    private fun goForward() {
        val wv = activeTab?.webView ?: return
        if (wv.canGoForward()) wv.goForward()
    }

    // ------------------------------------------------------------- UI state

    private fun updateChrome() {
        val tab = activeTab ?: return
        val url = tab.url
        val hint = url == null || tab.startPage
        addressText.text = if (url != null && !tab.startPage) Urls.displayUrl(url) else getString(R.string.address_hint)
        addressText.setTextColor(
            if (hint) OpenBrowserApp.palette.muted else OpenBrowserApp.palette.text
        )
        val secure = url != null && Urls.isHttps(url)
        securityIcon.setImageResource(if (secure) R.drawable.ic_lock else R.drawable.ic_globe)
        securityIcon.setColorFilter(
            if (secure) getColor(R.color.ob_success) else OpenBrowserApp.palette.muted
        )
        securityIcon.contentDescription =
            getString(if (secure) R.string.protected_site else R.string.not_secure)
        reloadIcon.setImageResource(if (loading) R.drawable.ic_close else R.drawable.ic_refresh)
        reloadCard.contentDescription =
            getString(if (loading) R.string.stop else R.string.refresh)
        updateBookmarkState(tab)
        tabsCount.text = tabs.size.toString()
        val wv = tab.webView
        val canBack = wv?.canGoBack() == true
        val canForward = wv?.canGoForward() == true
        backCard.alpha = if (canBack) 1f else 0.35f
        forwardCard.alpha = if (canForward) 1f else 0.35f
        backCard.isFocusable = canBack
        backCard.isClickable = canBack
        forwardCard.isFocusable = canForward
        forwardCard.isClickable = canForward
        incognitoBadge.setVisible(incognito)
        progress.setVisible(loading)
        if (!loading) progress.progress = 0
        rebuildTabStrip()
    }

    private fun updateBookmarkState(tab: Tab) {
        val url = tab.url
        if (url == null || tab.startPage) {
            bookmarkIcon.setImageResource(R.drawable.ic_star)
            bookmarkIcon.setColorFilter(OpenBrowserApp.palette.text)
            bookmarkCard.contentDescription = getString(R.string.add_bookmark)
            return
        }
        if (url == bookmarkCheckedUrl) {
            applyBookmarkVisual(bookmarked)
            return
        }
        scope.launch {
            val exists = BookmarkRepository.exists(this@BrowserActivity, url)
            if (isFinishing || isDestroyed) return@launch
            bookmarkCheckedUrl = url
            bookmarked = exists
            if (tab === activeTab) applyBookmarkVisual(exists)
        }
    }

    private fun applyBookmarkVisual(saved: Boolean) {
        bookmarkIcon.setImageResource(if (saved) R.drawable.ic_star_filled else R.drawable.ic_star)
        bookmarkIcon.setColorFilter(
            if (saved) getColor(R.color.ob_primary) else OpenBrowserApp.palette.text
        )
        bookmarkCard.contentDescription =
            getString(if (saved) R.string.bookmark_saved else R.string.add_bookmark)
    }

    private fun rebuildTabStrip() {
        val restoreFocus = currentFocus?.parent === tabChips
        tabChips.removeAllViews()
        val palette = OpenBrowserApp.palette
        val shown = tabs.take(MAX_STRIP_TABS)
        shown.forEach { tab ->
            val chip = FocusCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(200), dp(30)).apply {
                    marginEnd = dp(6)
                }
                cornerRadiusPx = dpf(9f)
                fillColor = if (tab === activeTab) palette.surface else Color.TRANSPARENT
                focusedFillColor = palette.surfaceFocused
                strokeColor = palette.stroke
                borderWidthPx = dpf(1f)
                showBorder = tab === activeTab
                contentDescription = tab.title.ifBlank { getString(R.string.tab_untitled) }
                setOnClickListener { selectTab(tab) }
                setOnLongClickListener {
                    closeTab(tab)
                    true
                }
            }
            val label = TextView(this).apply {
                text = tab.title.ifBlank { getString(R.string.tab_untitled) }
                setTextColor(if (tab === activeTab) palette.text else palette.muted)
                textSize = 11f
                isSingleLine = true
                ellipsize = android.text.TextUtils.TruncateAt.END
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), 0, dp(12), 0)
            }
            chip.addView(
                label,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            tabChips.addView(chip)
        }
        if (tabs.size > MAX_STRIP_TABS) {
            val more = TextView(this).apply {
                text = "+" + (tabs.size - MAX_STRIP_TABS)
                setTextColor(palette.muted)
                textSize = 11f
                gravity = Gravity.CENTER
            }
            tabChips.addView(
                more,
                LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(4) }
            )
        }
        if (restoreFocus) {
            val index = shown.indexOf(activeTab)
            if (index >= 0) tabChips.getChildAt(index)?.requestFocus()
        }
    }

    private fun showError(titleRes: Int, message: String) {
        loading = false
        progress.setVisible(false)
        hideOverlay()
        pageErrorVisible = true
        errorTitle.text = getString(titleRes)
        errorMessage.text = message
        errorPanel.setVisible(true)
        errorRetry.requestFocus()
        updateChrome()
    }

    private fun hideError() {
        pageErrorVisible = false
        errorPanel.setVisible(false)
    }

    private fun retryPage() {
        hideError()
        val tab = activeTab ?: return
        val wv = tab.webView
        if (wv != null && tab.url != null) {
            loading = true
            progress.setVisible(true)
            wv.reload()
        } else {
            loadStartPage(tab)
        }
    }

    private fun isOnline(): Boolean {
        return try {
            val cm = getSystemService(ConnectivityManager::class.java)
            val network = cm?.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            true
        }
    }

    // ---------------------------------------------------------- web clients

    private inner class BrowserClient(private val tab: Tab) : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            return handleUrl(tab, request.url.toString())
        }

        @Deprecated("Deprecated in Java")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
            return handleUrl(tab, url)
        }

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest
        ): WebResourceResponse? {
            if (!AppSettings.blockTrackers || request.isForMainFrame) return null
            val uri = request.url
            val scheme = uri.scheme ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase() ?: return null
            if (!isBlockedHost(host)) return null
            blockedRequests.incrementAndGet()
            return WebResourceResponse(
                "text/plain",
                "utf-8",
                ByteArrayInputStream(ByteArray(0))
            )
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            readerOpen = false
            applySiteOverrides(view, url)
            if (url != null) {
                if (tab.startPage && (url == START_BASE || url.startsWith(START_BASE))) {
                    tab.url = null
                } else if (url.startsWith("http://") || url.startsWith("https://")) {
                    tab.startPage = false
                    tab.url = url
                }
            }
            view.clearMatches()
            if (tab === activeTab) {
                loading = true
                hideError()
                progress.progress = 0
                progress.setVisible(true)
                updateChrome()
            }
        }

        override fun onPageCommitVisible(view: WebView, url: String?) {
            injectNav(view)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            if (tab === activeTab) {
                loading = false
                progress.setVisible(false)
                updateChrome()
            }
            if (!tab.startPage && !incognito && AppSettings.saveHistory) {
                val pageUrl = tab.url
                if (pageUrl != null && (pageUrl.startsWith("http://") || pageUrl.startsWith("https://"))) {
                    val title = view.title
                    scope.launch {
                        HistoryRepository.record(this@BrowserActivity, pageUrl, title, null)
                    }
                }
            }
            injectNav(view)
            view.evaluateJavascript(
                "window.__obSetHideHeaders&&window.__obSetHideHeaders(${AppSettings.hideSiteHeaders})",
                null
            )
            if (tab === activeTab && overlay == null && !keyboard.isShowing) {
                view.requestFocus()
            }
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            if (tab === activeTab) updateChrome()
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError
        ) {
            if (!request.isForMainFrame) return
            if (tab !== activeTab) return
            val message = when (error.errorCode) {
                ERROR_HOST_LOOKUP -> getString(R.string.error_host)
                ERROR_TIMEOUT -> getString(R.string.error_timeout)
                ERROR_CONNECT, ERROR_IO -> getString(R.string.error_connection)
                else -> if (!isOnline()) getString(R.string.error_offline)
                else getString(R.string.error_generic)
            }
            showError(R.string.page_load_error, message)
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
            handler.cancel()
            showError(R.string.page_load_error, getString(R.string.ssl_error))
        }
    }

    private inner class BrowserChromeClient(private val tab: Tab) : WebChromeClient() {

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            if (tab !== activeTab) return
            progress.progress = newProgress
            if (newProgress >= 100) {
                loading = false
                progress.setVisible(false)
                updateChrome()
            } else {
                loading = true
                progress.setVisible(true)
            }
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            tab.title = title?.trim().orEmpty().ifBlank {
                if (tab.startPage) getString(R.string.app_name) else Urls.host(tab.url ?: "")
            }
            updateTabRow(tab)
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            enterFullscreen(view, callback)
        }

        override fun onHideCustomView() {
            exitFullscreen()
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message
        ): Boolean {
            return handlePopup(isUserGesture, resultMsg)
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            runOnUiThread { handlePermissionRequest(request) }
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String,
            callback: GeolocationPermissions.Callback
        ) {
            runOnUiThread { handleGeolocation(origin, callback) }
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams
        ): Boolean {
            return openFileChooser(filePathCallback, fileChooserParams)
        }
    }

    private fun handleUrl(tab: Tab, url: String): Boolean {
        if (url.startsWith("http://") || url.startsWith("https://")) {
            tab.startPage = false
            tab.url = url
            if (tab === activeTab) updateChrome()
            return false
        }
        if (url.startsWith("openbrowser://")) {
            when (url.removePrefix("openbrowser://").trimEnd('/')) {
                "bookmarks" -> LibraryActivity.start(this, LibraryActivity.SECTION_BOOKMARKS)
                "history" -> LibraryActivity.start(this, LibraryActivity.SECTION_HISTORY)
                "downloads" -> LibraryActivity.start(this, LibraryActivity.SECTION_DOWNLOADS)
                "settings" -> SettingsActivity.start(this)
                "home" -> finish()
            }
            return true
        }
        if (url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:")) {
            return false
        }
        if (url.startsWith("javascript:", true)) return false
        if (url.startsWith("file:", true)) {
            toast(getString(R.string.action_failed))
            return true
        }
        return openExternal(url)
    }

    private fun openExternal(url: String): Boolean {
        val intent = try {
            if (url.startsWith("intent:", true)) {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
            }
        } catch (e: Exception) {
            null
        }
        if (intent == null) {
            toast(getString(R.string.action_failed))
            return true
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            toast(getString(R.string.action_failed))
            true
        } catch (e: Exception) {
            toast(getString(R.string.action_failed))
            true
        }
    }

    private fun injectNav(view: WebView) {
        val script = navScript ?: loadNavScript().also { navScript = it }
        if (script.isNotEmpty()) view.evaluateJavascript(script, null)
    }

    private fun loadNavScript(): String {
        return try {
            assets.open("tv-nav.js").bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            ""
        }
    }

    private fun loadBlocklist(): Set<String> {
        val hosts = HashSet<String>()
        try {
            assets.open("tracker_hosts.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val host = line.trim().lowercase(Locale.US)
                    if (host.isNotEmpty() && !host.startsWith("#")) hosts.add(host)
                }
            }
        } catch (ignored: Exception) {
        }
        return hosts
    }

    private fun isBlockedHost(host: String): Boolean {
        if (blockedHosts.isEmpty()) return false
        var candidate = host
        while (candidate.isNotEmpty()) {
            if (blockedHosts.contains(candidate)) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) return false
            candidate = candidate.substring(dot + 1)
        }
        return false
    }

    // --------------------------------------------------------------- popups

    private fun handlePopup(isUserGesture: Boolean, resultMsg: Message): Boolean {
        if (incognito) {
            toast(getString(R.string.popup_blocked))
            return false
        }
        if (AppSettings.blockPopups && !isUserGesture) {
            toast(getString(R.string.popup_blocked))
            return false
        }
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
        val popup = WebView(this)
        popup.settings.javaScriptEnabled = true
        popup.settings.userAgentString = userAgent(desktopMode)
        var captured = false

        fun capture(url: String?) {
            if (captured) return
            if (url.isNullOrBlank() || url == "about:blank" || url.startsWith("data:")) return
            captured = true
            handler.post {
                try {
                    popup.destroy()
                } catch (ignored: Exception) {
                }
                newTab(url, select = true)
            }
        }

        popup.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                capture(request.url.toString())
                return true
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                capture(url)
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                capture(url)
            }
        }
        transport.webView = popup
        resultMsg.sendToTarget()
        handler.postDelayed({
            if (!captured) {
                try {
                    popup.destroy()
                } catch (ignored: Exception) {
                }
            }
        }, 6000L)
        return true
    }

    // ----------------------------------------------------------- permissions

    private fun handlePermissionRequest(request: PermissionRequest) {
        val resources = request.resources
        val video = resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        val audio = resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
        if (!video && !audio) {
            if (resources.contains(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID)) {
                request.grant(resources)
            } else {
                request.deny()
            }
            return
        }
        val needs = mutableListOf<String>()
        if (video && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            needs.add(Manifest.permission.CAMERA)
        }
        if (audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needs.add(Manifest.permission.RECORD_AUDIO)
        }
        if (needs.isNotEmpty()) {
            pendingPermission = request
            pendingPermissionNeeds = needs
            requestPermissions(needs.toTypedArray(), REQ_PERMISSION)
            return
        }
        val labels = mutableListOf<String>()
        if (video) labels.add(getString(R.string.permission_camera))
        if (audio) labels.add(getString(R.string.permission_mic))
        val host = Urls.host(activeTab?.url ?: "")
        val message = getString(R.string.permission_request, host) + "\n\n" + labels.joinToString(", ")
        Dialogs.confirm(
            this,
            getString(R.string.permission_title),
            message,
            getString(R.string.allow),
            getString(R.string.deny),
            onDeny = { request.deny() }
        ) {
            request.grant(resources)
        }
    }

    private fun handleGeolocation(origin: String, callback: GeolocationPermissions.Callback) {
        if (incognito) {
            callback.invoke(origin, false, false)
            return
        }
        val host = Urls.host(origin)
        Dialogs.confirm(
            this,
            getString(R.string.permission_title),
            getString(R.string.permission_request, host) + "\n\n" +
                getString(R.string.permission_location),
            getString(R.string.allow),
            getString(R.string.deny),
            onDeny = { callback.invoke(origin, false, false) }
        ) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                callback.invoke(origin, true, false)
            } else {
                pendingGeo = origin to callback
                requestPermissions(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                    REQ_LOCATION
                )
            }
        }
    }

    private fun openFileChooser(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams
    ): Boolean {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = callback
        val intent = try {
            params.createIntent()
        } catch (e: Exception) {
            Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
        }
        return try {
            startActivityForResult(intent, REQ_FILE)
            true
        } catch (e: Exception) {
            pendingFileCallback = null
            toast(getString(R.string.file_chooser_unavailable))
            false
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQ_PERMISSION -> {
                val request = pendingPermission
                pendingPermission = null
                val allGranted = pendingPermissionNeeds.all {
                    checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
                }
                pendingPermissionNeeds = emptyList()
                if (request == null) return
                if (allGranted) request.grant(request.resources) else request.deny()
            }
            REQ_LOCATION -> {
                val pending = pendingGeo
                pendingGeo = null
                if (pending != null) {
                    val granted = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                        PackageManager.PERMISSION_GRANTED
                    pending.second.invoke(pending.first, granted, false)
                }
            }
            REQ_STORAGE -> {
                val download = pendingDownload
                pendingDownload = null
                if (download == null) return
                if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    enqueueDownload(download)
                } else {
                    toast(getString(R.string.storage_permission_needed))
                }
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_FILE) {
            val callback = pendingFileCallback
            pendingFileCallback = null
            callback?.onReceiveValue(
                if (resultCode == RESULT_OK) {
                    WebChromeClient.FileChooserParams.parseResult(resultCode, data)
                } else {
                    null
                }
            )
        }
        super.onActivityResult(requestCode, resultCode, data)
    }

    // ------------------------------------------------------------- downloads

    private fun onDownloadRequested(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mime: String?
    ) {
        if (incognito) {
            toast(getString(R.string.downloads_unavailable_incognito))
            return
        }
        if (Build.VERSION.SDK_INT <= 28 &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownload = PendingDownload(url, userAgent, contentDisposition, mime)
            requestPermissions(
                arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                REQ_STORAGE
            )
            return
        }
        enqueueDownload(PendingDownload(url, userAgent, contentDisposition, mime))
    }

    private fun enqueueDownload(download: PendingDownload) {
        val id = DownloadsRepository.enqueue(
            this,
            download.url,
            download.mime,
            download.contentDisposition,
            download.userAgent,
            activeTab?.url
        )
        toast(
            if (id != null) getString(R.string.download_started)
            else getString(R.string.download_failed)
        )
    }

    // --------------------------------------------------------------- overlays

    private fun showMenu() {
        if (videoFullscreen || overlay != null) return
        val url = activeTab?.url
        scope.launch {
            val bookmarked = if (url != null) {
                BookmarkRepository.exists(this@BrowserActivity, url)
            } else {
                false
            }
            if (isFinishing || isDestroyed) return@launch
            buildMenu(bookmarked)
        }
    }

    private fun buildMenu(bookmarked: Boolean) {
        val url = activeTab?.url
        val items = mutableListOf<MenuItem>()
        items.add(MenuItem(getString(R.string.new_tab)) { newTab(null, select = true) })
        items.add(MenuItem(getString(R.string.nav_bookmarks)) {
            LibraryActivity.start(this, LibraryActivity.SECTION_BOOKMARKS)
        })
        items.add(MenuItem(getString(R.string.nav_history)) {
            LibraryActivity.start(this, LibraryActivity.SECTION_HISTORY)
        })
        items.add(MenuItem(getString(R.string.nav_downloads)) {
            LibraryActivity.start(this, LibraryActivity.SECTION_DOWNLOADS)
        })
        if (url != null) {
            items.add(MenuItem(
                if (bookmarked) getString(R.string.remove_bookmark)
                else getString(R.string.add_bookmark)
            ) { toggleBookmark() })
        }
        items.add(MenuItem(
            if (desktopMode) getString(R.string.mobile_site)
            else getString(R.string.desktop_site)
        ) { toggleDesktop() })
        items.add(MenuItem(getString(R.string.zoom_in)) { changeZoom(10) })
        items.add(MenuItem(getString(R.string.zoom_out)) { changeZoom(-10) })
        items.add(MenuItem(getString(R.string.find_in_page)) { startFind() })
        items.add(MenuItem(
            if (readerOpen) getString(R.string.reader_exit)
            else getString(R.string.reader_mode)
        ) { toggleReader() })
        items.add(MenuItem(getString(R.string.share)) { sharePage() })
        items.add(MenuItem(getString(R.string.copy_link)) { copyUrl() })
        if (url != null) {
            items.add(MenuItem(getString(R.string.open_in_new_tab)) { newTab(url, select = true) })
            items.add(MenuItem(getString(R.string.open_in_app)) { openInAnotherApp(url) })
            if (url.startsWith("http://") || url.startsWith("https://")) {
                items.add(MenuItem(getString(R.string.site_settings)) { showSiteSettings() })
            }
        }
        items.add(MenuItem(getString(R.string.page_info)) { showPageInfo() })
        items.add(MenuItem(getString(R.string.incognito_title)) { openIncognito() })
        items.add(MenuItem(
            if (chromeHidden) getString(R.string.exit_fullscreen_view)
            else getString(R.string.fullscreen_view)
        ) { toggleFullscreen() })
        items.add(MenuItem(
            if (pointerMode) getString(R.string.mouse_pointer_off)
            else getString(R.string.mouse_pointer_on)
        ) { togglePointer() })
        items.add(MenuItem(
            if (AppSettings.hideSiteHeaders) getString(R.string.show_site_header)
            else getString(R.string.hide_site_header)
        ) { toggleSiteHeaders() })
        items.add(MenuItem(getString(R.string.settings)) { SettingsActivity.start(this) })
        items.add(MenuItem(getString(R.string.exit_browser)) { finish() })

        val panelHeight = min(dp(560), resources.displayMetrics.heightPixels - dp(80))
        val scroll = ScrollView(this).apply {
            isFocusable = false
            isVerticalScrollBarEnabled = false
            setBackgroundResource(R.drawable.bg_panel)
            layoutParams = FrameLayout.LayoutParams(
                min(dp(400), resources.displayMetrics.widthPixels - dp(60)),
                panelHeight,
                Gravity.END or Gravity.CENTER_VERTICAL
            ).apply { marginEnd = dp(16) }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        scroll.addView(column, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        column.addView(TextView(this).apply {
            text = getString(R.string.menu)
            setTextColor(OpenBrowserApp.palette.text)
            textSize = 18f
            setPadding(dp(10), 0, 0, dp(10))
        })

        var firstFocus: View? = null
        val rows = mutableListOf<View>()
        items.forEach { item ->
            val row = menuRow(item)
            column.addView(row)
            rows.add(row)
            if (firstFocus == null && item.action != null) firstFocus = row
        }
        // Keep D-pad focus inside the menu. Without the wrap, Up from the first
        // row jumps to the toolbar behind the scrim and the menu stops responding.
        rows.forEach { it.id = View.generateViewId() }
        if (rows.size > 1) {
            rows.first().nextFocusUpId = rows.last().id
            rows.last().nextFocusDownId = rows.first().id
        }

        if (blockedRequests.get() > 0) {
            column.addView(TextView(this).apply {
                text = getString(R.string.blocked_requests, blockedRequests.get())
                setTextColor(OpenBrowserApp.palette.dim)
                textSize = 10f
                setPadding(dp(10), dp(10), 0, 0)
            })
        }
        showOverlay(scroll, firstFocus)
    }

    private fun menuRow(item: MenuItem): View {
        val palette = OpenBrowserApp.palette
        val card = FocusCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { bottomMargin = dp(4) }
            cornerRadiusPx = dpf(12f)
            fillColor = Color.TRANSPARENT
            focusedFillColor = palette.surface
            strokeColor = Color.TRANSPARENT
            animateScale = false
            contentDescription = item.label
        }
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
        }
        holder.addView(TextView(this).apply {
            text = item.label
            setTextColor(palette.text)
            textSize = 13f
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (!item.value.isNullOrBlank()) {
            holder.addView(TextView(this).apply {
                text = item.value
                setTextColor(palette.muted)
                textSize = 11f
            })
        }
        card.addView(holder, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        if (item.action == null) {
            card.isFocusable = false
            card.isClickable = false
        } else {
            card.setOnClickListener {
                hideOverlay()
                item.action.invoke()
            }
        }
        return card
    }

    private fun showTabs() {
        if (videoFullscreen || overlay != null) return
        val palette = OpenBrowserApp.palette
        val panelHeight = min(dp(560), resources.displayMetrics.heightPixels - dp(80))
        val scroll = ScrollView(this).apply {
            isFocusable = false
            isVerticalScrollBarEnabled = false
            setBackgroundResource(R.drawable.bg_panel)
            layoutParams = FrameLayout.LayoutParams(
                min(dp(720), resources.displayMetrics.widthPixels - dp(80)),
                panelHeight,
                Gravity.CENTER
            )
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        scroll.addView(column, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        column.addView(TextView(this).apply {
            text = getString(R.string.tabs_title)
            setTextColor(palette.text)
            textSize = 18f
            setPadding(dp(8), 0, 0, dp(10))
        })

        var firstFocus: View? = null
        var activeRow: View? = null
        tabs.forEach { tab ->
            val row = tabRow(tab)
            column.addView(row)
            if (tab === activeTab) activeRow = row
            if (firstFocus == null) firstFocus = row
        }

        val newTabRow = menuRow(MenuItem(getString(R.string.new_tab)) {
            newTab(null, select = true)
        })
        column.addView(newTabRow)
        if (firstFocus == null) firstFocus = newTabRow

        if (closedTabs.isNotEmpty()) {
            column.addView(TextView(this).apply {
                text = getString(R.string.recently_closed).uppercase()
                setTextColor(palette.dim)
                textSize = 10f
                letterSpacing = 0.12f
                setPadding(dp(10), dp(14), 0, dp(8))
            })
            closedTabs.toList().forEach { closed ->
                val row = menuRow(MenuItem(closed.title, getString(R.string.reopen)) {
                    reopenClosed(closed)
                })
                column.addView(row)
            }
        }
        showOverlay(scroll, activeRow ?: firstFocus)
    }

    private fun tabRow(tab: Tab): View {
        val palette = OpenBrowserApp.palette
        val card = FocusCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(58)
            ).apply { bottomMargin = dp(6) }
            cornerRadiusPx = dpf(14f)
            fillColor = if (tab === activeTab) palette.surfaceFocused else palette.surface
            focusedFillColor = palette.surfaceFocused
            strokeColor = palette.stroke
            animateScale = false
            contentDescription = tab.title
        }
        val holder = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(10), 0)
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            tag = "tab_title_${tab.id}"
            text = tab.title.ifBlank {
                if (tab.startPage) getString(R.string.app_name) else Urls.displayUrl(tab.url ?: "")
            }
            setTextColor(palette.text)
            textSize = 13f
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        texts.addView(title)
        texts.addView(TextView(this).apply {
            text = if (tab.startPage) getString(R.string.internal_page)
            else Urls.displayUrl(tab.url ?: getString(R.string.tab_untitled))
            setTextColor(palette.muted)
            textSize = 10f
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(2), 0, 0)
        })
        holder.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val close = FocusCardView(this).apply {
            cornerRadiusPx = dpf(10f)
            fillColor = Color.TRANSPARENT
            focusedFillColor = palette.surface
            strokeColor = Color.TRANSPARENT
            animateScale = false
            contentDescription = getString(R.string.close_tab)
            setOnClickListener {
                if (closeTab(tab)) showTabs() else hideOverlay()
            }
        }
        close.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(palette.muted)
            contentDescription = null
        }, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER))
        holder.addView(close, LinearLayout.LayoutParams(dp(36), dp(36)))

        card.addView(holder, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        card.setOnClickListener {
            selectTab(tab)
            hideOverlay()
        }
        return card
    }

    private fun reopenClosed(closed: ClosedTab) {
        closedTabs.remove(closed)
        saveClosedTabs()
        hideOverlay()
        newTab(closed.url, select = true)
    }

    private fun updateTabRow(tab: Tab) {
        val view = overlayHost.findViewWithTag<TextView>("tab_title_${tab.id}") ?: return
        view.text = tab.title.ifBlank {
            if (tab.startPage) getString(R.string.app_name) else Urls.displayUrl(tab.url ?: "")
        }
    }

    private fun showOverlay(content: View, focus: View?) {
        hideOverlay()
        val scrim = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(215, 4, 6, 15))
            isClickable = true
            isFocusable = false
            setOnClickListener { hideOverlay() }
        }
        scrim.addView(content)
        overlayHost.removeAllViews()
        overlayHost.addView(scrim, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        overlayHost.setVisible(true)
        overlay = scrim
        focus?.post { focus.requestFocus() }
    }

    private fun hideOverlay() {
        if (overlay == null) return
        overlay = null
        overlayHost.removeAllViews()
        overlayHost.setVisible(false)
        activeTab?.webView?.requestFocus()
        scheduleChromeAutoHide()
    }

    // ------------------------------------------------------------ page tools

    private fun toggleBookmark() {
        val tab = activeTab ?: return
        val url = tab.url ?: return
        val title = tab.title.ifBlank { Urls.host(url) }
        scope.launch {
            val exists = BookmarkRepository.exists(this@BrowserActivity, url)
            if (exists) {
                BookmarkRepository.removeByUrl(this@BrowserActivity, url)
                toast(getString(R.string.bookmark_removed))
            } else {
                BookmarkRepository.add(this@BrowserActivity, url, title)
                toast(getString(R.string.bookmark_added))
            }
            if (!isFinishing && !isDestroyed) {
                bookmarkCheckedUrl = null
                updateChrome()
            }
        }
    }

    private fun openInAnotherApp(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val candidates = packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
        if (candidates.isEmpty()) {
            toast(getString(R.string.action_failed))
            return
        }
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.open_in_app)))
        } catch (e: Exception) {
            toast(getString(R.string.action_failed))
        }
    }

    private fun openHomeTab() {
        val tab = activeTab ?: return
        loadStartPage(tab)
        activeTab?.webView?.requestFocus()
    }

    private fun toggleDesktop() {
        desktopMode = !desktopMode
        val ua = userAgent(desktopMode)
        tabs.forEach { it.webView?.settings?.userAgentString = ua }
        activeTab?.webView?.reload()
        toast(getString(if (desktopMode) R.string.desktop_site else R.string.mobile_site))
    }

    private fun changeZoom(delta: Int) {
        zoom = (zoom + delta).coerceIn(50, 200)
        tabs.forEach { it.webView?.settings?.textZoom = zoom }
        toast(getString(R.string.zoom_value, zoom))
    }

    private fun startFind() {
        keyboardMode = KeyboardMode.FIND
        keyboard.allowEmptySubmit = false
        keyboard.show(
            "",
            getString(R.string.find_in_page),
            getString(R.string.search_action)
        )
    }

    private fun showSiteSettings() {
        val tab = activeTab ?: return
        val url = tab.url ?: return
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val host = Urls.host(url)
        val desktopOn = SiteSettings.desktop(host) ?: desktopMode
        val zoomNow = SiteSettings.zoom(host) ?: zoom
        Dialogs.singleChoice(
            this,
            getString(R.string.site_settings_title, host),
            listOf(
                getString(if (desktopOn) R.string.site_desktop_on else R.string.site_desktop_off),
                getString(R.string.site_zoom_value, zoomNow),
                getString(R.string.site_reset)
            ),
            0
        ) { index ->
            when (index) {
                0 -> {
                    SiteSettings.setDesktop(host, !desktopOn)
                    applySiteOverridesAndReload(tab, host)
                }
                1 -> chooseSiteZoom(tab, host)
                2 -> {
                    SiteSettings.clear(host)
                    applySiteOverridesAndReload(tab, host)
                }
            }
        }
    }

    private fun chooseSiteZoom(tab: Tab, host: String) {
        val levels = listOf(75, 90, 100, 110, 125, 150, 175, 200)
        val current = SiteSettings.zoom(host)
        val labels = mutableListOf(getString(R.string.site_zoom_default))
        labels.addAll(levels.map { getString(R.string.zoom_value, it) })
        val checked = if (current == null) 0 else (levels.indexOf(current) + 1).coerceAtLeast(0)
        Dialogs.singleChoice(
            this,
            getString(R.string.site_settings_title, host),
            labels,
            checked
        ) { index ->
            if (index == 0) SiteSettings.clearZoom(host) else SiteSettings.setZoom(host, levels[index - 1])
            applySiteOverridesAndReload(tab, host)
        }
    }

    private fun applySiteOverridesAndReload(tab: Tab, host: String) {
        val wv = tab.webView ?: return
        applySiteOverrides(wv, tab.url)
        wv.reload()
        toast(getString(R.string.settings_saved))
    }

    private fun applySiteOverrides(wv: WebView, url: String?) {
        if (url == null || (!url.startsWith("http://") && !url.startsWith("https://"))) return
        val host = Urls.host(url)
        wv.settings.userAgentString = userAgent(SiteSettings.desktop(host) ?: desktopMode)
        wv.settings.textZoom = SiteSettings.zoom(host) ?: zoom
    }

    private fun toggleReader() {        val wv = activeTab?.webView ?: return
        if (readerOpen) {
            wv.evaluateJavascript("window.__obReaderClose&&window.__obReaderClose()", null)
            readerOpen = false
            return
        }
        if (activeTab?.startPage == true) {
            toast(getString(R.string.reader_unavailable))
            return
        }
        val dark = AppSettings.theme.dark
        wv.evaluateJavascript("window.__obReader&&window.__obReader($dark)") { result ->
            if (result == "false" || result == "null") {
                toast(getString(R.string.reader_unavailable))
            } else {
                readerOpen = true
            }
        }
    }

    private fun sharePage() {
        val url = activeTab?.url ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.share)))
        } catch (e: Exception) {
            toast(getString(R.string.action_failed))
        }
    }

    private fun copyUrl() {
        val url = activeTab?.url ?: return
        try {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name), url))
            toast(getString(R.string.link_copied))
        } catch (e: Exception) {
            toast(getString(R.string.action_failed))
        }
    }

    private fun showPageInfo() {
        val tab = activeTab ?: return
        val url = tab.url ?: return
        val security = getString(
            if (Urls.isHttps(url)) R.string.protected_site else R.string.not_secure
        )
        val dialog = Dialogs.message(
            this,
            getString(R.string.page_info),
            getString(R.string.page_info_body, url, security)
        )
        dialog.setOnDismissListener { activeTab?.webView?.requestFocus() }
    }

    private fun openIncognito() {
        startActivity(Intent(this, BrowserActivity::class.java).putExtra(EXTRA_INCOGNITO, true))
    }

    fun onPageLinkOptions(tabId: Long, url: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (tab !== activeTab) return
        val options = listOf(
            getString(R.string.open_link),
            getString(R.string.open_in_new_tab),
            getString(R.string.copy_link),
            getString(R.string.download_link)
        )
        val dialog = Dialogs.options(this, getString(R.string.link_options), options) { index ->
            when (index) {
                0 -> navigate(tab, url)
                1 -> newTab(url, select = true)
                2 -> {
                    try {
                        val clipboard = getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText(getString(R.string.app_name), url)
                        )
                        toast(getString(R.string.link_copied))
                    } catch (e: Exception) {
                        toast(getString(R.string.action_failed))
                    }
                }
                3 -> {
                    val ua = tab.webView?.settings?.userAgentString
                    onDownloadRequested(url, ua, null, null)
                }
            }
        }
        dialog.setOnDismissListener { activeTab?.webView?.requestFocus() }
    }

    // --------------------------------------------------------------- video

    private fun enterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
            return
        }
        customView = view
        customViewCallback = callback
        hideOverlay()
        fullscreenContainer.addView(
            view,
            0,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        fullscreenContainer.setVisible(true)
        chromeRoot.setVisible(false)
        videoFullscreen = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.removeCallbacks(videoPoll)
        handler.post(videoPoll)
        videoPlay.post { videoPlay.requestFocus() }
    }

    private fun exitFullscreen() {
        if (!videoFullscreen && customView == null) return
        videoFullscreen = false
        handler.removeCallbacks(videoPoll)
        val view = customView
        if (view != null) {
            fullscreenContainer.removeView(view)
        }
        customView = null
        fullscreenContainer.setVisible(false)
        chromeRoot.setVisible(true)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val callback = customViewCallback
        customViewCallback = null
        try {
            callback?.onCustomViewHidden()
        } catch (ignored: Exception) {
        }
        activeTab?.webView?.requestFocus()
        updateChrome()
    }

    private fun videoCommand(action: String, arg: Int) {
        val script = "window.__obVideo&&window.__obVideo('$action',$arg)"
        activeTab?.webView?.evaluateJavascript(script, null)
    }

    private fun pollVideoState() {
        val wv = activeTab?.webView ?: return
        wv.evaluateJavascript(
            "(function(){try{return window.__obVideo?window.__obVideo('state'):null}catch(e){return null}})()"
        ) { raw ->
            if (!videoFullscreen || raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
            try {
                val state = JSONObject(raw)
                val playing = state.optBoolean("playing")
                val current = state.optDouble("current", 0.0)
                val duration = state.optDouble("duration", 0.0)
                videoPlayIcon.setImageResource(
                    if (playing) R.drawable.ic_pause else R.drawable.ic_play
                )
                videoPlay.contentDescription =
                    getString(if (playing) R.string.video_pause else R.string.video_play)
                videoTime.text = if (duration > 0) {
                    "${formatTime(current)} / ${formatTime(duration)}"
                } else {
                    ""
                }
            } catch (ignored: Exception) {
            }
        }
    }

    private fun formatTime(seconds: Double): String {
        if (!seconds.isFinite() || seconds < 0) return "0:00"
        val total = seconds.toLong()
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val secs = total % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, secs)
        }
    }

    // ------------------------------------------------- display and pointer

    private fun setupPointer() {
        pointerView = ImageView(this).apply {
            setImageResource(R.drawable.ic_pointer)
            contentDescription = getString(R.string.mouse_pointer_on)
            visibility = View.GONE
            elevation = dpf(24f)
        }
    }

    /** Keeps the cursor above the page; tabs clear the container when they change. */
    private fun attachPointer() {
        val p = pointerView ?: return
        if (p.parent !== webContainer) {
            webContainer.addView(p, FrameLayout.LayoutParams(dp(26), dp(34)))
        }
        p.bringToFront()
        p.visibility = if (pointerMode) View.VISIBLE else View.GONE
        p.translationX = pointerX
        p.translationY = pointerY
    }

    private fun togglePointer() {
        pointerMode = !pointerMode
        if (pointerMode) {
            webContainer.post {
                attachPointer()
                if (pointerX <= 0f && pointerY <= 0f) {
                    pointerX = ((webContainer.width - pointerView.width) / 2).coerceAtLeast(0).toFloat()
                    pointerY = ((webContainer.height - pointerView.height) / 2).coerceAtLeast(0).toFloat()
                }
                applyPointerPosition()
            }
            toast(getString(R.string.pointer_hint))
        } else {
            pointerView.visibility = View.GONE
            if (headerPeek) headerPeek(false)
            activeTab?.webView?.requestFocus()
        }
    }

    private fun movePointer(dx: Float, dy: Float) {
        val maxX = (webContainer.width - pointerView.width).coerceAtLeast(0).toFloat()
        val maxY = (webContainer.height - pointerView.height).coerceAtLeast(0).toFloat()
        pointerX = (pointerX + dx).coerceIn(0f, maxX)
        pointerY = (pointerY + dy).coerceIn(0f, maxY)
        applyPointerPosition()
        dispatchPointerHover()
        if (AppSettings.fullscreen) {
            if (pointerY <= dp(12).toFloat()) {
                handler.removeCallbacks(autoHideChrome)
                if (chromeHidden) setChromeHidden(false)
            } else if (!chromeHidden) {
                scheduleChromeAutoHide()
            }
        }
        if (AppSettings.hideSiteHeaders) headerPeek(pointerY < dp(72))
    }

    private fun applyPointerPosition() {
        pointerView.translationX = pointerX
        pointerView.translationY = pointerY
    }

    private fun dispatchPointerHover() {
        val wv = activeTab?.webView ?: return
        val now = SystemClock.uptimeMillis()
        try {
            val event = MotionEvent.obtain(
                now, now, MotionEvent.ACTION_HOVER_MOVE,
                pointerX + pointerView.width * 0.3f,
                pointerY + pointerView.height * 0.1f,
                0
            )
            event.source = InputDevice.SOURCE_MOUSE
            wv.dispatchGenericMotionEvent(event)
            event.recycle()
        } catch (ignored: Exception) {
        }
    }

    private fun clickPointer() {
        val wv = activeTab?.webView ?: return
        val x = pointerX + pointerView.width * 0.3f
        val y = pointerY + pointerView.height * 0.1f
        val now = SystemClock.uptimeMillis()
        try {
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
            val up = MotionEvent.obtain(now, now + 60, MotionEvent.ACTION_UP, x, y, 0)
            wv.dispatchTouchEvent(down)
            wv.dispatchTouchEvent(up)
            down.recycle()
            up.recycle()
        } catch (ignored: Exception) {
        }
    }

    private fun headerPeek(show: Boolean) {
        if (show == headerPeek) return
        headerPeek = show
        activeTab?.webView?.evaluateJavascript(
            "window.__obPeekHeaders&&window.__obPeekHeaders($show)",
            null
        )
    }

    private fun toggleFullscreen() {
        setChromeHidden(!chromeHidden)
        AppSettings.fullscreen = chromeHidden
        if (!chromeHidden) {
            addressCard.requestFocus()
            scheduleChromeAutoHide()
        }
    }

    private fun setChromeHidden(hidden: Boolean, focusPage: Boolean = false) {
        chromeHidden = hidden
        chromeRoot.setVisible(!hidden)
        // The browser stays immersive for the whole session; full screen only
        // controls the browser header. Showing the bars again after hiding them
        // makes the system lay the window out edge to edge, which overlaps chrome.
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        if (focusPage) activeTab?.webView?.requestFocus()
    }

    private fun scheduleChromeAutoHide() {
        handler.removeCallbacks(autoHideChrome)
        if (AppSettings.fullscreen && !chromeHidden && overlay == null) {
            handler.postDelayed(autoHideChrome, 4000L)
        }
    }

    private fun toggleSiteHeaders() {
        AppSettings.hideSiteHeaders = !AppSettings.hideSiteHeaders
        appliedHideHeaders = AppSettings.hideSiteHeaders
        applySiteHeaders()
    }

    private fun applySiteHeaders() {
        val on = AppSettings.hideSiteHeaders
        tabs.forEach { tab ->
            tab.webView?.evaluateJavascript(
                "window.__obSetHideHeaders&&window.__obSetHideHeaders($on)",
                null
            )
        }
        if (!on) headerPeek = false
    }

    // --------------------------------------------------------- page bridge

    fun onReaderState(tabId: Long, open: Boolean) {
        if (activeTab?.id == tabId) readerOpen = open
    }

    fun onPageReachedTop(tabId: Long) {
        if (activeTab?.id != tabId || overlay != null || videoFullscreen) return
        if (chromeHidden) {
            setChromeHidden(false)
            scheduleChromeAutoHide()
        }
        addressCard.requestFocus()
    }

    fun onPageRequestedKeyboard(tabId: Long, initial: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (tab !== activeTab || overlay != null || videoFullscreen) return
        if (keyboard.isShowing) return
        keyboardMode = KeyboardMode.INPUT
        keyboard.allowEmptySubmit = true
        keyboard.show(
            initial,
            getString(R.string.keyboard_title),
            getString(R.string.keyboard_done)
        )
    }

    fun onInlineVideoPlaying(tabId: Long) {
        if (activeTab?.id != tabId) return
        keepScreenOn(true)
    }

    fun onVideoError(tabId: Long) {
        if (activeTab?.id != tabId) return
        toast(getString(R.string.video_failed))
    }

    // ------------------------------------------------------------ lifecycle

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        val url = intent?.getStringExtra(EXTRA_URL) ?: return
        newTab(url, select = true)
    }

    override fun onStart() {
        super.onStart()
        activeTab?.webView?.onResume()
    }

    override fun onResume() {
        super.onResume()
        if (AppSettings.theme != appliedTheme) {
            intent.removeExtra(EXTRA_URL)
            recreate()
            return
        }
        if (AppSettings.fullscreen != chromeHidden) {
            setChromeHidden(AppSettings.fullscreen)
        }
        if (AppSettings.hideSiteHeaders != appliedHideHeaders) {
            appliedHideHeaders = AppSettings.hideSiteHeaders
            applySiteHeaders()
        }
        activeTab?.webView?.onResume()
        updateChrome()
    }

    override fun onPause() {
        super.onPause()
        saveSession()
        if (videoFullscreen) exitFullscreen()
        activeTab?.webView?.onPause()
        if (!incognito) {
            try {
                CookieManager.getInstance().flush()
            } catch (ignored: Exception) {
            }
        }
    }

    override fun onStop() {
        super.onStop()
        activeTab?.webView?.onPause()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            tabs.filter { it !== activeTab && it.webView != null }.forEach { destroyTabWebView(it) }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        tabs.filter { it !== activeTab && it.webView != null }.forEach { destroyTabWebView(it) }
    }

    override fun onDestroy() {
        saveSession()
        handler.removeCallbacksAndMessages(null)
        if (videoFullscreen || customView != null) {
            exitFullscreen()
        }
        tabs.forEach { tab ->
            tab.webView?.let { wv ->
                try {
                    wv.stopLoading()
                    wv.destroy()
                } catch (ignored: Exception) {
                }
            }
            tab.webView = null
        }
        if (incognito) {
            try {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
                WebViewDatabase.getInstance(this).clearFormData()
            } catch (ignored: Exception) {
            }
            CookieManager.getInstance().setAcceptCookie(true)
        }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBackPressed() {
        if (overlay != null) {
            hideOverlay()
            return
        }
        if (videoFullscreen) {
            exitFullscreen()
            return
        }
        if (pageErrorVisible) {
            hideError()
            val wv = activeTab?.webView
            if (wv?.canGoBack() == true) wv.goBack()
            else activeTab?.let { loadStartPage(it) }
            return
        }
        if (keyboard.isShowing) {
            keyboard.hide()
            return
        }
        if (readerOpen) {
            activeTab?.webView?.evaluateJavascript("window.__obReaderClose&&window.__obReaderClose()", null)
            readerOpen = false
            return
        }
        if (pointerMode) {
            togglePointer()
            return
        }
        val wv = activeTab?.webView
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
            return
        }
        if (tabs.size > 1) {
            activeTab?.let { closeTab(it) }
            return
        }
        super.onBackPressed()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            if (videoFullscreen) return true
            if (chromeHidden) setChromeHidden(false)
            if (overlay != null) hideOverlay() else showMenu()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (pointerMode && overlay == null && !videoFullscreen && !keyboard.isShowing) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                // Small taps for precision, faster movement while the key repeats.
                val step = dp(18 + event.repeatCount.coerceAtMost(12) * 6).toFloat()
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { movePointer(-step, 0f); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { movePointer(step, 0f); return true }
                    KeyEvent.KEYCODE_DPAD_UP -> { movePointer(0f, -step); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> { movePointer(0f, step); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER -> { clickPointer(); return true }
                }
            } else if (event.action == KeyEvent.ACTION_UP) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER -> return true
                }
            }
        }
        val wv = activeTab?.webView
        if (wv != null && overlay == null && !videoFullscreen && !keyboard.isShowing && wv.hasFocus()) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        val dir = when (event.keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP -> "up"
                            KeyEvent.KEYCODE_DPAD_DOWN -> "down"
                            KeyEvent.KEYCODE_DPAD_LEFT -> "left"
                            else -> "right"
                        }
                        wv.evaluateJavascript(
                            "window.__obNav&&window.__obNav('$dir')",
                            null
                        )
                        return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_SPACE -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        centerDownAt = event.eventTime
                        centerLongFired = false
                        handler.postDelayed(centerLongRunnable, 600L)
                        return true
                    }
                    if (event.action == KeyEvent.ACTION_UP) {
                        handler.removeCallbacks(centerLongRunnable)
                        val fired = centerLongFired
                        centerDownAt = 0L
                        if (!fired) {
                            wv.evaluateJavascript(
                                "window.__obActivate&&window.__obActivate()",
                                null
                            )
                        }
                        return true
                    }
                }
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN && !keyboard.isShowing) {
            val code = event.keyCode
            if (videoFullscreen) {
                when (code) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_HEADSETHOOK -> {
                        videoCommand("toggle", 0)
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        videoCommand("play", 0)
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        videoCommand("pause", 0)
                        return true
                    }
                }
            } else {
                when (code) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    KeyEvent.KEYCODE_HEADSETHOOK -> {
                        videoCommand("toggle", 0)
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> {
                        videoCommand("play", 0)
                        return true
                    }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        videoCommand("pause", 0)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_INCOGNITO = "incognito"
        private const val START_BASE = "https://start.openbrowser.local/"
        private const val REQ_FILE = 7001
        private const val REQ_PERMISSION = 7002
        private const val REQ_LOCATION = 7003
        private const val REQ_STORAGE = 7004
        private const val MAX_STRIP_TABS = 4

        fun start(context: Context, url: String?, incognito: Boolean) {
            val intent = Intent(context, BrowserActivity::class.java).apply {
                if (url != null) putExtra(EXTRA_URL, url)
                putExtra(EXTRA_INCOGNITO, incognito)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
        }
    }
}
