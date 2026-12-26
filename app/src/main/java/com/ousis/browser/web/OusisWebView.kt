package com.ousis.browser.web

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.*
import com.ousis.browser.OusisApp
import com.ousis.browser.data.AdBlockEngine
import com.ousis.browser.util.Utils
import java.io.ByteArrayInputStream

interface OusisWebCallbacks {
    fun onPageTitle(title: String)
    fun onPageProgress(progress: Int)
    fun onPageUrl(url: String, isStart: Boolean)
    fun onBlockedIncrement()
    fun onMediaScanned(json: String)
    fun onVideoDetected(url: String)
    fun onElementInspected(tag: String, html: String, css: String)
    fun onElementBlocked(selector: String)
    fun onReaderReady(json: String)
    fun onMetadataReady(json: String)
    fun onPageSource(html: String)
    fun onPageText(text: String)
    fun onScrollChangedDelta(dy: Int)
}

@SuppressLint("SetJavaScriptEnabled")
class OusisWebView(
    context: Context,
    private val incognito: Boolean,
    desktopMode: Boolean,
    private val cb: OusisWebCallbacks
) : WebView(context) {

    private val mobileUa: String = settings.userAgentString
    private val desktopUa =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    @Volatile var currentPageHost: String = ""
        private set

    init {
        applyBrowserSettings(desktopMode)

        addJavascriptInterface(object {
            @JavascriptInterface fun onMediaScanned(json: String) = cb.onMediaScanned(json)
            @JavascriptInterface fun onVideoDetected(url: String) = cb.onVideoDetected(url)
            @JavascriptInterface fun onElementInspected(tag: String, html: String, css: String) = cb.onElementInspected(tag, html, css)
            @JavascriptInterface fun onElementBlocked(selector: String) = cb.onElementBlocked(selector)
            @JavascriptInterface fun onReaderReady(json: String) = cb.onReaderReady(json)
            @JavascriptInterface fun onMetadataReady(json: String) = cb.onMetadataReady(json)
            @JavascriptInterface fun onPageSource(src: String) = cb.onPageSource(src)
            @JavascriptInterface fun onPageText(txt: String) = cb.onPageText(txt)
        }, "OusisBridge")

        setDownloadListener { url, ua, disp, mime, _ ->
            Utils.startDownload(context, url, ua, disp, mime)
        }

        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                if (AdBlockEngine.shouldBlock(url, OusisApp.prefs, currentPageHost)) {
                    cb.onBlockedIncrement()
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                val safe = url ?: ""
                currentPageHost = Utils.hostOf(safe)
                applySiteRuleIfAny(currentPageHost)
                cb.onPageUrl(safe, true)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val safe = url ?: ""
                val host = Utils.hostOf(safe)
                currentPageHost = host
                cb.onPageUrl(safe, false)
                val prefs = OusisApp.prefs
                if (prefs.adblockEnabled && !prefs.isAllowlisted(host)) {
                    evaluateJavascript(JsScripts.COSMETIC_ADBLOCK, null)
                }
                if (host.isNotBlank()) {
                    val rule = prefs.getSiteRule(host)
                    if (rule.blockedSelectors.isNotEmpty()) {
                        evaluateJavascript(JsScripts.buildCustomCssScript(rule.blockedSelectors), null)
                    }
                }
                if (prefs.forceWebDark) evaluateJavascript(JsScripts.FORCE_DARK_ON, null)
                if (!incognito && safe.startsWith("http")) prefs.addHistory(title ?: safe, safe)
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) = cb.onPageProgress(newProgress)
            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) cb.onPageTitle(title)
            }
            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                val host = Utils.hostOf(origin ?: "")
                val allow = if (host.isNotBlank()) OusisApp.prefs.getSiteRule(host).allowLocation else OusisApp.prefs.allowLocation
                callback?.invoke(origin, allow, false)
            }
            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val host = Utils.hostOf(request.origin?.toString() ?: "")
                val rule = if (host.isNotBlank()) OusisApp.prefs.getSiteRule(host) else null
                val allow = request.resources.all { r ->
                    when (r) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> rule?.allowCamera ?: OusisApp.prefs.allowCamera
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> rule?.allowMic ?: OusisApp.prefs.allowMic
                        else -> false
                    }
                }
                if (allow) request.grant(request.resources) else request.deny()
            }
        }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        cb.onScrollChangedDelta(t - oldt)
    }

    private fun applySiteRuleIfAny(host: String) {
        if (host.isBlank()) return
        val rule = OusisApp.prefs.getSiteRule(host)
        settings.javaScriptEnabled = rule.jsEnabled
        settings.setSupportMultipleWindows(rule.allowPopups)
        settings.javaScriptCanOpenWindowsAutomatically = rule.allowPopups
        CookieManager.getInstance().setAcceptCookie(!incognito && rule.cookiesEnabled)
    }

    fun applyBrowserSettings(desktop: Boolean) {
        val prefs = OusisApp.prefs
        settings.apply {
            javaScriptEnabled = prefs.javaScriptEnabled
            domStorageEnabled = !incognito
            databaseEnabled = !incognito
            cacheMode = if (incognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = prefs.textZoom
            setSupportMultipleWindows(prefs.allowPopups)
            javaScriptCanOpenWindowsAutomatically = prefs.allowPopups
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = if (desktop) desktopUa else mobileUa
            loadsImagesAutomatically = !prefs.blockImages
        }
        CookieManager.getInstance().setAcceptCookie(!incognito)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, !incognito)
    }
}
