package com.ousis.browser.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityMainBinding
import com.ousis.browser.model.BrowserTab
import com.ousis.browser.model.DefaultToolbar
import com.ousis.browser.model.SearchEngine
import com.ousis.browser.model.TabSwitchMode
import com.ousis.browser.util.Utils
import com.ousis.browser.web.JsScripts
import com.ousis.browser.web.OusisWebCallbacks
import com.ousis.browser.web.OusisWebView
import org.json.JSONArray

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val webViews = mutableMapOf<String, OusisWebView>()
    private var inspectorActive = false

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val query = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!query.isNullOrBlank()) loadInput(query)
        }
    }

    private val tabsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshActiveTabUi()
        renderDesktopStrip()
        renderBottomBar()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (OusisApp.tabs.isEmpty()) {
            OusisApp.tabs.add(BrowserTab())
            OusisApp.activeTabIndex = 0
        }

        setupBrandWordmark()
        setupShortcuts()
        setupOmnibox()
        setupInspectorAndStrip()
        renderBottomBar()
        refreshActiveTabUi()

        intent?.dataString?.let { incoming ->
            if (incoming.startsWith("http")) loadInput(incoming)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (inspectorActive) {
                    toggleInspector(false)
                    return
                }
                val wv = currentWebView()
                if (wv != null && wv.canGoBack() && binding.swipeRefresh.visibility == View.VISIBLE) {
                    wv.goBack()
                } else {
                    finish()
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        updateEngineBadges()
        applyAddressBarPlacement()
        renderDesktopStrip()
        renderBottomBar()
        binding.swipeRefresh.isEnabled = OusisApp.prefs.pullToRefresh
        webViews.values.forEach { it.applyBrowserSettings(false) }
        currentTab()?.let { tab ->
            webViews[tab.id]?.applyBrowserSettings(tab.desktopMode)
        }
    }

    private fun currentTab(): BrowserTab? {
        if (OusisApp.tabs.isEmpty()) return null
        OusisApp.activeTabIndex = OusisApp.activeTabIndex.coerceIn(0, OusisApp.tabs.lastIndex)
        return OusisApp.tabs[OusisApp.activeTabIndex]
    }

    private fun currentWebView(): OusisWebView? = currentTab()?.let { webViews[it.id] }

    private fun setupBrandWordmark() {
        val logo = SpannableString("ousis")
        logo.setSpan(
            ForegroundColorSpan(ContextCompat.getColor(this, R.color.ousis_blue)),
            3, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        binding.tvHomeLogo.text = logo
    }

    private fun setupShortcuts() {
        bindShortcut(binding.shortcutBookmarks.root, R.drawable.ic_bookmark, "Bookmarks") {
            startActivity(Intent(this, BookmarksActivity::class.java))
        }
        bindShortcut(binding.shortcutHistory.root, R.drawable.ic_history, "History") {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        bindShortcut(binding.shortcutDownloads.root, R.drawable.ic_download, "Downloads") {
            startActivity(Intent(this, DownloadsActivity::class.java))
        }
        bindShortcut(binding.shortcutTools.root, R.drawable.ic_tools, "Tools") {
            showToolsSheet()
        }
        bindShortcut(binding.shortcutIncognito.root, R.drawable.ic_incognito, "Incognito") {
            openNewTab(incognito = true)
        }
    }

    private fun bindShortcut(root: View, iconRes: Int, label: String, onClick: () -> Unit) {
        root.findViewById<ImageView>(R.id.shortcutIcon).setImageResource(iconRes)
        root.findViewById<TextView>(R.id.shortcutLabel).text = label
        root.setOnClickListener { onClick() }
    }

    private fun setupOmnibox() {
        updateEngineBadges()
        binding.btnHomeEnginePicker.setOnClickListener { showSearchEngineDialog() }
        binding.tvTopEngineBadge.setOnClickListener { showSearchEngineDialog() }

        binding.etHomeSearch.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                loadInput(binding.etHomeSearch.text.toString())
                true
            } else false
        }
        binding.etTopUrl.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                loadInput(binding.etTopUrl.text.toString())
                true
            } else false
        }

        binding.btnTopRefresh.setOnClickListener { currentWebView()?.reload() }
        binding.btnHomeTools.setOnClickListener { showToolsSheet() }
        binding.btnVoiceSearch.setOnClickListener {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search on Ousis")
            }
            runCatching { voiceLauncher.launch(intent) }.onFailure {
                Toast.makeText(this, "Voice input unavailable on this device", Toast.LENGTH_SHORT).show()
            }
        }
        binding.swipeRefresh.setOnRefreshListener {
            currentWebView()?.reload()
            binding.swipeRefresh.isRefreshing = false
        }
    }

    private fun setupInspectorAndStrip() {
        binding.btnStopInspector.setOnClickListener { toggleInspector(false) }
        binding.btnStripAddTab.setOnClickListener { openNewTab(false) }
    }

    private fun updateEngineBadges() {
        val engine = OusisApp.prefs.searchEngine
        binding.tvHomeEngineBadge.text = engine.badge
        binding.tvTopEngineBadge.text = engine.badge
        binding.etHomeSearch.hint = getString(R.string.omnibox_hint, engine.label)
    }

    private fun applyAddressBarPlacement() {
        val onPage = currentTab()?.url?.isNotBlank() == true
        binding.topBar.visibility = if (onPage) View.VISIBLE else View.GONE
    }

    private fun openNewTab(incognito: Boolean, url: String = "") {
        captureCurrentPreview()
        val tab = BrowserTab(url = url, isIncognito = incognito)
        OusisApp.tabs.add(tab)
        OusisApp.activeTabIndex = OusisApp.tabs.lastIndex
        refreshActiveTabUi()
        renderDesktopStrip()
        renderBottomBar()
        if (url.isNotBlank()) loadInput(url)
    }

    private fun loadInput(raw: String) {
        val url = Utils.resolveUrlOrSearch(raw)
        if (url.isBlank()) return
        val tab = currentTab() ?: return
        tab.url = url
        val wv = getOrCreateWebView(tab)
        binding.homeContainer.visibility = View.GONE
        binding.swipeRefresh.visibility = View.VISIBLE
        binding.topBar.visibility = View.VISIBLE
        binding.etTopUrl.setText(url)
        wv.loadUrl(url)
        renderDesktopStrip()
    }

    private fun getOrCreateWebView(tab: BrowserTab): OusisWebView {
        webViews[tab.id]?.let { existing ->
            attachOnly(existing)
            return existing
        }
        val wv = OusisWebView(this, tab.isIncognito, tab.desktopMode, object : OusisWebCallbacks {
            override fun onPageTitle(title: String) {
                runOnUiThread {
                    tab.title = title
                    renderDesktopStrip()
                }
            }
            override fun onPageProgress(progress: Int) {
                runOnUiThread {
                    binding.progressBar.visibility = if (progress in 1..99) View.VISIBLE else View.GONE
                    binding.progressBar.progress = progress
                }
            }
            override fun onPageUrl(url: String, isStart: Boolean) {
                runOnUiThread {
                    if (isStart) tab.blockedCount = 0
                    tab.url = url
                    if (currentTab()?.id == tab.id) {
                        binding.etTopUrl.setText(url)
                        updateAdblockBadge(tab.blockedCount)
                    }
                }
            }
            override fun onBlockedIncrement() {
                tab.blockedCount++
                runOnUiThread {
                    if (currentTab()?.id == tab.id) updateAdblockBadge(tab.blockedCount)
                }
            }
            override fun onImagesExtracted(jsonUrls: String) {
                runOnUiThread {
                    val list = mutableListOf<String>()
                    runCatching {
                        val arr = JSONArray(jsonUrls)
                        for (i in 0 until arr.length()) list.add(arr.getString(i))
                    }
                    if (list.isEmpty()) {
                        Toast.makeText(this@MainActivity, "No images found on this page", Toast.LENGTH_SHORT).show()
                    } else {
                        OusisApp.extractedImages = list
                        startActivity(Intent(this@MainActivity, SaveImagesActivity::class.java))
                    }
                }
            }
            override fun onVideoDetected(videoUrl: String) {
                runOnUiThread {
                    if (videoUrl.isBlank()) {
                        Toast.makeText(this@MainActivity, "No direct video stream found on this page", Toast.LENGTH_SHORT).show()
                    } else {
                        startActivity(Intent(this@MainActivity, VideoPlayerActivity::class.java).putExtra("video_url", videoUrl))
                    }
                }
            }
            override fun onElementInspected(tag: String, html: String, css: String) {
                runOnUiThread { showInspectorDialog(tag, html, css) }
            }
            override fun onPageSource(html: String) {
                runOnUiThread {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Page Source")
                        .setMessage(html)
                        .setPositiveButton("Copy") { _, _ -> copyText("Page Source", html) }
                        .setNegativeButton("Close", null)
                        .show()
                }
            }
        })
        webViews[tab.id] = wv
        attachOnly(wv)
        return wv
    }

    private fun attachOnly(target: OusisWebView) {
        binding.webViewContainer.removeAllViews()
        binding.webViewContainer.addView(
            target,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
        )
    }

    private fun updateAdblockBadge(count: Int) {
        if (OusisApp.prefs.adblockEnabled && count > 0) {
            binding.tvAdblockBadge.visibility = View.VISIBLE
            binding.tvAdblockBadge.text = count.toString()
        } else {
            binding.tvAdblockBadge.visibility = View.GONE
        }
    }

    private fun refreshActiveTabUi() {
        val tab = currentTab() ?: return
        binding.tvIncognitoHint.visibility = if (tab.isIncognito) View.VISIBLE else View.GONE
        if (tab.url.isBlank()) {
            binding.homeContainer.visibility = View.VISIBLE
            binding.swipeRefresh.visibility = View.GONE
            binding.topBar.visibility = View.GONE
            binding.etHomeSearch.setText("")
        } else {
            binding.homeContainer.visibility = View.GONE
            binding.swipeRefresh.visibility = View.VISIBLE
            binding.topBar.visibility = View.VISIBLE
            binding.etTopUrl.setText(tab.url)
            val wv = getOrCreateWebView(tab)
            if (wv.url.isNullOrBlank()) wv.loadUrl(tab.url)
            updateAdblockBadge(tab.blockedCount)
        }
    }

    private fun captureCurrentPreview() {
        val tab = currentTab() ?: return
        val wv = webViews[tab.id] ?: return
        if (wv.width > 0 && wv.height > 0 && binding.swipeRefresh.visibility == View.VISIBLE) {
            runCatching {
                val bmp = Bitmap.createBitmap(wv.width, (wv.width * 0.85f).toInt().coerceAtMost(wv.height), Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                wv.draw(c)
                tab.preview = bmp
            }
        }
    }

    private fun renderDesktopStrip() {
        if (OusisApp.prefs.tabSwitchMode != TabSwitchMode.DESKTOP) {
            binding.desktopTabStrip.visibility = View.GONE
            return
        }
        binding.desktopTabStrip.visibility = View.VISIBLE
        binding.desktopTabsContainer.removeAllViews()
        OusisApp.tabs.forEachIndexed { idx, tab ->
            val chip = TextView(this).apply {
                text = (tab.title.take(16)) + "  ×"
                textSize = 12f
                setPadding(24, 10, 24, 10)
                setTextColor(ContextCompat.getColor(context, R.color.ousis_text_primary))
                setBackgroundResource(if (idx == OusisApp.activeTabIndex) R.drawable.bg_btn_soft_blue else R.drawable.bg_pill)
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.marginEnd = 10
                layoutParams = lp
                setOnClickListener {
                    captureCurrentPreview()
                    OusisApp.activeTabIndex = idx
                    refreshActiveTabUi()
                    renderDesktopStrip()
                }
            }
            binding.desktopTabsContainer.addView(chip)
        }
    }

    private fun renderBottomBar() {
        binding.bottomBar.removeAllViews()
        val ids = OusisApp.prefs.toolbarButtons
        ids.forEach { id ->
            val view: View = if (id == "tabs") {
                TextView(this).apply {
                    text = OusisApp.tabs.size.toString()
                    gravity = Gravity.CENTER
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(context, R.color.ousis_icon))
                    setBackgroundResource(R.drawable.bg_tab_badge)
                    val s = (26 * resources.displayMetrics.density).toInt()
                    layoutParams = LinearLayout.LayoutParams(s, s)
                }
            } else {
                ImageButton(this).apply {
                    setImageResource(iconForToolbarId(id))
                    background = null
                    setColorFilter(ContextCompat.getColor(context, R.color.ousis_icon))
                }
            }
            val wrapper = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                addView(view)
                setOnClickListener { handleToolbarAction(id) }
            }
            binding.bottomBar.addView(wrapper)
        }
    }

    private fun iconForToolbarId(id: String): Int = when (id) {
        "home" -> R.drawable.ic_home
        "tools" -> R.drawable.ic_tools
        "menu" -> R.drawable.ic_menu
        "bookmarks" -> R.drawable.ic_bookmark
        "history" -> R.drawable.ic_history
        "downloads" -> R.drawable.ic_download
        "refresh" -> R.drawable.ic_refresh
        "share" -> R.drawable.ic_share
        "desktop" -> R.drawable.ic_desktop
        "settings" -> R.drawable.ic_settings
        else -> R.drawable.ic_home
    }

    private fun handleToolbarAction(id: String) {
        when (id) {
            "home" -> {
                currentTab()?.url = ""
                refreshActiveTabUi()
            }
            "tabs" -> {
                captureCurrentPreview()
                tabsLauncher.launch(Intent(this, TabsActivity::class.java))
            }
            "tools" -> showToolsSheet()
            "menu" -> showMainMenu()
            "bookmarks" -> startActivity(Intent(this, BookmarksActivity::class.java))
            "history" -> startActivity(Intent(this, HistoryActivity::class.java))
            "downloads" -> startActivity(Intent(this, DownloadsActivity::class.java))
            "refresh" -> currentWebView()?.reload()
            "share" -> currentTab()?.url?.takeIf { it.isNotBlank() }?.let { Utils.shareText(this, it) }
            "desktop" -> toggleDesktopMode()
            "settings" -> startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun showSearchEngineDialog() {
        val engines = SearchEngine.values()
        val names = engines.map { it.label }.toTypedArray()
        val checked = engines.indexOf(OusisApp.prefs.searchEngine)
        AlertDialog.Builder(this)
            .setTitle("Search Engine")
            .setSingleChoiceItems(names, checked) { dialog, which ->
                OusisApp.prefs.searchEngine = engines[which]
                updateEngineBadges()
                dialog.dismiss()
            }
            .show()
    }

    private fun showMainMenu() {
        val tab = currentTab()
        val items = arrayOf(
            "New tab",
            "New Incognito tab",
            "Bookmark current page",
            "History",
            "Downloads",
            "Bookmarks",
            "Save All Images",
            "Built-in Video Player",
            "Long Screenshot",
            "UI Element Inspector",
            "View Page Source",
            "Translate Page",
            "Share URL",
            "Delete browsing data",
            "Settings"
        )
        AlertDialog.Builder(this)
            .setTitle(tab?.title?.take(28) ?: "Ousis Menu")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> openNewTab(false)
                    1 -> openNewTab(true)
                    2 -> tab?.takeIf { it.url.isNotBlank() }?.let {
                        val added = OusisApp.prefs.toggleBookmark(it.title, it.url)
                        Toast.makeText(this, if (added) "Bookmarked" else "Bookmark removed", Toast.LENGTH_SHORT).show()
                    }
                    3 -> startActivity(Intent(this, HistoryActivity::class.java))
                    4 -> startActivity(Intent(this, DownloadsActivity::class.java))
                    5 -> startActivity(Intent(this, BookmarksActivity::class.java))
                    6 -> currentWebView()?.evaluateJavascript(JsScripts.EXTRACT_IMAGES, null)
                        ?: Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
                    7 -> currentWebView()?.evaluateJavascript(JsScripts.DETECT_VIDEO, null)
                        ?: Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
                    8 -> takeLongScreenshot()
                    9 -> toggleInspector(!inspectorActive)
                    10 -> currentWebView()?.evaluateJavascript(JsScripts.GET_PAGE_SOURCE, null)
                    11 -> tab?.url?.takeIf { it.isNotBlank() }?.let {
                        loadInput("https://translate.google.com/translate?sl=auto&tl=en&u=" + Uri.encode(it))
                    }
                    12 -> tab?.url?.takeIf { it.isNotBlank() }?.let { Utils.shareText(this, it) }
                    13 -> confirmClearData()
                    14 -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }
            .show()
    }

    private fun showToolsSheet() {
        val prefs = OusisApp.prefs
        val tab = currentTab()
        val labels = arrayOf(
            "Adblock: ${if (prefs.adblockEnabled) "ON" else "OFF"}",
            "Block Images: ${if (prefs.blockImages) "ON" else "OFF"}",
            "Block Videos: ${if (prefs.blockVideos) "ON" else "OFF"}",
            "Block GIFs: ${if (prefs.blockGifs) "ON" else "OFF"}",
            "Block Audio: ${if (prefs.blockAudio) "ON" else "OFF"}",
            "Desktop Mode: ${if (tab?.desktopMode == true) "ON" else "OFF"}",
            "Save All Images",
            "Play Page Video",
            "Long Screenshot",
            "Developer UI Inspector"
        )
        AlertDialog.Builder(this)
            .setTitle("Ousis Tools")
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> { prefs.adblockEnabled = !prefs.adblockEnabled; currentWebView()?.reload() }
                    1 -> { prefs.blockImages = !prefs.blockImages; currentWebView()?.applyBrowserSettings(tab?.desktopMode == true); currentWebView()?.reload() }
                    2 -> { prefs.blockVideos = !prefs.blockVideos; currentWebView()?.reload() }
                    3 -> { prefs.blockGifs = !prefs.blockGifs; currentWebView()?.reload() }
                    4 -> { prefs.blockAudio = !prefs.blockAudio; currentWebView()?.reload() }
                    5 -> toggleDesktopMode()
                    6 -> currentWebView()?.evaluateJavascript(JsScripts.EXTRACT_IMAGES, null)
                    7 -> currentWebView()?.evaluateJavascript(JsScripts.DETECT_VIDEO, null)
                    8 -> takeLongScreenshot()
                    9 -> toggleInspector(!inspectorActive)
                }
            }
            .show()
    }

    private fun toggleDesktopMode() {
        val tab = currentTab() ?: return
        tab.desktopMode = !tab.desktopMode
        webViews[tab.id]?.applyBrowserSettings(tab.desktopMode)
        webViews[tab.id]?.reload()
        Toast.makeText(this, if (tab.desktopMode) "Desktop Mode ON" else "Mobile Mode ON", Toast.LENGTH_SHORT).show()
    }

    private fun toggleInspector(enable: Boolean) {
        val wv = currentWebView()
        if (enable && wv == null) {
            Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
            return
        }
        inspectorActive = enable
        binding.inspectorBanner.visibility = if (enable) View.VISIBLE else View.GONE
        wv?.evaluateJavascript(if (enable) JsScripts.INSPECTOR_ENABLE else JsScripts.INSPECTOR_DISABLE, null)
    }

    private fun showInspectorDialog(tag: String, html: String, css: String) {
        AlertDialog.Builder(this)
            .setTitle("Element <$tag>")
            .setMessage("CSS:\n$css\n\nHTML:\n$html")
            .setPositiveButton("Copy HTML") { _, _ -> copyText("HTML", html) }
            .setNeutralButton("Copy CSS") { _, _ -> copyText("CSS", css) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun copyText(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, "$label copied", Toast.LENGTH_SHORT).show()
    }

    private fun takeLongScreenshot() {
        val wv = currentWebView()
        if (wv == null) {
            Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
            return
        }
        val file = Utils.captureLongScreenshot(this, wv)
        if (file != null) {
            Toast.makeText(this, "Saved to Pictures/Ousis/${file.name}", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "Could not capture screenshot", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmClearData() {
        AlertDialog.Builder(this)
            .setTitle("Delete browsing data")
            .setMessage("Clear history, cookies, and web cache?")
            .setPositiveButton("Clear") { _, _ ->
                OusisApp.prefs.clearHistory()
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.WebStorage.getInstance().deleteAllData()
                webViews.values.forEach { it.clearCache(true) }
                Toast.makeText(this, "Browsing data cleared", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
