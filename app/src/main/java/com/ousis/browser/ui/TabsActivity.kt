package com.ousis.browser.ui

import android.content.Intent
import android.graphics.Canvas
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
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityTabsBinding
import com.ousis.browser.model.BrowserTab
import com.ousis.browser.model.TabSwitchMode
import kotlin.math.abs

class TabsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTabsBinding
    private enum class Section { NORMAL, INCOGNITO, GROUPS }
    private var section = Section.NORMAL
    private var filter = ""
    private val groupColors = intArrayOf(
        0xFF1769FF.toInt(), 0xFF188038.toInt(), 0xFFEA4335.toInt(), 0xFF9334E6.toInt(), 0xFFFBBC05.toInt()
    )
    private var displayedTabs = mutableListOf<BrowserTab>()
    private var touchHelper: ItemTouchHelper? = null
    private var dragSrcTab: BrowserTab? = null
    private var dragOverlapTab: BrowserTab? = null
    private var dragMoved = false
    private var dragTargetView: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTabsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val current = OusisApp.tabs.getOrNull(OusisApp.activeTabIndex)
        section = if (current?.isIncognito == true) Section.INCOGNITO else Section.NORMAL

        binding.btnNewTab.setOnClickListener {
            val inc = section == Section.INCOGNITO
            OusisApp.tabs.add(BrowserTab(isIncognito = inc))
            OusisApp.activeTabIndex = OusisApp.tabs.lastIndex
            finish()
        }
        binding.tabSegmentCount.setOnClickListener { section = Section.NORMAL; refresh() }
        binding.tabSegmentIncognito.setOnClickListener { section = Section.INCOGNITO; refresh() }
        binding.tabSegmentGroups.setOnClickListener { section = Section.GROUPS; refresh() }

        binding.btnTabsMenu.setOnClickListener { showTabsOverflowMenu() }

        binding.etSearchTabs.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filter = s?.toString()?.trim()?.lowercase() ?: ""
                refresh()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        setupTouchHelper()
        refresh()
    }

    private fun showTabsOverflowMenu() {
        val labelCloseAll = if (section == Section.INCOGNITO) "Close all Incognito tabs" else "Close all tabs"
        val items = arrayOf(
            "New tab",
            "New Incognito tab",
            "New tab group",
            "Undo closed tab",
            "Switch Tab Mode",
            labelCloseAll,
            "Settings"
        )
        AlertDialog.Builder(this).setItems(items) { _, i ->
            when (i) {
                0 -> { OusisApp.tabs.add(BrowserTab(isIncognito = false)); OusisApp.activeTabIndex = OusisApp.tabs.lastIndex; finish() }
                1 -> { OusisApp.tabs.add(BrowserTab(isIncognito = true)); OusisApp.activeTabIndex = OusisApp.tabs.lastIndex; finish() }
                2 -> promptCreateEmptyGroup()
                3 -> undoClosedTab()
                4 -> {
                    val modes = TabSwitchMode.values()
                    AlertDialog.Builder(this).setTitle("Tab Switch Mode")
                        .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), modes.indexOf(OusisApp.prefs.tabSwitchMode)) { d, w ->
                            OusisApp.prefs.tabSwitchMode = modes[w]; refresh(); d.dismiss()
                        }.show()
                }
                5 -> {
                    val inc = section == Section.INCOGNITO
                    OusisApp.tabs.removeAll { it.isIncognito == inc }
                    if (OusisApp.tabs.isEmpty()) OusisApp.tabs.add(BrowserTab())
                    OusisApp.activeTabIndex = OusisApp.activeTabIndex.coerceIn(0, OusisApp.tabs.lastIndex)
                    refresh()
                }
                6 -> startActivity(Intent(this, SettingsActivity::class.java))
            }
        }.show()
    }

    private fun promptCreateEmptyGroup() {
        val active = OusisApp.tabs.getOrNull(OusisApp.activeTabIndex)
        if (active == null) return
        val input = EditText(this).apply { hint = "Group name"; setText("Group ${nextGroupNumber()}") }
        AlertDialog.Builder(this)
            .setTitle("New tab group")
            .setView(input)
            .setPositiveButton("Create") { _, _ ->
                val name = input.text.toString().trim().ifBlank { "Group ${nextGroupNumber()}" }
                active.groupName = name
                active.groupColor = groupColors[OusisApp.tabs.size % groupColors.size]
                section = Section.GROUPS
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun nextGroupNumber(): Int {
        return OusisApp.tabs.mapNotNull { it.groupName.takeIf { g -> g.isNotBlank() } }.distinct().size + 1
    }

    private fun undoClosedTab() {
        val t = OusisApp.lastClosedTab
        if (t == null) {
            Toast.makeText(this, "No closed tab to undo", Toast.LENGTH_SHORT).show()
            return
        }
        OusisApp.tabs.add(t)
        OusisApp.lastClosedTab = null
        section = if (t.isIncognito) Section.INCOGNITO else Section.NORMAL
        refresh()
    }

    private fun setupTouchHelper() {
        val helper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun isLongPressDragEnabled(): Boolean = section != Section.GROUPS
            override fun isItemViewSwipeEnabled(): Boolean = section != Section.GROUPS

            override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(vh, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && vh != null) {
                    val pos = vh.bindingAdapterPosition
                    if (pos in displayedTabs.indices) {
                        dragSrcTab = displayedTabs[pos]
                        dragMoved = false
                        dragOverlapTab = null
                        vh.itemView.animate().scaleX(1.05f).scaleY(1.05f).alpha(0.92f).setDuration(120).start()
                    }
                }
            }

            override fun onMove(rv: RecyclerView, src: RecyclerView.ViewHolder, dst: RecyclerView.ViewHolder): Boolean {
                val from = src.bindingAdapterPosition
                val to = dst.bindingAdapterPosition
                if (section == Section.GROUPS || from == to || from !in displayedTabs.indices || to !in displayedTabs.indices) {
                    return false
                }
                // Check if overlapping closely instead of swapping across edge
                val srcView = src.itemView
                val dstView = dst.itemView
                val srcCx = srcView.left + srcView.translationX + srcView.width / 2f
                val srcCy = srcView.top + srcView.translationY + srcView.height / 2f
                val dstCx = dstView.left + dstView.width / 2f
                val dstCy = dstView.top + dstView.height / 2f
                val dx = abs(srcCx - dstCx)
                val dy = abs(srcCy - dstCy)
                val overlapThresholdX = dstView.width * 0.42f
                val overlapThresholdY = dstView.height * 0.42f

                if (dx < overlapThresholdX && dy < overlapThresholdY) {
                    clearOverlapHighlight()
                    dragOverlapTab = displayedTabs[to]
                    dragTargetView = dstView
                    dstView.animate().scaleX(0.93f).scaleY(0.93f).alpha(0.75f).setDuration(100).start()
                    return false
                }

                // Otherwise smoothly swap/reorder tabs so neighbors make space
                clearOverlapHighlight()
                dragOverlapTab = null
                val tabA = displayedTabs[from]
                val tabB = displayedTabs[to]
                displayedTabs[from] = tabB
                displayedTabs[to] = tabA

                val realA = OusisApp.tabs.indexOf(tabA)
                val realB = OusisApp.tabs.indexOf(tabB)
                if (realA >= 0 && realB >= 0) {
                    OusisApp.tabs[realA] = tabB
                    OusisApp.tabs[realB] = tabA
                    if (OusisApp.activeTabIndex == realA) OusisApp.activeTabIndex = realB
                    else if (OusisApp.activeTabIndex == realB) OusisApp.activeTabIndex = realA
                }
                dragMoved = true
                rv.adapter?.notifyItemMoved(from, to)
                return true
            }

            override fun onChildDraw(
                c: Canvas, rv: RecyclerView, vh: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isCurrentlyActive: Boolean
            ) {
                super.onChildDraw(c, rv, vh, dX, dY, actionState, isCurrentlyActive)
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE) {
                    val alpha = (1f - abs(dX) / rv.width.coerceAtLeast(1)).coerceIn(0.2f, 1f)
                    vh.itemView.alpha = alpha
                }
            }

            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {
                val pos = vh.bindingAdapterPosition
                if (pos !in displayedTabs.indices) { refresh(); return }
                val tab = displayedTabs[pos]
                val realIdx = OusisApp.tabs.indexOf(tab)
                if (realIdx >= 0) closeTabWithUndo(realIdx, tab)
            }

            override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                super.clearView(rv, vh)
                vh.itemView.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(120).start()
                clearOverlapHighlight()

                val src = dragSrcTab
                val dst = dragOverlapTab
                dragSrcTab = null
                dragOverlapTab = null

                if (src != null && dst != null && src.id != dst.id) {
                    promptGroupConfirmation(src, dst)
                }
            }
        })
        touchHelper = helper
        helper.attachToRecyclerView(binding.rvTabs)
    }

    private fun clearOverlapHighlight() {
        dragTargetView?.animate()?.scaleX(1f)?.scaleY(1f)?.alpha(1f)?.setDuration(100)?.start()
        dragTargetView = null
    }

    private fun promptGroupConfirmation(dragged: BrowserTab, target: BrowserTab) {
        val defaultName = target.groupName.ifBlank { "Group ${nextGroupNumber()}" }
        val input = EditText(this).apply {
            setText(defaultName)
            setSelection(defaultName.length)
        }
        val title = if (target.groupName.isNotBlank()) "Add to \"$defaultName\"?" else "Create tab group?"
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage("Group \"${dragged.title}\" with \"${target.title}\".")
            .setView(input)
            .setPositiveButton("Group Tabs") { _, _ ->
                val gName = input.text.toString().trim().ifBlank { defaultName }
                val gColor = if (target.groupName.isNotBlank()) target.groupColor
                    else groupColors[OusisApp.tabs.indexOf(target).coerceAtLeast(0) % groupColors.size]
                target.groupName = gName
                target.groupColor = gColor
                dragged.groupName = gName
                dragged.groupColor = gColor
                Toast.makeText(this, "Grouped into $gName", Toast.LENGTH_SHORT).show()
                refresh()
            }
            .setNegativeButton("Cancel") { _, _ -> refresh() }
            .show()
    }

    private fun closeTabWithUndo(realIdx: Int, tab: BrowserTab) {
        OusisApp.lastClosedTab = OusisApp.tabs.removeAt(realIdx)
        if (OusisApp.tabs.isEmpty()) OusisApp.tabs.add(BrowserTab())
        OusisApp.activeTabIndex = OusisApp.activeTabIndex.coerceIn(0, OusisApp.tabs.lastIndex)
        refresh()
        Snackbar.make(binding.root, "Closed ${tab.title}", Snackbar.LENGTH_LONG)
            .setAction("UNDO") { undoClosedTab() }
            .show()
    }

    private fun refresh() {
        val normalTabs = OusisApp.tabs.filter { !it.isIncognito }
        val incTabs = OusisApp.tabs.filter { it.isIncognito }
        val isIncView = section == Section.INCOGNITO

        binding.tabsRoot.setBackgroundColor(
            if (isIncView) 0xFF0B0C11.toInt() else ContextCompat.getColor(this, R.color.ousis_bg)
        )
        binding.btnNewTab.setBackgroundResource(if (isIncView) R.drawable.bg_card_incognito else R.drawable.bg_btn_soft_blue)
        binding.btnNewTab.setColorFilter(if (isIncView) 0xFFA78BFA.toInt() else ContextCompat.getColor(this, R.color.ousis_black))

        binding.tabSegmentCount.text = normalTabs.size.toString()
        binding.tabSegmentCount.setBackgroundResource(if (section == Section.NORMAL) R.drawable.bg_btn_soft_blue else android.R.color.transparent)
        binding.tabSegmentCount.setTextColor(
            if (section == Section.NORMAL) ContextCompat.getColor(this, R.color.ousis_black)
            else ContextCompat.getColor(this, R.color.ousis_text_secondary)
        )

        binding.tabSegmentIncognito.setBackgroundResource(if (section == Section.INCOGNITO) R.drawable.bg_card_incognito else android.R.color.transparent)
        binding.tabSegmentIncognito.setColorFilter(
            if (section == Section.INCOGNITO) 0xFFA78BFA.toInt()
            else ContextCompat.getColor(this, R.color.ousis_text_secondary)
        )

        binding.tabSegmentGroups.setBackgroundResource(if (section == Section.GROUPS) R.drawable.bg_btn_soft_blue else android.R.color.transparent)
        binding.tabSegmentGroups.setColorFilter(
            if (section == Section.GROUPS) ContextCompat.getColor(this, R.color.ousis_black)
            else ContextCompat.getColor(this, R.color.ousis_text_secondary)
        )

        if (section == Section.GROUPS) {
            val grouped = OusisApp.tabs.filter { it.groupName.isNotBlank() }.groupBy { it.groupName }
            binding.tvDragHint.text = if (grouped.isEmpty()) "Drag a tab onto another in Tabs to create a group" else "${grouped.size} tab group(s)"
            binding.tvEmptyTabs.visibility = if (grouped.isEmpty()) View.VISIBLE else View.GONE
            binding.tvEmptyTabs.text = "No tab groups yet"
            binding.rvTabs.layoutManager = LinearLayoutManager(this)
            val entries = grouped.entries.toList()
            binding.rvTabs.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                    object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_simple_row, p, false)) {}
                override fun getItemCount() = entries.size
                override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                    val (name, tabs) = entries[pos]
                    h.itemView.findViewById<ImageView>(R.id.ivRowIcon).apply {
                        setImageResource(R.drawable.ic_folder)
                        setColorFilter(tabs.first().groupColor)
                    }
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

        val sourceList = if (isIncView) incTabs else normalTabs
        displayedTabs = sourceList.filter { t ->
            filter.isEmpty() || t.title.lowercase().contains(filter) || t.url.lowercase().contains(filter)
        }.toMutableList()

        binding.tvDragHint.text = if (isIncView) {
            "Incognito tabs are separate · Swipe to close · Drag to reorder/group"
        } else {
            "Hold & drag to reorder · Drop over a tab to group · Swipe to close"
        }
        binding.tvEmptyTabs.visibility = if (displayedTabs.isEmpty()) View.VISIBLE else View.GONE
        binding.tvEmptyTabs.text = if (isIncView) "No Incognito tabs. Tap + to browse privately." else "No open tabs"

        binding.rvTabs.layoutManager = when (OusisApp.prefs.tabSwitchMode) {
            TabSwitchMode.VERTICAL -> LinearLayoutManager(this)
            TabSwitchMode.HORIZONTAL -> LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            else -> GridLayoutManager(this, 2)
        }
        binding.rvTabs.adapter = object : RecyclerView.Adapter<TabVH>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                TabVH(LayoutInflater.from(p.context).inflate(R.layout.item_tab_card, p, false))
            override fun getItemCount() = displayedTabs.size
            override fun onBindViewHolder(h: TabVH, pos: Int) {
                val tab = displayedTabs[pos]
                val realIdx = OusisApp.tabs.indexOf(tab)
                val active = realIdx == OusisApp.activeTabIndex
                h.root.setBackgroundResource(
                    when {
                        tab.isIncognito -> R.drawable.bg_card_incognito
                        active -> R.drawable.bg_card_active
                        else -> R.drawable.bg_card
                    }
                )
                h.title.text = tab.title
                h.urlHint.text = if (tab.groupName.isNotBlank()) "[${tab.groupName}] ${tab.url.ifBlank { "New tab" }}" else tab.url.ifBlank { "New tab" }
                h.pin.visibility = if (tab.isPinned) View.VISIBLE else View.GONE
                if (tab.groupName.isNotBlank()) {
                    h.dot.visibility = View.VISIBLE
                    h.dot.background.setTint(tab.groupColor)
                } else h.dot.visibility = View.GONE
                if (tab.preview != null) h.preview.setImageBitmap(tab.preview) else h.preview.setImageDrawable(null)
                h.root.setOnClickListener {
                    val idx = OusisApp.tabs.indexOf(tab)
                    if (idx >= 0) { OusisApp.activeTabIndex = idx; finish() }
                }
                h.close.setOnClickListener {
                    val idx = OusisApp.tabs.indexOf(tab)
                    if (idx >= 0) closeTabWithUndo(idx, tab)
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
