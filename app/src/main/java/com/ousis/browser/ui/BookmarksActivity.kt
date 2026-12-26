package com.ousis.browser.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityListBinding

class BookmarksActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding
    private var query = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvTitle.text = "Bookmarks"
        binding.btnAction.visibility = View.INVISIBLE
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

    private fun render() {
        val list = OusisApp.prefs.getBookmarks().filter {
            query.isEmpty() || it.title.lowercase().contains(query) || it.url.lowercase().contains(query)
        }
        binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        binding.rvList.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_simple_row, parent, false)) {}
            override fun getItemCount() = list.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val item = list[pos]
                h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageResource(R.drawable.ic_bookmark)
                h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = item.title
                h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text = item.url
                h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).apply {
                    setImageResource(R.drawable.ic_close)
                    setOnClickListener {
                        OusisApp.prefs.saveBookmarks(OusisApp.prefs.getBookmarks().filterNot { it.url == item.url })
                        render()
                    }
                }
                h.itemView.setOnClickListener {
                    startActivity(Intent(this@BookmarksActivity, MainActivity::class.java).setData(Uri.parse(item.url)))
                    finish()
                }
            }
        }
    }
}
