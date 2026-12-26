package com.ousis.browser.data

import android.net.Uri

object AdBlockEngine {
    private val blockedHosts = hashSetOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "pagead2.googlesyndication.com", "adnxs.com",
        "adsrvr.org", "criteo.com", "taboola.com", "outbrain.com",
        "popads.net", "popcash.net", "propellerads.com", "adsterra.com",
        "mgid.com", "revcontent.com", "scorecardresearch.com", "quantserve.com",
        "advertising.com", "adroll.com", "rubiconproject.com", "pubmatic.com",
        "openx.net", "casalemedia.com", "media.net", "amazon-adsystem.com",
        "moatads.com", "hotjar.com", "mixpanel.com", "amplitude.com"
    )

    private val gifExt = listOf(".gif")
    private val imgExt = listOf(".png", ".jpg", ".jpeg", ".webp", ".bmp", ".svg", ".ico")
    private val videoExt = listOf(".mp4", ".webm", ".mkv", ".mov", ".m3u8", ".mpd")
    private val audioExt = listOf(".mp3", ".wav", ".ogg", ".m4a", ".flac", ".aac")

    fun shouldBlock(url: String, prefs: PrefsManager): Boolean {
        val lower = url.lowercase()
        val uri = runCatching { Uri.parse(lower) }.getOrNull() ?: return false
        val host = uri.host ?: return false
        val path = uri.path ?: ""

        if (prefs.adblockEnabled) {
            if (blockedHosts.any { host == it || host.endsWith(".$it") }) return true
            if (path.contains("/ads/") || path.contains("adsbygoogle")) return true
        }
        if (prefs.blockGifs && gifExt.any { path.endsWith(it) }) return true
        if (prefs.blockImages && imgExt.any { path.endsWith(it) }) return true
        if (prefs.blockVideos && videoExt.any { path.endsWith(it) }) return true
        if (prefs.blockAudio && audioExt.any { path.endsWith(it) }) return true
        return false
    }
}
