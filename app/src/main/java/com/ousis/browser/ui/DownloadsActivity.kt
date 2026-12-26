package com.ousis.browser.ui

import android.app.DownloadManager
import android.content.Context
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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityListBinding
import com.ousis.browser.model.DownloadRecord
import com.ousis.browser.util.Utils

class DownloadsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding
    private var filter = ""
    private var activeCat = "ALL"
    private val categories = listOf("ALL", "VIDEO", "AUDIO", "IMAGES", "DOCS", "ARCHIVES")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvListTitle.text = "Downloads"
        binding.btnListAction.text = "Clear"
        binding.btnBack.setOnClickListener { finish() }
        binding.btnListAction.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Clear download history?")
                .setPositiveButton("Clear") { _, _ -> OusisApp.prefs.saveDownloads(emptyList()); refresh() }
                .setNegativeButton("Cancel", null)
                .show()
        }
        binding.ivEmptyIcon.setImageResource(R.drawable.ic_download)
        binding.tvEmptyTitle.text = "No downloads yet"

        binding.listChipsScroll.visibility = View.VISIBLE
        renderChips()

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

    private fun renderChips() {
        binding.listChipsRow.removeAllViews()
        val d = resources.displayMetrics.density
        categories.forEach { cat ->
            val chip = TextView(this).apply {
                text = cat
                textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding((14 * d).toInt(), (7 * d).toInt(), (14 * d).toInt(), (7 * d).toInt())
                setBackgroundResource(if (cat == activeCat) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
                setTextColor(
                    if (cat == activeCat) ContextCompat.getColor(context, R.color.ousis_white)
                    else ContextCompat.getColor(context, R.color.ousis_text_primary)
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
                setOnClickListener { activeCat = cat; renderChips(); refresh() }
            }
            binding.listChipsRow.addView(chip)
        }
    }

    private fun categoryOf(r: DownloadRecord): String {
        val m = r.mimeType.lowercase()
        val n = r.fileName.lowercase()
        return when {
            m.startsWith("video/") || n.endsWith(".mp4") || n.endsWith(".webm") || n.endsWith(".mkv") -> "VIDEO"
            m.startsWith("audio/") || n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".m4a") -> "AUDIO"
            m.startsWith("image/") || n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".webp") || n.endsWith(".gif") -> "IMAGES"
            m.contains("pdf") || m.contains("document") || n.endsWith(".pdf") || n.endsWith(".doc") || n.endsWith(".txt") -> "DOCS"
            m.contains("zip") || m.contains("rar") || n.endsWith(".zip") || n.endsWith(".7z") || n.endsWith(".tar") -> "ARCHIVES"
            else -> "DOCS"
        }
    }

    private fun queryInfo(id: Long): Triple<Int, Long, String?> {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val c = dm.query(DownloadManager.Query().setFilterById(id)) ?: return Triple(-1, 0L, null)
        return c.use {
            if (it.moveToFirst()) {
                val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val uri = it.getString(it.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))
                Triple(status, total, uri)
            } else Triple(-1, 0L, null)
        }
    }

    private fun refresh() {
        val list = OusisApp.prefs.getDownloads().filter { r ->
            (activeCat == "ALL" || categoryOf(r) == activeCat) &&
                (filter.isEmpty() || r.fileName.lowercase().contains(filter) || r.url.lowercase().contains(filter))
        }
        binding.emptyStateView.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        binding.rvList.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_simple_row, p, false)) {}
            override fun getItemCount() = list.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val item = list[pos]
                val (status, totalBytes, localUri) = queryInfo(item.downloadId)
                val statusLabel = when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> "Completed"
                    DownloadManager.STATUS_FAILED -> "Failed · Tap to retry"
                    DownloadManager.STATUS_RUNNING -> "Downloading..."
                    DownloadManager.STATUS_PAUSED -> "Paused"
                    DownloadManager.STATUS_PENDING -> "Pending"
                    else -> "Saved"
                }
                val sizeStr = Utils.formatBytes(totalBytes).let { if (it.isNotBlank()) " · $it" else "" }
                h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageResource(R.drawable.ic_download)
                h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = item.fileName
                h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text = "$statusLabel$sizeStr"
                h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).apply {
                    setImageResource(R.drawable.ic_delete)
                    setOnClickListener {
                        val all = OusisApp.prefs.getDownloads()
                        all.removeAll { it.downloadId == item.downloadId }
                        OusisApp.prefs.saveDownloads(all)
                        refresh()
                    }
                }
                h.itemView.setOnClickListener {
                    if (status == DownloadManager.STATUS_FAILED) {
                        Utils.startDownload(this@DownloadsActivity, item.url, mime = item.mimeType)
                        refresh()
                    } else if (localUri != null) {
                        runCatching {
                            startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(localUri), item.mimeType.ifBlank { "*/*" })
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }, "Open with"))
                        }.onFailure { Toast.makeText(this@DownloadsActivity, "No app to open this file", Toast.LENGTH_SHORT).show() }
                    } else {
                        startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                    }
                }
            }
        }
    }
}
