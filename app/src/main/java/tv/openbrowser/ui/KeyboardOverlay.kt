package tv.openbrowser.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R

/**
 * D-pad-first text entry. Uses its own dialog window so focus can never escape
 * behind the keyboard. Works on TVs without any IME installed.
 */
class KeyboardOverlay(private val activity: Activity) {

    private val palette = OpenBrowserApp.palette
    private val view: View = activity.layoutInflater.inflate(R.layout.view_keyboard, null, false)
    private val panel: View = view.findViewById(R.id.keyboard_panel)
    private val titleView: TextView = view.findViewById(R.id.keyboard_title)
    private val display: TextView = view.findViewById(R.id.keyboard_display)
    private val keysContainer: LinearLayout = view.findViewById(R.id.keyboard_keys)
    private val cancelButton: FocusCardView = view.findViewById(R.id.keyboard_cancel)
    private val goButton: FocusCardView = view.findViewById(R.id.keyboard_go)
    private val goLabel: TextView = view.findViewById(R.id.keyboard_go_label)

    private val dialog = Dialog(activity, R.style.Theme_OpenBrowser_Keyboard).apply {
        setContentView(view)
        setCancelable(true)
        setOnDismissListener {
            onDismiss?.invoke()
            onSubmitPending?.let { pending ->
                onSubmitPending = null
                onSubmit?.invoke(pending)
            }
        }
    }

    private var text: String = ""
    private var symbols = false
    private var firstKey: View? = null
    private var onSubmitPending: String? = null
    private var submitLabel: String = activity.getString(R.string.go)

    var onSubmit: ((String) -> Unit)? = null
    var onDismiss: (() -> Unit)? = null

    /** Allows submitting an empty value, used when clearing a page text field. */
    var allowEmptySubmit: Boolean = false

    val isShowing: Boolean
        get() = dialog.isShowing

    init {
        val window = dialog.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.78f)
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        }
        panel.setBackgroundResource(R.drawable.bg_dialog)

        cancelButton.apply {
            fillColor = palette.surface
            focusedFillColor = palette.surfaceFocused
            strokeColor = palette.stroke
            cornerRadiusPx = activity.dpf(12f)
            setOnClickListener { dialog.cancel() }
        }
        goButton.apply {
            fillColor = palette.accent
            focusedFillColor = palette.accent2
            strokeColor = palette.accent
            cornerRadiusPx = activity.dpf(12f)
            setOnClickListener { submit() }
        }
        goLabel.setTextColor(Color.WHITE)
        goButton.contentDescription = activity.getString(R.string.go)

        display.setTextColor(palette.text)
        titleView.setTextColor(palette.text)
        keysContainer.setBackgroundColor(Color.TRANSPARENT)
        buildKeys()
    }

    fun show(initial: String, title: String? = null, submitText: String? = null) {
        text = initial
        symbols = false
        submitLabel = submitText ?: activity.getString(R.string.go)
        titleView.text = title ?: activity.getString(R.string.keyboard_title)
        goLabel.text = submitLabel
        buildKeys()
        updateDisplay()
        if (!dialog.isShowing) dialog.show()
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        view.post {
            firstKey?.requestFocus()
            if (firstKey == null) goButton.requestFocus()
        }
    }

    fun hide() {
        if (dialog.isShowing) dialog.dismiss()
    }

    private fun submit() {
        val value = text.trim()
        if (value.isEmpty() && !allowEmptySubmit) {
            goButton.requestFocus()
            return
        }
        onSubmitPending = value
        dialog.dismiss()
    }

    private fun updateDisplay() {
        if (text.isEmpty()) {
            display.text = activity.getString(R.string.search_hint)
            display.setTextColor(palette.muted)
        } else {
            val builder = SpannableStringBuilder(text)
            val cursorStart = builder.length
            builder.append("▏")
            builder.setSpan(
                ForegroundColorSpan(palette.accent),
                cursorStart,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            display.setTextColor(palette.text)
            display.text = builder
        }
    }

    private fun buildKeys() {
        keysContainer.removeAllViews()
        firstKey = null
        if (!symbols) {
            addRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"))
            addRow(listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"))
            addRow(listOf("a", "s", "d", "f", "g", "h", "j", "k", "l", "-"))
            addRow(listOf("z", "x", "c", "v", "b", "n", "m", ".", "/", "'"))
        } else {
            addRow(listOf("!", "@", "#", "$", "%", "&", "*", "(", ")", "\""))
            addRow(listOf("-", "_", "=", "+", "[", "]", "{", "}", ";", ":"))
            addRow(listOf("'", ",", ".", "/", "?", "<", ">", "\\", "|", "~"))
            addRow(listOf("€", "£", "¥", "°", "©", "®", "™", "`", "^", " "))
        }
        addActionRow()
    }

    private fun addRow(keys: List<String>) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        keys.forEach { key ->
            row.addView(makeKey(key, 1f) { append(key) })
        }
        keysContainer.addView(row, rowParams())
    }

    private fun addActionRow() {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        row.addView(makeKey(if (symbols) "ABC" else "123", 1.4f) {
            symbols = !symbols
            buildKeys()
            view.post { firstKey?.requestFocus() }
        })
        row.addView(makeKey(activity.getString(R.string.keyboard_space), 3.6f) { append(" ") })
        row.addView(makeKey("⌫", 1.2f) {
            if (text.isNotEmpty()) {
                text = text.dropLast(1)
                updateDisplay()
            }
        })
        row.addView(makeKey(activity.getString(R.string.clear), 1.2f) {
            text = ""
            updateDisplay()
        })
        keysContainer.addView(row, rowParams())
    }

    private fun rowParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

    private fun makeKey(label: String, weight: Float, action: () -> Unit): FocusCardView {
        val key = FocusCardView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, activity.dp(46), weight).apply {
                setMargins(activity.dp(3), activity.dp(3), activity.dp(3), activity.dp(3))
            }
            cornerRadiusPx = activity.dpf(10f)
            fillColor = palette.surfaceSoft
            focusedFillColor = palette.surfaceFocused
            strokeColor = palette.stroke
            borderWidthPx = activity.dpf(1f)
            contentDescription = label
            animateScale = false
        }
        val textView = TextView(activity).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(palette.text)
            textSize = if (label.length <= 2) 16f else 13f
            isSingleLine = true
        }
        key.addView(
            textView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        key.setOnClickListener {
            action()
        }
        if (firstKey == null) firstKey = key
        return key
    }

    private fun append(value: String) {
        if (text.length >= 400) return
        text += value
        updateDisplay()
    }
}
