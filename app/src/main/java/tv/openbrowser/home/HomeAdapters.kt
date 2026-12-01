package tv.openbrowser.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R
import tv.openbrowser.core.Urls
import tv.openbrowser.data.FaviconCodec
import tv.openbrowser.data.HistoryEntry
import tv.openbrowser.data.Shortcut
import tv.openbrowser.ui.FaviconView
import tv.openbrowser.ui.FocusCardView
import tv.openbrowser.ui.setTextIfChanged
import android.text.format.DateUtils

class ShortcutAdapter(
    private val onOpen: (Shortcut) -> Unit,
    private val onLongPress: (Shortcut) -> Unit,
    private val onAdd: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val items = mutableListOf<Shortcut>()

    init {
        setHasStableIds(true)
    }

    fun submit(list: List<Shortcut>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun indexOfUrl(url: String): Int = items.indexOfFirst { it.url == url }

    override fun getItemCount(): Int = items.size + 1

    override fun getItemId(position: Int): Long =
        if (position < items.size) items[position].id else -1L

    override fun getItemViewType(position: Int): Int =
        if (position == items.size) TYPE_ADD else TYPE_SITE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_ADD) {
            AddHolder(inflater.inflate(R.layout.item_add_site, parent, false))
        } else {
            SiteHolder(inflater.inflate(R.layout.item_shortcut, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is SiteHolder) {
            holder.bind(items[position], onOpen, onLongPress)
        } else if (holder is AddHolder) {
            holder.bind(onAdd)
        }
    }

    private class SiteHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val card = view as FocusCardView
        private val icon: FaviconView = view.findViewById(R.id.shortcut_icon)
        private val title: TextView = view.findViewById(R.id.shortcut_title)
        private val host: TextView = view.findViewById(R.id.shortcut_host)

        fun bind(item: Shortcut, onOpen: (Shortcut) -> Unit, onLongPress: (Shortcut) -> Unit) {
            val palette = OpenBrowserApp.palette
            val siteHost = Urls.host(item.url)
            card.applyPalette(palette)
            card.contentDescription = "${item.title}, $siteHost"
            icon.setSite(siteHost, null, item.accent)
            title.setTextIfChanged(item.title.ifBlank { siteHost })
            host.setTextIfChanged(siteHost)
            card.setOnClickListener { onOpen(item) }
            card.setOnLongClickListener {
                onLongPress(item)
                true
            }
        }
    }

    private class AddHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val card = view as FocusCardView

        fun bind(onAdd: () -> Unit) {
            card.applyPalette(OpenBrowserApp.palette)
            card.contentDescription = card.context.getString(R.string.add_site)
            card.setOnClickListener { onAdd() }
        }
    }

    companion object {
        private const val TYPE_SITE = 0
        private const val TYPE_ADD = 1
    }
}

class RecentAdapter(
    private val onOpen: (HistoryEntry) -> Unit,
    private val onLongPress: (HistoryEntry) -> Unit
) : RecyclerView.Adapter<RecentAdapter.Holder>() {

    private val items = mutableListOf<HistoryEntry>()

    init {
        setHasStableIds(true)
    }

    fun submit(list: List<HistoryEntry>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun indexOfUrl(url: String): Int = items.indexOfFirst { it.url == url }

    override fun getItemCount(): Int = items.size

    override fun getItemId(position: Int): Long = items[position].id

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_recent, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position], onOpen, onLongPress)
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val card = view as FocusCardView
        private val icon: FaviconView = view.findViewById(R.id.recent_icon)
        private val title: TextView = view.findViewById(R.id.recent_title)
        private val host: TextView = view.findViewById(R.id.recent_host)
        private val time: TextView = view.findViewById(R.id.recent_time)

        fun bind(item: HistoryEntry, onOpen: (HistoryEntry) -> Unit, onLongPress: (HistoryEntry) -> Unit) {
            val palette = OpenBrowserApp.palette
            val siteHost = Urls.host(item.url)
            val bitmap = FaviconCodec.decode(item.url, item.favicon)
            card.applyPalette(palette)
            card.contentDescription = "${item.title}, $siteHost"
            icon.setSite(siteHost, bitmap)
            title.setTextIfChanged(item.title.ifBlank { siteHost })
            host.setTextIfChanged(siteHost)
            time.setTextIfChanged(
                DateUtils.getRelativeTimeSpanString(
                    item.visitedAt,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE
                )
            )
            card.setOnClickListener { onOpen(item) }
            card.setOnLongClickListener {
                onLongPress(item)
                true
            }
        }
    }
}
