package com.ousis.browser.ui

import android.app.DownloadManager
import android.content.Intent
import android.os.Bundle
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

class DownloadsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvTitle.text = "Downloads"
        binding.etSearch.visibility = View.GONE
        binding.btnAction.setOnClickListener {
            OusisApp.prefs.saveDownloads(emptyList())
            render()
        }
        binding.btnBack.setOnClickListener { finish() }
        binding.rvList.layoutManager = LinearLayoutManager(this)
        render()
    }

    private fun render() {
        val list = OusisApp.prefs.getDownloads()
        binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        binding.rvList.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_simple_row, parent, false)) {}
            override fun getItemCount() = list.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val item = list[pos]
                h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageResource(R.drawable.ic_download)
                h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = item.fileName
                h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text = item.mimeType
                h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).apply {
                    setImageResource(R.drawable.ic_close)
                    setOnClickListener {
                        OusisApp.prefs.saveDownloads(OusisApp.prefs.getDownloads().filterNot { it.downloadId == item.downloadId })
                        render()
                    }
                }
                h.itemView.setOnClickListener {
                    if (item.mimeType.startsWith("video/")) {
                        startActivity(Intent(this@DownloadsActivity, VideoPlayerActivity::class.java).putExtra("video_url", item.url))
                    } else if (item.mimeType.startsWith("image/")) {
                        startActivity(Intent(this@DownloadsActivity, ImageViewerActivity::class.java).putExtra("image_url", item.url))
                    } else {
                        startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                    }
                }
            }
        }
    }
}
