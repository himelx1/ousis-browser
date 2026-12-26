package com.ousis.browser.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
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
import com.ousis.browser.model.DefaultToolbar
import com.ousis.browser.model.SearchEngine
import com.ousis.browser.model.TabSwitchMode

data class SettingRow(val icon: Int, val title: String, val subtitle: String, val value: String = "", val onClick: () -> Unit)

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvTitle.text = "Settings"
        binding.btnAction.visibility = View.INVISIBLE
        binding.etSearch.hint = getString(R.string.search_settings_hint)
        binding.btnBack.setOnClickListener { finish() }
        binding.rvList.layoutManager = LinearLayoutManager(this)

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                query = s?.toString()?.trim()?.lowercase() ?: ""
                render()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        render()
    }

    private fun buildRows(): List<SettingRow> {
        val p = OusisApp.prefs
        return listOf(
            SettingRow(R.drawable.ic_search, "Search engine", "Default omnibox search", p.searchEngine.label) {
                val all = SearchEngine.values()
                AlertDialog.Builder(this)
                    .setTitle("Search engine")
                    .setSingleChoiceItems(all.map { it.label }.toTypedArray(), all.indexOf(p.searchEngine)) { d, i ->
                        p.searchEngine = all[i]; render(); d.dismiss()
                    }.show()
            },
            SettingRow(R.drawable.ic_palette, "Theme", "Light, Dark, or follow System", p.themeMode.replaceFirstChar { it.uppercase() }) {
                val modes = arrayOf("light", "dark", "system")
                val labels = arrayOf("Light", "Dark", "System")
                AlertDialog.Builder(this)
                    .setTitle("Theme")
                    .setSingleChoiceItems(labels, modes.indexOf(p.themeMode).coerceAtLeast(1)) { d, i ->
                        p.themeMode = modes[i]
                        OusisApp.applyTheme(modes[i])
                        d.dismiss()
                    }.show()
            },
            SettingRow(R.drawable.ic_grid, "Tab Switch Mode", "Grid, Classic, or Desktop strip", p.tabSwitchMode.label) {
                val modes = TabSwitchMode.values()
                AlertDialog.Builder(this)
                    .setTitle("Tab Switch Mode")
                    .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), modes.indexOf(p.tabSwitchMode)) { d, i ->
                        p.tabSwitchMode = modes[i]; render(); d.dismiss()
                    }.show()
            },
            SettingRow(R.drawable.ic_tools, "Customize bottom toolbar", "Choose up to 5 quick buttons", "${p.toolbarButtons.size} items") {
                showToolbarCustomizer()
            },
            SettingRow(R.drawable.ic_shield, "Adblock", "Block ads & tracker hosts", if (p.adblockEnabled) "On" else "Off") {
                p.adblockEnabled = !p.adblockEnabled; render()
            },
            SettingRow(R.drawable.ic_image, "Block Images", "Hide images to save data", if (p.blockImages) "On" else "Off") {
                p.blockImages = !p.blockImages; render()
            },
            SettingRow(R.drawable.ic_video, "Block Videos", "Prevent video files from loading", if (p.blockVideos) "On" else "Off") {
                p.blockVideos = !p.blockVideos; render()
            },
            SettingRow(R.drawable.ic_refresh, "Pull down to refresh", "Swipe down to reload page", if (p.pullToRefresh) "On" else "Off") {
                p.pullToRefresh = !p.pullToRefresh; render()
            },
            SettingRow(R.drawable.ic_lock, "Site settings", "Location, camera, mic, JS, pop-ups") {
                startActivity(Intent(this, SiteSettingsActivity::class.java))
            },
            SettingRow(R.drawable.ic_delete, "Clear browsing data", "History, cookies & web storage") {
                AlertDialog.Builder(this)
                    .setTitle("Clear browsing data")
                    .setMessage("This removes history, cookies, and cached site storage.")
                    .setPositiveButton("Clear") { _, _ ->
                        p.clearHistory()
                        CookieManager.getInstance().removeAllCookies(null)
                        WebStorage.getInstance().deleteAllData()
                        Toast.makeText(this, "Cleared", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        )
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
                render()
            }
            .setNeutralButton("Reset") { _, _ ->
                OusisApp.prefs.toolbarButtons = DefaultToolbar.DEFAULT_IDS
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun render() {
        val rows = buildRows().filter {
            query.isEmpty() || it.title.lowercase().contains(query) || it.subtitle.lowercase().contains(query)
        }
        binding.rvList.adapter = object : RecyclerView.Adapter<RowVH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                RowVH(LayoutInflater.from(parent.context).inflate(R.layout.item_simple_row, parent, false))
            override fun getItemCount() = rows.size
            override fun onBindViewHolder(h: RowVH, pos: Int) {
                val r = rows[pos]
                h.icon.setImageResource(r.icon)
                h.title.text = r.title
                h.subtitle.text = r.subtitle
                if (r.value.isNotEmpty()) {
                    h.value.visibility = View.VISIBLE
                    h.value.text = r.value
                } else h.value.visibility = View.GONE
                h.itemView.setOnClickListener { r.onClick() }
            }
        }
    }

    class RowVH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.ivRowIcon)
        val title: TextView = v.findViewById(R.id.tvRowTitle)
        val subtitle: TextView = v.findViewById(R.id.tvRowSubtitle)
        val value: TextView = v.findViewById(R.id.tvRowValue)
    }
}
