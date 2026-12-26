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
import android.os.Environment
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityMainBinding
import com.ousis.browser.model.*
import com.ousis.browser.util.Utils
import com.ousis.browser.web.JsScripts
import com.ousis.browser.web.OusisWebCallbacks
import com.ousis.browser.web.OusisWebView
import org.json.JSONArray
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val webViews = mutableMapOf<String, OusisWebView>()
    private var inspectorActive = false
    private var isFullscreen = false
    private var screenFilterOn = false
    private var tts: TextToSpeech? = null
    private var pendingMediaOpen = false

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { loadInput(it) }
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

        setupShortcuts()
        setupOmnibox()
        setupFindBar()
        binding.btnStopInspector.setOnClickListener { toggleInspector(false) }
        binding.btnStripAddTab.setOnClickListener { openNewTab(false) }

        renderBottomBar()
        refreshActiveTabUi()

        intent?.dataString?.let { if (it.startsWith("http")) loadInput(it) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    inspectorActive -> toggleInspector(false)
                    isFullscreen -> toggleFullscreen(false)
                    binding.findBar.visibility == View.VISIBLE -> closeFindBar()
                    currentWebView()?.canGoBack() == true && binding.swipeRefresh.visibility == View.VISIBLE -> currentWebView()?.goBack()
                    else -> finish()
                }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        updateEngineLogos()
        renderDesktopStrip()
        renderBottomBar()
        binding.swipeRefresh.isEnabled = OusisApp.prefs.pullToRefresh
        currentTab()?.let { webViews[it.id]?.applyBrowserSettings(it.desktopMode) }
        applyIncognitoVisuals()
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    private fun currentTab(): BrowserTab? {
        if (OusisApp.tabs.isEmpty()) return null
        OusisApp.activeTabIndex = OusisApp.activeTabIndex.coerceIn(0, OusisApp.tabs.lastIndex)
        return OusisApp.tabs[OusisApp.activeTabIndex]
    }

    private fun currentWebView(): OusisWebView? = currentTab()?.let { webViews[it.id] }

    private fun applyIncognitoVisuals() {
        val incog = currentTab()?.isIncognito == true
        val bgColor = ContextCompat.getColor(this, if (incog) R.color.ousis_incognito_bg else R.color.ousis_bg)
        val barColor = ContextCompat.getColor(this, if (incog) R.color.ousis_incognito_surface else R.color.ousis_surface)
        binding.rootMain.setBackgroundColor(bgColor)
        binding.topBar.setBackgroundColor(if (incog) barColor else bgColor)
        binding.bottomBar.setBackgroundColor(barColor)
        window.statusBarColor = if (incog) barColor else bgColor
        window.navigationBarColor = barColor

        binding.ivIncognitoHomeHero.visibility = if (incog) View.VISIBLE else View.GONE
        binding.ivTopIncognitoBadge.visibility = if (incog) View.VISIBLE else View.GONE
        binding.tvIncognitoHint.visibility = if (incog) View.VISIBLE else View.GONE

        val logoText = if (incog) "ousis private" else "ousis"
        val logo = SpannableString(logoText)
        if (incog) {
            logo.setSpan(ForegroundColorSpan(ContextCompat.getColor(this, R.color.ousis_incognito_accent)), 6, logoText.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            binding.tvHomeLogo.setTextColor(ContextCompat.getColor(this, R.color.ousis_white))
            binding.tvHomeTagline.text = "Incognito mode"
            binding.tvHomeTagline.setTextColor(ContextCompat.getColor(this, R.color.ousis_incognito_accent))
        } else {
            logo.setSpan(ForegroundColorSpan(ContextCompat.getColor(this, R.color.ousis_blue)), 3, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            binding.tvHomeLogo.setTextColor(ContextCompat.getColor(this, R.color.ousis_text_primary))
            binding.tvHomeTagline.text = getString(R.string.tagline)
            binding.tvHomeTagline.setTextColor(ContextCompat.getColor(this, R.color.ousis_text_secondary))
        }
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
        bindShortcut(binding.shortcutMedia.root, R.drawable.ic_media_finder, "Media") {
            openMediaFinder()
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
        updateEngineLogos()
        binding.btnHomeEnginePicker.setOnClickListener { showSearchEngineSheet() }
        binding.ivTopEngineLogo.setOnClickListener { showSearchEngineSheet() }

        binding.etHomeSearch.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                loadInput(binding.etHomeSearch.text.toString()); true
            } else false
        }
        binding.etTopUrl.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO || event?.keyCode == KeyEvent.KEYCODE_ENTER) {
                loadInput(binding.etTopUrl.text.toString()); true
            } else false
        }

        binding.btnTopRefresh.setOnClickListener { currentWebView()?.reload() }
        binding.btnHomeMedia.setOnClickListener { openMediaFinder() }
        binding.btnQrScan.setOnClickListener {
            Toast.makeText(this, "Paste a URL or scan with your camera app", Toast.LENGTH_SHORT).show()
            binding.etHomeSearch.requestFocus()
        }
        binding.btnVoiceSearch.setOnClickListener {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search on Ousis")
            }
            runCatching { voiceLauncher.launch(intent) }.onFailure {
                Toast.makeText(this, "Voice input unavailable", Toast.LENGTH_SHORT).show()
            }
        }
        binding.swipeRefresh.setOnRefreshListener {
            currentWebView()?.reload()
            binding.swipeRefresh.isRefreshing = false
        }
    }

    private fun setupFindBar() {
        binding.etFindQuery.setOnEditorActionListener { _, _, _ ->
            currentWebView()?.findAllAsync(binding.etFindQuery.text.toString())
            true
        }
        binding.btnFindNext.setOnClickListener { currentWebView()?.findNext(true) }
        binding.btnFindPrev.setOnClickListener { currentWebView()?.findNext(false) }
        binding.btnFindClose.setOnClickListener { closeFindBar() }
    }

    private fun closeFindBar() {
        binding.findBar.visibility = View.GONE
        currentWebView()?.clearMatches()
    }

    private fun updateEngineLogos() {
        val e = OusisApp.prefs.searchEngine
        binding.ivHomeEngineLogo.setImageResource(e.logoRes)
        binding.ivTopEngineLogo.setImageResource(e.logoRes)
        binding.etHomeSearch.hint = getString(R.string.omnibox_hint, e.label)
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
        OusisApp.activeWebViewRef = wv
        binding.swipeRefresh.activeWebView = wv
        binding.homeContainer.visibility = View.GONE
        binding.swipeRefresh.visibility = View.VISIBLE
        binding.topBar.visibility = View.VISIBLE
        binding.etTopUrl.setText(url)
        wv.loadUrl(url)
        renderDesktopStrip()
        applyIncognitoVisuals()
    }

    private fun getOrCreateWebView(tab: BrowserTab): OusisWebView {
        webViews[tab.id]?.let { existing ->
            attachOnly(existing)
            binding.swipeRefresh.activeWebView = existing
            OusisApp.activeWebViewRef = existing
            return existing
        }
        val wv = OusisWebView(this, tab.isIncognito, tab.desktopMode, object : OusisWebCallbacks {
            override fun onPageTitle(title: String) = runOnUiThread { tab.title = title; renderDesktopStrip() }
            override fun onPageProgress(progress: Int) = runOnUiThread {
                binding.progressBar.visibility = if (progress in 1..99) View.VISIBLE else View.GONE
                binding.progressBar.progress = progress
            }
            override fun onPageUrl(url: String, isStart: Boolean) = runOnUiThread {
                if (isStart) tab.blockedCount = 0
                tab.url = url
                if (currentTab()?.id == tab.id) {
                    binding.etTopUrl.setText(url)
                    updateAdblockBadge(tab.blockedCount)
                }
            }
            override fun onBlockedIncrement() {
                tab.blockedCount++
                runOnUiThread { if (currentTab()?.id == tab.id) updateAdblockBadge(tab.blockedCount) }
            }
            override fun onMediaScanned(json: String) = runOnUiThread {
                val found = mutableListOf<MediaEntry>()
                runCatching {
                    val arr = JSONArray(json)
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        found.add(MediaEntry(o.getString("url"), o.getString("type"), o.getString("name")))
                    }
                }
                OusisApp.lastMediaList = found
                if (pendingMediaOpen) {
                    pendingMediaOpen = false
                    startActivity(Intent(this@MainActivity, MediaFinderActivity::class.java))
                }
            }
            override fun onVideoDetected(url: String) = runOnUiThread {
                if (url.isBlank()) Toast.makeText(this@MainActivity, "No direct video stream found", Toast.LENGTH_SHORT).show()
                else startActivity(Intent(this@MainActivity, VideoPlayerActivity::class.java).putExtra("video_url", url))
            }
            override fun onElementInspected(tag: String, html: String, css: String) = runOnUiThread {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Element <$tag>")
                    .setMessage("CSS:\n" + css + "\n\nHTML:\n" + html)
                    .setPositiveButton("Copy HTML") { _, _ -> copyText("HTML", html) }
                    .setNeutralButton("Copy CSS") { _, _ -> copyText("CSS", css) }
                    .setNegativeButton("Close", null)
                    .show()
            }
            override fun onPageSource(html: String) = runOnUiThread {
                OusisApp.lastPageSource = html
                startActivity(Intent(this@MainActivity, DevToolsActivity::class.java))
            }
            override fun onPageText(text: String) = runOnUiThread {
                speakText(text)
            }
        })
        webViews[tab.id] = wv
        attachOnly(wv)
        binding.swipeRefresh.activeWebView = wv
        OusisApp.activeWebViewRef = wv
        return wv
    }

    private fun attachOnly(target: OusisWebView) {
        binding.webViewContainer.removeAllViews()
        binding.webViewContainer.addView(target, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
    }

    private fun updateAdblockBadge(count: Int) {
        if (OusisApp.prefs.adblockEnabled && count > 0) {
            binding.tvAdblockBadge.visibility = View.VISIBLE
            binding.tvAdblockBadge.text = count.toString()
        } else binding.tvAdblockBadge.visibility = View.GONE
    }

    private fun refreshActiveTabUi() {
        val tab = currentTab() ?: return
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
        applyIncognitoVisuals()
    }

    private fun captureCurrentPreview() {
        val tab = currentTab() ?: return
        val wv = webViews[tab.id] ?: return
        if (wv.width > 0 && wv.height > 0 && binding.swipeRefresh.visibility == View.VISIBLE) {
            runCatching {
                val bmp = Bitmap.createBitmap(wv.width, (wv.width * 0.85f).toInt().coerceAtMost(wv.height), Bitmap.Config.ARGB_8888)
                wv.draw(Canvas(bmp))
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
                text = tab.title.take(15) + "  ×"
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
        val isInc = currentTab()?.isIncognito == true
        val modeCount = OusisApp.tabs.count { it.isIncognito == isInc }
        val iconTint = if (isInc) 0xFFA78BFA.toInt() else ContextCompat.getColor(this, R.color.ousis_icon)

        val rippleTv = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, rippleTv, true)

        OusisApp.prefs.toolbarButtons.forEach { id ->
            val iconSize = (24 * resources.displayMetrics.density).toInt()
            val badgeSize = (26 * resources.displayMetrics.density).toInt()
            val view: View = if (id == "tabs") {
                TextView(this).apply {
                    text = modeCount.toString()
                    gravity = Gravity.CENTER
                    textSize = 12f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setTextColor(iconTint)
                    setBackgroundResource(R.drawable.bg_tab_badge)
                    isClickable = false
                    isFocusable = false
                    layoutParams = LinearLayout.LayoutParams(badgeSize, badgeSize)
                }
            } else {
                ImageView(this).apply {
                    setImageResource(iconForToolbarId(id))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setColorFilter(iconTint)
                    isClickable = false
                    isFocusable = false
                    layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
                }
            }
            val wrap = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setBackgroundResource(rippleTv.resourceId)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                contentDescription = id
                addView(view)
                setOnClickListener { handleToolbarAction(id) }
            }
            binding.bottomBar.addView(wrap)
        }

        // Swipe left/right on the bottom toolbar to switch tabs (like Chrome)
        var startX = 0f
        binding.bottomBar.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> startX = ev.rawX
                android.view.MotionEvent.ACTION_UP -> {
                    val dx = ev.rawX - startX
                    if (kotlin.math.abs(dx) > 120 * resources.displayMetrics.density / 2.5f) {
                        val sameMode = OusisApp.tabs.withIndex().filter { it.value.isIncognito == isInc }
                        if (sameMode.size > 1) {
                            val curPos = sameMode.indexOfFirst { it.index == OusisApp.activeTabIndex }.coerceAtLeast(0)
                            val nextPos = if (dx < 0) (curPos + 1) % sameMode.size else (curPos - 1 + sameMode.size) % sameMode.size
                            OusisApp.activeTabIndex = sameMode[nextPos].index
                            refreshActiveTabUi()
                            return@setOnTouchListener true
                        }
                    }
                }
            }
            false
        }
    }

    private fun iconForToolbarId(id: String): Int = when (id) {
        "home" -> R.drawable.ic_home
        "media" -> R.drawable.ic_media_finder
        "menu" -> R.drawable.ic_menu
        "bookmarks" -> R.drawable.ic_bookmark
        "history" -> R.drawable.ic_history
        "downloads" -> R.drawable.ic_download
        "refresh" -> R.drawable.ic_refresh
        "share" -> R.drawable.ic_share
        "desktop" -> R.drawable.ic_desktop
        "shot" -> R.drawable.ic_screenshot
        "settings" -> R.drawable.ic_settings
        else -> R.drawable.ic_home
    }

    private fun handleToolbarAction(id: String) {
        when (id) {
            "home" -> { currentTab()?.url = ""; refreshActiveTabUi() }
            "tabs" -> { captureCurrentPreview(); tabsLauncher.launch(Intent(this, TabsActivity::class.java)) }
            "media" -> openMediaFinder()
            "menu" -> showGridToolsSheet()
            "bookmarks" -> startActivity(Intent(this, BookmarksActivity::class.java))
            "history" -> startActivity(Intent(this, HistoryActivity::class.java))
            "downloads" -> startActivity(Intent(this, DownloadsActivity::class.java))
            "refresh" -> currentWebView()?.reload()
            "share" -> currentTab()?.url?.takeIf { it.isNotBlank() }?.let { Utils.shareText(this, it) }
            "desktop" -> toggleDesktopMode()
            "shot" -> handleToolClick("shot")
            "settings" -> startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun openMediaFinder() {
        val wv = currentWebView()
        if (wv == null || binding.swipeRefresh.visibility != View.VISIBLE) {
            startActivity(Intent(this, MediaFinderActivity::class.java))
            return
        }
        pendingMediaOpen = true
        wv.evaluateJavascript(JsScripts.SCAN_ALL_MEDIA, null)
    }

    // Real Bottom Sheet Search Engine Picker with vector logos (matches 1000543797.png)
    private fun showSearchEngineSheet() {
        val dialog = BottomSheetDialog(this)
        val v = layoutInflater.inflate(R.layout.sheet_search_engine, null)
        val rv = v.findViewById<RecyclerView>(R.id.rvEngines)
        val engines = SearchEngine.values()
        rv.layoutManager = GridLayoutManager(this, 3)
        rv.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_engine_grid, p, false)) {}
            override fun getItemCount() = engines.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val eng = engines[pos]
                val root = h.itemView.findViewById<View>(R.id.engineRoot)
                root.setBackgroundResource(if (eng == OusisApp.prefs.searchEngine) R.drawable.bg_card_active else R.drawable.bg_card)
                h.itemView.findViewById<ImageView>(R.id.ivEngineLogo).setImageResource(eng.logoRes)
                h.itemView.findViewById<TextView>(R.id.tvEngineName).text = eng.label
                h.itemView.setOnClickListener {
                    OusisApp.prefs.searchEngine = eng
                    updateEngineLogos()
                    dialog.dismiss()
                }
            }
        }
        dialog.setContentView(v)
        dialog.show()
    }

    // EXACT 2-page 5x3 Grid Tools Drawer inside the Hamburger button (matches 1000544010.png & 1000544011.png!)
    private fun showGridToolsSheet() {
        val dialog = BottomSheetDialog(this)
        val v = layoutInflater.inflate(R.layout.sheet_tools_menu, null)
        val prefs = OusisApp.prefs
        val tab = currentTab()

        v.findViewById<View>(R.id.sheetAdblockDot).visibility = if (prefs.adblockEnabled) View.VISIBLE else View.GONE
        v.findViewById<View>(R.id.sheetBtnRefresh).setOnClickListener { currentWebView()?.reload(); dialog.dismiss() }
        v.findViewById<View>(R.id.sheetBtnAdblock).setOnClickListener {
            prefs.adblockEnabled = !prefs.adblockEnabled
            Toast.makeText(this, if (prefs.adblockEnabled) "Adblock ON" else "Adblock OFF", Toast.LENGTH_SHORT).show()
            currentWebView()?.reload()
            dialog.dismiss()
        }
        v.findViewById<View>(R.id.sheetBtnDesktop).setOnClickListener { toggleDesktopMode(); dialog.dismiss() }
        v.findViewById<View>(R.id.sheetBtnCustomizeBar).setOnClickListener { dialog.dismiss(); showToolbarCustomizer() }
        v.findViewById<View>(R.id.sheetBtnSettings).setOnClickListener { dialog.dismiss(); startActivity(Intent(this, SettingsActivity::class.java)) }

        val page1 = listOf(
            ToolItem("history", "History", R.drawable.ic_history),
            ToolItem("downloads", "Downloads", R.drawable.ic_download),
            ToolItem("new_tab", "New tab", R.drawable.ic_add_box),
            ToolItem("media", "Media finder", R.drawable.ic_media_finder),
            ToolItem("save_imgs", "Save images", R.drawable.ic_images_all),
            ToolItem("fullscreen", "Full screen", R.drawable.ic_fullscreen),
            ToolItem("theme", "Dark mode", R.drawable.ic_brightness),
            ToolItem("translate", "Translate", R.drawable.ic_translate),
            ToolItem("tts", "Read aloud", R.drawable.ic_tts),
            ToolItem("bookmark", "Bookmark", R.drawable.ic_bookmark),
            ToolItem("share", "Share URL", R.drawable.ic_share),
            ToolItem("find", "Find in page", R.drawable.ic_find),
            ToolItem("save_page", "Save page", R.drawable.ic_save_page),
            ToolItem("print", "Print / PDF", R.drawable.ic_print),
            ToolItem("video", "Video player", R.drawable.ic_video)
        )
        val page2 = listOf(
            ToolItem("adblock", "Ad blocker", R.drawable.ic_shield, prefs.adblockEnabled),
            ToolItem("blk_img", "Block images", R.drawable.ic_block_img, prefs.blockImages),
            ToolItem("blk_vid", "Block videos", R.drawable.ic_video, prefs.blockVideos),
            ToolItem("blk_gif", "Block GIFs", R.drawable.ic_image, prefs.blockGifs),
            ToolItem("desktop", "Desktop", R.drawable.ic_desktop, tab?.desktopMode == true),
            ToolItem("shot", "Screenshot", R.drawable.ic_screenshot),
            ToolItem("filter", "Screen filter", R.drawable.ic_brightness, screenFilterOn),
            ToolItem("zoom", "Text size", R.drawable.ic_text_size),
            ToolItem("inspector", "UI Inspector", R.drawable.ic_code, inspectorActive),
            ToolItem("source", "Page source", R.drawable.ic_save_page),
            ToolItem("devtools", "JS Console", R.drawable.ic_code),
            ToolItem("site_set", "Site settings", R.drawable.ic_lock),
            ToolItem("incognito", "Incognito", R.drawable.ic_incognito, tab?.isIncognito == true),
            ToolItem("bookmarks", "Bookmarks", R.drawable.ic_bookmark),
            ToolItem("clear", "Clear data", R.drawable.ic_delete)
        )

        val pages = listOf(page1, page2)
        val vp = v.findViewById<ViewPager2>(R.id.vpTools)
        val ind1 = v.findViewById<View>(R.id.indicatorPage1)
        val ind2 = v.findViewById<View>(R.id.indicatorPage2)

        vp.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val rv = RecyclerView(parent.context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    layoutManager = GridLayoutManager(parent.context, 5)
                }
                return object : RecyclerView.ViewHolder(rv) {}
            }
            override fun getItemCount() = pages.size
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, pageIdx: Int) {
                val rv = holder.itemView as RecyclerView
                val tools = pages[pageIdx]
                rv.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                        object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_tool_cell, p, false)) {}
                    override fun getItemCount() = tools.size
                    override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                        val tool = tools[pos]
                        val iv = h.itemView.findViewById<ImageView>(R.id.ivToolIcon)
                        val tv = h.itemView.findViewById<TextView>(R.id.tvToolLabel)
                        iv.setImageResource(tool.iconRes)
                        val tint = ContextCompat.getColor(this@MainActivity, if (tool.active) R.color.ousis_blue else R.color.ousis_icon)
                        iv.setColorFilter(tint)
                        tv.text = tool.label
                        tv.setTextColor(ContextCompat.getColor(this@MainActivity, if (tool.active) R.color.ousis_blue else R.color.ousis_text_primary))
                        h.itemView.setOnClickListener {
                            dialog.dismiss()
                            handleToolClick(tool.id)
                        }
                    }
                }
            }
        }

        vp.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val on = ContextCompat.getColor(this@MainActivity, R.color.ousis_text_primary)
                val off = ContextCompat.getColor(this@MainActivity, R.color.ousis_divider)
                ind1.setBackgroundColor(if (position == 0) on else off)
                ind2.setBackgroundColor(if (position == 1) on else off)
            }
        })

        // Bottom dock buttons
        v.findViewById<View>(R.id.dockIncognito).setOnClickListener { dialog.dismiss(); openNewTab(true) }
        v.findViewById<View>(R.id.dockTheme).setOnClickListener { dialog.dismiss(); toggleThemeQuick() }
        v.findViewById<View>(R.id.dockBookmarks).setOnClickListener { dialog.dismiss(); startActivity(Intent(this, BookmarksActivity::class.java)) }
        v.findViewById<View>(R.id.dockVideo).setOnClickListener { dialog.dismiss(); handleToolClick("video") }
        v.findViewById<View>(R.id.dockClose).setOnClickListener { dialog.dismiss() }

        dialog.setContentView(v)
        dialog.show()
    }

    private fun handleToolClick(id: String) {
        val prefs = OusisApp.prefs
        val tab = currentTab()
        when (id) {
            "history" -> startActivity(Intent(this, HistoryActivity::class.java))
            "downloads" -> startActivity(Intent(this, DownloadsActivity::class.java))
            "bookmarks" -> startActivity(Intent(this, BookmarksActivity::class.java))
            "new_tab" -> openNewTab(false)
            "incognito" -> openNewTab(true)
            "media", "save_imgs" -> openMediaFinder()
            "fullscreen" -> toggleFullscreen(!isFullscreen)
            "theme" -> toggleThemeQuick()
            "translate" -> tab?.url?.takeIf { it.isNotBlank() }?.let {
                loadInput("https://translate.google.com/translate?sl=auto&tl=en&u=" + Uri.encode(it))
            }
            "tts" -> currentWebView()?.evaluateJavascript(JsScripts.GET_PAGE_TEXT, null)
                ?: Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
            "bookmark" -> tab?.takeIf { it.url.isNotBlank() }?.let {
                val added = prefs.toggleBookmark(it.title, it.url)
                Toast.makeText(this, if (added) "Bookmarked" else "Removed bookmark", Toast.LENGTH_SHORT).show()
            }
            "share" -> tab?.url?.takeIf { it.isNotBlank() }?.let { Utils.shareText(this, it) }
            "find" -> { binding.findBar.visibility = View.VISIBLE; binding.etFindQuery.requestFocus() }
            "save_page" -> currentWebView()?.let { wv ->
                val out = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ousis_page_${System.currentTimeMillis()}.mht")
                wv.saveWebArchive(out.absolutePath)
                Toast.makeText(this, "Saved to Downloads/${out.name}", Toast.LENGTH_SHORT).show()
            }
            "print" -> currentWebView()?.let { Utils.printWebPage(this, it, tab?.title ?: "Ousis") }
            "video" -> currentWebView()?.evaluateJavascript(JsScripts.DETECT_VIDEO, null)
                ?: Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
            "adblock" -> { prefs.adblockEnabled = !prefs.adblockEnabled; currentWebView()?.reload() }
            "blk_img" -> { prefs.blockImages = !prefs.blockImages; currentWebView()?.applyBrowserSettings(tab?.desktopMode == true); currentWebView()?.reload() }
            "blk_vid" -> { prefs.blockVideos = !prefs.blockVideos; currentWebView()?.reload() }
            "blk_gif" -> { prefs.blockGifs = !prefs.blockGifs; currentWebView()?.reload() }
            "desktop" -> toggleDesktopMode()
            "shot" -> currentWebView()?.let { wv ->
                val f = Utils.captureLongScreenshot(this, wv)
                Toast.makeText(this, if (f != null) "Saved Pictures/Ousis/${f.name}" else "Capture failed", Toast.LENGTH_SHORT).show()
            }
            "filter" -> {
                screenFilterOn = !screenFilterOn
                binding.screenFilterOverlay.visibility = if (screenFilterOn) View.VISIBLE else View.GONE
            }
            "zoom" -> showTextZoomDialog()
            "inspector" -> toggleInspector(!inspectorActive)
            "source" -> currentWebView()?.evaluateJavascript(JsScripts.GET_PAGE_SOURCE, null)
            "devtools" -> startActivity(Intent(this, DevToolsActivity::class.java))
            "site_set" -> startActivity(Intent(this, SiteSettingsActivity::class.java))
            "clear" -> confirmClearData()
        }
    }

    private fun toggleThemeQuick() {
        val next = if (OusisApp.prefs.themeMode == "dark") "light" else "dark"
        OusisApp.prefs.themeMode = next
        OusisApp.applyTheme(next)
    }

    private fun toggleFullscreen(enable: Boolean) {
        isFullscreen = enable
        val ctrl = WindowCompat.getInsetsController(window, window.decorView)
        if (enable) {
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            binding.topBar.visibility = View.GONE
            binding.bottomBar.visibility = View.GONE
        } else {
            ctrl.show(WindowInsetsCompat.Type.systemBars())
            binding.bottomBar.visibility = View.VISIBLE
            if (currentTab()?.url?.isNotBlank() == true) binding.topBar.visibility = View.VISIBLE
        }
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
        if (enable && wv == null) { Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show(); return }
        inspectorActive = enable
        binding.inspectorBanner.visibility = if (enable) View.VISIBLE else View.GONE
        wv?.evaluateJavascript(if (enable) JsScripts.INSPECTOR_ENABLE else JsScripts.INSPECTOR_DISABLE, null)
    }

    private fun showTextZoomDialog() {
        val sb = SeekBar(this).apply { max = 150; progress = (OusisApp.prefs.textZoom - 50).coerceIn(0, 150) }
        AlertDialog.Builder(this)
            .setTitle("Text size (${OusisApp.prefs.textZoom}%)")
            .setView(sb)
            .setPositiveButton("Apply") { _, _ ->
                val zoom = sb.progress + 50
                OusisApp.prefs.textZoom = zoom
                webViews.values.forEach { it.settings.textZoom = zoom }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showToolbarCustomizer() {
        val all = DefaultToolbar.ALL
        val selected = OusisApp.prefs.toolbarButtons.toMutableSet()
        val checked = BooleanArray(all.size) { selected.contains(all[it].id) }
        AlertDialog.Builder(this)
            .setTitle("Customize bottom toolbar")
            .setMultiChoiceItems(all.map { it.label }.toTypedArray(), checked) { _, which, isChecked ->
                if (isChecked) selected.add(all[which].id) else selected.remove(all[which].id)
            }
            .setPositiveButton("Confirm") { _, _ ->
                OusisApp.prefs.toolbarButtons = if (selected.isEmpty()) DefaultToolbar.DEFAULT_IDS else selected.take(5)
                renderBottomBar()
            }
            .setNeutralButton("Reset") { _, _ -> OusisApp.prefs.toolbarButtons = DefaultToolbar.DEFAULT_IDS; renderBottomBar() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun speakText(text: String) {
        if (text.isBlank()) return
        if (tts == null) {
            tts = TextToSpeech(this) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.getDefault()
                    tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ousis_tts")
                }
            }
        } else tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ousis_tts")
        Toast.makeText(this, "Reading page aloud...", Toast.LENGTH_SHORT).show()
    }

    private fun copyText(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, "$label copied", Toast.LENGTH_SHORT).show()
    }

    private fun confirmClearData() {
        AlertDialog.Builder(this)
            .setTitle("Clear browsing data")
            .setMessage("Clear history, cookies, and web cache?")
            .setPositiveButton("Clear") { _, _ ->
                OusisApp.prefs.clearHistory()
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.WebStorage.getInstance().deleteAllData()
                webViews.values.forEach { it.clearCache(true) }
                Toast.makeText(this, "Cleared", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
