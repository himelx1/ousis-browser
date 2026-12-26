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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTabsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnNewTab.setOnClickListener {
            OusisApp.tabs.add(BrowserTab())
            OusisApp.activeTabIndex = OusisApp.tabs.lastIndex
            finish()
        }

        binding.tabSegmentCount.setOnClickListener {
            showGroups = false
            refresh()
        }
        binding.tabSegmentGroups.setOnClickListener {
            showGroups = true
            refresh()
        }

        binding.btnTabsMenu.setOnClickListener {
            val items = arrayOf(
                "New tab", "New Incognito tab", "Undo closed tab",
                "Switch Tab Mode", "Close all tabs", "Settings"
            )
            AlertDialog.Builder(this)
                .setItems(items) { _, i ->
                    when (i) {
                        0 -> { OusisApp.tabs.add(BrowserTab()); OusisApp.activeTabIndex = OusisApp.tabs.lastIndex; finish() }
                        1 -> { OusisApp.tabs.add(BrowserTab(isIncognito = true)); OusisApp.activeTabIndex = OusisApp.tabs.lastIndex; finish() }
                        2 -> {
                            OusisApp.lastClosedTab?.let {
                                OusisApp.tabs.add(it)
                                OusisApp.lastClosedTab = null
                                refresh()
                            } ?: Toast.makeText(this, "No recently closed tab", Toast.LENGTH_SHORT).show()
                        }
                        3 -> showTabModePicker()
                        4 -> {
                            OusisApp.tabs.clear()
                            OusisApp.tabs.add(BrowserTab())
                            OusisApp.activeTabIndex = 0
                            refresh()
                        }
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

        refresh()
    }

    private fun showTabModePicker() {
        val modes = TabSwitchMode.values()
        val names = modes.map { it.label }.toTypedArray()
        val cur = modes.indexOf(OusisApp.prefs.tabSwitchMode)
        AlertDialog.Builder(this)
            .setTitle("Tab Switch Mode")
            .setSingleChoiceItems(names, cur) { d, which ->
                OusisApp.prefs.tabSwitchMode = modes[which]
                refresh()
                d.dismiss()
            }.show()
    }

    private fun refresh() {
        binding.tabSegmentCount.text = OusisApp.tabs.size.toString()
        val list = OusisApp.tabs.withIndex().filter { (_, t) ->
            filter.isEmpty() || t.title.lowercase().contains(filter) || t.url.lowercase().contains(filter)
        }

        binding.rvTabs.layoutManager = when (OusisApp.prefs.tabSwitchMode) {
            TabSwitchMode.VERTICAL -> LinearLayoutManager(this)
            TabSwitchMode.HORIZONTAL -> LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            else -> GridLayoutManager(this, if (showGroups) 1 else 2)
        }

        binding.rvTabs.adapter = object : RecyclerView.Adapter<TabVH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TabVH {
                val v = LayoutInflater.from(parent.context).inflate(R.layout.item_tab_card, parent, false)
                return TabVH(v)
            }
            override fun getItemCount() = list.size
            override fun onBindViewHolder(h: TabVH, pos: Int) {
                val (realIdx, tab) = list[pos]
                val active = realIdx == OusisApp.activeTabIndex
                h.root.setBackgroundResource(if (active) R.drawable.bg_card_active else R.drawable.bg_card)
                h.title.text = if (tab.isIncognito) "Incognito · ${tab.title}" else tab.title
                h.urlHint.text = tab.url.ifBlank { "New tab" }
                h.pin.visibility = if (tab.isPinned) View.VISIBLE else View.GONE
                if (tab.preview != null) h.preview.setImageBitmap(tab.preview) else h.preview.setImageDrawable(null)
                h.root.setOnClickListener {
                    OusisApp.activeTabIndex = realIdx
                    finish()
                }
                h.root.setOnLongClickListener {
                    tab.isPinned = !tab.isPinned
                    refresh()
                    true
                }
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
        val title: TextView = v.findViewById(R.id.tvTabTitle)
        val urlHint: TextView = v.findViewById(R.id.tvTabUrlHint)
        val preview: ImageView = v.findViewById(R.id.ivTabPreview)
        val pin: ImageView = v.findViewById(R.id.ivTabPin)
        val close: ImageButton = v.findViewById(R.id.btnCloseTab)
    }
}
