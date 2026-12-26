package com.ousis.browser.ui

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

class SiteSettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityListBinding
    private data class Item(val title: String, val subtitle: String, val icon: Int, val onToggle: () -> Unit)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tvListTitle.text = "Site Settings"
        binding.etListSearch.visibility = View.GONE
        binding.btnListAction.text = ""
        binding.btnBack.setOnClickListener { finish() }
        binding.rvList.layoutManager = LinearLayoutManager(this)
        render()
    }

    private fun render() {
        val p = OusisApp.prefs
        val items = listOf(
            Item("JavaScript", if (p.javaScriptEnabled) "Allowed" else "Blocked", R.drawable.ic_code) { p.javaScriptEnabled = !p.javaScriptEnabled; render() },
            Item("Location", if (p.allowLocation) "Allowed" else "Blocked", R.drawable.ic_location) { p.allowLocation = !p.allowLocation; render() },
            Item("Camera", if (p.allowCamera) "Allowed" else "Blocked", R.drawable.ic_camera) { p.allowCamera = !p.allowCamera; render() },
            Item("Microphone", if (p.allowMic) "Allowed" else "Blocked", R.drawable.ic_mic) { p.allowMic = !p.allowMic; render() },
            Item("Notifications", if (p.allowNotifications) "Allowed" else "Blocked", R.drawable.ic_notifications) { p.allowNotifications = !p.allowNotifications; render() },
            Item("Pop-ups & redirects", if (p.allowPopups) "Allowed" else "Blocked", R.drawable.ic_fullscreen) { p.allowPopups = !p.allowPopups; render() }
        )
        binding.rvList.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(p: ViewGroup, t: Int) =
                object : RecyclerView.ViewHolder(LayoutInflater.from(p.context).inflate(R.layout.item_simple_row, p, false)) {}
            override fun getItemCount() = items.size
            override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) {
                val r = items[pos]
                h.itemView.findViewById<ImageView>(R.id.ivRowIcon).setImageResource(r.icon)
                h.itemView.findViewById<TextView>(R.id.tvRowTitle).text = r.title
                h.itemView.findViewById<TextView>(R.id.tvRowSubtitle).text = r.subtitle
                h.itemView.findViewById<ImageButton>(R.id.btnRowEnd).setImageResource(R.drawable.ic_chevron_right)
                h.itemView.setOnClickListener { r.onToggle() }
            }
        }
    }
}
