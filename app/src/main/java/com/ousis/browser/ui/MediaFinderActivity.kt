package com.ousis.browser.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityMediaFinderBinding
import com.ousis.browser.model.MediaEntry
import com.ousis.browser.util.Utils
import com.ousis.browser.web.JsScripts
import java.net.URL
import kotlin.concurrent.thread

class MediaFinderActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMediaFinderBinding
    private val filters = listOf("all", "image", "video", "audio", "gif", "font", "pdf")
    private var activeFilter = "all"
    private val selected = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMediaFinderBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBack.setOnClickListener { finish() }
        binding.rvMedia.layoutManager = LinearLayoutManager(this)
        renderChips()

        binding.btnFindNow.setOnClickListener {
            val wv = OusisApp.activeWebViewRef
            if (wv == null) {
                Toast.makeText(this, "Open a webpage first, then tap Find Media", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            wv.evaluateJavascript(JsScripts.SCAN_ALL_MEDIA, null)
            binding.tvMediaStatus.text = "Scanning active page..."
            binding.rvMedia.postDelayed({ renderList() }, 450)
        }

        binding.btnSelectAll.setOnClickListener {
            val visible = filteredList().map { it.url }
            if (selected.size == visible.size && visible.isNotEmpty()) selected.clear() else selected.addAll(visible)
            renderList()
        }

        binding.btnDownloadSelected.setOnClickListener {
            if (selected.isEmpty()) {
                Toast.makeText(this, "Select media items first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            selected.forEach { Utils.startDownload(this, it) }
            Toast.makeText(this, "Started ${selected.size} download(s)", Toast.LENGTH_SHORT).show()
            finish()
        }

        renderList()
    }

    private fun renderChips() {
        binding.chipRow.removeAllViews()
        filters.forEach { f ->
            val chip = TextView(this).apply {
                text = f.uppercase()
                textSize = 12f
                setPadding(30, 14, 30, 14)
                val active = f == activeFilter
                setBackgroundResource(if (active) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
                setTextColor(ContextCompat.getColor(context, if (active) R.color.ousis_white else R.color.ousis_text_primary))
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.marginEnd = 12
                layoutParams = lp
                setOnClickListener {
                    activeFilter = f
                    renderChips()
                    renderList()
                }
            }
            binding.chipRow.addView(chip)
        }
    }

    private fun filteredList(): List<MediaEntry> =
        if (activeFilter == "all") OusisApp.lastMediaList
        else OusisApp.lastMediaList.filter { it.type.equals(activeFilter, ignoreCase = true) }

    private fun renderList() {
        val items = filteredList()
        binding.tvMediaStatus.text = "Found ${items.size} item(s) · Filter: ${activeFilter.uppercase()}"
        binding.btnDownloadSelected.text = "Download Selected (${selected.size})"
        binding.rvMedia.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_media_row, p, false)) {}
            override fun getItemCount() = items.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val m = items[pos]
                val cb = h.itemView.findViewById<CheckBox>(R.id.cbMedia)
                val iv = h.itemView.findViewById<ImageView>(R.id.ivMediaThumb)
                h.itemView.findViewById<TextView>(R.id.tvMediaName).text = m.name
                h.itemView.findViewById<TextView>(R.id.tvMediaMeta).text = "${m.type.uppercase()} · ${m.url}"
                cb.isChecked = selected.contains(m.url)
                cb.setOnClickListener {
                    if (cb.isChecked) selected.add(m.url) else selected.remove(m.url)
                    binding.btnDownloadSelected.text = "Download Selected (${selected.size})"
                }
                if (m.type == "image" || m.type == "gif") {
                    thread {
                        val bmp = runCatching { URL(m.url).openStream().use { BitmapFactory.decodeStream(it) } }.getOrNull()
                        if (bmp != null) runOnUiThread { iv.setImageBitmap(bmp) }
                    }
                    iv.setOnClickListener {
                        startActivity(Intent(this@MediaFinderActivity, ImageViewerActivity::class.java).putExtra("image_url", m.url))
                    }
                } else {
                    iv.setImageResource(when (m.type) {
                        "video" -> R.drawable.ic_video
                        "audio" -> R.drawable.ic_tts
                        "pdf" -> R.drawable.ic_save_page
                        else -> R.drawable.ic_media_finder
                    })
                    iv.setOnClickListener {
                        if (m.type == "video") startActivity(Intent(this@MediaFinderActivity, VideoPlayerActivity::class.java).putExtra("video_url", m.url))
                    }
                }
            }
        }
    }
}
