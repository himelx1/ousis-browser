package com.ousis.browser.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ousis.browser.OusisApp
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivityListBinding

class SiteSettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvTitle.text = "Site settings"
        binding.etSearch.visibility = View.GONE
        binding.btnAction.visibility = View.INVISIBLE
        binding.btnBack.setOnClickListener { finish() }
        binding.rvList.layoutManager = LinearLayoutManager(this)
        render()
    }

    private fun render() {
        val p = OusisApp.prefs
        val rows = listOf(
            SettingRow(R.drawable.ic_location, "Location", "Allow websites to request location", if (p.allowLocation) "Allowed" else "Blocked") {
                p.allowLocation = !p.allowLocation; render()
            },
            SettingRow(R.drawable.ic_camera, "Camera", "Allow websites to use camera", if (p.allowCamera) "Allowed" else "Blocked") {
                p.allowCamera = !p.allowCamera; render()
            },
            SettingRow(R.drawable.ic_mic, "Microphone", "Allow websites to use microphone", if (p.allowMic) "Allowed" else "Blocked") {
                p.allowMic = !p.allowMic; render()
            },
            SettingRow(R.drawable.ic_notifications, "Notifications", "Website notification prompts", if (p.allowNotifications) "Allowed" else "Blocked") {
                p.allowNotifications = !p.allowNotifications; render()
            },
            SettingRow(R.drawable.ic_code, "JavaScript", "Run scripts on websites", if (p.javaScriptEnabled) "Allowed" else "Blocked") {
                p.javaScriptEnabled = !p.javaScriptEnabled; render()
            },
            SettingRow(R.drawable.ic_share, "Pop-ups & redirects", "Allow sites to open pop-up windows", if (p.allowPopups) "Allowed" else "Blocked") {
                p.allowPopups = !p.allowPopups; render()
            }
        )
        binding.rvList.adapter = object : RecyclerView.Adapter<SettingsActivity.RowVH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                SettingsActivity.RowVH(LayoutInflater.from(parent.context).inflate(R.layout.item_simple_row, parent, false))
            override fun getItemCount() = rows.size
            override fun onBindViewHolder(h: SettingsActivity.RowVH, pos: Int) {
                val r = rows[pos]
                h.icon.setImageResource(r.icon)
                h.title.text = r.title
                h.subtitle.text = r.subtitle
                h.value.visibility = View.VISIBLE
                h.value.text = r.value
                h.itemView.setOnClickListener { r.onClick() }
            }
        }
    }
}
