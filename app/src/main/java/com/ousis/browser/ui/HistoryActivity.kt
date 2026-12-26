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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityListBinding

class HistoryActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding
    private var filter = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvListTitle.text = "History"
        binding.btnListAction.text = "Clear"
        binding.btnBack.setOnClickListener { finish() }
        binding.btnListAction.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Clear history?")
                .setPositiveButton("Clear") { _, _ -> OusisApp.prefs.clearHistory(); refresh() }
                .setNegativeButton("Cancel", null)
                .show()
        }
        binding.ivEmptyIcon.setImageResource(R.drawable.ic_history)
        binding.tvEmptyTitle.text = "No browsing history yet"
        binding.etListSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filter = s?.toString()?.trim()?.lowercase() ?: ""
                refresh()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        binding.rvList.layoutManager = LinearLayoutManager(this)
        refresh()
    }

    private fun refresh() {
        val list = OusisApp.prefs.getHistory().filter {
            filter.isEmpty() || it.title.lowercase().contains(filter) || it.url.lowercase().contains(filter)
        }
        binding.emptyStateView.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        binding.rvList.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_simple_row, p, false)) {}
            override fun getItemCount() = list.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val item = list[pos]
                h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageResource(R.drawable.ic_history)
                h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = item.title
                h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text = item.url
                h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).apply {
                    setImageResource(R.drawable.ic_delete)
                    setOnClickListener {
                        val all = OusisApp.prefs.getHistory()
                        all.removeAll { it.url == item.url && it.timestamp == item.timestamp }
                        OusisApp.prefs.saveHistory(all)
                        refresh()
                    }
                }
                h.itemView.setOnClickListener {
                    startActivity(Intent(this@HistoryActivity, MainActivity::class.java).apply {
                        putExtra("open_url", item.url)
                        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    })
                    finish()
                }
            }
        }
    }
}
