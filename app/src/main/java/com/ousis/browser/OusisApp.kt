package com.ousis.browser

import android.app.Application
import android.webkit.WebView
import androidx.appcompat.app.AppCompatDelegate
import com.ousis.browser.data.PrefsManager
import com.ousis.browser.model.BrowserTab
import com.ousis.browser.model.MediaEntry

class OusisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = PrefsManager(this)
        applyTheme(prefs.themeMode)
    }

    companion object {
        lateinit var instance: OusisApp
            private set
        lateinit var prefs: PrefsManager
            private set

        val tabs = mutableListOf<BrowserTab>()
        var activeTabIndex = 0
        var lastClosedTab: BrowserTab? = null
        var lastMediaList = mutableListOf<MediaEntry>()
        var lastPageSource = ""
        var activeWebViewRef: WebView? = null

        fun applyTheme(mode: String) {
            when (mode) {
                "light" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                "dark" -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                else -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            }
        }
    }
}
