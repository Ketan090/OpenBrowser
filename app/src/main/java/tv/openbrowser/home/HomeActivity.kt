package tv.openbrowser.home

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R
import tv.openbrowser.browser.BrowserActivity
import tv.openbrowser.core.AppSettings
import tv.openbrowser.core.ThemeMode
import tv.openbrowser.core.Urls
import tv.openbrowser.data.HistoryEntry
import tv.openbrowser.data.HistoryRepository
import tv.openbrowser.data.Shortcut
import tv.openbrowser.data.ShortcutRepository
import tv.openbrowser.library.LibraryActivity
import tv.openbrowser.settings.SettingsActivity
import tv.openbrowser.ui.BaseActivity
import tv.openbrowser.ui.Dialogs
import tv.openbrowser.ui.FocusCardView
import tv.openbrowser.ui.GradientBackgroundView
import tv.openbrowser.ui.KeyboardOverlay
import tv.openbrowser.ui.NavSection
import tv.openbrowser.ui.SidebarView
import tv.openbrowser.ui.dp
import tv.openbrowser.ui.setVisible
import tv.openbrowser.ui.setTextIfChanged
import tv.openbrowser.ui.toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HomeActivity : BaseActivity() {

    private lateinit var background: GradientBackgroundView
    private lateinit var sidebar: SidebarView
    private lateinit var menuButton: FocusCardView
    private lateinit var searchCard: FocusCardView
    private lateinit var searchText: TextView
    private lateinit var voiceButton: FocusCardView
    private lateinit var shortcutList: RecyclerView
    private lateinit var recentList: RecyclerView
    private lateinit var recentEmpty: TextView
    private lateinit var networkIcon: ImageView
    private lateinit var networkText: TextView
    private lateinit var clockView: TextView
    private lateinit var dateView: TextView
    private lateinit var shortcutAdapter: ShortcutAdapter
    private lateinit var recentAdapter: RecentAdapter
    private lateinit var keyboard: KeyboardOverlay

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            clockHandler.postDelayed(this, 20_000L)
        }
    }
    private val networkReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateNetwork()
        }
    }

    private var appliedTheme: ThemeMode = ThemeMode.MIDNIGHT
    private var pendingFocusUrl: String? = null
    private var keyboardMode = KeyboardMode.SEARCH
    private var pendingSiteUrl: String? = null
    private var receiverRegistered = false

    private enum class KeyboardMode { SEARCH, ADD_URL, ADD_NAME }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        appliedTheme = AppSettings.theme
        bindViews()
        applyPalette()

        sidebar.setSelected(NavSection.HOME)
        sidebar.onSelect = ::onSidebarSelected

        shortcutAdapter = ShortcutAdapter(
            onOpen = { openShortcut(it) },
            onLongPress = { showShortcutOptions(it) },
            onAdd = { startAddSite() }
        )
        recentAdapter = RecentAdapter(
            onOpen = { openUrl(it.url, it.url) },
            onLongPress = { showRecentOptions(it) }
        )
        shortcutList.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        shortcutList.adapter = shortcutAdapter
        shortcutList.setHasFixedSize(true)
        recentList.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        recentList.adapter = recentAdapter
        recentList.setHasFixedSize(true)

        keyboard = KeyboardOverlay(this)
        keyboard.onSubmit = { onKeyboardSubmit(it) }
        keyboard.onDismiss = {
            if (!isFinishing && !keyboard.isShowing) {
                searchCard.requestFocus()
            }
        }

        searchCard.setOnClickListener { openSearchKeyboard() }
        voiceButton.setOnClickListener { startVoiceSearch() }
        menuButton.setOnClickListener { toggleSidebar() }
        findViewById<FocusCardView>(R.id.header_settings).setOnClickListener {
            SettingsActivity.start(this)
        }

        updateClock()
        updateNetwork()
        updateVoiceVisibility()
        loadData(initial = true)
        window.decorView.post { searchCard.requestFocus() }
    }

    private fun bindViews() {
        background = findViewById(R.id.background)
        sidebar = findViewById(R.id.sidebar)
        menuButton = findViewById(R.id.menu_button)
        searchCard = findViewById(R.id.search_card)
        searchText = findViewById(R.id.search_text)
        voiceButton = findViewById(R.id.voice_button)
        shortcutList = findViewById(R.id.shortcut_list)
        recentList = findViewById(R.id.recent_list)
        recentEmpty = findViewById(R.id.recent_empty)
        networkIcon = findViewById(R.id.network_icon)
        networkText = findViewById(R.id.network_text)
        clockView = findViewById(R.id.header_clock)
        dateView = findViewById(R.id.header_date)
    }

    private fun applyPalette() {
        val palette = OpenBrowserApp.palette
        background.applyPalette(palette)
        sidebar.applyPalette(palette)
        searchCard.applyPalette(palette)
        voiceButton.applyPalette(palette)
        menuButton.applyPalette(palette)
        findViewById<FocusCardView>(R.id.header_settings).applyPalette(palette)
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            registerReceiver(networkReceiver, IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION))
            receiverRegistered = true
        }
        clockHandler.removeCallbacks(clockTick)
        clockHandler.post(clockTick)
    }

    override fun onResume() {
        super.onResume()
        if (AppSettings.theme != appliedTheme) {
            recreate()
            return
        }
        updateVoiceVisibility()
        updateNetwork()
        loadData(initial = false)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && currentFocus == null && ::searchCard.isInitialized) {
            searchCard.requestFocus()
        }
    }

    override fun onStop() {
        super.onStop()
        clockHandler.removeCallbacks(clockTick)
        if (receiverRegistered) {
            try {
                unregisterReceiver(networkReceiver)
            } catch (ignored: Exception) {
            }
            receiverRegistered = false
        }
    }

    override fun onDestroy() {
        scope.cancel()
        clockHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun loadData(initial: Boolean) {
        scope.launch {
            ShortcutRepository.ensureSeeded(this@HomeActivity)
            val shortcuts = ShortcutRepository.all(this@HomeActivity)
            val recents = HistoryRepository.recent(this@HomeActivity, 8)
            if (isFinishing || isDestroyed) return@launch
            shortcutAdapter.submit(shortcuts)
            recentAdapter.submit(recents)
            recentEmpty.setVisible(recents.isEmpty())
            if (initial) {
                searchCard.requestFocus()
            } else {
                restoreFocus()
            }
        }
    }

    private fun restoreFocus() {
        val target = pendingFocusUrl ?: return
        pendingFocusUrl = null
        val shortcutIndex = shortcutAdapter.indexOfUrl(target)
        if (shortcutIndex >= 0) {
            shortcutList.post {
                shortcutList.scrollToPosition(shortcutIndex)
                shortcutList.findViewHolderForAdapterPosition(shortcutIndex)?.itemView?.requestFocus()
            }
            return
        }
        val recentIndex = recentAdapter.indexOfUrl(target)
        if (recentIndex >= 0) {
            recentList.post {
                recentList.scrollToPosition(recentIndex)
                recentList.findViewHolderForAdapterPosition(recentIndex)?.itemView?.requestFocus()
            }
        }
    }

    private fun onSidebarSelected(section: NavSection) {
        hideSidebar(focusMenu = false)
        when (section) {
            NavSection.HOME -> searchCard.requestFocus()
            NavSection.BOOKMARKS -> LibraryActivity.start(this, LibraryActivity.SECTION_BOOKMARKS)
            NavSection.HISTORY -> LibraryActivity.start(this, LibraryActivity.SECTION_HISTORY)
            NavSection.DOWNLOADS -> LibraryActivity.start(this, LibraryActivity.SECTION_DOWNLOADS)
            NavSection.INCOGNITO -> BrowserActivity.start(this, null, incognito = true)
            NavSection.SETTINGS -> SettingsActivity.start(this)
        }
    }

    private fun toggleSidebar() {
        if (sidebar.visibility == android.view.View.VISIBLE) {
            hideSidebar(focusMenu = true)
        } else {
            sidebar.visibility = android.view.View.VISIBLE
            sidebar.post { sidebar.focusSelected() }
        }
    }

    private fun hideSidebar(focusMenu: Boolean) {
        sidebar.visibility = android.view.View.GONE
        if (focusMenu) menuButton.requestFocus()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (sidebar.visibility == android.view.View.VISIBLE) {
            hideSidebar(focusMenu = true)
        } else {
            super.onBackPressed()
        }
    }

    private fun openShortcut(shortcut: Shortcut) {
        openUrl(shortcut.url, shortcut.url)
    }

    private fun openUrl(url: String, focusKey: String?) {
        pendingFocusUrl = focusKey
        BrowserActivity.start(this, url, incognito = false)
    }

    private fun showShortcutOptions(shortcut: Shortcut) {
        val options = mutableListOf(
            getString(R.string.open),
            getString(R.string.move_left),
            getString(R.string.move_right),
            getString(R.string.remove_site)
        )
        Dialogs.options(this, shortcut.title, options) { index ->
            when (index) {
                0 -> openShortcut(shortcut)
                1 -> moveShortcut(shortcut, -1)
                2 -> moveShortcut(shortcut, 1)
                3 -> removeShortcut(shortcut)
            }
        }
    }

    private fun moveShortcut(shortcut: Shortcut, delta: Int) {
        scope.launch {
            val moved = ShortcutRepository.move(this@HomeActivity, shortcut.id, delta)
            if (moved) {
                loadData(initial = false)
                shortcutList.post {
                    val index = shortcutAdapter.indexOfUrl(shortcut.url)
                    if (index >= 0) {
                        shortcutList.findViewHolderForAdapterPosition(index)?.itemView?.requestFocus()
                    }
                }
            }
        }
    }

    private fun removeShortcut(shortcut: Shortcut) {
        Dialogs.confirm(
            this,
            getString(R.string.remove_site),
            getString(R.string.remove_site) + " — " + shortcut.title,
            getString(R.string.remove)
        ) {
            scope.launch {
                ShortcutRepository.remove(this@HomeActivity, shortcut.id)
                loadData(initial = false)
                toast(getString(R.string.site_removed))
            }
        }
    }

    private fun showRecentOptions(entry: HistoryEntry) {
        Dialogs.options(
            this,
            entry.title.ifBlank { Urls.host(entry.url) },
            listOf(getString(R.string.open), getString(R.string.delete_entry))
        ) { index ->
            when (index) {
                0 -> openUrl(entry.url, entry.url)
                1 -> scope.launch {
                    HistoryRepository.delete(this@HomeActivity, entry.id)
                    loadData(initial = false)
                    toast(getString(R.string.entry_deleted))
                }
            }
        }
    }

    private fun openSearchKeyboard() {
        keyboardMode = KeyboardMode.SEARCH
        keyboard.show(
            "",
            getString(R.string.keyboard_title),
            getString(R.string.search_action)
        )
    }

    private fun startAddSite() {
        keyboardMode = KeyboardMode.ADD_URL
        keyboard.show(
            "",
            getString(R.string.add_site_title),
            getString(R.string.next)
        )
    }

    private fun onKeyboardSubmit(value: String) {
        when (keyboardMode) {
            KeyboardMode.SEARCH -> {
                val url = Urls.resolve(value)
                if (url != null) openUrl(url, null)
            }

            KeyboardMode.ADD_URL -> {
                if (!Urls.looksLikeAddress(value)) {
                    toast(getString(R.string.site_invalid))
                    keyboardMode = KeyboardMode.ADD_URL
                    clockHandler.post {
                        keyboard.show(value, getString(R.string.add_site_title), getString(R.string.next))
                    }
                    return
                }
                val url = Urls.resolve(value) ?: return
                pendingSiteUrl = url
                keyboardMode = KeyboardMode.ADD_NAME
                clockHandler.post {
                    keyboard.show(
                        Urls.host(url),
                        getString(R.string.site_name),
                        getString(R.string.add)
                    )
                }
            }

            KeyboardMode.ADD_NAME -> {
                val url = pendingSiteUrl ?: return
                val title = value.ifBlank { Urls.host(url) }
                scope.launch {
                    ShortcutRepository.add(
                        this@HomeActivity,
                        url,
                        title,
                        ShortcutRepository.accentFor(Urls.host(url))
                    )
                    pendingSiteUrl = null
                    keyboardMode = KeyboardMode.SEARCH
                    loadData(initial = false)
                    toast(getString(R.string.site_added))
                }
            }
        }
    }

    private fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_search))
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_VOICE)
        } catch (e: ActivityNotFoundException) {
            toast(getString(R.string.voice_unavailable))
            voiceButton.setVisible(false)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_VOICE && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                val url = Urls.resolve(spoken)
                if (url != null) openUrl(url, null)
            }
        }
    }

    private fun updateVoiceVisibility() {
        val available = AppSettings.voiceSearch && isVoiceSearchAvailable()
        voiceButton.setVisible(available)
    }

    private fun isVoiceSearchAvailable(): Boolean {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        return packageManager.queryIntentActivities(intent, 0).isNotEmpty()
    }

    private fun updateClock() {
        val now = Date()
        val is24 = DateFormat.is24HourFormat(this)
        clockView.text = SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(now)
        dateView.text = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now)
    }

    private fun updateNetwork() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val network = cm?.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val label = when {
            !online -> getString(R.string.offline)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> getString(R.string.wifi)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> getString(R.string.ethernet)
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> getString(R.string.mobile_network)
            else -> getString(R.string.online)
        }
        networkText.setTextIfChanged(label)
        networkIcon.setImageResource(if (online) R.drawable.ic_wifi else R.drawable.ic_wifi_off)
        networkIcon.setColorFilter(
            if (online) getColor(R.color.ob_success) else getColor(R.color.ob_warning)
        )
    }

    // Deterministic D-pad flow: search -> favourites -> recents -> search.
    // Android's default focus finder otherwise jumps sideways to the sidebar
    // because it scores the nearest focusable rectangle, which feels wrong on TV.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val focused = currentFocus
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (focused === searchCard || focused === voiceButton) {
                        if (focusShortcut(0)) return true
                    }
                    if (isInside(shortcutList, focused)) {
                        if (focusRecent(0)) return true
                    }
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    if (isInside(recentList, focused)) {
                        if (shortcutAdapter.itemCount == 0 || !focusShortcut(shortcutAdapter.itemCount - 1)) {
                            searchCard.requestFocus()
                        }
                        return true
                    }
                    if (isInside(shortcutList, focused)) {
                        searchCard.requestFocus()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isInside(container: View, child: View?): Boolean {
        var node: View? = child
        while (node != null) {
            if (node === container) return true
            node = (node.parent as? View)
        }
        return false
    }

    private fun focusShortcut(index: Int): Boolean {
        if (shortcutAdapter.itemCount == 0) return false
        val target = index.coerceIn(0, shortcutAdapter.itemCount - 1)
        shortcutList.post {
            shortcutList.scrollToPosition(target)
            shortcutList.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus()
        }
        return true
    }

    private fun focusRecent(index: Int): Boolean {
        if (recentAdapter.itemCount == 0) return false
        val target = index.coerceIn(0, recentAdapter.itemCount - 1)
        recentList.post {
            recentList.scrollToPosition(target)
            recentList.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus()
        }
        return true
    }

    companion object {
        private const val REQUEST_VOICE = 4101
    }
}
