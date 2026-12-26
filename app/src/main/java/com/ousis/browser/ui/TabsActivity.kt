package com.ousis.browser.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityTabsBinding
import com.ousis.browser.model.BrowserTab
import com.ousis.browser.model.TabSwitchMode

class TabsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTabsBinding
    private var filter = ""
    private var showGroups = false
    private val groupColors = intArrayOf(0xFF1769FF.toInt(), 0xFF188038.toInt(), 0xFFEA4335.toInt(), 0xFF9334E6.toInt(), 0xFFFBBC05.toInt())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTabsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnNewTab.setOnClickListener {
            OusisApp.tabs.add(BrowserTab())
            OusisApp.activeTabIndex = OusisApp.tabs.lastIndex
            finish()
        }
        binding.tabSegmentCount.setOnClickListener { showGroups = false; refresh() }
        binding.tabSegmentGroups.setOnClickListener { showGroups = true; refresh() }

        binding.btnTabsMenu.setOnClickListener {
            val items = arrayOf("New tab", "New Incognito tab", "Undo closed tab", "Switch Tab Mode", "Close all tabs", "Settings")
            AlertDialog.Builder(this).setItems(items) { _, i ->
                when (i) {
                    0 -> { OusisApp.tabs.add(BrowserTab()); OusisApp.activeTabIndex = OusisApp.tabs.lastIndex; finish() }
                    1 -> { OusisApp.tabs.add(BrowserTab(isIncognito = true)); OusisApp.activeTabIndex = OusisApp.tabs.lastIndex; finish() }
                    2 -> OusisApp.lastClosedTab?.let { OusisApp.tabs.add(it); OusisApp.lastClosedTab = null; refresh() }
                        ?: Toast.makeText(this, "No closed tab to undo", Toast.LENGTH_SHORT).show()
                    3 -> {
                        val modes = TabSwitchMode.values()
                        AlertDialog.Builder(this).setTitle("Tab Switch Mode")
                            .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), modes.indexOf(OusisApp.prefs.tabSwitchMode)) { d, w ->
                                OusisApp.prefs.tabSwitchMode = modes[w]; refresh(); d.dismiss()
                            }.show()
                    }
                    4 -> { OusisApp.tabs.clear(); OusisApp.tabs.add(BrowserTab()); OusisApp.activeTabIndex = 0; refresh() }
                    5 -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }.show()
        }

        binding.etSearchTabs.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filter = s?.toString()?.trim()?.lowercase() ?: ""
                refresh()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Hold & drag one tab onto another to create/join a Tab Group!
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT, 0
        ) {
            override fun onMove(rv: RecyclerView, src: RecyclerView.ViewHolder, dst: RecyclerView.ViewHolder): Boolean {
                val from = src.bindingAdapterPosition
                val to = dst.bindingAdapterPosition
                if (showGroups || from == to || from !in OusisApp.tabs.indices || to !in OusisApp.tabs.indices) return false
                val target = OusisApp.tabs[to]
                val dragged = OusisApp.tabs[from]
                val gName = target.groupName.ifBlank { "Group ${OusisApp.tabs.count { it.groupName.isNotBlank() } + 1}" }
                val gColor = if (target.groupName.isNotBlank()) target.groupColor else groupColors[(to) % groupColors.size]
                target.groupName = gName
                target.groupColor = gColor
                dragged.groupName = gName
                dragged.groupColor = gColor
                Toast.makeText(this@TabsActivity, "Grouped into $gName", Toast.LENGTH_SHORT).show()
                refresh()
                return true
            }
            override fun onSwiped(vh: RecyclerView.ViewHolder, dir: Int) {}
        }).attachToRecyclerView(binding.rvTabs)

        refresh()
    }

    private fun refresh() {
        binding.tabSegmentCount.text = OusisApp.tabs.size.toString()
        binding.tabSegmentCount.setBackgroundResource(if (!showGroups) R.drawable.bg_btn_soft_blue else android.R.color.transparent)
        binding.tabSegmentGroups.setBackgroundResource(if (showGroups) R.drawable.bg_btn_soft_blue else android.R.color.transparent)

        if (showGroups) {
            val grouped = OusisApp.tabs.filter { it.groupName.isNotBlank() }.groupBy { it.groupName }
            binding.tvDragHint.text = if (grouped.isEmpty()) "Drag a tab onto another in the tabs view to group them" else "${grouped.size} tab group(s)"
            binding.rvTabs.layoutManager = LinearLayoutManager(this)
            val entries = grouped.entries.toList()
            binding.rvTabs.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                    object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_simple_row, p, false)) {}
                override fun getItemCount() = entries.size
                override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                    val (name, tabs) = entries[pos]
                    h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageResource(R.drawable.ic_folder)
                    h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = name
                    h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text = "${tabs.size} tab(s)"
                    h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).apply {
                        setImageResource(R.drawable.ic_close)
                        setOnClickListener { tabs.forEach { it.groupName = "" }; refresh() }
                    }
                    h.itemView.setOnClickListener {
                        OusisApp.activeTabIndex = OusisApp.tabs.indexOf(tabs.first()).coerceAtLeast(0)
                        finish()
                    }
                }
            }
            return
        }

        binding.tvDragHint.text = "Hold & drag a tab onto another tab to create a group"
        val list = OusisApp.tabs.withIndex().filter { (_, t) ->
            filter.isEmpty() || t.title.lowercase().contains(filter) || t.url.lowercase().contains(filter)
        }
        binding.rvTabs.layoutManager = when (OusisApp.prefs.tabSwitchMode) {
            TabSwitchMode.VERTICAL -> LinearLayoutManager(this)
            TabSwitchMode.HORIZONTAL -> LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            else -> GridLayoutManager(this, 2)
        }
        binding.rvTabs.adapter = object : RecyclerView.Adapter<TabVH>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                TabVH(LayoutInflater.from(p.context).inflate(R.layout.item_tab_card, p, false))
            override fun getItemCount() = list.size
            override fun onBindViewHolder(h: TabVH, pos: Int) {
                val (realIdx, tab) = list[pos]
                val active = realIdx == OusisApp.activeTabIndex
                h.root.setBackgroundResource(
                    when {
                        tab.isIncognito -> R.drawable.bg_card_incognito
                        active -> R.drawable.bg_card_active
                        else -> R.drawable.bg_card
                    }
                )
                h.title.text = if (tab.isIncognito) "Incognito · ${tab.title}" else tab.title
                h.urlHint.text = if (tab.groupName.isNotBlank()) "[${tab.groupName}] ${tab.url.ifBlank { "New tab" }}" else tab.url.ifBlank { "New tab" }
                h.pin.visibility = if (tab.isPinned) View.VISIBLE else View.GONE
                if (tab.groupName.isNotBlank()) {
                    h.dot.visibility = View.VISIBLE
                    h.dot.background.setTint(tab.groupColor)
                } else h.dot.visibility = View.GONE
                if (tab.preview != null) h.preview.setImageBitmap(tab.preview) else h.preview.setImageDrawable(null)
                h.root.setOnClickListener { OusisApp.activeTabIndex = realIdx; finish() }
                h.close.setOnClickListener {
                    OusisApp.lastClosedTab = OusisApp.tabs.removeAt(realIdx)
                    if (OusisApp.tabs.isEmpty()) OusisApp.tabs.add(BrowserTab())
                    OusisApp.activeTabIndex = OusisApp.activeTabIndex.coerceIn(0, OusisApp.tabs.lastIndex)
                    refresh()
                }
            }
        }
    }

    class TabVH(v: View) : RecyclerView.ViewHolder(v) {
        val root: View = v.findViewById(R.id.tabCardRoot)
        val dot: View = v.findViewById(R.id.vGroupDot)
        val pin: ImageView = v.findViewById(R.id.ivTabPin)
        val title: TextView = v.findViewById(R.id.tvTabTitle)
        val urlHint: TextView = v.findViewById(R.id.tvTabUrlHint)
        val preview: ImageView = v.findViewById(R.id.ivTabPreview)
        val close: ImageButton = v.findViewById(R.id.btnCloseTab)
    }
}
