package tv.openbrowser.browser

import android.webkit.JavascriptInterface

/**
 * The only bridge exposed to web pages. Each method hops to the UI thread and
 * the activity checks that the calling tab is still the active one, so a page
 * in a background tab cannot steal focus or open dialogs.
 */
class JsBridge internal constructor(
    private val activity: BrowserActivity,
    private val tabId: Long
) {

    @JavascriptInterface
    fun reachTop() {
        activity.runOnUiThread { activity.onPageReachedTop(tabId) }
    }

    @JavascriptInterface
    fun openKeyboard(initial: String?) {
        activity.runOnUiThread { activity.onPageRequestedKeyboard(tabId, initial ?: "") }
    }

    @JavascriptInterface
    fun linkOptions(url: String?) {
        if (url.isNullOrBlank()) return
        activity.runOnUiThread { activity.onPageLinkOptions(tabId, url) }
    }

    @JavascriptInterface
    fun readerState(open: Boolean) {
        activity.runOnUiThread { activity.onReaderState(tabId, open) }
    }

    @JavascriptInterface
    fun videoPlaying() {
        activity.runOnUiThread { activity.onInlineVideoPlaying(tabId) }
    }

    @JavascriptInterface
    fun videoError() {
        activity.runOnUiThread { activity.onVideoError(tabId) }
    }
}
