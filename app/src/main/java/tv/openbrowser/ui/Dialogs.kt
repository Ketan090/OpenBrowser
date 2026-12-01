package tv.openbrowser.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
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
        val body = scrollingBody(context, message)
        val dialog = AlertDialog.Builder(context, R.style.Theme_OpenBrowser_Dialog)
            .setTitle(title)
            .setView(body)
            .setPositiveButton(R.string.ok, null)
            .create()
        dialog.show()
        dialog.window?.setLayout(context.dp(520), ViewGroup.LayoutParams.WRAP_CONTENT)
        // A long body (About, licence notes) must not be cut off on a TV.
        // Keep the focus in the text so the remote scrolls it; DPAD_DOWN at
        // the end falls through to the OK button.
        body.setOnKeyListener { _, keyCode, event ->
            if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            val direction = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_DOWN -> 1
                KeyEvent.KEYCODE_DPAD_UP -> -1
                else -> return@setOnKeyListener false
            }
            if (body.canScrollVertically(direction)) {
                body.scrollBy(0, direction * context.dp(72))
                true
            } else {
                false
            }
        }
        body.setOnClickListener { dialog.dismiss() }
        body.post { body.requestFocus() }
        return dialog
    }

    private fun scrollingBody(context: Context, message: String): ScrollView {
        val palette: Palette = OpenBrowserApp.palette
        val cap = context.resources.displayMetrics.heightPixels * 55 / 100
        return MaxHeightScrollView(context, cap).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            clipToPadding = false
            setPadding(context.dp(24), context.dp(14), context.dp(24), context.dp(10))
            addView(TextView(context).apply {
                text = message
                textSize = 15f
                setTextColor(palette.text)
                setLineSpacing(context.dp(2).toFloat(), 1f)
            })
        }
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

/**
 * A ScrollView that wraps its content but never grows past [maxHeightPx], so a
 * long dialog body scrolls instead of running off the bottom of the screen.
 */
private class MaxHeightScrollView(
    context: Context,
    private val maxHeightPx: Int
) : ScrollView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(
            widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
        )
    }
}

fun Activity.toast(message: String) {
    android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
}
