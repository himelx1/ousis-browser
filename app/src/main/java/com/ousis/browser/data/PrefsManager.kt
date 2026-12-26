package com.ousis.browser.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ousis.browser.model.BookmarkItem
import com.ousis.browser.model.DefaultToolbar
import com.ousis.browser.model.DownloadRecord
import com.ousis.browser.model.HistoryItem
import com.ousis.browser.model.SearchEngine
import com.ousis.browser.model.TabSwitchMode

class PrefsManager(context: Context) {
    private val sp = context.getSharedPreferences("ousis_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    var themeMode: String
        get() = sp.getString("theme_mode", "dark") ?: "dark"
        set(v) = sp.edit().putString("theme_mode", v).apply()

    var searchEngine: SearchEngine
        get() = runCatching {
            SearchEngine.valueOf(sp.getString("search_engine", "GOOGLE") ?: "GOOGLE")
        }.getOrDefault(SearchEngine.GOOGLE)
        set(v) = sp.edit().putString("search_engine", v.name).apply()

    var tabSwitchMode: TabSwitchMode
        get() = runCatching {
            TabSwitchMode.valueOf(sp.getString("tab_mode", "GRID") ?: "GRID")
        }.getOrDefault(TabSwitchMode.GRID)
        set(v) = sp.edit().putString("tab_mode", v.name).apply()

    var addressBarBottom: Boolean
        get() = sp.getBoolean("address_bottom", false)
        set(v) = sp.edit().putBoolean("address_bottom", v).apply()

    var adblockEnabled: Boolean
        get() = sp.getBoolean("adblock", true)
        set(v) = sp.edit().putBoolean("adblock", v).apply()

    var blockImages: Boolean
        get() = sp.getBoolean("block_images", false)
        set(v) = sp.edit().putBoolean("block_images", v).apply()

    var blockVideos: Boolean
        get() = sp.getBoolean("block_videos", false)
        set(v) = sp.edit().putBoolean("block_videos", v).apply()

    var blockGifs: Boolean
        get() = sp.getBoolean("block_gifs", false)
        set(v) = sp.edit().putBoolean("block_gifs", v).apply()

    var blockAudio: Boolean
        get() = sp.getBoolean("block_audio", false)
        set(v) = sp.edit().putBoolean("block_audio", v).apply()

    var pullToRefresh: Boolean
        get() = sp.getBoolean("pull_refresh", true)
        set(v) = sp.edit().putBoolean("pull_refresh", v).apply()

    var javaScriptEnabled: Boolean
        get() = sp.getBoolean("js_enabled", true)
        set(v) = sp.edit().putBoolean("js_enabled", v).apply()

    var allowLocation: Boolean
        get() = sp.getBoolean("perm_location", false)
        set(v) = sp.edit().putBoolean("perm_location", v).apply()

    var allowCamera: Boolean
        get() = sp.getBoolean("perm_camera", false)
        set(v) = sp.edit().putBoolean("perm_camera", v).apply()

    var allowMic: Boolean
        get() = sp.getBoolean("perm_mic", false)
        set(v) = sp.edit().putBoolean("perm_mic", v).apply()

    var allowPopups: Boolean
        get() = sp.getBoolean("perm_popups", false)
        set(v) = sp.edit().putBoolean("perm_popups", v).apply()

    var allowNotifications: Boolean
        get() = sp.getBoolean("perm_notifications", false)
        set(v) = sp.edit().putBoolean("perm_notifications", v).apply()

    var toolbarButtons: List<String>
        get() {
            val raw = sp.getString("toolbar_buttons", null) ?: return DefaultToolbar.DEFAULT_IDS
            return runCatching {
                val type = object : TypeToken<List<String>>() {}.type
                gson.fromJson<List<String>>(raw, type).ifEmpty { DefaultToolbar.DEFAULT_IDS }
            }.getOrDefault(DefaultToolbar.DEFAULT_IDS)
        }
        set(v) = sp.edit().putString("toolbar_buttons", gson.toJson(v)).apply()

    fun getHistory(): MutableList<HistoryItem> {
        val raw = sp.getString("history_list", null) ?: return mutableListOf()
        return runCatching {
            val type = object : TypeToken<MutableList<HistoryItem>>() {}.type
            gson.fromJson<MutableList<HistoryItem>>(raw, type) ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }

    fun addHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        val list = getHistory()
        list.removeAll { it.url == url }
        list.add(0, HistoryItem(title.ifBlank { url }, url))
        if (list.size > 400) list.subList(400, list.size).clear()
        sp.edit().putString("history_list", gson.toJson(list)).apply()
    }

    fun saveHistory(list: List<HistoryItem>) {
        sp.edit().putString("history_list", gson.toJson(list)).apply()
    }

    fun clearHistory() = sp.edit().remove("history_list").apply()

    fun getBookmarks(): MutableList<BookmarkItem> {
        val raw = sp.getString("bookmarks_list", null) ?: return mutableListOf()
        return runCatching {
            val type = object : TypeToken<MutableList<BookmarkItem>>() {}.type
            gson.fromJson<MutableList<BookmarkItem>>(raw, type) ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }

    fun toggleBookmark(title: String, url: String): Boolean {
        val list = getBookmarks()
        val existing = list.indexOfFirst { it.url == url }
        val added = if (existing >= 0) {
            list.removeAt(existing)
            false
        } else {
            list.add(0, BookmarkItem(title.ifBlank { url }, url))
            true
        }
        sp.edit().putString("bookmarks_list", gson.toJson(list)).apply()
        return added
    }

    fun saveBookmarks(list: List<BookmarkItem>) {
        sp.edit().putString("bookmarks_list", gson.toJson(list)).apply()
    }

    fun getDownloads(): MutableList<DownloadRecord> {
        val raw = sp.getString("downloads_list", null) ?: return mutableListOf()
        return runCatching {
            val type = object : TypeToken<MutableList<DownloadRecord>>() {}.type
            gson.fromJson<MutableList<DownloadRecord>>(raw, type) ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }

    fun addDownload(record: DownloadRecord) {
        val list = getDownloads()
        list.add(0, record)
        sp.edit().putString("downloads_list", gson.toJson(list)).apply()
    }

    fun saveDownloads(list: List<DownloadRecord>) {
        sp.edit().putString("downloads_list", gson.toJson(list)).apply()
    }
}
