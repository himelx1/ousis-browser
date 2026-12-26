package com.ousis.browser.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityMainBinding
import com.ousis.browser.model.BrowserTab
import com.ousis.browser.model.DefaultToolbar
import com.ousis.browser.model.HomeShortcut
import com.ousis.browser.model.MediaEntry
import com.ousis.browser.model.SearchEngine
import com.ousis.browser.model.ToolItem
import com.ousis.browser.util.Utils
import com.ousis.browser.web.JsScripts
import com.ousis.browser.web.OusisWebCallbacks
import com.ousis.browser.web.OusisWebView
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {
    private lateinit var binding: ActivityMainBinding
    private val webViews = mutableMapOf<String, OusisWebView>()
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isFullscreen = false
    private var inspectorActive = false
    private var blockerActive = false
    private var screenFilterOn = false
    private var oneHandOn = false
    private var pendingMediaOpen = false
    private var readerFontSize = 17
    private var readerLineHeight = 1.65f
    private var readerTheme = "paper" // paper, sepia, dark
    private var readerTitle = ""
    private var readerHtml = ""
    private var toolbarsHiddenByScroll = false
    private var edgeStartX = 0f
    private var edgeDragging = false
    private var incognitoLockedSincePause = false
    private val gson = Gson()

    private val tabsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshActiveTabUi()
    }
    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val txt = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!txt.isNullOrBlank()) loadInput(txt)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tts = TextToSpeech(this, this)
        initTabsOnLaunch()

        binding.btnHomeEnginePicker.setOnClickListener { showSearchEngineSheet() }
        binding.ivTopEngineLogo.setOnClickListener { showSearchEngineSheet() }
        binding.ivTopLock.setOnClickListener { showSiteInfoSheet() }
        binding.tvAdblockBadge.setOnClickListener { showAdblockShieldPopup() }
        binding.btnHomeMedia.setOnClickListener { openMediaFinder() }
        binding.btnQrScan.setOnClickListener { openQrHelper() }
        binding.btnVoiceSearch.setOnClickListener { launchVoiceSearch() }
        binding.btnTopRefresh.setOnClickListener { currentWebView()?.reload() }
        binding.btnStripAddTab.setOnClickListener { openNewTab(currentTab()?.isIncognito == true) }
        binding.btnStopInspector.setOnClickListener { toggleInspector(false) }
        binding.btnStopBlocker.setOnClickListener { toggleBlocker(false) }

        setupOmniboxAndAutocomplete()
        setupAddressBarGestures()
        setupFindBar()
        setupReaderControls()
        setupFloatingQuickBall()

        binding.swipeRefresh.setOnRefreshListener {
            currentWebView()?.reload()
            binding.swipeRefresh.isRefreshing = false
        }

        renderHomeShortcuts()
        renderBottomBar()
        refreshActiveTabUi()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    binding.rvOmniboxSuggestions.visibility == View.VISIBLE -> hideOmniboxOverlay()
                    binding.readerOverlay.visibility == View.VISIBLE -> binding.readerOverlay.visibility = View.GONE
                    inspectorActive -> toggleInspector(false)
                    blockerActive -> toggleBlocker(false)
                    binding.findBar.visibility == View.VISIBLE -> binding.findBar.visibility = View.GONE
                    isFullscreen -> toggleFullscreen(false)
                    currentWebView()?.canGoBack() == true && binding.swipeRefresh.visibility == View.VISIBLE -> currentWebView()?.goBack()
                    else -> finish()
                }
            }
        })

        intent?.getStringExtra("open_url")?.takeIf { it.isNotBlank() }?.let { loadInput(it) }
        intent?.dataString?.takeIf { it.startsWith("http") }?.let { loadInput(it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("open_url")?.takeIf { it.isNotBlank() }?.let { loadInput(it) }
        intent.dataString?.takeIf { it.startsWith("http") }?.let { loadInput(it) }
    }

    override fun onPause() {
        super.onPause()
        OusisApp.prefs.saveLastSession(OusisApp.tabs)
        if (OusisApp.prefs.biometricLockEnabled && currentTab()?.isIncognito == true) {
            incognitoLockedSincePause = true
        }
    }

    override fun onResume() {
        super.onResume()
        renderHomeShortcuts()
        renderBottomBar()
        binding.swipeRefresh.isEnabled = OusisApp.prefs.pullToRefresh
        binding.floatingQuickBall.visibility = if (OusisApp.prefs.floatingBallEnabled) View.VISIBLE else View.GONE
        updateEngineIcons()
        if (incognitoLockedSincePause && OusisApp.prefs.biometricLockEnabled && currentTab()?.isIncognito == true) {
            promptBiometricUnlock()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (OusisApp.prefs.edgeSwipeEnabled && binding.swipeRefresh.visibility == View.VISIBLE && binding.readerOverlay.visibility != View.VISIBLE) {
            val w = resources.displayMetrics.widthPixels
            val edgePx = 30 * resources.displayMetrics.density
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    edgeStartX = ev.rawX
                    edgeDragging = edgeStartX < edgePx || edgeStartX > w - edgePx
                }
                MotionEvent.ACTION_MOVE -> {
                    if (edgeDragging) {
                        val dx = ev.rawX - edgeStartX
                        if (edgeStartX < edgePx && dx > 40 && currentWebView()?.canGoBack() == true) {
                            binding.edgeArrowLeft.visibility = View.VISIBLE
                            binding.edgeArrowLeft.translationX = (dx * 0.25f).coerceAtMost(72f)
                        } else if (edgeStartX > w - edgePx && dx < -40 && currentWebView()?.canGoForward() == true) {
                            binding.edgeArrowRight.visibility = View.VISIBLE
                            binding.edgeArrowRight.translationX = (dx * 0.25f).coerceAtLeast(-72f)
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (edgeDragging) {
                        val dx = ev.rawX - edgeStartX
                        val thresh = 80 * resources.displayMetrics.density
                        if (edgeStartX < edgePx && dx > thresh && currentWebView()?.canGoBack() == true) {
                            currentWebView()?.goBack()
                        } else if (edgeStartX > w - edgePx && dx < -thresh && currentWebView()?.canGoForward() == true) {
                            currentWebView()?.goForward()
                        }
                    }
                    binding.edgeArrowLeft.visibility = View.GONE
                    binding.edgeArrowRight.visibility = View.GONE
                    binding.edgeArrowLeft.translationX = 0f
                    binding.edgeArrowRight.translationX = 0f
                    edgeDragging = false
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun initTabsOnLaunch() {
        if (OusisApp.tabs.isNotEmpty()) return
        val prefs = OusisApp.prefs
        when (prefs.startBehavior) {
            "resume" -> {
                val saved = prefs.loadLastSession()
                if (saved.isNotEmpty()) {
                    saved.forEach {
                        OusisApp.tabs.add(BrowserTab(title = it.title, url = it.url, isPinned = it.isPinned, groupName = it.groupName, groupColor = it.groupColor, desktopMode = it.desktopMode))
                    }
                } else OusisApp.tabs.add(BrowserTab())
            }
            "custom" -> OusisApp.tabs.add(BrowserTab(url = prefs.customHomeUrl))
            else -> OusisApp.tabs.add(BrowserTab())
        }
        OusisApp.activeTabIndex = 0
    }

    private fun promptBiometricUnlock() {
        val mgr = BiometricManager.from(this)
        if (mgr.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) != BiometricManager.BIOMETRIC_SUCCESS) {
            incognitoLockedSincePause = false
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                incognitoLockedSincePause = false
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val normalIdx = OusisApp.tabs.indexOfFirst { !it.isIncognito }
                if (normalIdx >= 0) {
                    OusisApp.activeTabIndex = normalIdx
                    refreshActiveTabUi()
                }
                incognitoLockedSincePause = false
            }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Incognito Tabs")
                .setSubtitle("Verify your identity to view private tabs")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
        )
    }

    private fun setupOmniboxAndAutocomplete() {
        binding.etHomeSearch.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO || id == EditorInfo.IME_ACTION_SEARCH) {
                loadInput(binding.etHomeSearch.text.toString()); true
            } else false
        }
        binding.etTopUrl.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO || id == EditorInfo.IME_ACTION_SEARCH) {
                hideOmniboxOverlay()
                loadInput(binding.etTopUrl.text.toString()); true
            } else false
        }
        binding.etTopUrl.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                binding.omniboxChipsBar.visibility = View.VISIBLE
                showSuggestions(binding.etTopUrl.text.toString())
            }
        }
        binding.chipCopyUrl.setOnClickListener {
            currentTab()?.url?.takeIf { it.isNotBlank() }?.let { Utils.copyToClipboard(this, it, "URL") }
            hideOmniboxOverlay()
        }
        binding.chipShareUrl.setOnClickListener {
            currentTab()?.url?.takeIf { it.isNotBlank() }?.let { Utils.shareText(this, it) }
            hideOmniboxOverlay()
        }
        binding.chipEditUrl.setOnClickListener {
            binding.etTopUrl.setText("")
            binding.etTopUrl.requestFocus()
        }
        binding.chipCloseOmnibox.setOnClickListener { hideOmniboxOverlay() }

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString() ?: ""
                if (binding.etTopUrl.hasFocus() || (binding.etHomeSearch.hasFocus() && q.isNotBlank())) {
                    showSuggestions(q)
                } else {
                    binding.rvOmniboxSuggestions.visibility = View.GONE
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        }
        binding.etTopUrl.addTextChangedListener(watcher)
        binding.etHomeSearch.addTextChangedListener(watcher)
        binding.rvOmniboxSuggestions.layoutManager = LinearLayoutManager(this)
    }

    private fun hideOmniboxOverlay() {
        binding.omniboxChipsBar.visibility = View.GONE
        binding.rvOmniboxSuggestions.visibility = View.GONE
        binding.etTopUrl.clearFocus()
        binding.etHomeSearch.clearFocus()
    }

    private fun showSuggestions(rawQuery: String) {
        val q = rawQuery.trim().lowercase()
        val matches = mutableListOf<Triple<String, String, Int>>()
        OusisApp.prefs.getBookmarks().filter { q.isEmpty() || it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
            .take(4).forEach { matches.add(Triple(it.title, it.url, R.drawable.ic_bookmark)) }
        OusisApp.prefs.getHistory().filter { q.isEmpty() || it.title.lowercase().contains(q) || it.url.lowercase().contains(q) }
            .take(6).forEach { h ->
                if (matches.none { it.second == h.url }) matches.add(Triple(h.title, h.url, R.drawable.ic_history))
            }
        if (matches.isEmpty()) {
            binding.rvOmniboxSuggestions.visibility = View.GONE
            return
        }
        binding.rvOmniboxSuggestions.visibility = View.VISIBLE
        binding.rvOmniboxSuggestions.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_simple_row, p, false)) {}
            override fun getItemCount() = matches.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val (title, url, icon) = matches[pos]
                h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageResource(icon)
                h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = title
                h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text = url
                h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).apply {
                    setImageResource(R.drawable.ic_forward)
                    setOnClickListener {
                        binding.etTopUrl.setText(url)
                        binding.etTopUrl.setSelection(url.length)
                    }
                }
                h.itemView.setOnClickListener {
                    hideOmniboxOverlay()
                    loadInput(url)
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupAddressBarGestures() {
        var downX = 0f
        var downY = 0f
        binding.topBar.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = ev.rawX; downY = ev.rawY }
                MotionEvent.ACTION_UP -> {
                    val dx = ev.rawX - downX
                    val dy = ev.rawY - downY
                    val d = resources.displayMetrics.density
                    if (dy > 55 * d && abs(dx) < 50 * d) {
                        captureCurrentPreview()
                        tabsLauncher.launch(Intent(this, TabsActivity::class.java))
                        return@setOnTouchListener true
                    } else if (abs(dx) > 70 * d && abs(dy) < 40 * d) {
                        cycleTab(if (dx < 0) 1 else -1)
                        return@setOnTouchListener true
                    }
                }
            }
            false
        }
    }

    private fun cycleTab(dir: Int) {
        val isInc = currentTab()?.isIncognito == true
        val sameMode = OusisApp.tabs.withIndex().filter { it.value.isIncognito == isInc }
        if (sameMode.size > 1) {
            val curPos = sameMode.indexOfFirst { it.index == OusisApp.activeTabIndex }.coerceAtLeast(0)
            val nextPos = (curPos + dir + sameMode.size) % sameMode.size
            OusisApp.activeTabIndex = sameMode[nextPos].index
            refreshActiveTabUi()
        }
    }

    private fun setupFindBar() {
        binding.etFindQuery.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentWebView()?.findAllAsync(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        binding.btnFindPrev.setOnClickListener { currentWebView()?.findNext(false) }
        binding.btnFindNext.setOnClickListener { currentWebView()?.findNext(true) }
        binding.btnFindClose.setOnClickListener { currentWebView()?.clearMatches(); binding.findBar.visibility = View.GONE }
    }

    private fun setupReaderControls() {
        binding.btnReaderPaper.setOnClickListener { readerTheme = "paper"; renderReaderHtml() }
        binding.btnReaderSepia.setOnClickListener { readerTheme = "sepia"; renderReaderHtml() }
        binding.btnReaderDark.setOnClickListener { readerTheme = "dark"; renderReaderHtml() }
        binding.btnReaderFontMinus.setOnClickListener { readerFontSize = (readerFontSize - 2).coerceAtLeast(13); renderReaderHtml() }
        binding.btnReaderFontPlus.setOnClickListener { readerFontSize = (readerFontSize + 2).coerceAtMost(28); renderReaderHtml() }
        binding.btnReaderLineHeight.setOnClickListener {
            readerLineHeight = if (readerLineHeight < 1.8f) 1.95f else 1.5f
            renderReaderHtml()
        }
        binding.btnReaderClose.setOnClickListener { binding.readerOverlay.visibility = View.GONE }
    }

    private fun renderReaderHtml() {
        val (bg, fg) = when (readerTheme) {
            "sepia" -> "#F4ECD8" to "#3B2F2F"
            "dark" -> "#181A20" to "#EAECEF"
            else -> "#FAF8F2" to "#181A20"
        }
        val doc = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{background:$bg;color:$fg;font-family:sans-serif;font-size:${readerFontSize}px;line-height:$readerLineHeight;padding:18px;max-width:720px;margin:0 auto;}
            img{max-width:100%;height:auto;border-radius:10px;}a{color:#1769FF;}h1{font-size:1.5em;line-height:1.25;}</style></head>
            <body><h1>$readerTitle</h1>$readerHtml</body></html>""".trimIndent()
        binding.readerWebView.loadDataWithBaseURL(null, doc, "text/html", "utf-8", null)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingQuickBall() {
        var dX = 0f; var dY = 0f; var startX = 0f; var startY = 0f
        binding.floatingQuickBall.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dX = v.x - ev.rawX; dY = v.y - ev.rawY
                    startX = ev.rawX; startY = ev.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    v.x = (ev.rawX + dX).coerceIn(0f, (binding.rootMain.width - v.width).toFloat().coerceAtLeast(0f))
                    v.y = (ev.rawY + dY).coerceIn(0f, (binding.rootMain.height - v.height - 80).toFloat().coerceAtLeast(0f))
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(ev.rawX - startX) < 18 && abs(ev.rawY - startY) < 18) {
                        AlertDialog.Builder(this)
                            .setTitle("Quick Ball")
                            .setItems(arrayOf("Back", "Home", "Screenshot", "Media Finder", "Tools Menu", "Hide Quick Ball")) { _, w ->
                                when (w) {
                                    0 -> currentWebView()?.goBack()
                                    1 -> { currentTab()?.url = ""; refreshActiveTabUi() }
                                    2 -> handleToolClick("shot")
                                    3 -> openMediaFinder()
                                    4 -> showGridToolsSheet()
                                    5 -> { OusisApp.prefs.floatingBallEnabled = false; binding.floatingQuickBall.visibility = View.GONE }
                                }
                            }.show()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun renderHomeShortcuts() {
        binding.shortcutsRow.removeAllViews()
        val shortcuts = OusisApp.prefs.getHomeShortcuts()
        val isInc = currentTab()?.isIncognito == true
        val tint = if (isInc) 0xFFA78BFA.toInt() else ContextCompat.getColor(this, R.color.ousis_icon)
        val d = resources.displayMetrics.density

        shortcuts.forEach { sc ->
            val v = LayoutInflater.from(this).inflate(R.layout.item_shortcut, binding.shortcutsRow, false)
            v.layoutParams = LinearLayout.LayoutParams((72 * d).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
            val iconRes = when (sc.iconKey) {
                "bookmarks" -> R.drawable.ic_bookmark
                "history" -> R.drawable.ic_history
                "downloads" -> R.drawable.ic_download
                "media" -> R.drawable.ic_media_finder
                "incognito" -> R.drawable.ic_incognito
                else -> R.drawable.ic_globe
            }
            v.findViewById<ImageView>(R.id.shortcutIcon).apply {
                setImageResource(iconRes)
                setColorFilter(tint)
            }
            v.findViewById<TextView>(R.id.shortcutLabel).text = sc.title
            v.setOnClickListener { openShortcut(sc) }
            v.setOnLongClickListener { showShortcutEditDialog(sc); true }
            binding.shortcutsRow.addView(v)
        }

        val addBtn = LayoutInflater.from(this).inflate(R.layout.item_shortcut, binding.shortcutsRow, false)
        addBtn.layoutParams = LinearLayout.LayoutParams((72 * d).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        addBtn.findViewById<ImageView>(R.id.shortcutIcon).apply {
            setImageResource(R.drawable.ic_add)
            setColorFilter(tint)
        }
        addBtn.findViewById<TextView>(R.id.shortcutLabel).text = "Add"
        addBtn.setOnClickListener { showShortcutEditDialog(null) }
        binding.shortcutsRow.addView(addBtn)
    }

    private fun openShortcut(sc: HomeShortcut) {
        when (sc.url) {
            "ousis://bookmarks" -> startActivity(Intent(this, BookmarksActivity::class.java))
            "ousis://history" -> startActivity(Intent(this, HistoryActivity::class.java))
            "ousis://downloads" -> startActivity(Intent(this, DownloadsActivity::class.java))
            "ousis://media" -> openMediaFinder()
            "ousis://incognito" -> openNewTab(true)
            else -> loadInput(sc.url)
        }
    }

    private fun showShortcutEditDialog(existing: HomeShortcut?) {
        val etTitle = EditText(this).apply { hint = "Title"; setText(existing?.title ?: "") }
        val etUrl = EditText(this).apply { hint = "https://example.com"; setText(existing?.url ?: "") }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 0)
            addView(etTitle); addView(etUrl)
        }
        val b = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Add Shortcut" else "Edit Shortcut")
            .setView(wrap)
            .setPositiveButton("Save") { _, _ ->
                val list = OusisApp.prefs.getHomeShortcuts()
                val title = etTitle.text.toString().trim().ifBlank { "Site" }
                val url = etUrl.text.toString().trim().ifBlank { return@setPositiveButton }
                if (existing == null) list.add(HomeShortcut(title = title, url = url))
                else list.firstOrNull { it.id == existing.id }?.let { it.title = title; it.url = url }
                OusisApp.prefs.saveHomeShortcuts(list)
                renderHomeShortcuts()
            }
            .setNegativeButton("Cancel", null)
        if (existing != null) {
            b.setNeutralButton("Delete") { _, _ ->
                val list = OusisApp.prefs.getHomeShortcuts()
                list.removeAll { it.id == existing.id }
                OusisApp.prefs.saveHomeShortcuts(list)
                renderHomeShortcuts()
            }
        }
        b.show()
    }

    private fun showSiteInfoSheet() {
        val tab = currentTab() ?: return
        val url = tab.url
        val host = Utils.hostOf(url)
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.sheet_site_info, null)
        v.findViewById<TextView>(R.id.tvSiteHost).text = host.ifBlank { "Ousis Home" }
        val isHttps = url.startsWith("https://")
        v.findViewById<TextView>(R.id.tvSiteStatus).text = when {
            url.isBlank() -> "Internal browser page"
            isHttps -> "Connection is secure (HTTPS)"
            else -> "Not secure (HTTP)"
        }
        v.findViewById<ImageView>(R.id.ivSiteHttpsIcon).setColorFilter(if (isHttps) 0xFF188038.toInt() else 0xFFEA4335.toInt())

        val container = v.findViewById<LinearLayout>(R.id.siteTogglesContainer)
        val rule = OusisApp.prefs.getSiteRule(host)

        fun addToggle(label: String, initial: Boolean, onChange: (Boolean) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 14, 0, 14)
            }
            row.addView(TextView(this).apply {
                text = label
                textSize = 14f
                setTextColor(getColor(R.color.ousis_text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(Switch(this).apply {
                isChecked = initial
                setOnCheckedChangeListener { _, checked -> onChange(checked) }
            })
            container.addView(row)
        }

        if (host.isNotBlank()) {
            addToggle("JavaScript", rule.jsEnabled) { rule.jsEnabled = it; OusisApp.prefs.saveSiteRule(rule); currentWebView()?.reload() }
            addToggle("Cookies", rule.cookiesEnabled) { rule.cookiesEnabled = it; OusisApp.prefs.saveSiteRule(rule); currentWebView()?.reload() }
            addToggle("Location", rule.allowLocation) { rule.allowLocation = it; OusisApp.prefs.saveSiteRule(rule) }
            addToggle("Camera", rule.allowCamera) { rule.allowCamera = it; OusisApp.prefs.saveSiteRule(rule) }
            addToggle("Microphone", rule.allowMic) { rule.allowMic = it; OusisApp.prefs.saveSiteRule(rule) }
            addToggle("Notifications", rule.allowNotifications) { rule.allowNotifications = it; OusisApp.prefs.saveSiteRule(rule) }
            addToggle("Popups", rule.allowPopups) { rule.allowPopups = it; OusisApp.prefs.saveSiteRule(rule) }
        }

        v.findViewById<View>(R.id.btnClearThisSite).setOnClickListener {
            if (host.isNotBlank()) {
                OusisApp.prefs.clearSiteRule(host)
                WebStorage.getInstance().deleteOrigin("https://$host")
                currentWebView()?.reload()
                Toast.makeText(this, "Cleared rules & storage for $host", Toast.LENGTH_SHORT).show()
            }
            dialog.dismiss()
        }
        dialog.setContentView(v)
        dialog.show()
    }

    private fun showAdblockShieldPopup() {
        val tab = currentTab() ?: return
        val host = Utils.hostOf(tab.url)
        val allowlisted = OusisApp.prefs.isAllowlisted(host)
        val opts = arrayOf(
            "Global Ad & Tracker Blocker: ${if (OusisApp.prefs.adblockEnabled) "ON" else "OFF"}",
            if (host.isNotBlank()) "Allowlist $host: ${if (allowlisted) "ON (ads allowed)" else "OFF (blocking)"}" else "No active website",
            "Block an element on this page"
        )
        AlertDialog.Builder(this)
            .setTitle("Shield · ${tab.blockedCount} blocked")
            .setItems(opts) { _, w ->
                when (w) {
                    0 -> { OusisApp.prefs.adblockEnabled = !OusisApp.prefs.adblockEnabled; currentWebView()?.reload() }
                    1 -> if (host.isNotBlank()) { OusisApp.prefs.setAllowlisted(host, !allowlisted); currentWebView()?.reload() }
                    2 -> toggleBlocker(true)
                }
            }.show()
    }

    private fun showToolbarCustomizer() {
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.sheet_toolbar_customizer, null)
        val rvOpt = v.findViewById<RecyclerView>(R.id.rvToolbarOptional)
        val rvPrev = v.findViewById<RecyclerView>(R.id.rvToolbarPreview)
        val working = OusisApp.prefs.toolbarButtons.toMutableList()

        fun refreshPreview() {
            rvPrev.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            rvPrev.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
                    val col = LinearLayout(p.context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        val d = resources.displayMetrics.density
                        layoutParams = RecyclerView.LayoutParams((68 * d).toInt(), RecyclerView.LayoutParams.MATCH_PARENT)
                    }
                    val icon = ImageView(p.context).apply {
                        id = View.generateViewId(); tag = "icon"
                        val s = (22 * resources.displayMetrics.density).toInt()
                        layoutParams = LinearLayout.LayoutParams(s, s)
                    }
                    val lbl = TextView(p.context).apply {
                        tag = "lbl"; textSize = 10f; gravity = Gravity.CENTER
                        setTextColor(getColor(R.color.ousis_text_primary))
                    }
                    col.addView(icon); col.addView(lbl)
                    return object : RecyclerView.ViewHolder(col) {}
                }
                override fun getItemCount() = working.size
                override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                    val id = working[pos]
                    val col = h.itemView as LinearLayout
                    col.findViewWithTag<ImageView>("icon").apply {
                        setImageResource(iconForToolbarId(id))
                        setColorFilter(getColor(R.color.ousis_icon))
                    }
                    col.findViewWithTag<TextView>("lbl").text = "${DefaultToolbar.ALL.firstOrNull { it.id == id }?.label ?: id} ×"
                    col.setOnClickListener {
                        if (working.size > 1) { working.removeAt(pos); refreshPreview() }
                        else Toast.makeText(this@MainActivity, "Keep at least 1 button", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT, 0) {
            override fun onMove(rv: RecyclerView, src: RecyclerView.ViewHolder, dst: RecyclerView.ViewHolder): Boolean {
                val f = src.bindingAdapterPosition; val t = dst.bindingAdapterPosition
                if (f in working.indices && t in working.indices && f != t) {
                    val tmp = working[f]; working[f] = working[t]; working[t] = tmp
                    rv.adapter?.notifyItemMoved(f, t)
                    return true
                }
                return false
            }
            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {}
        }).attachToRecyclerView(rvPrev)

        rvOpt.layoutManager = GridLayoutManager(this, 4)
        val allSlots = DefaultToolbar.ALL
        rvOpt.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_tool_cell, p, false)) {}
            override fun getItemCount() = allSlots.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val slot = allSlots[pos]
                h.itemView.findViewById<ImageView>(R.id.ivToolIcon).setImageResource(iconForToolbarId(slot.id))
                h.itemView.findViewById<TextView>(R.id.tvToolLabel).text = slot.label
                h.itemView.setOnClickListener {
                    if (working.contains(slot.id)) Toast.makeText(this@MainActivity, "Already added", Toast.LENGTH_SHORT).show()
                    else if (working.size >= 5) Toast.makeText(this@MainActivity, "Max 5 buttons", Toast.LENGTH_SHORT).show()
                    else { working.add(slot.id); refreshPreview() }
                }
            }
        }

        v.findViewById<View>(R.id.btnToolbarReset).setOnClickListener {
            working.clear(); working.addAll(DefaultToolbar.DEFAULT_IDS); refreshPreview()
        }
        v.findViewById<View>(R.id.btnToolbarCancel).setOnClickListener { dialog.dismiss() }
        v.findViewById<View>(R.id.btnToolbarConfirm).setOnClickListener {
            OusisApp.prefs.toolbarButtons = working.toList()
            renderBottomBar()
            dialog.dismiss()
        }
        refreshPreview()
        dialog.setContentView(v)
        dialog.show()
    }

    private fun currentTab(): BrowserTab? = OusisApp.tabs.getOrNull(OusisApp.activeTabIndex)
    private fun currentWebView(): OusisWebView? = currentTab()?.let { webViews[it.id] }

    private fun openNewTab(incognito: Boolean) {
        OusisApp.tabs.add(BrowserTab(isIncognito = incognito))
        OusisApp.activeTabIndex = OusisApp.tabs.lastIndex
        refreshActiveTabUi()
    }

    private fun loadInput(raw: String) {
        val url = Utils.resolveUrlOrSearch(raw)
        if (url.isBlank()) return
        val tab = currentTab() ?: return
        tab.url = url
        tab.blockedCount = 0
        val wv = getOrCreateWebView(tab)
        OusisApp.activeWebViewRef = wv
        binding.swipeRefresh.activeWebView = wv
        binding.homeContainer.visibility = View.GONE
        binding.swipeRefresh.visibility = View.VISIBLE
        binding.topBar.visibility = View.VISIBLE
        updateDesktopTabStrip()
        wv.loadUrl(url)
        updateTabUiState(tab)
    }

    private fun getOrCreateWebView(tab: BrowserTab): OusisWebView {
        val existing = webViews[tab.id]
        if (existing != null) {
            if (existing.parent !== binding.webViewContainer) {
                (existing.parent as? ViewGroup)?.removeView(existing)
                binding.webViewContainer.removeAllViews()
                binding.webViewContainer.addView(existing)
            }
            binding.swipeRefresh.activeWebView = existing
            return existing
        }
        val wv = OusisWebView(this, tab.isIncognito, tab.desktopMode, object : OusisWebCallbacks {
            override fun onPageTitle(title: String) = runOnUiThread { tab.title = title; updateDesktopTabStrip() }
            override fun onPageProgress(progress: Int) = runOnUiThread {
                binding.progressBar.visibility = if (progress in 1..99) View.VISIBLE else View.GONE
                binding.progressBar.progress = progress
            }
            override fun onPageUrl(url: String, isStart: Boolean) = runOnUiThread {
                if (url.isNotBlank()) tab.url = url
                if (currentTab()?.id == tab.id) binding.etTopUrl.setText(tab.url)
            }
            override fun onBlockedIncrement() = runOnUiThread {
                tab.blockedCount++
                if (currentTab()?.id == tab.id) binding.tvAdblockBadge.text = tab.blockedCount.toString()
            }
            override fun onMediaScanned(json: String) = runOnUiThread {
                val type = object : TypeToken<List<MediaEntry>>() {}.type
                val list = runCatching { gson.fromJson<List<MediaEntry>>(json, type) }.getOrDefault(emptyList())
                OusisApp.lastMediaList.clear()
                OusisApp.lastMediaList.addAll(list)
                if (pendingMediaOpen) {
                    pendingMediaOpen = false
                    startActivity(Intent(this@MainActivity, MediaFinderActivity::class.java))
                }
            }
            override fun onVideoDetected(url: String) = runOnUiThread {
                if (url.isBlank()) Toast.makeText(this@MainActivity, "No direct video stream found on this page", Toast.LENGTH_SHORT).show()
                else startActivity(Intent(this@MainActivity, VideoPlayerActivity::class.java).putExtra("video_url", url))
            }
            override fun onElementInspected(tag: String, html: String, css: String) = runOnUiThread {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("<$tag> Inspected")
                    .setMessage("CSS:\n$css\n\nHTML:\n${html.take(600)}")
                    .setPositiveButton("Copy CSS") { _, _ -> Utils.copyToClipboard(this@MainActivity, css, "CSS") }
                    .setNeutralButton("Copy HTML") { _, _ -> Utils.copyToClipboard(this@MainActivity, html, "HTML") }
                    .setNegativeButton("Close", null).show()
            }
            override fun onElementBlocked(selector: String) = runOnUiThread {
                val host = Utils.hostOf(tab.url)
                OusisApp.prefs.addBlockedSelector(host, selector)
                Toast.makeText(this@MainActivity, "Hidden & saved rule: $selector", Toast.LENGTH_SHORT).show()
            }
            override fun onReaderReady(json: String) = runOnUiThread {
                runCatching {
                    val obj = JSONObject(json)
                    readerTitle = obj.optString("title", tab.title)
                    readerHtml = obj.optString("html", "")
                    binding.readerOverlay.visibility = View.VISIBLE
                    renderReaderHtml()
                }.onFailure { Toast.makeText(this@MainActivity, "Reader mode unavailable for this page", Toast.LENGTH_SHORT).show() }
            }
            override fun onMetadataReady(json: String) = runOnUiThread {
                runCatching {
                    val o = JSONObject(json)
                    val msg = "Title: ${o.optString("title")}\n\n" +
                        "Description: ${o.optString("description").ifBlank { "(none)" }}\n\n" +
                        "Canonical: ${o.optString("canonical")}\n\n" +
                        "OG Image: ${o.optString("ogImage").ifBlank { "(none)" }}\n\n" +
                        "Links: ${o.optInt("links")} · Images: ${o.optInt("images")} · Scripts: ${o.optInt("scripts")}"
                    AlertDialog.Builder(this@MainActivity).setTitle("Page Metadata & SEO")
                        .setMessage(msg)
                        .setPositiveButton("Copy") { _, _ -> Utils.copyToClipboard(this@MainActivity, msg, "SEO Info") }
                        .setNegativeButton("Close", null).show()
                }
            }
            override fun onPageSource(html: String) = runOnUiThread {
                OusisApp.lastPageSource = html
                startActivity(Intent(this@MainActivity, DevToolsActivity::class.java))
            }
            override fun onPageText(text: String) = runOnUiThread { speakText(text) }
            override fun onScrollChangedDelta(dy: Int) {
                if (!OusisApp.prefs.autoHideToolbars || isFullscreen) return
                if (dy > 18 && !toolbarsHiddenByScroll) {
                    toolbarsHiddenByScroll = true
                    binding.topBar.animate().translationY(-binding.topBar.height.toFloat()).setDuration(150).withEndAction { binding.topBar.visibility = View.GONE }.start()
                    binding.bottomBar.animate().translationY(binding.bottomBar.height.toFloat()).setDuration(150).withEndAction { binding.bottomBar.visibility = View.GONE }.start()
                } else if (dy < -12 && toolbarsHiddenByScroll) {
                    toolbarsHiddenByScroll = false
                    binding.topBar.visibility = View.VISIBLE
                    binding.bottomBar.visibility = View.VISIBLE
                    binding.topBar.animate().translationY(0f).setDuration(150).start()
                    binding.bottomBar.animate().translationY(0f).setDuration(150).start()
                }
            }
        })
        webViews[tab.id] = wv
        binding.webViewContainer.removeAllViews()
        binding.webViewContainer.addView(wv)
        binding.swipeRefresh.activeWebView = wv
        return wv
    }

    private fun refreshActiveTabUi() {
        val tab = currentTab() ?: return
        binding.readerOverlay.visibility = View.GONE
        if (tab.url.isBlank()) {
            binding.homeContainer.visibility = View.VISIBLE
            binding.swipeRefresh.visibility = View.GONE
            binding.topBar.visibility = View.GONE
            binding.desktopTabStrip.visibility = View.GONE
            binding.progressBar.visibility = View.GONE
            binding.etHomeSearch.setText("")
        } else {
            val wv = getOrCreateWebView(tab)
            OusisApp.activeWebViewRef = wv
            binding.homeContainer.visibility = View.GONE
            binding.swipeRefresh.visibility = View.VISIBLE
            binding.topBar.visibility = View.VISIBLE
            binding.topBar.translationY = 0f
            binding.bottomBar.visibility = View.VISIBLE
            binding.bottomBar.translationY = 0f
            toolbarsHiddenByScroll = false
            binding.etTopUrl.setText(tab.url)
            if (wv.url.isNullOrBlank()) wv.loadUrl(tab.url)
        }
        updateTabUiState(tab)
        updateDesktopTabStrip()
        renderHomeShortcuts()
        renderBottomBar()
    }

    private fun updateTabUiState(tab: BrowserTab) {
        val isInc = tab.isIncognito
        val bg = if (isInc) 0xFF0B0C11.toInt() else ContextCompat.getColor(this, R.color.ousis_bg)
        val surf = if (isInc) 0xFF1A1C26.toInt() else ContextCompat.getColor(this, R.color.ousis_surface)
        binding.rootMain.setBackgroundColor(bg)
        binding.homeContainer.setBackgroundColor(bg)
        binding.topBar.setBackgroundColor(surf)
        binding.bottomBar.setBackgroundColor(surf)
        binding.ivIncognitoHomeHero.visibility = if (isInc) View.VISIBLE else View.GONE
        binding.tvIncognitoHint.visibility = if (isInc) View.VISIBLE else View.GONE
        binding.ivTopIncognitoBadge.visibility = if (isInc) View.VISIBLE else View.GONE
        binding.tvHomeLogo.text = if (isInc) "ousis private" else "ousis"
        binding.tvHomeLogo.setTextColor(if (isInc) 0xFFA78BFA.toInt() else ContextCompat.getColor(this, R.color.ousis_text_primary))
        binding.tvAdblockBadge.text = tab.blockedCount.toString()
        updateEngineIcons()
    }

    private fun updateEngineIcons() {
        val eng = OusisApp.prefs.searchEngine
        binding.ivHomeEngineLogo.setImageResource(eng.logoRes)
        binding.ivTopEngineLogo.setImageResource(eng.logoRes)
    }

    private fun updateDesktopTabStrip() {
        val tab = currentTab()
        val show = tab?.desktopMode == true && tab.url.isNotBlank()
        binding.desktopTabStrip.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        binding.desktopTabsContainer.removeAllViews()
        val d = resources.displayMetrics.density
        OusisApp.tabs.filter { it.isIncognito == tab?.isIncognito }.forEach { t ->
            val pill = TextView(this).apply {
                text = t.title.take(18)
                textSize = 12f
                maxLines = 1
                setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
                val active = t.id == tab?.id
                setBackgroundResource(if (active) R.drawable.bg_btn_soft_blue else R.drawable.bg_chip_idle)
                setTextColor(if (active) ContextCompat.getColor(context, R.color.ousis_black) else ContextCompat.getColor(context, R.color.ousis_text_primary))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = (6 * d).toInt() }
                setOnClickListener {
                    val idx = OusisApp.tabs.indexOf(t)
                    if (idx >= 0) { OusisApp.activeTabIndex = idx; refreshActiveTabUi() }
                }
            }
            binding.desktopTabsContainer.addView(pill)
        }
    }

    private fun captureCurrentPreview() {
        val tab = currentTab() ?: return
        val wv = webViews[tab.id] ?: return
        if (wv.width > 0 && wv.height > 0 && binding.swipeRefresh.visibility == View.VISIBLE) {
            runCatching {
                val bmp = Bitmap.createBitmap(wv.width / 2, wv.height / 2, Bitmap.Config.RGB_565)
                val c = Canvas(bmp); c.scale(0.5f, 0.5f); wv.draw(c); tab.preview = bmp
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun renderBottomBar() {
        binding.bottomBar.removeAllViews()
        val isInc = currentTab()?.isIncognito == true
        val modeCount = OusisApp.tabs.count { it.isIncognito == isInc }
        val iconTint = if (isInc) 0xFFA78BFA.toInt() else ContextCompat.getColor(this, R.color.ousis_icon)
        val rippleTv = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, rippleTv, true)

        OusisApp.prefs.toolbarButtons.forEach { id ->
            val iconSize = (24 * resources.displayMetrics.density).toInt()
            val badgeSize = (26 * resources.displayMetrics.density).toInt()
            val view: View = if (id == "tabs") {
                TextView(this).apply {
                    text = modeCount.toString()
                    gravity = Gravity.CENTER
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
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

        var startX = 0f
        binding.bottomBar.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> startX = ev.rawX
                MotionEvent.ACTION_UP -> {
                    val dx = ev.rawX - startX
                    if (abs(dx) > 120 * resources.displayMetrics.density / 2.5f) {
                        cycleTab(if (dx < 0) 1 else -1)
                        return@setOnTouchListener true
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
        "reader" -> R.drawable.ic_reader
        "onehand" -> R.drawable.ic_one_hand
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
            "reader" -> handleToolClick("reader")
            "onehand" -> handleToolClick("onehand")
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

    private fun showSearchEngineSheet() {
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.sheet_search_engine, null)
        val rv = v.findViewById<RecyclerView>(R.id.rvEngines)
        rv.layoutManager = GridLayoutManager(this, 3)
        val all = SearchEngine.values()
        rv.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_engine_grid, p, false)) {}
            override fun getItemCount() = all.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val e = all[pos]
                h.itemView.findViewById<ImageView>(R.id.ivEngineLogo).setImageResource(e.logoRes)
                h.itemView.findViewById<TextView>(R.id.tvEngineName).text = e.label
                h.itemView.setOnClickListener {
                    OusisApp.prefs.searchEngine = e
                    updateEngineIcons()
                    dialog.dismiss()
                }
            }
        }
        dialog.setContentView(v)
        dialog.show()
    }

    private fun showGridToolsSheet() {
        val dialog = BottomSheetDialog(this)
        val v = LayoutInflater.from(this).inflate(R.layout.sheet_tools_menu, null)
        val prefs = OusisApp.prefs

        v.findViewById<View>(R.id.sheetBtnRefresh).setOnClickListener { dialog.dismiss(); currentWebView()?.reload() }
        v.findViewById<View>(R.id.sheetAdblockDot).visibility = if (prefs.adblockEnabled) View.VISIBLE else View.GONE
        v.findViewById<View>(R.id.sheetBtnAdblock).setOnClickListener { dialog.dismiss(); showAdblockShieldPopup() }
        v.findViewById<View>(R.id.sheetBtnDesktop).setOnClickListener { dialog.dismiss(); toggleDesktopMode() }
        v.findViewById<View>(R.id.sheetBtnCustomizeBar).setOnClickListener { dialog.dismiss(); showToolbarCustomizer() }
        v.findViewById<View>(R.id.sheetBtnSettings).setOnClickListener { dialog.dismiss(); startActivity(Intent(this, SettingsActivity::class.java)) }

        val page1 = listOf(
            ToolItem("history", "History", R.drawable.ic_history),
            ToolItem("downloads", "Downloads", R.drawable.ic_download),
            ToolItem("new_tab", "New tab", R.drawable.ic_add_box),
            ToolItem("media", "Media Finder", R.drawable.ic_media_finder),
            ToolItem("shot", "Screenshot", R.drawable.ic_screenshot),
            ToolItem("reader", "Reader Mode", R.drawable.ic_reader),
            ToolItem("dark_web", "Force Dark", R.drawable.ic_dark_web),
            ToolItem("translate", "Translate", R.drawable.ic_translate),
            ToolItem("tts", "Read aloud", R.drawable.ic_tts),
            ToolItem("fullscreen", "Full screen", R.drawable.ic_fullscreen),
            ToolItem("bookmark", "Bookmark", R.drawable.ic_bookmark),
            ToolItem("share", "Share URL", R.drawable.ic_share),
            ToolItem("find", "Find in page", R.drawable.ic_find),
            ToolItem("save_page", "Save page", R.drawable.ic_save_page),
            ToolItem("print", "Print / PDF", R.drawable.ic_print)
        )
        val page2 = listOf(
            ToolItem("block_el", "Block element", R.drawable.ic_block_el),
            ToolItem("adblock", "Ad blocker", R.drawable.ic_shield),
            ToolItem("blk_img", "Block images", R.drawable.ic_block_img),
            ToolItem("blk_vid", "Block videos", R.drawable.ic_video),
            ToolItem("desktop", "Desktop", R.drawable.ic_desktop),
            ToolItem("seo", "SEO / Meta", R.drawable.ic_info),
            ToolItem("clip", "Clipboard", R.drawable.ic_clipboard),
            ToolItem("onehand", "One-handed", R.drawable.ic_one_hand),
            ToolItem("ball", "Quick ball", R.drawable.ic_ball),
            ToolItem("zoom", "Text size", R.drawable.ic_text_size),
            ToolItem("filter", "Screen filter", R.drawable.ic_brightness),
            ToolItem("inspector", "UI Inspector", R.drawable.ic_palette),
            ToolItem("source", "Page source", R.drawable.ic_code),
            ToolItem("site_set", "Site settings", R.drawable.ic_settings),
            ToolItem("clear", "Clear data", R.drawable.ic_delete)
        )
        val pages = listOf(page1, page2)
        val vp = v.findViewById<ViewPager2>(R.id.vpTools)
        val ind1 = v.findViewById<View>(R.id.indicatorPage1)
        val ind2 = v.findViewById<View>(R.id.indicatorPage2)

        vp.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
                val rv = RecyclerView(p.context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    layoutManager = GridLayoutManager(p.context, 5)
                }
                return object : RecyclerView.ViewHolder(rv) {}
            }
            override fun getItemCount() = pages.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val items = pages[pos]
                (h.itemView as RecyclerView).adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                        object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_tool_cell, p, false)) {}
                    override fun getItemCount() = items.size
                    override fun onBindViewHolder(ch: RecyclerView.ViewHolder, cpos: Int) {
                        val tool = items[cpos]
                        ch.itemView.findViewById<ImageView>(R.id.ivToolIcon).setImageResource(tool.iconRes)
                        ch.itemView.findViewById<TextView>(R.id.tvToolLabel).text = tool.label
                        ch.itemView.setOnClickListener { dialog.dismiss(); handleToolClick(tool.id) }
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
            "reader" -> currentWebView()?.evaluateJavascript(JsScripts.READER_MODE_EXTRACT, null)
                ?: Toast.makeText(this, "Open an article first", Toast.LENGTH_SHORT).show()
            "dark_web" -> {
                prefs.forceWebDark = !prefs.forceWebDark
                currentWebView()?.evaluateJavascript(if (prefs.forceWebDark) JsScripts.FORCE_DARK_ON else JsScripts.FORCE_DARK_OFF, null)
                Toast.makeText(this, if (prefs.forceWebDark) "Force Dark ON" else "Force Dark OFF", Toast.LENGTH_SHORT).show()
            }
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
            "adblock" -> showAdblockShieldPopup()
            "block_el" -> toggleBlocker(!blockerActive)
            "blk_img" -> { prefs.blockImages = !prefs.blockImages; currentWebView()?.applyBrowserSettings(tab?.desktopMode == true); currentWebView()?.reload() }
            "blk_vid" -> { prefs.blockVideos = !prefs.blockVideos; currentWebView()?.reload() }
            "desktop" -> toggleDesktopMode()
            "shot" -> currentWebView()?.let { wv ->
                val f = Utils.captureLongScreenshot(this, wv)
                Toast.makeText(this, if (f != null) "Saved Pictures/Ousis/${f.name}" else "Capture failed", Toast.LENGTH_SHORT).show()
            } ?: Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
            "seo" -> currentWebView()?.evaluateJavascript(JsScripts.GET_PAGE_METADATA, null)
                ?: Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show()
            "clip" -> {
                val list = prefs.getClipboardHistory()
                if (list.isEmpty()) Toast.makeText(this, "Clipboard history empty", Toast.LENGTH_SHORT).show()
                else AlertDialog.Builder(this).setTitle("Clipboard History")
                    .setItems(list.map { "${it.label}: ${it.text.take(60)}" }.toTypedArray()) { _, w ->
                        Utils.copyToClipboard(this, list[w].text, list[w].label)
                    }
                    .setNeutralButton("Clear") { _, _ -> prefs.clearClipboardHistory() }
                    .setNegativeButton("Close", null).show()
            }
            "onehand" -> {
                oneHandOn = !oneHandOn
                binding.oneHandSpacer.visibility = if (oneHandOn) View.VISIBLE else View.GONE
                val lp = binding.oneHandSpacer.layoutParams
                lp.height = if (oneHandOn) (resources.displayMetrics.heightPixels * 0.36f).toInt() else 0
                binding.oneHandSpacer.layoutParams = lp
            }
            "ball" -> {
                prefs.floatingBallEnabled = !prefs.floatingBallEnabled
                binding.floatingQuickBall.visibility = if (prefs.floatingBallEnabled) View.VISIBLE else View.GONE
            }
            "filter" -> {
                screenFilterOn = !screenFilterOn
                binding.screenFilterOverlay.visibility = if (screenFilterOn) View.VISIBLE else View.GONE
            }
            "zoom" -> showTextZoomDialog()
            "inspector" -> toggleInspector(!inspectorActive)
            "source" -> currentWebView()?.evaluateJavascript(JsScripts.GET_PAGE_SOURCE, null)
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
        updateDesktopTabStrip()
        Toast.makeText(this, if (tab.desktopMode) "Desktop Mode ON" else "Mobile Mode ON", Toast.LENGTH_SHORT).show()
    }

    private fun toggleInspector(enable: Boolean) {
        val wv = currentWebView()
        if (enable && wv == null) { Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show(); return }
        inspectorActive = enable
        binding.inspectorBanner.visibility = if (enable) View.VISIBLE else View.GONE
        wv?.evaluateJavascript(if (enable) JsScripts.INSPECTOR_ENABLE else JsScripts.INSPECTOR_DISABLE, null)
    }

    private fun toggleBlocker(enable: Boolean) {
        val wv = currentWebView()
        if (enable && wv == null) { Toast.makeText(this, "Open a webpage first", Toast.LENGTH_SHORT).show(); return }
        blockerActive = enable
        binding.blockerBanner.visibility = if (enable) View.VISIBLE else View.GONE
        wv?.evaluateJavascript(if (enable) JsScripts.BLOCK_ELEMENT_ENABLE else JsScripts.BLOCK_ELEMENT_DISABLE, null)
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
            .setNegativeButton("Cancel", null).show()
    }

    private fun speakText(text: String) {
        if (!ttsReady || text.isBlank()) {
            Toast.makeText(this, "Text-to-speech unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ousis_tts")
        Toast.makeText(this, "Reading page aloud...", Toast.LENGTH_SHORT).show()
    }

    private fun confirmClearData() {
        AlertDialog.Builder(this).setTitle("Clear browsing data?")
            .setMessage("Clears history, cookies, cache and WebView storage.")
            .setPositiveButton("Clear") { _, _ ->
                OusisApp.prefs.clearHistory()
                CookieManager.getInstance().removeAllCookies(null)
                WebStorage.getInstance().deleteAllData()
                webViews.values.forEach { it.clearCache(true) }
                Toast.makeText(this, "Browsing data cleared", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun launchVoiceSearch() {
        runCatching {
            voiceLauncher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search")
            })
        }.onFailure { Toast.makeText(this, "Voice search unavailable", Toast.LENGTH_SHORT).show() }
    }

    private fun openQrHelper() {
        val et = EditText(this).apply { hint = "Paste QR text or URL" }
        AlertDialog.Builder(this).setTitle("QR / Link Input").setView(et)
            .setPositiveButton("Open") { _, _ -> loadInput(et.text.toString()) }
            .setNegativeButton("Cancel", null).show()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) { tts?.language = Locale.US; ttsReady = true }
    }

    override fun onDestroy() {
        tts?.stop(); tts?.shutdown()
        webViews.values.forEach { it.destroy() }
        super.onDestroy()
    }
}
