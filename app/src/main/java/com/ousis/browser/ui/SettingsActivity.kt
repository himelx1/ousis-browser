package com.ousis.browser.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityListBinding
import com.ousis.browser.model.SearchEngine
import com.ousis.browser.model.TabSwitchMode

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding
    private data class Row(
        val category: String,
        val title: String,
        val subtitle: String,
        val icon: Int,
        val isHeader: Boolean = false,
        val action: () -> Unit = {}
    )
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvListTitle.text = "Settings"
        binding.btnListAction.text = ""
        binding.etListSearch.hint = "Search settings..."
        binding.btnBack.setOnClickListener { finish() }
        binding.rvList.layoutManager = LinearLayoutManager(this)
        binding.etListSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                query = s?.toString()?.trim()?.lowercase() ?: ""
                refresh()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        refresh()
    }

    private fun buildRows(): List<Row> {
        val p = OusisApp.prefs
        val startLabel = when (p.startBehavior) {
            "custom" -> "Custom URL (${p.customHomeUrl})"
            "resume" -> "Resume last session"
            else -> "Ousis Home"
        }
        return listOf(
            // Browse
            Row("Browse", "Search Engine", p.searchEngine.label, R.drawable.ic_search) {
                val all = SearchEngine.values()
                AlertDialog.Builder(this).setTitle("Search Engine")
                    .setSingleChoiceItems(all.map { it.label }.toTypedArray(), all.indexOf(p.searchEngine)) { d, w ->
                        p.searchEngine = all[w]; refresh(); d.dismiss()
                    }.show()
            },
            Row("Browse", "Homepage & Start Behavior", startLabel, R.drawable.ic_home) {
                val opts = arrayOf("Ousis Home", "Custom URL", "Resume last session")
                val keys = arrayOf("home", "custom", "resume")
                AlertDialog.Builder(this).setTitle("On Launch")
                    .setSingleChoiceItems(opts, keys.indexOf(p.startBehavior).coerceAtLeast(0)) { d, w ->
                        p.startBehavior = keys[w]
                        d.dismiss()
                        if (keys[w] == "custom") {
                            val et = EditText(this).apply { setText(p.customHomeUrl) }
                            AlertDialog.Builder(this).setTitle("Custom Homepage URL").setView(et)
                                .setPositiveButton("Save") { _, _ -> p.customHomeUrl = et.text.toString().trim(); refresh() }
                                .setNegativeButton("Cancel", null).show()
                        } else refresh()
                    }.show()
            },
            Row("Browse", "New tab on last close", if (p.newTabOnLastClose) "ON" else "OFF", R.drawable.ic_add_box) {
                p.newTabOnLastClose = !p.newTabOnLastClose; refresh()
            },
            Row("Browse", "Tab Switch Mode", p.tabSwitchMode.label, R.drawable.ic_grid) {
                val modes = TabSwitchMode.values()
                AlertDialog.Builder(this).setTitle("Tab Switch Mode")
                    .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), modes.indexOf(p.tabSwitchMode)) { d, w ->
                        p.tabSwitchMode = modes[w]; refresh(); d.dismiss()
                    }.show()
            },
            // Appearance
            Row("Appearance", "App Theme", p.themeMode.replaceFirstChar { it.uppercase() }, R.drawable.ic_palette) {
                val opts = arrayOf("Light", "Dark", "System")
                val keys = arrayOf("light", "dark", "system")
                AlertDialog.Builder(this).setTitle("Theme")
                    .setSingleChoiceItems(opts, keys.indexOf(p.themeMode).coerceAtLeast(1)) { d, w ->
                        p.themeMode = keys[w]; OusisApp.applyTheme(keys[w]); refresh(); d.dismiss()
                    }.show()
            },
            Row("Appearance", "Force Dark Mode for Websites", if (p.forceWebDark) "ON" else "OFF", R.drawable.ic_dark_web) {
                p.forceWebDark = !p.forceWebDark; refresh()
            },
            Row("Appearance", "Auto-Hide Toolbars on Scroll", if (p.autoHideToolbars) "ON" else "OFF", R.drawable.ic_collapse) {
                p.autoHideToolbars = !p.autoHideToolbars; refresh()
            },
            Row("Appearance", "Edge Swipe Back & Forward", if (p.edgeSwipeEnabled) "ON" else "OFF", R.drawable.ic_forward) {
                p.edgeSwipeEnabled = !p.edgeSwipeEnabled; refresh()
            },
            Row("Appearance", "Floating Quick Ball", if (p.floatingBallEnabled) "ON" else "OFF", R.drawable.ic_ball) {
                p.floatingBallEnabled = !p.floatingBallEnabled; refresh()
            },
            Row("Appearance", "Pull-to-Refresh", if (p.pullToRefresh) "ON" else "OFF", R.drawable.ic_refresh) {
                p.pullToRefresh = !p.pullToRefresh; refresh()
            },
            Row("Appearance", "Default Text Zoom", "${p.textZoom}%", R.drawable.ic_text_size) {
                val opts = arrayOf("80%", "90%", "100%", "115%", "130%", "150%")
                val vals = intArrayOf(80, 90, 100, 115, 130, 150)
                AlertDialog.Builder(this).setTitle("Text Zoom")
                    .setItems(opts) { _, w -> p.textZoom = vals[w]; refresh() }.show()
            },
            // Privacy & Security
            Row("Privacy & Security", "Ad & Tracker Blocker", if (p.adblockEnabled) "ON" else "OFF", R.drawable.ic_shield) {
                p.adblockEnabled = !p.adblockEnabled; refresh()
            },
            Row("Privacy & Security", "Adblock Allowlist", "${p.getAllowlist().size} site(s)", R.drawable.ic_check) {
                val list = p.getAllowlist().toList()
                if (list.isEmpty()) Toast.makeText(this, "No allowlisted sites", Toast.LENGTH_SHORT).show()
                else AlertDialog.Builder(this).setTitle("Tap a site to remove")
                    .setItems(list.toTypedArray()) { _, w -> p.setAllowlisted(list[w], false); refresh() }
                    .setNegativeButton("Close", null).show()
            },
            Row("Privacy & Security", "Biometric Incognito Lock", if (p.biometricLockEnabled) "ON" else "OFF", R.drawable.ic_lock) {
                p.biometricLockEnabled = !p.biometricLockEnabled; refresh()
            },
            Row("Privacy & Security", "Site Settings", "JS, Cookies, Location, Camera, Mic", R.drawable.ic_settings) {
                startActivity(Intent(this, SiteSettingsActivity::class.java))
            },
            Row("Privacy & Security", "Clipboard History", "${p.getClipboardHistory().size} saved item(s)", R.drawable.ic_clipboard) {
                val list = p.getClipboardHistory()
                if (list.isEmpty()) Toast.makeText(this, "Clipboard history empty", Toast.LENGTH_SHORT).show()
                else AlertDialog.Builder(this).setTitle("Recent Copied Items")
                    .setItems(list.map { "${it.label}: ${it.text.take(60)}" }.toTypedArray()) { _, w ->
                        com.ousis.browser.util.Utils.copyToClipboard(this, list[w].text, list[w].label)
                    }
                    .setNeutralButton("Clear") { _, _ -> p.clearClipboardHistory(); refresh() }
                    .setNegativeButton("Close", null).show()
            },
            // Downloads & Media
            Row("Downloads & Media", "Warn on Mobile Data Downloads", if (p.warnMobileDownload) "ON" else "OFF", R.drawable.ic_download) {
                p.warnMobileDownload = !p.warnMobileDownload; refresh()
            },
            Row("Downloads & Media", "Block Images", if (p.blockImages) "ON" else "OFF", R.drawable.ic_block_img) {
                p.blockImages = !p.blockImages; refresh()
            },
            Row("Downloads & Media", "Block Videos", if (p.blockVideos) "ON" else "OFF", R.drawable.ic_video) {
                p.blockVideos = !p.blockVideos; refresh()
            },
            Row("Downloads & Media", "Block GIFs", if (p.blockGifs) "ON" else "OFF", R.drawable.ic_image) {
                p.blockGifs = !p.blockGifs; refresh()
            },
            Row("Downloads & Media", "Block Audio", if (p.blockAudio) "ON" else "OFF", R.drawable.ic_tts) {
                p.blockAudio = !p.blockAudio; refresh()
            },
            // Advanced
            Row("Advanced", "Developer Tools", "Page source & JS Console", R.drawable.ic_code) {
                startActivity(Intent(this, DevToolsActivity::class.java))
            },
            Row("Advanced", "About Ousis", "Version 2.2.0 · Chromium WebView", R.drawable.ic_info) {
                Toast.makeText(this, "Ousis Browser v2.2.0", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun refresh() {
        val raw = buildRows().filter {
            query.isEmpty() || it.title.lowercase().contains(query) ||
                it.subtitle.lowercase().contains(query) || it.category.lowercase().contains(query)
        }
        val grouped = mutableListOf<Row>()
        var lastCat = ""
        raw.forEach { r ->
            if (r.category != lastCat) {
                lastCat = r.category
                grouped.add(Row(r.category, r.category, "", 0, isHeader = true))
            }
            grouped.add(r)
        }
        binding.emptyStateView.visibility = if (raw.isEmpty()) View.VISIBLE else View.GONE
        binding.tvEmptyTitle.text = "No matching settings"
        binding.rvList.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemViewType(position: Int) = if (grouped[position].isHeader) 0 else 1
            override fun onCreateViewHolder(p: ViewGroup, t: Int): RecyclerView.ViewHolder {
                return if (t == 0) {
                    val tv = TextView(p.context).apply {
                        textSize = 12f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setTextColor(getColor(R.color.ousis_blue))
                        setPadding(16, 28, 16, 8)
                    }
                    object : RecyclerView.ViewHolder(tv) {}
                } else {
                    object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_simple_row, p, false)) {}
                }
            }
            override fun getItemCount() = grouped.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val r = grouped[pos]
                if (r.isHeader) {
                    (h.itemView as TextView).text = r.title.uppercase()
                } else {
                    h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageResource(r.icon)
                    h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = r.title
                    h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text = r.subtitle
                    h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).setImageResource(R.drawable.ic_chevron_right)
                    h.itemView.setOnClickListener { r.action() }
                }
            }
        }
    }
}
