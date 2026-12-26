package com.ousis.browser.model

import android.graphics.Bitmap
import java.util.UUID

enum class SearchEngine(val label: String, val badge: String, val queryUrl: String) {
    GOOGLE("Google", "G", "https://www.google.com/search?q="),
    YANDEX("Yandex", "Y", "https://yandex.com/search/?text="),
    DUCKDUCKGO("DuckDuckGo", "D", "https://duckduckgo.com/?q="),
    BING("Bing", "B", "https://www.bing.com/search?q="),
    BAIDU("Baidu", "百", "https://www.baidu.com/s?wd=")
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
    var desktopMode: Boolean = false,
    var blockedCount: Int = 0,
    @Transient var preview: Bitmap? = null
)

data class HistoryItem(
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class BookmarkItem(
    val title: String,
    val url: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class DownloadRecord(
    val downloadId: Long,
    val fileName: String,
    val url: String,
    val mimeType: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ToolbarSlot(
    val id: String,
    val label: String
)

object DefaultToolbar {
    val ALL = listOf(
        ToolbarSlot("home", "Home"),
        ToolbarSlot("tabs", "Tabs"),
        ToolbarSlot("tools", "Tools"),
        ToolbarSlot("menu", "Menu"),
        ToolbarSlot("bookmarks", "Bookmarks"),
        ToolbarSlot("history", "History"),
        ToolbarSlot("downloads", "Downloads"),
        ToolbarSlot("refresh", "Refresh"),
        ToolbarSlot("share", "Share"),
        ToolbarSlot("desktop", "Desktop"),
        ToolbarSlot("settings", "Settings")
    )
    val DEFAULT_IDS = listOf("home", "tabs", "tools", "menu")
}
