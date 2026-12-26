package com.ousis.browser.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ousis.browser.model.*

class PrefsManager(context: Context) {
    private val sp = context.getSharedPreferences("ousis_prefs_v2", Context.MODE_PRIVATE)
    private val gson = Gson()

    var themeMode: String
        get() = sp.getString("theme_mode", "dark") ?: "dark"
        set(v) = sp.edit().putString("theme_mode", v).apply()

    var searchEngine: SearchEngine
        get() = runCatching { SearchEngine.valueOf(sp.getString("search_engine", "GOOGLE") ?: "GOOGLE") }.getOrDefault(SearchEngine.GOOGLE)
        set(v) = sp.edit().putString("search_engine", v.name).apply()

    var tabSwitchMode: TabSwitchMode
        get() = runCatching { TabSwitchMode.valueOf(sp.getString("tab_mode", "GRID") ?: "GRID") }.getOrDefault(TabSwitchMode.GRID)
        set(v) = sp.edit().putString("tab_mode", v.name).apply()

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

    var autoHideToolbars: Boolean
        get() = sp.getBoolean("auto_hide_toolbars", true)
        set(v) = sp.edit().putBoolean("auto_hide_toolbars", v).apply()

    var edgeSwipeEnabled: Boolean
        get() = sp.getBoolean("edge_swipe", true)
        set(v) = sp.edit().putBoolean("edge_swipe", v).apply()

    var biometricLockEnabled: Boolean
        get() = sp.getBoolean("bio_incognito_lock", false)
        set(v) = sp.edit().putBoolean("bio_incognito_lock", v).apply()

    var floatingBallEnabled: Boolean
        get() = sp.getBoolean("floating_ball", false)
        set(v) = sp.edit().putBoolean("floating_ball", v).apply()

    var forceWebDark: Boolean
        get() = sp.getBoolean("force_web_dark", false)
        set(v) = sp.edit().putBoolean("force_web_dark", v).apply()

    var warnMobileDownload: Boolean
        get() = sp.getBoolean("warn_mobile_dl", true)
        set(v) = sp.edit().putBoolean("warn_mobile_dl", v).apply()

    var startBehavior: String
        get() = sp.getString("start_behavior", "home") ?: "home" // home, custom, resume
        set(v) = sp.edit().putString("start_behavior", v).apply()

    var customHomeUrl: String
        get() = sp.getString("custom_home_url", "https://www.google.com") ?: "https://www.google.com"
        set(v) = sp.edit().putString("custom_home_url", v).apply()

    var newTabOnLastClose: Boolean
        get() = sp.getBoolean("new_tab_last_close", true)
        set(v) = sp.edit().putBoolean("new_tab_last_close", v).apply()

    var textZoom: Int
        get() = sp.getInt("text_zoom", 100)
        set(v) = sp.edit().putInt("text_zoom", v).apply()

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

    // Per-site adblock allowlist
    fun getAllowlist(): MutableSet<String> = (sp.getStringSet("adblock_allowlist", emptySet()) ?: emptySet()).toMutableSet()
    fun isAllowlisted(host: String): Boolean {
        val h = host.lowercase()
        return h.isNotBlank() && getAllowlist().any { h == it || h.endsWith(".$it") }
    }
    fun setAllowlisted(host: String, allow: Boolean) {
        val set = getAllowlist()
        val h = host.lowercase()
        if (allow) set.add(h) else set.remove(h)
        sp.edit().putStringSet("adblock_allowlist", set).apply()
    }

    // Collapsed tab groups
    fun getCollapsedGroups(): MutableSet<String> = (sp.getStringSet("collapsed_groups", emptySet()) ?: emptySet()).toMutableSet()
    fun toggleGroupCollapsed(name: String): Boolean {
        val set = getCollapsedGroups()
        val collapsed = if (set.contains(name)) { set.remove(name); false } else { set.add(name); true }
        sp.edit().putStringSet("collapsed_groups", set).apply()
        return collapsed
    }

    // Site-specific permission rules + cosmetic CSS blocked selectors
    fun getSiteRules(): MutableMap<String, SiteRule> {
        val raw = sp.getString("site_rules_map", null) ?: return mutableMapOf()
        return runCatching {
            val type = object : TypeToken<MutableMap<String, SiteRule>>() {}.type
            gson.fromJson<MutableMap<String, SiteRule>>(raw, type) ?: mutableMapOf()
        }.getOrDefault(mutableMapOf())
    }
    fun getSiteRule(host: String): SiteRule {
        val h = host.lowercase()
        return getSiteRules()[h] ?: SiteRule(
            host = h,
            jsEnabled = javaScriptEnabled,
            allowLocation = allowLocation,
            allowCamera = allowCamera,
            allowMic = allowMic,
            allowNotifications = allowNotifications,
            allowPopups = allowPopups
        )
    }
    fun saveSiteRule(rule: SiteRule) {
        val map = getSiteRules()
        map[rule.host.lowercase()] = rule
        sp.edit().putString("site_rules_map", gson.toJson(map)).apply()
    }
    fun addBlockedSelector(host: String, selector: String) {
        if (host.isBlank() || selector.isBlank()) return
        val rule = getSiteRule(host)
        if (!rule.blockedSelectors.contains(selector)) {
            rule.blockedSelectors.add(selector)
            saveSiteRule(rule)
        }
    }
    fun clearSiteRule(host: String) {
        val map = getSiteRules()
        map.remove(host.lowercase())
        sp.edit().putString("site_rules_map", gson.toJson(map)).apply()
    }

