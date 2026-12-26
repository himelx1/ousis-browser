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
    fun onImagesExtracted(jsonUrls: String)
    fun onVideoDetected(videoUrl: String)
    fun onElementInspected(tag: String, html: String, css: String)
    fun onPageSource(html: String)
}

@SuppressLint("SetJavaScriptEnabled")
class OusisWebView(
    context: Context,
    private val incognito: Boolean,
    private val desktopMode: Boolean,
    private val cb: OusisWebCallbacks
) : WebView(context) {

    private val mobileUa: String
    private val desktopUa =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    init {
        mobileUa = settings.userAgentString
        applyBrowserSettings(desktopMode)

        addJavascriptInterface(object {
            @JavascriptInterface fun onImagesExtracted(json: String) = cb.onImagesExtracted(json)
            @JavascriptInterface fun onVideoDetected(url: String) = cb.onVideoDetected(url)
            @JavascriptInterface fun onElementInspected(tag: String, html: String, css: String) = cb.onElementInspected(tag, html, css)
            @JavascriptInterface fun onPageSource(src: String) = cb.onPageSource(src)
        }, "OusisBridge")

        setDownloadListener { url, ua, disp, mime, _ ->
            Utils.startDownload(context, url, ua, disp, mime)
        }

        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                if (AdBlockEngine.shouldBlock(url, OusisApp.prefs)) {
                    cb.onBlockedIncrement()
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                cb.onPageUrl(url ?: "", true)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                val safeUrl = url ?: ""
                cb.onPageUrl(safeUrl, false)
                if (OusisApp.prefs.adblockEnabled) {
                    evaluateJavascript(JsScripts.COSMETIC_ADBLOCK, null)
                }
                if (!incognito && safeUrl.startsWith("http")) {
                    OusisApp.prefs.addHistory(title ?: safeUrl, safeUrl)
                }
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                cb.onPageProgress(newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) cb.onPageTitle(title)
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                callback?.invoke(origin, OusisApp.prefs.allowLocation, false)
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val allow = request.resources.all { res ->
                    when (res) {
                        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> OusisApp.prefs.allowCamera
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> OusisApp.prefs.allowMic
                        else -> false
                    }
                }
                if (allow) request.grant(request.resources) else request.deny()
            }
        }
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
