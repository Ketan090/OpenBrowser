package tv.openbrowser.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R

/**
 * Text entry that hands typing to the device's own keyboard app.
 *
 * Android TV (and every Google TV remote) already has a D-pad-friendly IME
 * installed, so the browser no longer ships a second on-screen keyboard. This
 * class just opens a focused text field and lets the system IME take over; the
 * dialog keeps focus inside, so a stray D-pad press cannot reach the page.
 */
class KeyboardOverlay(private val activity: Activity) {

    var onSubmit: ((String) -> Unit)? = null
    var onDismiss: (() -> Unit)? = null

    /** Allows submitting an empty value, used when clearing a page text field. */
    var allowEmptySubmit: Boolean = false

    private var dialog: AlertDialog? = null
    private var input: EditText? = null
    private var pending: String? = null

    val isShowing: Boolean
        get() = dialog?.isShowing == true

    fun show(initial: String, title: String? = null, submitText: String? = null) {
        hide()
        val palette = OpenBrowserApp.palette
        val edit = EditText(activity).apply {
            setText(initial)
            setSelection(initial.length)
            hint = activity.getString(R.string.search_hint)
            setSingleLine(true)
            textSize = 18f
            setTextColor(palette.text)
            setHintTextColor(palette.muted)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setBackgroundResource(R.drawable.bg_input)
            setPadding(activity.dp(16), 0, activity.dp(16), 0)
        }

        // The stock dialog title and button bar are rebuilt here on purpose:
        // once the system keyboard opens the dialog window is resized, and the
        // framework chrome used to be clipped away (title and Cancel vanished,
        // leaving a full-width white slab). Owning the content keeps everything
        // inside the space the IME leaves.
        fun actionButton(label: String, primary: Boolean, run: () -> Unit): FocusCardView {
            val card = FocusCardView(activity).apply {
                id = android.view.View.generateViewId()
                cornerRadiusPx = activity.dpf(14f)
                fillColor = if (primary) palette.accent else palette.surface
                focusedFillColor = if (primary) palette.accent2 else palette.surfaceFocused
                strokeColor = if (primary) Color.TRANSPARENT else palette.stroke
                showBorder = !primary
                animateScale = false
                setOnClickListener { run() }
            }
            card.addView(TextView(activity).apply {
                text = label
                textSize = 16f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(if (primary) Color.WHITE else palette.text)
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
            return card
        }

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(22), activity.dp(20), activity.dp(22), activity.dp(12))
        }
        content.addView(TextView(activity).apply {
            text = title ?: activity.getString(R.string.keyboard_title)
            textSize = 18f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.text)
            setPadding(activity.dp(2), 0, 0, activity.dp(12))
        })
        content.addView(edit, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(54)
        ))

        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, activity.dp(14), 0, 0)
        }
        actions.addView(
            actionButton(activity.getString(R.string.cancel), false) { hide() },
            LinearLayout.LayoutParams(0, activity.dp(50), 1f)
        )
        actions.addView(
            actionButton(submitText ?: activity.getString(R.string.go), true) { submit() },
            LinearLayout.LayoutParams(0, activity.dp(50), 1f).apply {
                marginStart = activity.dp(10)
            }
        )
        content.addView(actions)

        // A single-line EditText keeps Down for itself, so link the field to the
        // buttons explicitly; otherwise the D-pad cannot reach Go or Cancel.
        edit.id = android.view.View.generateViewId()
        val cancelButton = actions.getChildAt(0)
        val goButton = actions.getChildAt(1)
        edit.nextFocusDownId = goButton.id
        goButton.nextFocusUpId = edit.id
        cancelButton.nextFocusUpId = edit.id

        val dlg = AlertDialog.Builder(activity, R.style.Theme_OpenBrowser_Dialog)
            .setView(content)
            .create()

        dlg.setOnShowListener {
            edit.requestFocus()
            edit.post {
                val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE)
                    as InputMethodManager
                imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
            }
        }
        dlg.setOnDismissListener {
            val value = pending
            pending = null
            if (dialog === dlg) {
                dialog = null
                input = null
            }
            if (value != null) onSubmit?.invoke(value)
            onDismiss?.invoke()
        }
        edit.setOnEditorActionListener { _, _, _ ->
            submit()
            true
        }

        dialog = dlg
        input = edit
        dlg.show()
        dlg.window?.setLayout(activity.dp(560), ViewGroup.LayoutParams.WRAP_CONTENT)
        dlg.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
    }

    fun hide() {
        val current = dialog ?: return
        pending = null
        if (current.isShowing) current.dismiss()
    }

    private fun submit() {
        val value = input?.text?.toString()?.trim().orEmpty()
        if (value.isEmpty() && !allowEmptySubmit) {
            input?.requestFocus()
            return
        }
        pending = value
        dialog?.dismiss()
    }
}
