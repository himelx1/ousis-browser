package com.ousis.browser.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.ousis.browser.databinding.ActivityVideoPlayerBinding
import com.ousis.browser.util.Utils

class VideoPlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityVideoPlayerBinding
    private var player: ExoPlayer? = null
    private val speeds = floatArrayOf(1.0f, 1.25f, 1.5f, 2.0f, 0.75f)
    private var speedIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityVideoPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val url = intent.getStringExtra("video_url") ?: ""
        binding.btnBack.setOnClickListener { finish() }
        binding.btnDownloadVideo.setOnClickListener {
            if (url.isNotBlank()) Utils.startDownload(this, url, mimeType = "video/mp4")
        }
        binding.tvSpeed.setOnClickListener {
            speedIndex = (speedIndex + 1) % speeds.size
            val s = speeds[speedIndex]
            player?.setPlaybackSpeed(s)
            binding.tvSpeed.text = "${s}x"
        }

        if (url.isNotBlank()) {
            player = ExoPlayer.Builder(this).build().also { exo ->
                binding.playerView.player = exo
                exo.setMediaItem(MediaItem.fromUri(url))
                exo.prepare()
                exo.playWhenReady = true
            }
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
