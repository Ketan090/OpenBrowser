package tv.openbrowser.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R
import tv.openbrowser.core.Palette

enum class NavSection { HOME, BOOKMARKS, HISTORY, DOWNLOADS, INCOGNITO, SETTINGS }

/**
 * Persistent left navigation rail. Built in code so each row shares one focus
 * surface implementation and selection state stays in a single place.
 */
class SidebarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private data class Item(
        val card: FocusCardView,
        val bar: android.view.View,
        val icon: ImageView,
        val label: TextView
    )

    private val items = LinkedHashMap<NavSection, Item>()
    private var palette: Palette = OpenBrowserApp.palette
    private var selected: NavSection = NavSection.HOME

    var onSelect: ((NavSection) -> Unit)? = null

    init {
        orientation = VERTICAL
        gravity = Gravity.TOP
        setPadding(context.dp(8), context.dp(10), context.dp(8), context.dp(10))
        build()
    }

    fun applyPalette(newPalette: Palette) {
        palette = newPalette
        items.forEach { (_, item) ->
            item.card.fillColor = Color.TRANSPARENT
            item.card.focusedFillColor = palette.surface
            item.card.strokeColor = palette.stroke
        }
        updateSelection()
    }

    private fun build() {
        addView(caption("BROWSE").apply {
            val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            lp.setMargins(context.dp(12), context.dp(4), 0, context.dp(10))
            layoutParams = lp
        })

        addItem(NavSection.HOME, R.drawable.ic_home, context.getString(R.string.nav_home))
        addItem(NavSection.BOOKMARKS, R.drawable.ic_bookmark, context.getString(R.string.nav_bookmarks))
        addItem(NavSection.HISTORY, R.drawable.ic_history, context.getString(R.string.nav_history))
        addItem(NavSection.DOWNLOADS, R.drawable.ic_download, context.getString(R.string.nav_downloads))

        val divider = android.view.View(context).apply {
            setBackgroundColor(palette.stroke)
        }
        addView(divider, LayoutParams(LayoutParams.MATCH_PARENT, context.dp(1)).apply {
            setMargins(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
        })

        addItem(NavSection.INCOGNITO, R.drawable.ic_incognito, context.getString(R.string.nav_incognito))
        addItem(NavSection.SETTINGS, R.drawable.ic_settings, context.getString(R.string.nav_settings))

        addView(android.view.View(context), LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun caption(text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(palette.dim)
        textSize = 10f
        letterSpacing = 0.14f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private fun addItem(section: NavSection, iconRes: Int, label: String) {
        val card = FocusCardView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, context.dp(48)).apply {
                bottomMargin = context.dp(4)
            }
            cornerRadiusPx = context.dpf(14f)
            fillColor = Color.TRANSPARENT
            focusedFillColor = palette.surface
            strokeColor = palette.stroke
            showBorder = false
            contentDescription = label
        }

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(10), 0, context.dp(10), 0)
        }
        val bar = android.view.View(context).apply {
            setBackground(roundedBackground(palette.accent, 2))
            visibility = INVISIBLE
        }
        row.addView(bar, LayoutParams(context.dp(3), context.dp(20)).apply {
            marginEnd = context.dp(12)
        })
        val icon = ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(palette.muted)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        row.addView(icon, LayoutParams(context.dp(20), context.dp(20)).apply {
            marginEnd = context.dp(14)
        })
        val text = TextView(context).apply {
            this.text = label
            setTextColor(palette.muted)
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            isSingleLine = true
        }
        row.addView(text, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        card.addView(row, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        card.setOnClickListener {
            selected = section
            updateSelection()
            onSelect?.invoke(section)
        }
        addView(card)
        items[section] = Item(card, bar, icon, text)
    }

    fun setSelected(section: NavSection) {
        selected = section
        updateSelection()
    }

    private fun updateSelection() {
        items.forEach { (section, item) ->
            val active = section == selected
            item.bar.visibility = if (active) android.view.View.VISIBLE else android.view.View.INVISIBLE
            item.icon.setColorFilter(if (active) palette.accent else palette.muted)
            item.label.setTextColor(if (active) palette.text else palette.muted)
            item.card.fillColor = if (active) palette.surfaceFocused else Color.TRANSPARENT
            item.card.focusedFillColor = palette.surface
        }
    }

    /** Used when returning from another screen. */
    fun focusSelected() {
        items[selected]?.card?.requestFocus()
    }
}