    // Custom Home Shortcuts
    fun defaultShortcuts(): MutableList<HomeShortcut> = mutableListOf(
        HomeShortcut(id = "sc_bm", title = "Bookmarks", url = "ousis://bookmarks", iconKey = "bookmarks"),
        HomeShortcut(id = "sc_hi", title = "History", url = "ousis://history", iconKey = "history"),
        HomeShortcut(id = "sc_dl", title = "Downloads", url = "ousis://downloads", iconKey = "downloads"),
        HomeShortcut(id = "sc_md", title = "Media", url = "ousis://media", iconKey = "media"),
        HomeShortcut(id = "sc_in", title = "Incognito", url = "ousis://incognito", iconKey = "incognito")
    )
    fun getHomeShortcuts(): MutableList<HomeShortcut> {
        val list = readList<HomeShortcut>("home_shortcuts")
        return if (list.isEmpty()) defaultShortcuts() else list
    }
    fun saveHomeShortcuts(list: List<HomeShortcut>) = sp.edit().putString("home_shortcuts", gson.toJson(list)).apply()

    // Clipboard History (last 10)
    fun getClipboardHistory(): MutableList<ClipboardEntry> = readList("clipboard_history")
    fun addClipboardEntry(text: String, label: String = "Copied") {
        val t = text.trim()
        if (t.isEmpty()) return
        val list = getClipboardHistory()
        list.removeAll { it.text == t }
        list.add(0, ClipboardEntry(t.take(2000), label))
        if (list.size > 10) list.subList(10, list.size).clear()
        sp.edit().putString("clipboard_history", gson.toJson(list)).apply()
    }
    fun clearClipboardHistory() = sp.edit().remove("clipboard_history").apply()

    // Last session (normal tabs only)
    fun saveLastSession(tabs: List<BrowserTab>) {
        val states = tabs.filter { !it.isIncognito }.map {
            SavedTabState(it.title, it.url, it.isPinned, it.groupName, it.groupColor, it.desktopMode)
        }
        sp.edit().putString("last_session", gson.toJson(states)).apply()
    }
    fun loadLastSession(): List<SavedTabState> = readList("last_session")

    fun getHistory(): MutableList<HistoryItem> = readList("history_list")
    fun addHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        val list = getHistory()
        list.removeAll { it.url == url }
        list.add(0, HistoryItem(title.ifBlank { url }, url))
        if (list.size > 400) list.subList(400, list.size).clear()
        saveHistory(list)
    }
    fun saveHistory(list: List<HistoryItem>) = sp.edit().putString("history_list", gson.toJson(list)).apply()
    fun clearHistory() = sp.edit().remove("history_list").apply()

    fun getBookmarks(): MutableList<BookmarkItem> = readList("bookmarks_list")
    fun isBookmarked(url: String): Boolean = url.isNotBlank() && getBookmarks().any { it.url == url }
    fun toggleBookmark(title: String, url: String): Boolean {
        val list = getBookmarks()
        val idx = list.indexOfFirst { it.url == url }
        val added = if (idx >= 0) { list.removeAt(idx); false } else { list.add(0, BookmarkItem(title.ifBlank { url }, url)); true }
        saveBookmarks(list)
        return added
    }
    fun saveBookmarks(list: List<BookmarkItem>) = sp.edit().putString("bookmarks_list", gson.toJson(list)).apply()

    fun getDownloads(): MutableList<DownloadRecord> = readList("downloads_list")
    fun addDownload(r: DownloadRecord) { val l = getDownloads(); l.add(0, r); saveDownloads(l) }
    fun saveDownloads(list: List<DownloadRecord>) = sp.edit().putString("downloads_list", gson.toJson(list)).apply()

    private inline fun <reified T> readList(key: String): MutableList<T> {
        val raw = sp.getString(key, null) ?: return mutableListOf()
        return runCatching {
            val type = object : TypeToken<MutableList<T>>() {}.type
            gson.fromJson<MutableList<T>>(raw, type) ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }
}
