package tv.openbrowser.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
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
import tv.openbrowser.core.Urls
import tv.openbrowser.data.Bookmark
import tv.openbrowser.data.BookmarkRepository
import tv.openbrowser.data.FaviconCodec
import tv.openbrowser.data.HistoryEntry
import tv.openbrowser.data.HistoryRepository
import tv.openbrowser.downloads.DownloadItem
import tv.openbrowser.downloads.DownloadsRepository
import tv.openbrowser.settings.SettingsActivity
import tv.openbrowser.ui.BaseActivity
import tv.openbrowser.ui.Dialogs
import tv.openbrowser.ui.FaviconView
import tv.openbrowser.ui.FocusCardView
import tv.openbrowser.ui.GradientBackgroundView
import tv.openbrowser.ui.NavSection
import tv.openbrowser.ui.SidebarView
import tv.openbrowser.ui.dp
import tv.openbrowser.ui.setVisible
import tv.openbrowser.ui.setTextIfChanged
import tv.openbrowser.ui.toast
import java.text.DateFormat
import java.util.Date

/**
 * One screen for Bookmarks, History and Downloads. The three lists share a row
 * layout and differ only in how rows are built and what long-press offers.
 */
class LibraryActivity : BaseActivity() {

    private lateinit var background: GradientBackgroundView
    private lateinit var sidebar: SidebarView
    private lateinit var titleView: TextView
    private lateinit var subtitleView: TextView
    private lateinit var actionCard: FocusCardView
    private lateinit var actionLabel: TextView
    private lateinit var list: RecyclerView
    private lateinit var emptyView: View
    private lateinit var emptyIcon: ImageView
    private lateinit var emptyText: TextView
    private lateinit var adapter: RowAdapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var section: Int = SECTION_BOOKMARKS
    private var poller: Runnable? = null
    private var loading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_library)

        section = intent.getIntExtra(EXTRA_SECTION, SECTION_BOOKMARKS)
        background = findViewById(R.id.background)
        sidebar = findViewById(R.id.sidebar)
        titleView = findViewById(R.id.library_title)
        subtitleView = findViewById(R.id.library_subtitle)
        actionCard = findViewById(R.id.library_action)
        actionLabel = findViewById(R.id.library_action_label)
        list = findViewById(R.id.library_list)
        emptyView = findViewById(R.id.library_empty)
        emptyIcon = findViewById(R.id.library_empty_icon)
        emptyText = findViewById(R.id.library_empty_text)

        background.applyPalette(OpenBrowserApp.palette)
        sidebar.applyPalette(OpenBrowserApp.palette)
        actionCard.applyPalette(OpenBrowserApp.palette)

        adapter = RowAdapter(
            onOpen = ::onRowClicked,
            onOptions = ::onRowLongPressed
        )
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        list.setHasFixedSize(true)

        sidebar.onSelect = ::onSidebarSelected
        actionCard.setOnClickListener { onHeaderAction() }

        applySection()
        load()
        window.decorView.post { focusFirst() }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent?.let {
            section = it.getIntExtra(EXTRA_SECTION, SECTION_BOOKMARKS)
            applySection()
            load()
        }
    }

    override fun onResume() {
        super.onResume()
        if (AppSettingsThemeChanged) {
            recreate()
            return
        }
        load()
        startPollingIfNeeded()
    }

    override fun onPause() {
        super.onPause()
        stopPolling()
    }

    override fun onDestroy() {
        stopPolling()
        scope.cancel()
        super.onDestroy()
    }

    private val AppSettingsThemeChanged: Boolean
        get() = tv.openbrowser.core.AppSettings.theme != appliedTheme

    private var appliedTheme: tv.openbrowser.core.ThemeMode = tv.openbrowser.core.AppSettings.theme

    private fun applySection() {
        val nav = when (section) {
            SECTION_HISTORY -> NavSection.HISTORY
            SECTION_DOWNLOADS -> NavSection.DOWNLOADS
            else -> NavSection.BOOKMARKS
        }
        sidebar.setSelected(nav)
        when (section) {
            SECTION_HISTORY -> {
                titleView.text = getString(R.string.nav_history)
                subtitleView.text = getString(R.string.history_empty)
                actionCard.setVisible(true)
                actionLabel.text = getString(R.string.clear_history)
                actionCard.contentDescription = getString(R.string.clear_history)
                emptyIcon.setImageResource(R.drawable.ic_history)
                emptyText.text = getString(R.string.history_empty)
            }
            SECTION_DOWNLOADS -> {
                titleView.text = getString(R.string.nav_downloads)
                subtitleView.text = getString(R.string.download_location)
                actionCard.setVisible(true)
                actionLabel.text = getString(R.string.downloads_clear_finished)
                actionCard.contentDescription = getString(R.string.downloads_clear_finished)
                emptyIcon.setImageResource(R.drawable.ic_download)
                emptyText.text = getString(R.string.downloads_empty)
            }
            else -> {
                titleView.text = getString(R.string.nav_bookmarks)
                subtitleView.text = getString(R.string.bookmarks_empty)
                actionCard.setVisible(false)
                emptyIcon.setImageResource(R.drawable.ic_bookmark)
                emptyText.text = getString(R.string.bookmarks_empty)
            }
        }
    }

    private fun onSidebarSelected(target: NavSection) {
        when (target) {
            NavSection.HOME -> finish()
            NavSection.BOOKMARKS -> switchSection(SECTION_BOOKMARKS)
            NavSection.HISTORY -> switchSection(SECTION_HISTORY)
            NavSection.DOWNLOADS -> switchSection(SECTION_DOWNLOADS)
            NavSection.INCOGNITO -> BrowserActivity.start(this, null, incognito = true)
            NavSection.SETTINGS -> SettingsActivity.start(this)
        }
    }

    private fun switchSection(target: Int) {
        if (target == section) {
            focusFirst()
            return
        }
        section = target
        applySection()
        load()
        stopPolling()
        startPollingIfNeeded()
        focusFirst()
    }

    private fun focusFirst() {
        if (adapter.itemCount > 0) {
            list.scrollToPosition(0)
            list.post {
                list.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
            }
        } else if (actionCard.visibility == View.VISIBLE) {
            actionCard.requestFocus()
        } else {
            sidebar.focusSelected()
        }
    }

    private fun load() {
        if (loading) return
        loading = true
        scope.launch {
            val rows = when (section) {
                SECTION_HISTORY -> HistoryRepository.all(this@LibraryActivity).map { it.toRow() }
                SECTION_DOWNLOADS -> DownloadsRepository.query(this@LibraryActivity).map { it.toRow() }
                else -> BookmarkRepository.all(this@LibraryActivity).map { it.toRow() }
            }
            loading = false
            if (isFinishing || isDestroyed) return@launch
            adapter.submit(rows)
            emptyView.setVisible(rows.isEmpty())
            subtitleView.text = when (section) {
                SECTION_HISTORY -> if (rows.isEmpty()) getString(R.string.history_empty)
                    else resources.getQuantityString(R.plurals.pages_count, rows.size, rows.size)
                SECTION_DOWNLOADS -> if (rows.isEmpty()) getString(R.string.download_location)
                    else resources.getQuantityString(R.plurals.downloads_count, rows.size, rows.size)
                else -> if (rows.isEmpty()) getString(R.string.bookmarks_empty)
                    else resources.getQuantityString(R.plurals.bookmarks_count, rows.size, rows.size)
            }
        }
    }

    private fun startPollingIfNeeded() {
        if (section != SECTION_DOWNLOADS) return
        val runner = object : Runnable {
            override fun run() {
                if (section == SECTION_DOWNLOADS && !isFinishing) {
                    refreshDownloads()
                    list.postDelayed(this, 1000L)
                }
            }
        }
        poller = runner
        list.postDelayed(runner, 1000L)
    }

    private fun stopPolling() {
        poller?.let { list.removeCallbacks(it) }
        poller = null
    }

    private fun refreshDownloads() {
        scope.launch {
            val items = DownloadsRepository.query(this@LibraryActivity)
            if (isFinishing || isDestroyed) return@launch
            val rows = items.map { it.toRow() }
            val hadFocus = list.findFocus()
            adapter.submit(rows)
            emptyView.setVisible(rows.isEmpty())
            // Keep the user's place while progress updates arrive.
            hadFocus?.let { focused ->
                if (focused is FocusCardView) {
                    val tag = focused.tag
                    if (tag is Long) {
                        val index = rows.indexOfFirst { it.stableId == tag }
                        if (index >= 0) {
                            list.findViewHolderForAdapterPosition(index)?.itemView?.requestFocus()
                        }
                    }
                }
            }
        }
    }

    private fun onHeaderAction() {
        when (section) {
            SECTION_HISTORY -> Dialogs.confirm(
                this,
                getString(R.string.clear_history),
                getString(R.string.clear_history_confirm),
                getString(R.string.clear)
            ) {
                scope.launch {
                    HistoryRepository.clear(this@LibraryActivity)
                    load()
                    toast(getString(R.string.history_cleared))
                }
            }
            SECTION_DOWNLOADS -> Dialogs.confirm(
                this,
                getString(R.string.downloads_clear_finished),
                getString(R.string.downloads_clear_confirm),
                getString(R.string.clear)
            ) {
                DownloadsRepository.clearFinished(this)
                load()
                toast(getString(R.string.download_removed))
            }
        }
    }

    private fun onRowClicked(row: Row) {
        when (row.kind) {
            KIND_DOWNLOAD -> {
                val item = row.download ?: return
                when {
                    item.isSuccessful -> openDownload(item)
                    item.isFailed -> retryDownload(item)
                    item.isActive -> confirmCancel(item)
                }
            }
            else -> openUrl(row.url)
        }
    }

    private fun onRowLongPressed(row: Row) {
        when (row.kind) {
            KIND_BOOKMARK -> {
                val bookmark = row.bookmark ?: return
                Dialogs.options(
                    this,
                    row.title,
                    listOf(getString(R.string.open), getString(R.string.delete))
                ) { index ->
                    when (index) {
                        0 -> openUrl(bookmark.url)
                        1 -> scope.launch {
                            BookmarkRepository.delete(this@LibraryActivity, bookmark.id)
                            load()
                            toast(getString(R.string.bookmark_removed))
                        }
                    }
                }
            }
            KIND_HISTORY -> {
                val entry = row.history ?: return
                Dialogs.options(
                    this,
                    row.title,
                    listOf(getString(R.string.open), getString(R.string.delete))
                ) { index ->
                    when (index) {
                        0 -> openUrl(entry.url)
                        1 -> scope.launch {
                            HistoryRepository.delete(this@LibraryActivity, entry.id)
                            load()
                            toast(getString(R.string.entry_deleted))
                        }
                    }
                }
            }
            KIND_DOWNLOAD -> {
                val item = row.download ?: return
                val options = mutableListOf<String>()
                if (item.isSuccessful) options.add(getString(R.string.open))
                if (item.isFailed) options.add(getString(R.string.download_retry))
                if (item.isActive) options.add(getString(R.string.download_cancel))
                options.add(getString(R.string.download_remove))
                Dialogs.options(this, row.title, options) { index ->
                    val label = options[index]
                    when (label) {
                        getString(R.string.open) -> openDownload(item)
                        getString(R.string.download_retry) -> retryDownload(item)
                        getString(R.string.download_cancel) -> confirmCancel(item)
                        else -> {
                            DownloadsRepository.remove(this, item.id)
                            load()
                            toast(getString(R.string.download_removed))
                        }
                    }
                }
            }
        }
    }

    private fun openUrl(url: String) {
        if (url.isBlank()) return
        BrowserActivity.start(this, url, incognito = false)
    }

    private fun openDownload(item: DownloadItem) {
        if (!DownloadsRepository.open(this, item)) {
            toast(getString(R.string.download_open_failed))
        }
    }

    private fun retryDownload(item: DownloadItem) {
        scope.launch {
            val id = DownloadsRepository.retry(this@LibraryActivity, item)
            if (id == null) toast(getString(R.string.download_open_failed))
            else {
                toast(getString(R.string.download_started))
                load()
            }
        }
    }

    private fun confirmCancel(item: DownloadItem) {
        Dialogs.confirm(
            this,
            getString(R.string.download_cancel),
            item.title,
            getString(R.string.download_cancel)
        ) {
            DownloadsRepository.cancel(this, item.id)
            toast(getString(R.string.download_cancelled))
            load()
        }
    }

    private data class Row(
        val stableId: Long,
        val kind: Int,
        val title: String,
        val subtitle: String,
        val meta: String,
        val progress: Int?,
        val accent: Int?,
        val favicon: Bitmap?,
        val url: String = "",
        val bookmark: Bookmark? = null,
        val history: HistoryEntry? = null,
        val download: DownloadItem? = null
    )

    private fun Bookmark.toRow(): Row = Row(
        stableId = id,
        kind = KIND_BOOKMARK,
        title = title.ifBlank { Urls.host(url) },
        subtitle = Urls.displayUrl(url),
        meta = DateUtils.getRelativeTimeSpanString(
            createdAt, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS
        ).toString(),
        progress = null,
        accent = null,
        favicon = null,
        url = url,
        bookmark = this
    )

    private fun HistoryEntry.toRow(): Row = Row(
        stableId = id,
        kind = KIND_HISTORY,
        title = title.ifBlank { Urls.host(url) },
        subtitle = Urls.displayUrl(url),
        meta = DateUtils.getRelativeTimeSpanString(
            visitedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString(),
        progress = null,
        accent = null,
        favicon = FaviconCodec.decode(url, favicon),
        url = url,
        history = this
    )

    private fun DownloadItem.toRow(): Row {
        val statusText = when {
            isSuccessful -> getString(R.string.download_successful)
            isFailed -> getString(R.string.download_failed)
            status == android.app.DownloadManager.STATUS_PAUSED -> getString(R.string.download_paused)
            status == android.app.DownloadManager.STATUS_PENDING -> getString(R.string.download_queued)
            else -> getString(R.string.download_running)
        }
        val size = if (total > 0) formatBytes(total) else getString(R.string.unknown_size)
        val meta = when {
            isActive && total > 0 -> "${progress}% · ${formatBytes(bytes)} / $size"
            isActive -> formatBytes(bytes)
            else -> size
        }
        return Row(
            stableId = id,
            kind = KIND_DOWNLOAD,
            title = title,
            subtitle = statusText,
            meta = meta,
            progress = if (isActive) progress else null,
            accent = null,
            favicon = null,
            download = this
        )
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        var value = bytes.toDouble()
        var index = 0
        while (value >= 1024 && index < units.lastIndex) {
            value /= 1024
            index++
        }
        return if (index == 0) "${value.toInt()} ${units[index]}"
        else String.format(java.util.Locale.US, "%.1f %s", value, units[index])
    }

    private inner class RowAdapter(
        private val onOpen: (Row) -> Unit,
        private val onOptions: (Row) -> Unit
    ) : RecyclerView.Adapter<RowAdapter.RowHolder>() {

        private val rows = mutableListOf<Row>()

        init {
            setHasStableIds(true)
        }

        fun submit(newRows: List<Row>) {
            rows.clear()
            rows.addAll(newRows)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = rows.size

        override fun getItemId(position: Int): Long = rows[position].stableId

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RowHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_library_row, parent, false)
            return RowHolder(view)
        }

        override fun onBindViewHolder(holder: RowHolder, position: Int) {
            holder.bind(rows[position])
        }

        inner class RowHolder(view: View) : RecyclerView.ViewHolder(view) {
            private val card = view as FocusCardView
            private val icon: FaviconView = view.findViewById(R.id.row_icon)
            private val title: TextView = view.findViewById(R.id.row_title)
            private val subtitle: TextView = view.findViewById(R.id.row_subtitle)
            private val meta: TextView = view.findViewById(R.id.row_meta)
            private val progress: ProgressBar = view.findViewById(R.id.row_progress)

            fun bind(row: Row) {
                card.applyPalette(OpenBrowserApp.palette)
                card.tag = row.stableId
                card.contentDescription = "${row.title}. ${row.subtitle}"
                val host = when (row.kind) {
                    KIND_DOWNLOAD -> row.title
                    else -> Urls.host(row.url)
                }
                icon.setSite(host, row.favicon, row.accent)
                title.setTextIfChanged(row.title)
                subtitle.setTextIfChanged(row.subtitle)
                meta.setTextIfChanged(row.meta)
                if (row.progress != null) {
                    progress.setVisible(true)
                    progress.progress = row.progress
                } else {
                    progress.setVisible(false)
                }
                card.setOnClickListener { onOpen(row) }
                card.setOnLongClickListener {
                    onOptions(row)
                    true
                }
            }
        }
    }

    companion object {
        const val SECTION_BOOKMARKS = 0
        const val SECTION_HISTORY = 1
        const val SECTION_DOWNLOADS = 2

        private const val EXTRA_SECTION = "section"
        private const val KIND_BOOKMARK = 0
        private const val KIND_HISTORY = 1
        private const val KIND_DOWNLOAD = 2

        fun start(context: Context, section: Int) {
            val intent = Intent(context, LibraryActivity::class.java)
            intent.putExtra(EXTRA_SECTION, section)
            context.startActivity(intent)
        }
    }
}
