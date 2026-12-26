package com.ousis.browser.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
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
import com.ousis.browser.model.TabGroupColors
import com.ousis.browser.model.TabSwitchMode
import com.ousis.browser.util.Utils
import kotlin.math.abs

class TabsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityTabsBinding
    private enum class Section { NORMAL, INCOGNITO, GROUPS }
    private var section = Section.NORMAL
    private var filter = ""
    private var displayedTabs = mutableListOf<BrowserTab>()
    private var multiSelectMode = false
    private val selectedIds = mutableSetOf<String>()
    private var dragSrcTab: BrowserTab? = null
    private var dragOverlapTab: BrowserTab? = null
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
        binding.tabSegmentCount.setOnClickListener { section = Section.NORMAL; exitMultiSelect(); refresh() }
        binding.tabSegmentIncognito.setOnClickListener { section = Section.INCOGNITO; exitMultiSelect(); refresh() }
        binding.tabSegmentGroups.setOnClickListener { section = Section.GROUPS; exitMultiSelect(); refresh() }
        binding.btnTabsMenu.setOnClickListener { showTabsOverflowMenu() }

        binding.btnCancelSelect.setOnClickListener { exitMultiSelect(); refresh() }
        binding.btnCloseSelected.setOnClickListener {
            val toClose = OusisApp.tabs.filter { selectedIds.contains(it.id) && !it.isPinned }
            OusisApp.tabs.removeAll(toClose.toSet())
            if (OusisApp.tabs.isEmpty()) OusisApp.tabs.add(BrowserTab())
            OusisApp.activeTabIndex = OusisApp.activeTabIndex.coerceIn(0, OusisApp.tabs.lastIndex)
            exitMultiSelect(); refresh()
        }
        binding.btnGroupSelected.setOnClickListener {
            val chosen = OusisApp.tabs.filter { selectedIds.contains(it.id) }
            if (chosen.isNotEmpty()) promptGroupTabsList(chosen)
        }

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

    private fun exitMultiSelect() {
        multiSelectMode = false
        selectedIds.clear()
        binding.multiSelectBar.visibility = View.GONE
    }

    private fun updateMultiSelectBar() {
        binding.multiSelectBar.visibility = if (multiSelectMode) View.VISIBLE else View.GONE
        binding.tvSelectedCount.text = "${selectedIds.size} selected"
    }

    private fun showTabsOverflowMenu() {
        val labelCloseAll = if (section == Section.INCOGNITO) "Close all Incognito tabs" else "Close all unpinned tabs"
        val items = arrayOf(
            "New tab",
            "New Incognito tab",
            "New tab group",
            "Select multiple tabs",
            "Undo closed tab",
            "Switch Tab Mode",
            labelCloseAll,
            "Settings"
        )
        AlertDialog.Builder(this).setItems(items) { _, i ->
            when (i) {
                0 -> { OusisApp.tabs.add(BrowserTab(isIncognito = false)); OusisApp.activeTabIndex = OusisApp.tabs.lastIndex; finish() }
                1 -> { OusisApp.tabs.add(BrowserTab(isIncognito = true)); OusisApp.activeTabIndex = OusisApp.tabs.lastIndex; finish() }
                2 -> OusisApp.tabs.getOrNull(OusisApp.activeTabIndex)?.let { promptGroupTabsList(listOf(it)) }
                3 -> { multiSelectMode = true; selectedIds.clear(); updateMultiSelectBar(); refresh() }
                4 -> undoClosedTab()
                5 -> {
                    val modes = TabSwitchMode.values()
                    AlertDialog.Builder(this).setTitle("Tab Switch Mode")
                        .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), modes.indexOf(OusisApp.prefs.tabSwitchMode)) { d, w ->
                            OusisApp.prefs.tabSwitchMode = modes[w]; refresh(); d.dismiss()
                        }.show()
                }
                6 -> {
                    val inc = section == Section.INCOGNITO
                    OusisApp.tabs.removeAll { it.isIncognito == inc && !it.isPinned }
                    if (OusisApp.tabs.isEmpty()) OusisApp.tabs.add(BrowserTab())
                    OusisApp.activeTabIndex = OusisApp.activeTabIndex.coerceIn(0, OusisApp.tabs.lastIndex)
                    refresh()
                }
                7 -> startActivity(Intent(this, SettingsActivity::class.java))
            }
        }.show()
    }

    private fun showTabLongPressMenu(tab: BrowserTab) {
        val pinLabel = if (tab.isPinned) "Unpin tab" else "Pin tab (locks swipe)"
        val opts = arrayOf(pinLabel, "Move to group", "Duplicate tab", "Share URL", "Select multiple", "Close tab")
        AlertDialog.Builder(this)
            .setTitle(tab.title.take(40))
            .setItems(opts) { _, w ->
                when (w) {
                    0 -> { tab.isPinned = !tab.isPinned; refresh() }
                    1 -> promptMoveToGroup(tab)
                    2 -> {
                        OusisApp.tabs.add(BrowserTab(title = tab.title, url = tab.url, isIncognito = tab.isIncognito, desktopMode = tab.desktopMode))
                        refresh()
                    }
                    3 -> if (tab.url.isNotBlank()) Utils.shareText(this, tab.url)
                    4 -> { multiSelectMode = true; selectedIds.add(tab.id); updateMultiSelectBar(); refresh() }
                    5 -> {
                        if (tab.isPinned) Toast.makeText(this, "Unpin tab before closing", Toast.LENGTH_SHORT).show()
                        else {
                            val idx = OusisApp.tabs.indexOf(tab)
                            if (idx >= 0) closeTabWithUndo(idx, tab)
                        }
                    }
                }
            }.show()
    }

    private fun promptMoveToGroup(tab: BrowserTab) {
        val existing = OusisApp.tabs.mapNotNull { it.groupName.takeIf { g -> g.isNotBlank() } }.distinct()
        val opts = (existing + listOf("+ Create new group", "Remove from group")).toTypedArray()
        AlertDialog.Builder(this).setTitle("Move to group")
            .setItems(opts) { _, w ->
                when {
                    w < existing.size -> {
                        val name = existing[w]
                        val col = OusisApp.tabs.firstOrNull { it.groupName == name }?.groupColor ?: TabGroupColors.ALL[0]
                        tab.groupName = name; tab.groupColor = col; refresh()
                    }
                    w == existing.size -> promptGroupTabsList(listOf(tab))
                    else -> { tab.groupName = ""; refresh() }
                }
            }.show()
    }

    private fun promptGroupTabsList(tabs: List<BrowserTab>, suggestedName: String = "") {
        val defaultName = suggestedName.ifBlank { "Group ${nextGroupNumber()}" }
        var pickedColor = TabGroupColors.ALL[nextGroupNumber() % TabGroupColors.ALL.size]
        val input = EditText(this).apply { setText(defaultName); setSelection(defaultName.length) }
        val colorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(24, 16, 24, 8)
            TabGroupColors.ALL.forEachIndexed { idx, col ->
                val dot = View(context).apply {
                    val s = (32 * resources.displayMetrics.density).toInt()
                    layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = (12 * resources.displayMetrics.density).toInt() }
                    setBackgroundResource(R.drawable.bg_circle_blue)
                    background.setTint(col)
                    alpha = if (col == pickedColor) 1f else 0.45f
                    setOnClickListener {
                        pickedColor = col
                        for (c in 0 until childCount) getChildAt(c).alpha = if (c == idx) 1f else 0.45f
                    }
                }
                addView(dot)
            }
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 12, 40, 0)
            addView(input)
            addView(colorRow)
        }
        AlertDialog.Builder(this)
            .setTitle("Group ${tabs.size} tab(s)")
            .setView(wrap)
            .setPositiveButton("Save Group") { _, _ ->
                val gName = input.text.toString().trim().ifBlank { defaultName }
                tabs.forEach { it.groupName = gName; it.groupColor = pickedColor }
                exitMultiSelect()
                refresh()
            }
            .setNegativeButton("Cancel") { _, _ -> refresh() }
            .show()
    }

    private fun nextGroupNumber(): Int =
        OusisApp.tabs.mapNotNull { it.groupName.takeIf { g -> g.isNotBlank() } }.distinct().size + 1

    private fun undoClosedTab() {
        val t = OusisApp.lastClosedTab ?: run {
            Toast.makeText(this, "No closed tab to undo", Toast.LENGTH_SHORT).show()
            return
        }
        OusisApp.tabs.add(t)
        OusisApp.lastClosedTab = null
        section = if (t.isIncognito) Section.INCOGNITO else Section.NORMAL
        refresh()
    }

    private fun buildGroupThumbnail(tabs: List<BrowserTab>): Bitmap {
        val size = 180
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF20222B.toInt()
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        val half = size / 2
        val rects = arrayOf(
            Rect(2, 2, half - 2, half - 2),
            Rect(half + 2, 2, size - 2, half - 2),
            Rect(2, half + 2, half - 2, size - 2),
            Rect(half + 2, half + 2, size - 2, size - 2)
        )
        tabs.take(4).forEachIndexed { idx, t ->
            val b = t.preview
            if (b != null) c.drawBitmap(b, null, rects[idx], p)
            else { p.color = t.groupColor; c.drawRect(rects[idx], p) }
        }
        return bmp
    }

    private fun setupTouchHelper() {
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN or ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT,
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun isLongPressDragEnabled(): Boolean = section != Section.GROUPS && !multiSelectMode
            override fun isItemViewSwipeEnabled(): Boolean = section != Section.GROUPS && !multiSelectMode

            override fun getSwipeDirs(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int {
                val pos = vh.bindingAdapterPosition
                val tab = displayedTabs.getOrNull(pos) ?: return 0
                if (tab.isPinned) return 0 // Lock pinned tabs from swipe-to-close!
                return super.getSwipeDirs(rv, vh)
            }

            override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(vh, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && vh != null) {
                    val pos = vh.bindingAdapterPosition
                    if (pos in displayedTabs.indices) {
                        dragSrcTab = displayedTabs[pos]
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
                val sV = src.itemView
                val dV = dst.itemView
                val dx = abs((sV.left + sV.translationX + sV.width / 2f) - (dV.left + dV.width / 2f))
                val dy = abs((sV.top + sV.translationY + sV.height / 2f) - (dV.top + dV.height / 2f))
                if (dx < dV.width * 0.42f && dy < dV.height * 0.42f) {
                    clearOverlapHighlight()
                    dragOverlapTab = displayedTabs[to]
                    dragTargetView = dV
                    dV.animate().scaleX(0.93f).scaleY(0.93f).alpha(0.75f).setDuration(100).start()
                    return false
                }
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
                rv.adapter?.notifyItemMoved(from, to)
                return true
            }

            override fun onChildDraw(c: Canvas, rv: RecyclerView, vh: RecyclerView.ViewHolder, dX: Float, dY: Float, actionState: Int, active: Boolean) {
                super.onChildDraw(c, rv, vh, dX, dY, actionState, active)
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE) {
                    vh.itemView.alpha = (1f - abs(dX) / rv.width.coerceAtLeast(1)).coerceIn(0.2f, 1f)
                }
            }

            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {
                val pos = vh.bindingAdapterPosition
                val tab = displayedTabs.getOrNull(pos) ?: run { refresh(); return }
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
                    promptGroupTabsList(listOf(src, dst), dst.groupName)
                }
            }
        }).attachToRecyclerView(binding.rvTabs)
    }

    private fun clearOverlapHighlight() {
        dragTargetView?.animate()?.scaleX(1f)?.scaleY(1f)?.alpha(1f)?.setDuration(100)?.start()
        dragTargetView = null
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

        binding.tabsRoot.setBackgroundColor(if (isIncView) 0xFF0B0C11.toInt() else ContextCompat.getColor(this, R.color.ousis_bg))
        binding.btnNewTab.setBackgroundResource(if (isIncView) R.drawable.bg_card_incognito else R.drawable.bg_btn_soft_blue)
        binding.btnNewTab.setColorFilter(if (isIncView) 0xFFA78BFA.toInt() else ContextCompat.getColor(this, R.color.ousis_black))

        binding.tabSegmentCount.text = normalTabs.size.toString()
        binding.tabSegmentCount.setBackgroundResource(if (section == Section.NORMAL) R.drawable.bg_btn_soft_blue else android.R.color.transparent)
        binding.tabSegmentCount.setTextColor(if (section == Section.NORMAL) ContextCompat.getColor(this, R.color.ousis_black) else ContextCompat.getColor(this, R.color.ousis_text_secondary))
        binding.tabSegmentIncognito.setBackgroundResource(if (section == Section.INCOGNITO) R.drawable.bg_card_incognito else android.R.color.transparent)
        binding.tabSegmentIncognito.setColorFilter(if (section == Section.INCOGNITO) 0xFFA78BFA.toInt() else ContextCompat.getColor(this, R.color.ousis_text_secondary))
        binding.tabSegmentGroups.setBackgroundResource(if (section == Section.GROUPS) R.drawable.bg_btn_soft_blue else android.R.color.transparent)
        binding.tabSegmentGroups.setColorFilter(if (section == Section.GROUPS) ContextCompat.getColor(this, R.color.ousis_black) else ContextCompat.getColor(this, R.color.ousis_text_secondary))

        if (section == Section.GROUPS) {
            val grouped = OusisApp.tabs.filter { it.groupName.isNotBlank() }.groupBy { it.groupName }
            val collapsedSet = OusisApp.prefs.getCollapsedGroups()
            binding.tvDragHint.text = if (grouped.isEmpty()) "Drag a tab onto another in Tabs to create a group" else "${grouped.size} group(s) · Tap to open · Long-press to edit"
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
                    val collapsed = collapsedSet.contains(name)
                    h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageBitmap(buildGroupThumbnail(tabs))
                    h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = name
                    h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text =
                        "${tabs.size} tab(s) · ${if (collapsed) "Collapsed" else "Expanded"}"
                    h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).apply {
                        setImageResource(if (collapsed) R.drawable.ic_expand else R.drawable.ic_collapse)
                        setOnClickListener { OusisApp.prefs.toggleGroupCollapsed(name); refresh() }
                    }
                    h.itemView.setOnClickListener {
                        OusisApp.activeTabIndex = OusisApp.tabs.indexOf(tabs.first()).coerceAtLeast(0)
                        finish()
                    }
                    h.itemView.setOnLongClickListener {
                        AlertDialog.Builder(this@TabsActivity).setTitle(name)
                            .setItems(arrayOf("Rename & Change Color", "Ungroup all tabs", "Close all tabs in group")) { _, w ->
                                when (w) {
                                    0 -> promptGroupTabsList(tabs, name)
                                    1 -> { tabs.forEach { it.groupName = "" }; refresh() }
                                    2 -> {
                                        OusisApp.tabs.removeAll(tabs.toSet())
                                        if (OusisApp.tabs.isEmpty()) OusisApp.tabs.add(BrowserTab())
                                        OusisApp.activeTabIndex = OusisApp.activeTabIndex.coerceIn(0, OusisApp.tabs.lastIndex)
                                        refresh()
                                    }
                                }
                            }.show()
                        true
                    }
                }
            }
            return
        }

        val sourceList = if (isIncView) incTabs else normalTabs
        displayedTabs = sourceList.filter { t ->
            filter.isEmpty() || t.title.lowercase().contains(filter) || t.url.lowercase().contains(filter)
        }.toMutableList()

        binding.tvDragHint.text = if (isIncView) "Incognito tabs are separate · Drag to reorder/group · Swipe to close"
        else "Hold & drag to reorder · Drop over a tab to group · Swipe to close"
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
                val isSelected = selectedIds.contains(tab.id)
                h.root.setBackgroundResource(
                    when {
                        isSelected -> R.drawable.bg_card_active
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
                    if (multiSelectMode) {
                        if (selectedIds.contains(tab.id)) selectedIds.remove(tab.id) else selectedIds.add(tab.id)
                        updateMultiSelectBar(); notifyItemChanged(pos)
                    } else {
                        val idx = OusisApp.tabs.indexOf(tab)
                        if (idx >= 0) { OusisApp.activeTabIndex = idx; finish() }
                    }
                }
                h.root.setOnLongClickListener {
                    if (!multiSelectMode) showTabLongPressMenu(tab)
                    true
                }
                h.close.setOnClickListener {
                    if (tab.isPinned) Toast.makeText(this@TabsActivity, "Pinned tab is locked", Toast.LENGTH_SHORT).show()
                    else {
                        val idx = OusisApp.tabs.indexOf(tab)
                        if (idx >= 0) closeTabWithUndo(idx, tab)
                    }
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
