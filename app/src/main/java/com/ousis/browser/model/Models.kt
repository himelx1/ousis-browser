package com.ousis.browser.model

import android.graphics.Bitmap
import com.ousis.browser.R
import java.util.UUID

enum class SearchEngine(val label: String, val logoRes: Int, val queryUrl: String) {
    GOOGLE("Google", R.drawable.logo_google, "https://www.google.com/search?q="),
    YANDEX("Yandex", R.drawable.logo_yandex, "https://yandex.com/search/?text="),
    DUCKDUCKGO("DuckDuckGo", R.drawable.logo_duckduckgo, "https://duckduckgo.com/?q="),
    BING("Bing", R.drawable.logo_bing, "https://www.bing.com/search?q="),
    BAIDU("Baidu", R.drawable.logo_baidu, "https://www.baidu.com/s?wd=")
}

enum class TabSwitchMode(val label: String) {
    VERTICAL("Classic Mode (Vertical)"),
    HORIZONTAL("Classic Mode (Horizontal)"),
    GRID("Grid Mode"),
    DESKTOP("Desktop Mode")
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    var title: String = "New tab",
    var url: String = "",
    var isIncognito: Boolean = false,
    var isPinned: Boolean = false,
    var groupName: String = "",
    var groupColor: Int = 0xFF1769FF.toInt(),
    var desktopMode: Boolean = false,
    var blockedCount: Int = 0,
    @Transient var preview: Bitmap? = null
)

data class SavedTabState(
    val title: String,
    val url: String,
    val isPinned: Boolean = false,
    val groupName: String = "",
    val groupColor: Int = 0xFF1769FF.toInt(),
    val desktopMode: Boolean = false
)

data class MediaEntry(
    val url: String,
    val type: String, // image, video, audio, gif, font, pdf
    val name: String
)

data class HistoryItem(val title: String, val url: String, val timestamp: Long = System.currentTimeMillis())
data class BookmarkItem(val title: String, val url: String, val addedAt: Long = System.currentTimeMillis())
data class DownloadRecord(val downloadId: Long, val fileName: String, val url: String, val mimeType: String, val createdAt: Long = System.currentTimeMillis())
data class ToolItem(val id: String, val label: String, val iconRes: Int, val active: Boolean = false)
data class ToolbarSlot(val id: String, val label: String)

data class HomeShortcut(
    val id: String = UUID.randomUUID().toString(),
    var title: String,
    var url: String,
    var iconKey: String = "globe" // bookmarks, history, downloads, media, incognito, globe
)

data class ClipboardEntry(
    val text: String,
    val label: String = "Copied",
    val timestamp: Long = System.currentTimeMillis()
)

data class SiteRule(
    val host: String,
    var jsEnabled: Boolean = true,
    var cookiesEnabled: Boolean = true,
    var allowLocation: Boolean = false,
    var allowCamera: Boolean = false,
    var allowMic: Boolean = false,
    var allowNotifications: Boolean = false,
    var allowPopups: Boolean = false,
    var blockedSelectors: MutableList<String> = mutableListOf()
)

object DefaultToolbar {
    val ALL = listOf(
        ToolbarSlot("home", "Home"),
        ToolbarSlot("tabs", "Tabs"),
        ToolbarSlot("media", "Media"),
        ToolbarSlot("menu", "Menu"),
        ToolbarSlot("bookmarks", "Bookmarks"),
        ToolbarSlot("history", "History"),
        ToolbarSlot("downloads", "Downloads"),
        ToolbarSlot("refresh", "Refresh"),
        ToolbarSlot("share", "Share"),
        ToolbarSlot("desktop", "Desktop"),
        ToolbarSlot("shot", "Screenshot"),
        ToolbarSlot("reader", "Reader"),
        ToolbarSlot("onehand", "One-Handed"),
        ToolbarSlot("settings", "Settings")
    )
    val DEFAULT_IDS = listOf("home", "tabs", "media", "menu")
}

object TabGroupColors {
    val ALL = intArrayOf(
        0xFF1769FF.toInt(), // Blue
        0xFF188038.toInt(), // Green
        0xFFEA4335.toInt(), // Red
        0xFF9334E6.toInt(), // Purple
        0xFFFBBC05.toInt()  // Yellow
    )
    val NAMES = arrayOf("Blue", "Green", "Red", "Purple", "Yellow")
}
