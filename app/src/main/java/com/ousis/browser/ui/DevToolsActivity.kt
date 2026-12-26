package com.ousis.browser.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.ousis.browser.OusisApp
import com.ousis.browser.databinding.ActivityDevToolsBinding

class DevToolsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityDevToolsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDevToolsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBack.setOnClickListener { finish() }
        binding.tvOutput.text = OusisApp.lastPageSource.ifBlank { "Open a webpage and tap Page Source or run JavaScript above." }

        binding.btnRunJs.setOnClickListener {
            val js = binding.etJsInput.text.toString().trim()
            val wv = OusisApp.activeWebViewRef
            if (wv == null || js.isEmpty()) {
                Toast.makeText(this, "Open a webpage and enter JS code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            wv.evaluateJavascript(js) { result ->
                runOnUiThread { binding.tvOutput.text = "Result:\n$result" }
            }
        }

        binding.btnCopyOutput.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Ousis DevTools", binding.tvOutput.text))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }
    }
}
