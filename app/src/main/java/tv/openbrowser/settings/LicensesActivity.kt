package tv.openbrowser.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import tv.openbrowser.OpenBrowserApp
import tv.openbrowser.R
import tv.openbrowser.ui.BaseActivity
import tv.openbrowser.ui.GradientBackgroundView

class LicensesActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_licenses)
        findViewById<GradientBackgroundView>(R.id.background).applyPalette(OpenBrowserApp.palette)
        findViewById<TextView>(R.id.licenses_text).apply {
            text = getString(R.string.licenses_body)
            setTextColor(OpenBrowserApp.palette.muted)
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, LicensesActivity::class.java))
        }
    }
}
