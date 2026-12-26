package com.ousis.browser.web

import android.content.Context
import android.util.AttributeSet
import android.webkit.WebView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

/**
 * Fixes the scroll-up-triggers-refresh bug:
 * Only allows pull-to-refresh when the active WebView is strictly at scrollY == 0
 * AND cannot scroll up vertically.
 */
class WebViewSwipeRefreshLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : SwipeRefreshLayout(context, attrs) {

    var activeWebView: WebView? = null

    init {
        val dist = (170 * resources.displayMetrics.density).toInt()
        setDistanceToTriggerSync(dist)
        setSlingshotDistance(dist)
    }

    override fun canChildScrollUp(): Boolean {
        val wv = activeWebView ?: return super.canChildScrollUp()
        return wv.scrollY > 0 || wv.canScrollVertically(-1)
    }
}
