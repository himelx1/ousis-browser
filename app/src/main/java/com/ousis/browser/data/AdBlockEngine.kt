package com.ousis.browser.data

import android.net.Uri

object AdBlockEngine {
    private val blockedHosts = hashSetOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "pagead2.googlesyndication.com", "adnxs.com",
        "adsrvr.org", "criteo.com", "criteo.net", "taboola.com", "outbrain.com",
        "popads.net", "popcash.net", "propellerads.com", "adsterra.com",
        "mgid.com", "revcontent.com", "scorecardresearch.com", "quantserve.com",
        "advertising.com", "adroll.com", "rubiconproject.com", "pubmatic.com",
        "openx.net", "casalemedia.com", "media.net", "amazon-adsystem.com",
        "admob.com", "google-analytics.com", "googletagmanager.com",
        "hotjar.com", "mixpanel.com", "segment.io", "amplitude.com",
        "appsflyer.com", "adjust.com", "branch.io", "unityads.unity3d.com",
        "applovin.com", "ironsrc.com", "vungle.com", "chartboost.com",
        "inmobi.com", "mopub.com", "flurry.com", "moatads.com",
        "doubleverify.com", "adsafeprotected.com", "bluekai.com", "exelator.com",
        "demdex.net", "krxd.net", "rlcdn.com", "tapad.com", "bidswitch.net",
        "smartadserver.com", "yieldmo.com", "sharethrough.com", "triplelift.com",
        "teads.tv", "adform.net", "zedo.com", "chitika.net", "infolinks.com",
        "exoclick.com", "juicyads.com", "trafficjunky.net", "clickadu.com",
        "hilltopads.com", "adcash.com", "push.house", "evadav.com"
    )
    private val gifExt = listOf(".gif")
    private val imgExt = listOf(".png", ".jpg", ".jpeg", ".webp", ".bmp", ".svg", ".ico")
    private val videoExt = listOf(".mp4", ".webm", ".mkv", ".mov", ".m3u8", ".mpd")
    private val audioExt = listOf(".mp3", ".wav", ".ogg", ".m4a", ".flac", ".aac")

    fun shouldBlock(url: String, prefs: PrefsManager, pageHost: String = ""): Boolean {
        val lower = url.lowercase()
        val uri = runCatching { Uri.parse(lower) }.getOrNull() ?: return false
        val host = uri.host ?: return false
        val path = uri.path ?: ""
        if (prefs.adblockEnabled && !prefs.isAllowlisted(pageHost)) {
            if (blockedHosts.any { host == it || host.endsWith(".$it") }) return true
            if (path.contains("/ads/") || path.contains("/adserver") || path.contains("adsbygoogle")) return true
        }
        if (prefs.blockGifs && gifExt.any { path.endsWith(it) }) return true
        if (prefs.blockImages && imgExt.any { path.endsWith(it) }) return true
        if (prefs.blockVideos && videoExt.any { path.endsWith(it) }) return true
        if (prefs.blockAudio && audioExt.any { path.endsWith(it) }) return true
        return false
    }
}
