package tv.openbrowser.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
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
        }

        val dlg = AlertDialog.Builder(activity, R.style.Theme_OpenBrowser_Dialog)
            .setTitle(title ?: activity.getString(R.string.keyboard_title))
            .setView(edit)
            .setPositiveButton(submitText ?: activity.getString(R.string.go), null)
            .setNegativeButton(activity.getString(R.string.cancel), null)
            .create()

        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { submit() }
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
