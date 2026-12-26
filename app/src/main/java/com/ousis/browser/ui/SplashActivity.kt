package com.ousis.browser.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.UnderlineSpan
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.ousis.browser.R
import com.ousis.browser.databinding.ActivitySplashBinding

class SplashActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySplashBinding
    private var pausedForTerms = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Color only the letter 'i' in "ousis" with solid Ousis blue
        val logo = SpannableString("ousis")
        logo.setSpan(
            ForegroundColorSpan(ContextCompat.getColor(this, R.color.ousis_blue)),
            3, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        binding.tvSplashLogo.text = logo

        val terms = SpannableString(getString(R.string.terms_link))
        terms.setSpan(UnderlineSpan(), 0, terms.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        binding.tvTerms.text = terms
        binding.tvTerms.setOnClickListener {
            pausedForTerms = true
            AlertDialog.Builder(this)
                .setTitle("Terms & Policies")
                .setMessage("Ousis stores your history, bookmarks, and preferences locally on your device. Incognito tabs do not save browsing history or cookies.")
                .setPositiveButton("Close") { _, _ -> launchMain() }
                .setCancelable(false)
                .show()
        }

        Handler(Looper.getMainLooper()).postDelayed({
            if (!pausedForTerms && !isFinishing) launchMain()
        }, 1200)
    }

    private fun launchMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
