package com.ousis.browser.ui

import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.ousis.browser.databinding.ActivityImageViewerBinding
import com.ousis.browser.util.Utils
import java.net.URL
import kotlin.concurrent.thread

class ImageViewerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityImageViewerBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityImageViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val url = intent.getStringExtra("image_url") ?: ""
        binding.btnBack.setOnClickListener { finish() }
        binding.btnShare.setOnClickListener { if (url.isNotBlank()) Utils.shareText(this, url) }
        binding.btnSave.setOnClickListener { if (url.isNotBlank()) Utils.startDownload(this, url) }

        if (url.isNotBlank()) {
            thread {
                val bmp = runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) } }.getOrNull()
                runOnUiThread {
                    if (bmp != null) binding.ivFullImage.setImageBitmap(bmp)
                    else Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
