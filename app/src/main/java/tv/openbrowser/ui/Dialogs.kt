package tv.openbrowser.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R
import tv.openbrowser.core.Palette

object Dialogs {

    fun options(
        context: Context,
        title: String?,
        items: List<String>,
        onSelected: (Int) -> Unit
    ): AlertDialog {
        val dialog = AlertDialog.Builder(context, R.style.Theme_OpenBrowser_Dialog)
            .setTitle(title)
            .setItems(items.toTypedArray()) { _, which -> onSelected(which) }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.show()
        dialog.window?.setLayout(context.dp(520), ViewGroup.LayoutParams.WRAP_CONTENT)
        return dialog
    }

    fun confirm(
        context: Context,
        title: String?,
        message: String,
        positive: String,
        negative: String = context.getString(R.string.cancel),
        onDeny: (() -> Unit)? = null,
        onConfirm: () -> Unit
    ): AlertDialog {
        val dialog = AlertDialog.Builder(context, R.style.Theme_OpenBrowser_Dialog)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positive) { _, _ -> onConfirm() }
            .setNegativeButton(negative) { _, _ -> onDeny?.invoke() }
            .setOnCancelListener { onDeny?.invoke() }
            .create()
        dialog.show()
        dialog.window?.setLayout(context.dp(520), ViewGroup.LayoutParams.WRAP_CONTENT)
        return dialog
    }

    fun message(context: Context, title: String?, message: String): AlertDialog {
        val dialog = AlertDialog.Builder(context, R.style.Theme_OpenBrowser_Dialog)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(R.string.ok, null)
            .create()
        dialog.show()
        dialog.window?.setLayout(context.dp(520), ViewGroup.LayoutParams.WRAP_CONTENT)
        return dialog
    }

    /**
     * A list dialog that is built from FocusCardView rows. The framework's
     * single-choice list draws no focus indicator once the remote takes over,
     * so on a TV the selection was invisible. These rows show the same purple
     * focus ring as the rest of the app and keep the selected row marked.
     */
    fun singleChoice(
        context: Context,
        title: String,
        options: List<String>,
        selectedIndex: Int,
        onSelected: (Int) -> Unit
    ): AlertDialog = listDialog(context, title, options, selectedIndex, onSelected)

    private fun listDialog(
        context: Context,
        title: String,
        options: List<String>,
        selectedIndex: Int,
        onSelected: (Int) -> Unit
    ): AlertDialog {
        val palette: Palette = OpenBrowserApp.palette
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(16))
        }

        root.addView(TextView(context).apply {
            text = title
            textSize = 19f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.text)
            setPadding(dp(10), 0, 0, dp(14))
        })

        lateinit var dialog: AlertDialog
        var firstRow: View? = null

        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val row = FocusCardView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(50)
                ).apply { bottomMargin = dp(5) }
                cornerRadiusPx = dpf(14f, density)
                fillColor = if (selected) palette.surfaceFocused else Color.TRANSPARENT
                focusedFillColor = palette.surfaceFocused
                strokeColor = if (selected) palette.accent else Color.TRANSPARENT
                borderWidthPx = dpf(1.4f, density)
                showBorder = selected
                isFocusableInTouchMode = true
                applyPalette(palette)
                setOnClickListener {
                    onSelected(index)
                    dialog.dismiss()
                }
            }
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), 0, dp(14), 0)
            }
            line.addView(TextView(context).apply {
                text = label
                textSize = 16f
                setTextColor(palette.text)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (selected) {
                line.addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_check)
                    setColorFilter(palette.accent)
                }, LinearLayout.LayoutParams(dp(18), dp(18)))
            }
            row.addView(line, ViewGroup.LayoutParams.MATCH_PARENT)
            root.addView(row)
            if (firstRow == null) firstRow = row
        }

        val cancel = FocusCardView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { topMargin = dp(8) }
            cornerRadiusPx = dpf(14f, density)
            fillColor = Color.TRANSPARENT
            focusedFillColor = palette.surfaceFocused
            strokeColor = Color.TRANSPARENT
            isFocusableInTouchMode = true
            applyPalette(palette)
            setOnClickListener { dialog.dismiss() }
        }
        cancel.addView(TextView(context).apply {
            text = context.getString(R.string.cancel).uppercase()
            textSize = 14f
            letterSpacing = 0.06f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.accent)
            gravity = Gravity.CENTER
        }, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(cancel)

        dialog = AlertDialog.Builder(context, R.style.Theme_OpenBrowser_Dialog)
            .setView(root)
            .create()
        dialog.setOnShowListener {
            dialog.window?.setLayout(context.dp(560), ViewGroup.LayoutParams.WRAP_CONTENT)
            firstRow?.post { firstRow?.requestFocus() }
        }
        dialog.show()
        return dialog
    }

    private fun dpf(value: Float, density: Float) = value * density
}

fun Activity.toast(message: String) {
    android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
}
