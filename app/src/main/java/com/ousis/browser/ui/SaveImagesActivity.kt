package com.ousis.browser.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivitySaveImagesBinding
import com.ousis.browser.util.Utils
import java.net.URL
import kotlin.concurrent.thread

class SaveImagesActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySaveImagesBinding
    private val selected = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySaveImagesBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val images = OusisApp.extractedImages
        binding.btnBack.setOnClickListener { finish() }
        binding.rvImages.layoutManager = GridLayoutManager(this, 3)

        binding.btnSelectAll.setOnClickListener {
            if (selected.size == images.size) selected.clear() else selected.addAll(images)
            updateCount()
            binding.rvImages.adapter?.notifyDataSetChanged()
        }

        binding.btnDownloadSelected.setOnClickListener {
            if (selected.isEmpty()) {
                Toast.makeText(this, "Select at least one image", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            selected.forEach { Utils.startDownload(this, it) }
            finish()
        }

        binding.rvImages.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_image_grid, parent, false)) {}
            override fun getItemCount() = images.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val url = images[pos]
                val iv = h.itemView.findViewById<ImageView>(R.id.ivThumb)
                val cb = h.itemView.findViewById<CheckBox>(R.id.cbSelect)
                cb.isChecked = selected.contains(url)
                iv.setImageDrawable(null)
                thread {
                    val bmp = runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) } }.getOrNull()
                    if (bmp != null) runOnUiThread { iv.setImageBitmap(bmp) }
                }
                cb.setOnClickListener {
                    if (cb.isChecked) selected.add(url) else selected.remove(url)
                    updateCount()
                }
                iv.setOnClickListener {
                    startActivity(Intent(this@SaveImagesActivity, ImageViewerActivity::class.java).putExtra("image_url", url))
                }
            }
        }
        updateCount()
    }

    private fun updateCount() {
        binding.btnDownloadSelected.text = "Download Selected (${selected.size})"
    }
}
